#pragma once

#include <algorithm>
#include <array>
#include <cstddef>
#include <cstdint>
#include <cstring>

// Stereo PCM16 ring. The caller serializes access. No allocation per packet,
// and a stalled consumer cannot create unbounded latency or memory growth.
template<size_t Capacity> class PcmRing {
    static_assert(Capacity > 0);
    std::array<int16_t, Capacity * 2> data_{};
    size_t head_ = 0, count_ = 0;
public:
    size_t size() const { return count_; }
    size_t clear() { const size_t n = count_; head_ = count_ = 0; return n; }
    size_t push(const void *pcm, size_t frames) {
        if (!pcm || !frames) return 0;
        auto *src = static_cast<const uint8_t *>(pcm);
        size_t dropped = 0;
        // Keep the newest audio when recovery cannot keep up.
        if (frames > Capacity) {
            dropped += frames - Capacity;
            src += (frames - Capacity) * 4;
            frames = Capacity;
        }
        const size_t overflow = count_ + frames > Capacity ? count_ + frames - Capacity : 0;
        head_ = (head_ + overflow) % Capacity;
        count_ -= overflow;
        dropped += overflow;
        const size_t tail = (head_ + count_) % Capacity;
        const size_t first = std::min(frames, Capacity - tail);
        std::memcpy(data_.data() + 2 * tail, src, first * 4);
        if (first < frames) std::memcpy(data_.data(), src + first * 4, (frames - first) * 4);
        count_ += frames;
        return dropped;
    }
    size_t pop(int16_t *out, size_t requested) {
        if (!out) return 0;
        const size_t n = std::min(requested, count_);
        const size_t first = std::min(n, Capacity - head_);
        std::memcpy(out, data_.data() + 2 * head_, first * 4);
        if (first < n) std::memcpy(out + first * 2, data_.data(), (n - first) * 4);
        head_ = (head_ + n) % Capacity;
        count_ -= n;
        return n;
    }
};

namespace pc_audio {
constexpr int RATE = 44100;
constexpr int QUEUE_FRAMES = 88200; // Bounded two-second PCM reservoir (353 KB).
constexpr int MAX_DELAY_MS = 1000;
enum Profile { BALANCED = 0, LOW_LATENCY = 1, RESILIENT = 2 };
enum State { IDLE = 0, OPENING = 1, RUNNING = 2, RECOVERING = 3 };

inline int base_ms(int profile, bool mirror) {
    // Keep the inherited 250 ms target for AAC/mirroring A/V timing.
    if (mirror) return 250;
    return profile == LOW_LATENCY ? 125 : profile == RESILIENT ? 750 : 350;
}
// Hold actual decoded PCM before starting the sink, independently of the
// platform's claimed buffer capacity. Short finite bursts cannot get stuck.
inline int prebuffer_frames(int profile, bool mirror) {
    return mirror || profile == LOW_LATENCY ? 0 : RATE * (profile == RESILIENT ? 500 : 200) / 1000;
}
inline int prebuffer_timeout_ms(int profile) { return profile == RESILIENT ? 800 : 350; }
inline int base_frames(int profile, bool mirror, int burst, int capacity) {
    if (capacity <= 0) return 0;
    return std::clamp(std::max(base_ms(profile, mirror) * RATE / 1000, 2 * std::max(1, burst)), 1, capacity);
}
inline int grown_frames(int current, int burst, int capacity) {
    if (capacity <= 0) return 0;
    // At most one second, never beyond the actual platform capacity.
    const int ceiling = std::min(capacity, RATE);
    if (current >= ceiling) return current;
    return std::min(ceiling, current + std::max(2 * std::max(1, burst), RATE / 50));
}
inline int shrunk_frames(int current, int base, int burst) {
    if (current <= base) return current;
    return std::max(base, current - std::max(1, burst));
}
inline int retry_ms(unsigned failures) {
    return std::min(4000, 250 << std::min(failures ? failures - 1 : 0, 4u));
}

// Negative write error => recover, zero writes are bounded before recovery,
// short writes advance only by frames actually accepted.
struct WriteProgress {
    int total, offset = 0, no_progress = 0;
    explicit WriteProgress(int frames): total(frames) {}
    enum Result { CONTINUE, COMPLETE, RECOVER };
    Result accept(int written) {
        if (written < 0 || written > total - offset) return RECOVER;
        if (!written) return ++no_progress >= 20 ? RECOVER : CONTINUE;
        offset += written;
        no_progress = 0;
        return offset == total ? COMPLETE : CONTINUE;
    }
};

// Estimate presentation delay from a successful AAudio monotonic timestamp.
// If unavailable, use the sink's read counter instead. Never return nonsense.
inline int delay_ms(int64_t written, int64_t presented) {
    if (written < 0 || presented < 0) return -1;
    const int64_t pending = written > presented ? written - presented : 0;
    return static_cast<int>(std::min<int64_t>(pending, RATE) * 1000 / RATE);
}
inline int timestamp_delay_ms(int64_t written, int64_t position,
                              int64_t stamp_ns, int64_t now_ns) {
    if (position < 0 || stamp_ns <= 0 || now_ns <= 0 ||
        stamp_ns > now_ns + 100000000LL || now_ns - stamp_ns > 2000000000LL) return -1;
    // Extrapolate only up to now; avoid arithmetic overflow from bogus counters.
    const int64_t elapsed = std::max<int64_t>(0, now_ns - stamp_ns);
    if (position > INT64_MAX - 2 * RATE) return -1;
    return delay_ms(written, position + elapsed * RATE / 1000000000LL);
}
}

