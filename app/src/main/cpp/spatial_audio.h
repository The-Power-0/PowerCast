#pragma once
#include <algorithm>
#include <cstddef>
#include <cstdint>
#include <cmath>

// Original, stereo-matrix-compatible music enhancement, tuned for 44.1 kHz.
// Not a licensed Dolby encoder, source separator or discrete surround codec.
// All state belongs to the output writer; no allocations or block buffering.
namespace pc_audio {
enum SpatialMode { STEREO = 0, NATURAL = 1, MUSIC = 2, CONCERT = 3, CINEMA = 4, PARTY = 5 };

enum BassMode { BASS_FLAT = 0, BASS_BOOST = 1, BASS_REDUCTION = 2 };
inline int spatial_config(int mode, int strength, int bass = BASS_FLAT) {
    return std::clamp(mode, 0, static_cast<int>(PARTY)) * 256 + std::clamp(strength, 50, 150) +
        (std::clamp(bass, 0, 2) << 16);
}

class AmbienceAudio {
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
    void reset() { *this = AmbienceAudio{}; }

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
// Rate-specific party matrix and bass shelf. This original, windowed
// band-limited Hilbert FIR uses antisymmetry (127 multiplies per frame) to
// create a broadly quadrature rear copy of the source. In Party, align
// the three front cues with its 127-frame (~2.9 ms) group delay. This is
// fixed storage, not an audible echo or additional transport buffer.
class PartyMatrix {
    static constexpr int kDelay = 127, kMask = 255;
    static constexpr float kHilbert[kDelay] = {
        1.4555781683e-01f, 2.2441346868e-01f, 2.1063884238e-01f, 1.3178550525e-01f, 4.6084326715e-02f, 2.1515024344e-03f,
        1.0336009606e-02f, 4.4050718191e-02f, 6.6129369658e-02f, 5.7790426118e-02f, 2.8773279525e-02f, 4.1315058604e-03f,
        1.4659349797e-03f, 1.7801508667e-02f, 3.5077762139e-02f, 3.7187498004e-02f, 2.3105414744e-02f, 5.7879449798e-03f,
        -4.9872447507e-04f, 7.5398116861e-03f, 2.0629874177e-02f, 2.6207268339e-02f, 1.9538724525e-02f, 7.0049802052e-03f,
        -4.9686519697e-04f, 2.5821575796e-03f, 1.2116953828e-02f, 1.8756818138e-02f, 1.6519545399e-02f, 7.7149043533e-03f,
        2.2852577905e-04f, 1.6669782302e-04f, 6.6553335237e-03f, 1.3161616104e-02f, 1.3666072813e-02f, 7.9036528582e-03f,
        1.1533653874e-03f, -8.2330061034e-04f, 3.1138371672e-03f, 8.8242321640e-03f, 1.0921735170e-02f, 7.6093561037e-03f,
        1.9998284647e-03f, -9.8556356587e-04f, 9.1220676100e-04f, 5.4889029281e-03f, 8.3423031907e-03f, 6.9143888828e-03f,
        2.6166266016e-03f, -7.0073422669e-04f, -3.2312609054e-04f, 3.0124394417e-03f, 6.0156945511e-03f, 5.9322955179e-03f,
        2.9375841020e-03f, -2.3030924283e-04f, -8.7495092682e-04f, 1.2798106411e-03f, 4.0229587312e-03f, 4.7916576536e-03f,
        2.9601310638e-03f, 2.4780489794e-04f, -9.7450880101e-04f, 1.7343268977e-04f, 2.4177020915e-03f, 3.6193234148e-03f,
        2.7280529766e-03f, 6.2366002612e-04f, -8.1195103000e-04f, -4.3359305386e-04f, 1.2169965927e-03f, 2.5253861004e-03f,
        2.3144854449e-03f, 8.4460307735e-04f, -5.3663061534e-04f, -6.7272515240e-04f, 4.0083852296e-04f, 1.5919052278e-03f,
        1.8050716232e-03f, 9.0420582971e-04f, -2.5558626688e-04f, -6.7032435004e-04f, -8.1944911423e-05f, 8.6667841169e-04f,
        1.2825874022e-03f, 8.2945394815e-04f, -3.4119699078e-05f, -5.3728829866e-04f, -3.0348630804e-04f, 3.6251971555e-04f,
        8.1461951977e-04f, 6.6677944270e-04f, 1.0005547395e-04f, -3.6077342974e-04f, -3.4465655667e-04f, 6.1622678305e-05f,
        4.4556778414e-04f, 4.6838598323e-04f, 1.4914836838e-04f, -1.9967757112e-04f, -2.8308121542e-04f, -7.6172952971e-05f,
        1.9360163096e-04f, 2.8052322864e-04f, 1.3515638600e-04f, -8.4526494539e-05f, -1.8333164178e-04f, -1.0291471120e-04f,
        5.2430827611e-05f, 1.3511353959e-04f, 8.8857192230e-05f, -2.1480114375e-05f, -9.0662359870e-05f, -7.1787652421e-05f,
        -2.9821876598e-06f, 4.5576981507e-05f, 3.9664003485e-05f, 5.7192254414e-07f, -2.8934817270e-05f, -2.7880869027e-05f,
        -8.1991148954e-06f, 6.9900990729e-06f, 7.8643583493e-06f, 1.3388902267e-06f, -2.5914069237e-06f, -1.8600665627e-06f,
        -2.9399867028e-07f,
    };
    float hist_l_[256]{}, hist_r_[256]{}, hist_mid_[256]{};
    int pos_ = 0;
    float bass_l_ = 0, bass_r_ = 0, cut_l_ = 0, cut_r_ = 0;
    float party_mix_ = 0, bass_mix_ = 0, surround_gain_ = 0, limit_ = 1;
    static float clean(float v) { return std::abs(v) < 1e-15f ? 0.0f : v; }
    static float follow(float old, float in, float a) { return clean(old + a*(in-old)); }
    static float ramp(float current, float target) {
        constexpr float step = 1.0f/1764.0f; // 40 ms, no extra buffering.
        return current < target ? std::min(target, current+step) : std::max(target, current-step);
    }
    static int16_t pcm16(float v) {
        return static_cast<int16_t>(std::clamp(static_cast<int>(std::lround(v*32768.0f)), -32768, 32767));
    }
public:
    void reset() { *this = PartyMatrix{}; }

    void process(int16_t* pcm, size_t frames, bool party, int strength, int bass) {
        if (!party && !bass && party_mix_ == 0 && bass_mix_ == 0 && limit_ == 1) return;
        constexpr float max_pcm = 32767.0f/32768.0f;
        constexpr float wet_ceiling = 0.94406f; // -0.5 dBFS sample peak margin
        const float target_surround = 1.25f * static_cast<float>(strength)*0.01f;
        for (size_t i=0; i<frames; ++i) {
            party_mix_ = ramp(party_mix_, party ? 1.0f : 0.0f);
            bass_mix_ = ramp(bass_mix_, bass == BASS_REDUCTION ? -1.0f : bass == BASS_BOOST ? 1.0f : 0.0f);
            if (party) surround_gain_ = follow(surround_gain_, target_surround, 0.0012f);
            float l = pcm[2*i]/32768.0f, r = pcm[2*i+1]/32768.0f;
            // First-order low shelf (+4 dB DC, rolling off above ~105 Hz).
            // Identical filters on both channels preserve stereo phase cues.
            bass_l_ = follow(bass_l_, l, 0.01485f);
            bass_r_ = follow(bass_r_, r, 0.01485f);
            // Reduction is a separate -6 dB DC low shelf (~175 Hz).
            // Subtract the filtered low end before encoding, reducing amp
            // demand from both direct and center/rear mono contributions.
            // Keep each filter warm for smooth, mutually exclusive EQ modes.
            cut_l_ = follow(cut_l_, l, 0.02463f);
            cut_r_ = follow(cut_r_, r, 0.02463f);
            if (bass_mix_ >= 0) {
                l += 0.585f*bass_mix_*bass_l_;
                r += 0.585f*bass_mix_*bass_r_;
            } else {
                l += 0.5f*bass_mix_*cut_l_;
                r += 0.5f*bass_mix_*cut_r_;
            }
            // Keep aligned front signals and a common mix in a bounded
            // history. The two-block-independent FIR creates phase cues
            // from 100 Hz to 7 kHz without duplicating coherent mono directly.
            pos_ = (pos_+1)&kMask;
            hist_l_[pos_] = l;
            hist_r_[pos_] = r;
            hist_mid_[pos_] = (l+r)*0.5f;
            if (party || party_mix_ > 0) {
                const int center = (pos_-kDelay)&kMask;
                float phase = 0;
                for (int n=1; n<=kDelay; ++n)
                    phase += kHilbert[n-1]*(hist_mid_[(center-n)&kMask]-hist_mid_[(center+n)&kMask]);
                // 100% center mix, opposite-polarity compensated rear cue.
                // Dry stereo is preserved in the delayed direct term; the
                // same limiter gain is applied to both encoded channels.
                const float c = 0.70710678f*hist_mid_[center];
                const float s = phase*surround_gain_;
                l += party_mix_*(hist_l_[center]+c+s-l);
                r += party_mix_*(hist_r_[center]+c-s-r);
            }
            // Linked, sample-peak limiter: same gain on both channels to
            // retain the matrix information, zero lookahead, slow recovery.
            // Do not attenuate unprocessed PCM when fully bypassed.
            const float wet_amount = std::max(party_mix_, std::abs(bass_mix_));
            const bool wet = wet_amount > 0;
            const float peak = std::max(std::abs(l),std::abs(r));
            const float ceiling = max_pcm - (max_pcm-wet_ceiling)*wet_amount;
            const float wanted = wet && peak > ceiling ? ceiling/peak : 1.0f;
            limit_ = wanted < limit_ ? wanted : std::min(wanted, limit_ + 0.00032f*(1.0f-limit_));
            if (limit_ > 0.99995f && wanted == 1.0f) limit_ = 1.0f;
            if (!party && bass == BASS_FLAT && !wet && limit_ == 1.0f) {
                reset();
                // If both ramps finished, remaining samples are bit-exact.
                return;
            }
            pcm[2*i] = pcm16(l*limit_);
            pcm[2*i+1] = pcm16(r*limit_);
        }
    }
};

// One state per output writer; retained original ambience modes are useful
// for compatibility and regression testing, while the UI exposes three
// profiles. The writer never allocates or changes the transport format.
class SpatialAudio {
    AmbienceAudio ambience_;
    PartyMatrix party_;
public:
    void reset() { ambience_.reset(); party_.reset(); }
    void process(int16_t* pcm, size_t frames, int config, bool mirror = false) {
        if (mirror) { reset(); return; }
        const int mode = (config >> 8) & 0xff;
        const int strength = std::clamp(config & 0xff, 50, 150);
        ambience_.process(pcm, frames, spatial_config(mode == PARTY ? STEREO : mode, strength));
        party_.process(pcm, frames, mode == PARTY, strength, (config >> 16) & 0x03);
    }
};
} // namespace pc_audio
