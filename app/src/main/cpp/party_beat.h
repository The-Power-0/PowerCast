#pragma once
#include <algorithm>
#include <cmath>

// Analyze continuous post-write PCM in 10 ms blocks, not render snapshots.
// Detect percussive attacks relative to both recent troughs and slower program
// energy. Stereo power preserves anti-phase material. No allocation/FFT here.
class PartyBeat {
    static constexpr int Block = 220; // 22050 Hz, ~10 ms
    static constexpr int Refractory = 17; // ~170 ms, supports fast rhythms
    float lo_l=0, lo_r=0, dc_l=0, dc_r=0, last_l=0, last_r=0;
    float kick_sum=0, edge_sum=0, full_sum=0;
    float kick_fast=0, edge_fast=0, kick_avg=0, edge_avg=0;
    float kick_floor=0, edge_floor=0;
    int count=0, since=Refractory, quiet=0;
public:
    void reset() { *this = PartyBeat{}; }
    bool sample(float l, float r) {
        // Two first-order low-pass paths isolate bass from DC; a first
        // difference captures snare/other sharp percussive energy.
        lo_l += .045f*(l-lo_l); lo_r += .045f*(r-lo_r);
        dc_l += .0085f*(l-dc_l); dc_r += .0085f*(r-dc_r);
        float kl=lo_l-dc_l, kr=lo_r-dc_r, dl=l-last_l, dr=r-last_r;
        last_l=l; last_r=r;
        kick_sum+=kl*kl+kr*kr; edge_sum+=dl*dl+dr*dr; full_sum+=l*l+r*r;
        if (++count < Block) return false;
        float kick=std::sqrt(kick_sum/(2*Block));
        float edge=std::sqrt(edge_sum/(2*Block));
        float rms=std::sqrt(full_sum/(2*Block));
        kick_sum=edge_sum=full_sum=0; count=0;
        since=std::min(since+1,1000);
        if (rms<.00020f) {
            if (++quiet>=20) {
                kick_fast=edge_fast=kick_avg=edge_avg=kick_floor=edge_floor=0;
            }
            return false;
        }
        quiet=0;
        // An actual rise is necessary: steady bass, sustained notes and
        // elapsed time alone can never generate repeated beats.
        bool bass=kick>std::max(.00035f,kick_floor*1.70f) &&
                  kick>kick_fast*1.16f+.00012f &&
                  kick>kick_avg*.72f+.00010f;
        bool sharp=edge>std::max(.00025f,edge_floor*2.4f) &&
                   edge>edge_fast*1.40f+.00010f && edge>edge_avg*1.35f+.00010f;
        bool beat=since>=Refractory && (bass || sharp);
        if (beat) since=0;
        // Quick falling floor recovers between hits; slow rise tracks
        // sustained material. Fast envelope suppresses repeated note cycles.
        kick_floor += (kick-kick_floor)*(kick<kick_floor?.38f:.045f);
        edge_floor += (edge-edge_floor)*(edge<edge_floor?.38f:.045f);
        kick_fast += (kick-kick_fast)*(kick>kick_fast?.75f:.28f);
        edge_fast += (edge-edge_fast)*(edge>edge_fast?.75f:.28f);
        kick_avg += (kick-kick_avg)*.024f; edge_avg += (edge-edge_avg)*.024f;
        return beat;
    }
};
