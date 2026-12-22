#pragma once
#include <algorithm>
#include <cstddef>
#include <cstdint>

// Original, stereo-matrix-compatible music enhancement, tuned for 44.1 kHz.
// Not a licensed Dolby encoder, source separator or discrete surround codec.
// All state belongs to the output writer; no allocations or block buffering.
namespace pc_audio {
enum SpatialMode { STEREO = 0, NATURAL = 1, MUSIC = 2, CONCERT = 3, CINEMA = 4 };

inline int spatial_config(int mode, int strength) {
    return std::clamp(mode, 0, 4) * 256 + std::clamp(strength, 50, 150);
}

class SpatialAudio {
    float left_energy_ = 0, right_energy_ = 0, mid_energy_ = 0, side_energy_ = 0;
    float fast_side_ = 0, slow_side_ = 0, low_ = 0, high_ = 0, gain_ = 0;
    float mix_ = 0;
    static float unit(float x) { return std::clamp(x, 0.0f, 1.0f); }
    static float follow(float old, float target, float rate) {
        // Suppress tiny subnormal tails during silence on low-power ARM.
        const float next = old + rate * (target - old);
        return next > -1e-12f && next < 1e-12f ? 0.0f : next;
    }
public:
    void reset() { *this = SpatialAudio{}; }

    // In-place PCM16, stereo. The encoded sum is *exactly* unchanged.
    // Mirror bypass is immediate and bit-exact; ordinary mode changes ramp.
    void process(int16_t* pcm, size_t frames, int config, bool mirror = false) {
        if (mirror) { reset(); return; }
        const int mode = std::clamp(config / 256, 0, 4);
        const int strength = std::clamp(config % 256, 50, 150);
        if (mode == STEREO && mix_ == 0.0f) return;
        // Cinema prioritizes stability of transients more than Concert.
        constexpr float boost[] = {0.0f, 0.18f, 0.36f, 0.58f, 0.45f};
        const float max_gain = std::min(0.80f, boost[mode] * strength * 0.01f);
        const float transient_floor = mode == CINEMA ? 0.20f : 0.40f;
        const float target_mix = mode == STEREO ? 0.0f : 1.0f;
        constexpr float ramp = 1.0f / 1764.0f; // ~40 ms, no lookahead or delay.
        for (size_t i = 0; i < frames; ++i) {
            if (mix_ < target_mix) mix_ = std::min(target_mix, mix_ + ramp);
            else if (mix_ > target_mix) mix_ = std::max(target_mix, mix_ - ramp);
            // Preserve dry sample positions; only the existing stereo difference
            // receives a bounded, opposite-polarity ambience contribution.
            const int l = pcm[2*i], r = pcm[2*i+1];
            const float lf = l / 32768.0f, rf = r / 32768.0f;
            const float m = (lf + rf) * 0.5f, s = (lf - rf) * 0.5f;
            left_energy_  = follow(left_energy_, lf*lf, 0.00045f);
            right_energy_ = follow(right_energy_, rf*rf, 0.00045f);
            mid_energy_   = follow(mid_energy_, m*m, 0.00045f);
            side_energy_  = follow(side_energy_, s*s, 0.00045f);
            fast_side_ = follow(fast_side_, s*s, 0.012f);
            slow_side_ = follow(slow_side_, s*s, 0.00025f);

            // Two one-pole lowpasses isolate the useful ambience band of a
            // first-generation matrix receiver (~180 Hz to ~6.5 kHz).
            // Only the added side component is shaped; dry bass stays intact.
            low_  = follow(low_, s, 0.02532f);
            high_ = follow(high_, s, 0.60392f);
            const float band = high_ - low_;
            // Hard-panned sources should not be pulled into surrounds.
            // Suppress excess enhancement of already out-of-phase material.
            const float balance = 2.0f * std::min(left_energy_, right_energy_) /
                (left_energy_ + right_energy_ + 1e-9f);
            const float coherence = mid_energy_ / (mid_energy_ + side_energy_ + 1e-9f);
            const float balance_gate = unit((balance - 0.30f) / 0.60f);
            const float anti_phase_gate = unit((coherence - 0.08f) / 0.37f);
            const float transient = unit((fast_side_ - 1.8f*slow_side_) /
                (fast_side_ + 1e-8f));
            const float steady = 1.0f - (1.0f - transient_floor)*transient;
            // Keep changes smooth even when the soundstage changes abruptly.
            // During bypass ramp, retain the last gain until mix reaches zero.
            if (mode != STEREO)
                gain_ = follow(gain_, max_gain*balance_gate*anti_phase_gate*steady, 0.0012f);

            const float delta_float = band * gain_ * mix_ * 32768.0f;
            int delta = static_cast<int>(delta_float + (delta_float >= 0 ? 0.5f : -0.5f));
            // Exact linked headroom protection: modify only ambience, never
            // clip either channel independently or modulate the dry center.
            const int min_delta = std::max(-32768 - l, r - 32767);
            const int max_delta = std::min(32767 - l, r + 32768);
            delta = std::clamp(delta, min_delta, max_delta);
            pcm[2*i] = static_cast<int16_t>(l + delta);
            pcm[2*i+1] = static_cast<int16_t>(r - delta);
        }
        if (mode == STEREO && mix_ == 0.0f) reset();
    }
};
} // namespace pc_audio
