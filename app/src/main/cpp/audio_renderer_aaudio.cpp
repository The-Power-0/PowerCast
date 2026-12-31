// PowerCast audio renderer. ALAC and AAC-ELD decode on their existing threads;
// the bounded PCM queue isolates RTP and MediaCodec from blocking AAudio I/O.
#include "audio_renderer_aaudio.h"
#include "audio_buffer.h"
#include "spatial_audio.h"
#include "visualizer.h"
#include <ALACDecoder.h>
#include <ALACBitUtilities.h>
#include <aaudio/AAudio.h>
#include <android/log.h>
#include <media/NdkMediaCodec.h>
#include <media/NdkMediaFormat.h>
#include <atomic>
#include <chrono>
#include <condition_variable>
#include <mutex>
#include <new>
#include <system_error>
#include <thread>
#include <time.h>

#define TAG "PowerCast-audio"
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, TAG, __VA_ARGS__)
#define LOGW(...) __android_log_print(ANDROID_LOG_WARN, TAG, __VA_ARGS__)
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, TAG, __VA_ARGS__)

namespace {
using namespace pc_audio;
using Clock = std::chrono::steady_clock;
using namespace std::chrono_literals;
constexpr int kChannels = 2;
constexpr int kAlacFrameSize = 352;
constexpr int kChunk = 1024;
constexpr int kWriteTimeoutNs = 50 * 1000 * 1000;
constexpr int kMaxEncodedBytes = 65536;

// Codec/control lock is never acquired by the sink or AAC drain. The short
// queue lock protects copies and state only; never hold it over platform I/O.
std::mutex control, queue_lock;
std::condition_variable wake;
PcmRing<QUEUE_FRAMES> queue;
std::thread writer;
bool active = false; // control lock
bool stopping = false; // queue lock
uint32_t generation = 1; // queue lock
int kind = 0; // control lock: 2 ALAC / 8 AAC
bool mirror = false; // queue lock
Clock::time_point last_pcm{};
Clock::time_point first_pcm{}; // queue lock: start of the current nonempty run
ALACDecoder *alac = nullptr;
// Retain the inherited oversized decoder scratch allowance, with fixed storage.
alignas(16) std::array<uint8_t, kAlacFrameSize * kChannels * sizeof(int16_t) * 4> pcm{};
AMediaCodec *aac = nullptr;
bool aac_started = false;
std::thread aac_drain;
std::atomic<bool> aac_run{false};
int64_t aac_pts_frames = 0; // control lock
unsigned aac_failures = 0; // control lock
Clock::time_point aac_retry{};

std::atomic<int> spatial{spatial_config(STEREO, 100)};
std::atomic<int> profile{RESILIENT}, output_state{IDLE}, sink_buffer{0}, delay{-1}, queued{0};
std::atomic<uint32_t> xruns{0}, recoveries{0}, drops{0}, short_writes{0},
    output_errors{0}, decoder_errors{0}, input_drops{0};

const uint8_t kAlacCookie[] = {
    0x00,0x00,0x01,0x60,0x00,0x10,0x28,0x0a,
    0x0e,0x02,0x00,0xff,0x00,0x00,0x10,0x00,
    0x00,0x02,0x00,0x00,0x00,0x00,0xac,0x44,
};

struct Sink {
    // All stream calls are made by the same writer thread, including close.
    AAudioStream *stream = nullptr;
    int burst = 0, capacity = 0, base = 0, buffer = 0, last_xruns = 0;
    bool is_mirror = false;
    int64_t position_anchor=-1, time_anchor_ns=0;
    Clock::time_point last_check{}, last_growth{}, last_write{}, last_delay{};

    void close() {
        if (stream) {
            AAudioStream_requestStop(stream);
            AAudioStream_close(stream);
            stream = nullptr;
        }
        sink_buffer.store(0);
        delay.store(-1);
        position_anchor=-1; time_anchor_ns=0;
    }
    bool open(bool for_mirror) {
        is_mirror = for_mirror;
        AAudioStreamBuilder *builder = nullptr;
        if (AAudio_createStreamBuilder(&builder) != AAUDIO_OK || !builder) return false;
        AAudioStreamBuilder_setDirection(builder, AAUDIO_DIRECTION_OUTPUT);
        AAudioStreamBuilder_setFormat(builder, AAUDIO_FORMAT_PCM_I16);
        AAudioStreamBuilder_setSampleRate(builder, RATE);
        AAudioStreamBuilder_setChannelCount(builder, kChannels);
        AAudioStreamBuilder_setSharingMode(builder, AAUDIO_SHARING_MODE_SHARED);
        AAudioStreamBuilder_setPerformanceMode(builder, AAUDIO_PERFORMANCE_MODE_NONE);
        AAudioStreamBuilder_setUsage(builder, AAUDIO_USAGE_MEDIA);
        AAudioStreamBuilder_setBufferCapacityInFrames(builder, RATE);
        const auto result = AAudioStreamBuilder_openStream(builder, &stream);
        AAudioStreamBuilder_delete(builder);
        if (result != AAUDIO_OK || !stream) { LOGW("openStream: %d", result); close(); return false; }
        if (AAudioStream_getFormat(stream) != AAUDIO_FORMAT_PCM_I16 ||
            AAudioStream_getSampleRate(stream) != RATE ||
            AAudioStream_getChannelCount(stream) != kChannels) {
            LOGE("Incompatible AAudio output format"); close(); return false;
        }
        burst = AAudioStream_getFramesPerBurst(stream);
        capacity = AAudioStream_getBufferCapacityInFrames(stream);
        base = base_frames(profile.load(), is_mirror, burst, capacity);
        const int chosen = AAudioStream_setBufferSizeInFrames(stream, base);
        buffer = chosen > 0 ? chosen : AAudioStream_getBufferSizeInFrames(stream);
        if (AAudioStream_requestStart(stream) != AAUDIO_OK) {
            LOGW("AAudio start failed"); close(); return false;
        }
        sink_buffer.store(std::max(0, buffer));
        last_xruns = std::max(0, AAudioStream_getXRunCount(stream));
        last_check = last_growth = last_write = Clock::now();
        last_delay = Clock::time_point{};
        LOGI("AAudio ready: %d Hz stereo, buffer=%d burst=%d capacity=%d", RATE, buffer, burst, capacity);
        return true;
    }

    // Map the newest accepted sample to the AAudio playout clock, rather
    // than adding a stale queue delay to when Java happens to poll.
    void visualizer_timing(int64_t &accepted_ms, int64_t &presentation_ms) {
        struct timespec ts{};
        if (clock_gettime(CLOCK_MONOTONIC, &ts) != 0) return;
        const int64_t now_ns=static_cast<int64_t>(ts.tv_sec)*1000000000LL+ts.tv_nsec;
        accepted_ms=now_ns/1000000;
        presentation_ms=accepted_ms+std::max(0,delay.load());
        if (position_anchor<0 || time_anchor_ns<=0) return;
        const int64_t written=AAudioStream_getFramesWritten(stream);
        if (written<position_anchor || written-position_anchor>3LL*RATE) return;
        const int64_t tail_ns=time_anchor_ns+(written-position_anchor)*1000000000LL/RATE;
        presentation_ms=std::clamp(tail_ns/1000000,accepted_ms,accepted_ms+1000);
    }
    void after_write() {
        const auto now = Clock::now();
        // Timing only while audio flows: 10Hz for a visible reactive mode,
        // 1Hz for on-demand diagnostics when the visualizer is disabled.
        const auto timing_period = powercast_visualizer_is_enabled() ? 100ms : 1000ms;
        if (now - last_delay >= timing_period) {
            last_delay = now;
            const int64_t written = AAudioStream_getFramesWritten(stream);
            int64_t position = 0, time_ns = 0;
            int ms = -1;
            struct timespec ts{};
            if (AAudioStream_getTimestamp(stream, CLOCK_MONOTONIC, &position, &time_ns) == AAUDIO_OK &&
                clock_gettime(CLOCK_MONOTONIC, &ts) == 0) {
                ms = timestamp_delay_ms(written, position, time_ns,
                    static_cast<int64_t>(ts.tv_sec) * 1000000000LL + ts.tv_nsec);
            }
            if (ms >= 0) { position_anchor=position; time_anchor_ns=time_ns; }
            else {
                position_anchor=-1; time_anchor_ns=0;
                ms = delay_ms(written, AAudioStream_getFramesRead(stream));
            }
            delay.store(ms);
        }
        // Ignore XRuns during intentional idle gaps / initial restart when
        // tuning. The platform count is still informational in diagnostics.
        const bool gap = now - last_write > 250ms;
        last_write = now;
        if (gap || now - last_check >= 1s) {
            last_check = now;
            const int current = AAudioStream_getXRunCount(stream);
            if (current < 0) return; // unsupported on some devices
            const int increase = current >= last_xruns ? current - last_xruns : 0;
            last_xruns = current;
            if (increase) xruns.fetch_add(static_cast<uint32_t>(increase));
            if (gap) { last_growth = now; return; }
            if (is_mirror) return; // keep the existing A/V buffer policy.
            int target = buffer;
            if (increase > 0) {
                target = grown_frames(buffer, burst, capacity);
                last_growth = now;
            } else if (profile.load() != RESILIENT && now - last_growth >= 60s) {
                target = shrunk_frames(buffer, base, burst);
                last_growth = now;
            }
            if (target > 0 && target != buffer) {
                const int applied = AAudioStream_setBufferSizeInFrames(stream, target);
                if (applied > 0) { buffer = applied; sink_buffer.store(applied); }
            }
        }
    }
};

void discard_pending_locked() {
    drops.fetch_add(static_cast<uint32_t>(queue.clear()));
    queued.store(0);
}

void output_loop() {
    Sink sink;
    SpatialAudio matrix;
    uint32_t seen = 0;
    unsigned failures = 0;
    auto retry_at = Clock::time_point{};
    bool prebuffer = true;
    std::array<int16_t, kChunk * kChannels> block{};
    for (;;) {
        bool mode;
        {
            std::unique_lock<std::mutex> lock(queue_lock);
            if (stopping) break;
            if (seen != generation) {
                seen = generation;
                matrix.reset();
                failures = 0; retry_at = Clock::time_point{};
                prebuffer = true;
                lock.unlock();
                sink.close();
                output_state.store(IDLE);
                powercast_visualizer_reset();
                continue;
            }
            if (!queue.size()) {
                if (sink.stream) {
                    // Normal packet cadence is not starvation. Only re-prime
                    // after a sustained input gap; leave the sink alive to
                    // drain any accepted samples and avoid needless restarts.
                    if (wake.wait_for(lock, 250ms, [&]{ return stopping || generation != seen || queue.size(); }))
                        continue;
                    prebuffer = true;
                    if (wake.wait_for(lock, 4750ms, [&]{ return stopping || generation != seen || queue.size(); }))
                        continue;
                    lock.unlock();
                    sink.close();
                    matrix.reset();
                    output_state.store(IDLE);
                    powercast_visualizer_reset();
                } else {
                    wake.wait(lock, [&]{ return stopping || generation != seen || queue.size(); });
                }
                continue;
            }
            if (!sink.stream && Clock::now() < retry_at) {
                wake.wait_until(lock, retry_at, [&]{ return stopping || generation != seen; });
                continue;
            }
            // Never play a stale backlog after a long outage or pause.
            if (!sink.stream && Clock::now() - last_pcm > 2000ms) {
                discard_pending_locked();
                output_state.store(IDLE);
                powercast_visualizer_reset();
                continue;
            }
            mode = mirror;
            if (prebuffer) {
                const int configured = profile.load();
                const auto deadline = first_pcm + std::chrono::milliseconds(prebuffer_timeout_ms(configured));
                const auto target = static_cast<size_t>(prebuffer_frames(configured, mode));
                if (queue.size() < target && Clock::now() < deadline) {
                    wake.wait_until(lock, deadline, [&]{ return stopping || generation != seen || queue.size() >= target; });
                    continue;
                }
                prebuffer = false;
            }
        }
        if (!sink.stream) {
            output_state.store(failures ? RECOVERING : OPENING);
            if (!sink.open(mode)) {
                output_errors.fetch_add(1);
                ++failures;
                retry_at = Clock::now() + std::chrono::milliseconds(retry_ms(failures));
                output_state.store(RECOVERING);
                continue;
            }
            // Treat reopening as successful only after real PCM is accepted.
            matrix.reset();
            output_state.store(failures ? RECOVERING : RUNNING);
        }

        int frames;
        {
            std::lock_guard<std::mutex> lock(queue_lock);
            if (stopping || seen != generation) continue;
            frames = static_cast<int>(queue.pop(block.data(), kChunk));
            queued.store(static_cast<int>(queue.size()));
        }
        if (!frames) continue;
        // Process once, before partial-write retries. AAC/mirroring stays dry.
        matrix.process(block.data(), frames, spatial.load(), sink.is_mirror);
        WriteProgress progress(frames);
        for (;;) {
            {
                std::lock_guard<std::mutex> lock(queue_lock);
                if (stopping || seen != generation) break;
            }
            const int remaining = frames - progress.offset;
            const auto raw = AAudioStream_write(sink.stream, block.data() + progress.offset * kChannels,
                remaining, kWriteTimeoutNs);
            const int result = raw == AAUDIO_ERROR_TIMEOUT ? 0 : raw;
            if (result > 0 && result <= remaining) {
                if (failures) {
                    recoveries.fetch_add(1);
                    failures = 0;
                    output_state.store(RUNNING);
                }
                if (result < remaining) short_writes.fetch_add(1);
                // Only accepted samples feed the effect; no producer-side wait.
                sink.after_write();
                int64_t accepted=0,presentation=0;
                if (powercast_visualizer_beats_enabled()) sink.visualizer_timing(accepted,presentation);
                powercast_visualizer_push(block.data() + progress.offset * kChannels, result, accepted, presentation);
            }
            const auto action = progress.accept(result);
            if (action == WriteProgress::COMPLETE) break;
            if (action == WriteProgress::RECOVER) {
                output_errors.fetch_add(1);
                drops.fetch_add(static_cast<uint32_t>(frames - progress.offset));
                LOGW("Audio output stalled/disconnected (%d); reopening", result);
                sink.close();
                prebuffer = true;
                powercast_visualizer_reset();
                output_state.store(RECOVERING);
                ++failures;
                retry_at = Clock::now() + std::chrono::milliseconds(retry_ms(failures));
                break;
            }
            if (!result) std::this_thread::sleep_for(2ms);
        }
    }
    sink.close();
    output_state.store(IDLE);
}

void enqueue(const void *samples, int frames) {
    if (!samples || frames <= 0) return;
    size_t discarded;
    {
        std::lock_guard<std::mutex> lock(queue_lock);
        if (stopping) return;
        if (!queue.size()) first_pcm = Clock::now();
        discarded = queue.push(samples, static_cast<size_t>(frames));
        queued.store(static_cast<int>(queue.size()));
        last_pcm = Clock::now();
    }
    if (discarded) {
        drops.fetch_add(static_cast<uint32_t>(discarded));
        // Dropped queued PCM was never accepted by AAudio or the visualizer.
        // Resetting here repeatedly starved the post-write FFT/animation.
        // Real flush/reopen operations still reset the visualizer epoch.
    }
    wake.notify_one();
}

bool start_writer() {
    // Resource exhaustion must not escape across a C RTP callback.
    if (writer.joinable()) return true;
    try { writer = std::thread(output_loop); return true; }
    catch (const std::system_error &) { output_errors.fetch_add(1); return false; }
}

void stop_aac() {
    aac_run.store(false);
    if (aac_drain.joinable()) aac_drain.join();
    if (aac) {
        if (aac_started) AMediaCodec_stop(aac);
        AMediaCodec_delete(aac);
    }
    aac = nullptr;
    aac_started = false;
    aac_pts_frames = 0;
}

void drain_aac() {
    bool compatible = true; // Decoder requested PCM16 stereo / 44.1 kHz.
    while (aac_run.load()) {
        AMediaCodecBufferInfo info{};
        const ssize_t idx = AMediaCodec_dequeueOutputBuffer(aac, &info, 50000);
        if (idx >= 0) {
            size_t cap = 0;
            const uint8_t *out = AMediaCodec_getOutputBuffer(aac, idx, &cap);
            if (compatible && out && info.offset >= 0 && info.size > 0 &&
                static_cast<size_t>(info.offset) <= cap &&
                static_cast<size_t>(info.size) <= cap - static_cast<size_t>(info.offset) &&
                info.size % 4 == 0 && aac_run.load()) {
                enqueue(out + info.offset, info.size / 4);
            } else if (info.size > 0 && aac_run.load()) decoder_errors.fetch_add(1);
            AMediaCodec_releaseOutputBuffer(aac, idx, false);
        } else if (idx == AMEDIACODEC_INFO_OUTPUT_FORMAT_CHANGED) {
            AMediaFormat *format = AMediaCodec_getOutputFormat(aac);
            if (format) {
                int32_t rate = RATE, channels = kChannels, encoding = 2;
                AMediaFormat_getInt32(format, AMEDIAFORMAT_KEY_SAMPLE_RATE, &rate);
                AMediaFormat_getInt32(format, AMEDIAFORMAT_KEY_CHANNEL_COUNT, &channels);
                AMediaFormat_getInt32(format, "pcm-encoding", &encoding);
                compatible = rate == RATE && channels == kChannels && encoding == 2;
                LOGI("AAC output format: %s", AMediaFormat_toString(format));
                AMediaFormat_delete(format);
            }
        } else if (idx != AMEDIACODEC_INFO_TRY_AGAIN_LATER &&
                   idx != AMEDIACODEC_INFO_OUTPUT_BUFFERS_CHANGED) {
            decoder_errors.fetch_add(1);
            aac_run.store(false); // next input recreates the decoder
        }
    }
}

bool open_aac() {
    aac = AMediaCodec_createDecoderByType("audio/mp4a-latm");
    if (!aac) return false;
    AMediaFormat *format = AMediaFormat_new();
    if (!format) { stop_aac(); return false; }
    AMediaFormat_setString(format, AMEDIAFORMAT_KEY_MIME, "audio/mp4a-latm");
    AMediaFormat_setInt32(format, AMEDIAFORMAT_KEY_SAMPLE_RATE, RATE);
    AMediaFormat_setInt32(format, AMEDIAFORMAT_KEY_CHANNEL_COUNT, kChannels);
    AMediaFormat_setInt32(format, AMEDIAFORMAT_KEY_AAC_PROFILE, 39);
    static const uint8_t csd[] = {0xF8,0xE8,0x50,0x00};
    AMediaFormat_setBuffer(format, "csd-0", const_cast<uint8_t *>(csd), sizeof(csd));
    const auto configured = AMediaCodec_configure(aac, format, nullptr, nullptr, 0);
    AMediaFormat_delete(format);
    if (configured != AMEDIA_OK || AMediaCodec_start(aac) != AMEDIA_OK) {
        stop_aac(); return false;
    }
    aac_started = true;
    aac_run.store(true);
    try { aac_drain = std::thread(drain_aac); }
    catch (const std::system_error &) { stop_aac(); return false; }
    return true;
}

void reset_queue(bool for_mirror) {
    {
        std::lock_guard<std::mutex> lock(queue_lock);
        // Intentional seek/flush drops are not reported as device failures.
        queue.clear();
        queued.store(0);
        mirror = for_mirror;
        ++generation;
        delay.store(-1);
    }
    powercast_visualizer_reset();
    wake.notify_one();
}

void switch_codec(int next) {
    if (kind == next) return;
    stop_aac();
    delete alac; alac = nullptr;
    kind = next;
    aac_failures = 0;
    aac_retry = Clock::time_point{};
    reset_queue(next == 8);
}
} // namespace

void fireplay_audio_init() {
    std::lock_guard<std::mutex> lock(control);
    if (active) return;
    active = true;
    kind = 0;
    aac_failures = 0;
    aac_retry = Clock::time_point{};
    {
        std::lock_guard<std::mutex> q(queue_lock);
        stopping = false;
        queue.clear();
        queued.store(0);
        ++generation;
    }
    // No audio threads, decoder or output device until real audio arrives.
    xruns.store(0); recoveries.store(0); drops.store(0); short_writes.store(0);
    output_errors.store(0); decoder_errors.store(0); input_drops.store(0);
}

void fireplay_audio_shutdown() {
    std::lock_guard<std::mutex> lock(control);
    active = false;
    stop_aac();
    delete alac; alac = nullptr;
    kind = 0;
    {
        std::lock_guard<std::mutex> q(queue_lock);
        stopping = true;
        queue.clear();
        queued.store(0);
        ++generation;
    }
    wake.notify_one();
    if (writer.joinable()) writer.join();
    powercast_visualizer_reset();
}

void fireplay_audio_flush() {
    std::lock_guard<std::mutex> lock(control);
    if (!active) return;
    // Recreate AAC on the next packet so pre-seek buffered decoder output
    // cannot leak into the new hardware stream.
    stop_aac();
    aac_failures = 0;
    aac_retry = Clock::time_point{};
    reset_queue(kind == 8);
}

void fireplay_audio_push_alac(const uint8_t *encoded, int length) {
    if (!encoded || length <= 0 || length > kMaxEncodedBytes) return;
    std::lock_guard<std::mutex> lock(control);
    if (!active) return;
    switch_codec(2);
    if (!alac) {
        alac = new (std::nothrow) ALACDecoder();
        if (!alac || alac->Init((void *)kAlacCookie, sizeof(kAlacCookie)) != 0) {
            delete alac; alac = nullptr; decoder_errors.fetch_add(1); return;
        }
    }
    // The legacy ALAC bitreader uses multi-byte lookahead. Keep a
    // reusable zero-padded input, not a pointer into a short RTP allocation.
    static std::array<uint8_t, kMaxEncodedBytes + 4096> encoded_scratch{};
    std::memcpy(encoded_scratch.data(), encoded, static_cast<size_t>(length));
    std::memset(encoded_scratch.data() + length, 0, 4096);
    BitBuffer bits;
    BitBufferInit(&bits, encoded_scratch.data(), static_cast<uint32_t>(length));
    uint32_t frames = 0;
    if (alac->Decode(&bits, pcm.data(), kAlacFrameSize, kChannels, &frames) != 0 ||
        frames > kAlacFrameSize) { decoder_errors.fetch_add(1); return; }
    if (frames) {
        if (!start_writer()) { input_drops.fetch_add(1); return; }
        enqueue(pcm.data(), static_cast<int>(frames));
    }
}

void fireplay_audio_push_aac_eld(const uint8_t *encoded, int length) {
    if (!encoded || length <= 0 || length > kMaxEncodedBytes) return;
    std::lock_guard<std::mutex> lock(control);
    if (!active) return;
    switch_codec(8);
    if (!aac_run.load()) {
        if (Clock::now() < aac_retry) { input_drops.fetch_add(1); return; }
        stop_aac();
        if (!open_aac()) {
            decoder_errors.fetch_add(1);
            aac_retry = Clock::now() + std::chrono::milliseconds(retry_ms(++aac_failures));
            return;
        }
        // Rate-limit rapid recreate loops if a decoder starts but fails
        // before returning usable audio. New sessions/flush reset this.
        aac_retry = Clock::now() + 250ms;
        aac_failures = 0;
    }
    if (!start_writer()) { input_drops.fetch_add(1); return; }
    const ssize_t idx = AMediaCodec_dequeueInputBuffer(aac, 10000);
    if (idx < 0) {
        input_drops.fetch_add(1);
        if (idx != AMEDIACODEC_INFO_TRY_AGAIN_LATER) aac_run.store(false);
        return;
    }
    size_t cap = 0;
    uint8_t *buffer = AMediaCodec_getInputBuffer(aac, idx, &cap);
    if (!buffer || static_cast<size_t>(length) > cap) {
        AMediaCodec_queueInputBuffer(aac, idx, 0, 0, 0, 0);
        input_drops.fetch_add(1);
        return;
    }
    std::memcpy(buffer, encoded, static_cast<size_t>(length));
    const int64_t pts = aac_pts_frames * 1000000LL / RATE;
    aac_pts_frames += 480; // AAC ELD frame size in the inherited RAOP format.
    if (AMediaCodec_queueInputBuffer(aac, idx, 0, length, pts, 0) != AMEDIA_OK) {
        decoder_errors.fetch_add(1);
        aac_run.store(false);
    }
}

void fireplay_audio_set_spatial(int mode, int strength, int bass_boost) {
    spatial.store(spatial_config(mode, strength, bass_boost != 0));
}
void fireplay_audio_set_profile(int value) { profile.store(std::clamp(value, 0, 2)); }
int fireplay_audio_delay_ms() { return delay.load(); }
void fireplay_audio_stats(int64_t stats[PC_AUDIO_STATS]) {
    if (!stats) return;
    stats[0] = output_state.load(); stats[1] = xruns.load(); stats[2] = recoveries.load();
    stats[3] = drops.load(); stats[4] = short_writes.load(); stats[5] = output_errors.load();
    stats[6] = queued.load(); stats[7] = sink_buffer.load(); stats[8] = delay.load();
    stats[9] = decoder_errors.load(); stats[10] = input_drops.load();
}

