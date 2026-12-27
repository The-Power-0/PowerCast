#include "visualizer.h"
#include "party_beat.h"
#include "party_intelligence.h"
#include <algorithm>
#include <array>
#include <atomic>
#include <cmath>
#include <cstring>

namespace {
constexpr int N = 1024;
constexpr float RATE = 22050.0f; // 44.1kHz PCM, averaged in pairs.
constexpr float PI = 3.14159265358979323846f;
std::atomic<bool> enabled{false}, beats_enabled{false}, intelligent_enabled{false};
std::atomic<uint32_t> epoch{1};
std::atomic_flag gate = ATOMIC_FLAG_INIT;

// All state below is accessed only while holding the nonblocking gate.
std::array<int16_t, N> left{}, right{};
uint32_t ring_epoch = 0, serial = 0, consumed = 0;
int cursor = 0, count = 0, pending_l = 0, pending_r = 0;
bool have_pending = false;
PartyBeat detector;
struct Timing { int64_t accepted = 0, presentation = 0; };
Timing tail_time;
std::array<Timing,32> beat_events{};
int beat_head=0, beat_count=0;
void queue_beat(Timing event) {
    if (beat_count == int(beat_events.size())) {
        beat_head=(beat_head+1)%int(beat_events.size()); --beat_count;
    }
    beat_events[(beat_head+beat_count)%int(beat_events.size())]=event; ++beat_count;
}

struct TryGate {
    bool acquired = !gate.test_and_set(std::memory_order_acquire);
    ~TryGate() { if (acquired) gate.clear(std::memory_order_release); }
};

void synchronize_epoch(uint32_t e) {
    if (e == ring_epoch) return;
    ring_epoch = e;
    count = cursor = 0;
    serial = consumed = 0;
    have_pending = false;
    detector.reset(); beat_head=beat_count=0; tail_time={};
}

// Immutable FFT tables constructed once on the worker, never in the producer.
struct Tables {
    std::array<float, N> window{};
    std::array<float, N/2> cosines{}, sines{};
    Tables() {
        for (int i=0; i<N; ++i) window[i] = 0.5f - 0.5f * std::cos(2*PI*i/(N-1));
        for (int i=0; i<N/2; ++i) {
            cosines[i] = std::cos(-2*PI*i/N);
            sines[i] = std::sin(-2*PI*i/N);
        }
    }
};
const Tables &tables() { static const Tables t; return t; }

// Pack left/right channels as real/imaginary inputs. For real L/R,
// mean stereo power is (|Z[k]|² + |Z[N-k]|²) / 4, exactly equivalent
// to two independent FFTs. Opposite-phase stereo is not cancelled.
void stereo_fft(const std::array<int16_t,N> &l, const std::array<int16_t,N> &r,
                std::array<float,N/2> &power, bool full) {
    const auto &t = tables();
    std::array<float,N> re{}, im{};
    for (int i=0, j=0; i<N; ++i) {
        const float scale = (1.0f/32768.0f) * t.window[i];
        re[j] = l[i] * scale;
        im[j] = r[i] * scale;
        int bit = N >> 1;
        for (; bit && (j & bit); bit >>= 1) j ^= bit;
        j ^= bit;
    }
    for (int len=2; len<=N; len<<=1) {
        int half=len/2, stride=N/len;
        for (int i=0; i<N; i+=len) for (int j=0; j<half; ++j) {
            const int k=j*stride, a=i+j, b=a+half;
            const float tr=re[b]*t.cosines[k]-im[b]*t.sines[k];
            const float ti=re[b]*t.sines[k]+im[b]*t.cosines[k];
            re[b]=re[a]-tr; im[b]=im[a]-ti;
            re[a]+=tr; im[a]+=ti;
        }
    }
    for (int i=full ? 1 : 2; i<(full ? N/2 : 8); ++i) {
        const int j = N-i;
        power[i] = (re[i]*re[i] + im[i]*im[i] + re[j]*re[j] + im[j]*im[j]) * (4.0f/(N*N));
    }
}

float band_power(const std::array<float,N/2> &power, float low, float high) {
    int lo = std::clamp(static_cast<int>(std::ceil(low*N/RATE)), 1, N/2-1);
    int hi = std::clamp(static_cast<int>(std::ceil(high*N/RATE))-1, lo, N/2-1);
    float peak = 0;
    for (int i=lo; i<=hi; ++i) peak = std::max(peak, power[i]);
    return peak;
}
}

void powercast_visualizer_enable(bool value, bool beats, bool intelligent) {
    const bool intelligenceChanged = intelligent_enabled.exchange(value && beats && intelligent, std::memory_order_acq_rel) != (value && beats && intelligent);
    // Reset on every actual change; no lock is taken by the lifecycle caller.
    const bool changed = beats_enabled.exchange(value && beats, std::memory_order_acq_rel) != (value && beats);
    if ((enabled.exchange(value, std::memory_order_acq_rel) != value) || changed || intelligenceChanged)
        epoch.fetch_add(1, std::memory_order_acq_rel);
}

bool powercast_visualizer_is_enabled() { return enabled.load(std::memory_order_acquire); }
bool powercast_visualizer_beats_enabled() { return enabled.load(std::memory_order_acquire) && beats_enabled.load(std::memory_order_acquire); }
void powercast_visualizer_reset() {
    epoch.fetch_add(1, std::memory_order_acq_rel);
}

void powercast_visualizer_push(const void *pcm, int frames, int64_t accepted, int64_t presentation) {
    if (!enabled.load(std::memory_order_acquire) || !pcm || frames <= 0) return;
    const uint32_t e = epoch.load(std::memory_order_acquire);
    if (intelligent_enabled.load(std::memory_order_acquire)) {
        pc_party_push(pcm,frames,accepted,presentation,e);
        return;
    }
    TryGate lock;
    if (!lock.acquired || !enabled.load(std::memory_order_acquire)) return;
    synchronize_epoch(e);
    const bool detect = beats_enabled.load(std::memory_order_relaxed);
    tail_time={accepted,presentation};
    // Keep at most the most recent 2048 source frames in a call. Buffers
    // are stereo signed 16-bit; memcpy also supports unaligned AAC output.
    auto *bytes = static_cast<const uint8_t *>(pcm);
    if (frames > 2*N && !detect) {
        bytes += static_cast<size_t>(frames - 2*N) * 4;
        frames = 2*N;
        have_pending = false;
    }
    for (int i=0; i<frames; ++i, bytes+=4) {
        int16_t l, r;
        std::memcpy(&l, bytes, 2); std::memcpy(&r, bytes+2, 2);
        if (!have_pending) {
            pending_l=l; pending_r=r; have_pending=true;
        } else {
            left[cursor] = static_cast<int16_t>((pending_l + int(l))/2);
            right[cursor] = static_cast<int16_t>((pending_r + int(r))/2);
            if (detect && detector.sample(left[cursor]/32768.0f,right[cursor]/32768.0f)) {
                // A block ends ~5ms after its center. Schedule the actual
                // onset sample in the hardware clock domain, not poll time.
                int ago=(frames-1-i)*1000/44100+5;
                queue_beat({accepted-ago,presentation-ago});
            }
            cursor = (cursor+1) & (N-1);
            count=std::min(count+1,N); ++serial;
            have_pending=false;
        }
    }
}

uint32_t powercast_visualizer_epoch() { return epoch.load(std::memory_order_acquire); }

void powercast_visualizer_pump(){
    if(enabled.load(std::memory_order_acquire)&&intelligent_enabled.load(std::memory_order_acquire))
        pc_party_pump(epoch.load(std::memory_order_acquire));
}

uint32_t powercast_visualizer_overruns(){return pc_party_overruns();}

bool powercast_visualizer_read_beat(int64_t *timing, int64_t *details) {
    if (!timing || !powercast_visualizer_beats_enabled()) return false;
    const auto e=epoch.load(std::memory_order_acquire);
    if(intelligent_enabled.load(std::memory_order_acquire)) {
        return pc_party_event(timing,details,e) && e==epoch.load(std::memory_order_acquire);
    }
    TryGate lock;
    if (!lock.acquired || !powercast_visualizer_beats_enabled()) return false;
    synchronize_epoch(epoch.load(std::memory_order_acquire));
    if (!beat_count) return false;
    const auto event=beat_events[beat_head];
    beat_head=(beat_head+1)%int(beat_events.size()); --beat_count;
    timing[0]=event.accepted; timing[1]=event.presentation;
    if(details){details[0]=PC_ACCENT;details[1]=1000;details[2]=details[3]=0;}
    return true;
}

int powercast_visualizer_read_party_batch(float *values,int64_t *timing,int capacity){
    if(!enabled.load(std::memory_order_acquire)||!intelligent_enabled.load(std::memory_order_acquire))return 0;
    const auto e=epoch.load(std::memory_order_acquire);
    return pc_party_spectra(values,timing,capacity,e);
}
bool powercast_visualizer_read(float *values, int analysis, int64_t *timing) {
    if (!values || !enabled.load(std::memory_order_acquire)) return false;
    if(analysis==PC_VIS_PARTY && intelligent_enabled.load(std::memory_order_acquire)){
        const auto e=epoch.load(std::memory_order_acquire);
        return pc_party_spectrum(values,timing,e) && e==epoch.load(std::memory_order_acquire);
    }
    std::array<int16_t,N> l{}, r{};
    uint32_t e;
    {
        TryGate lock;
        if (!lock.acquired || !enabled.load(std::memory_order_acquire)) return false;
        e = epoch.load(std::memory_order_acquire);
        synchronize_epoch(e);
        if (count < N || consumed == serial) return false;
        if (analysis != PC_VIS_ACTIVITY) for (int i=0; i<N; ++i) {
            int p=(cursor+i)&(N-1);
            l[i]=left[p]; r[i]=right[p];
        }
        consumed=serial;
        if (timing) {
            // Hann-window center (half of 46.4ms) rather than the polling time.
            timing[0]=tail_time.accepted-23;
            timing[1]=tail_time.presentation-23;
        }
    } // Release producer gate before ANY analysis.
    float result[PC_VIS_VALUES]{};
    if (analysis == PC_VIS_ACTIVITY) {
        // Vinyl only needs a fresh-frame signal to rotate; no FFT or RMS.
        if (!enabled.load(std::memory_order_acquire) || epoch.load(std::memory_order_acquire)!=e)
            return false;
        std::memcpy(values,result,sizeof(result));
        return true;
    }
    std::array<float,N/2> power{};
    const bool full = analysis == PC_VIS_SPECTRUM || analysis == PC_VIS_PARTY;
    stereo_fft(l,r,power,full);
    constexpr float edges[PC_VIS_BANDS+1] = {
        21,43,65,86,108,140,180,230,290,370,470,600,760,970,
        1230,1560,1980,2510,3180,4030,5100,6460,8180,10000,11025
    };
    // Atmosphere/Party need only RMS + bass, not the 24 log-band conversions.
    if (full) for (int i=0; i<PC_VIS_BANDS; ++i) {
        float peak=band_power(power,edges[i],edges[i+1]);
        float db=10.0f*std::log10(std::max(peak,1e-12f));
        result[i]=std::clamp((db+60.0f)/60.0f, 0.0f, 1.0f);
    }
    float sum=0;
    for (int i=0; i<N; ++i) {
        float a=l[i]/32768.0f, b=r[i]/32768.0f;
        sum+=a*a+b*b;
    }
    result[PC_VIS_BANDS] = std::clamp(std::sqrt(sum/(2*N)),0.0f,1.0f);
    result[PC_VIS_BANDS+1] = std::clamp(std::sqrt(band_power(power, 35, 160)),0.0f,1.0f);
    if (!enabled.load(std::memory_order_acquire) || epoch.load(std::memory_order_acquire)!=e)
        return false;
    std::memcpy(values,result,sizeof(result));
    return true;
}
