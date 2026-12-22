#include "spatial_audio.h"
#include <algorithm>
#include <cassert>
#include <chrono>
#include <cmath>
#include <cstdint>
#include <iostream>
#include <random>
#include <vector>

using namespace pc_audio;
constexpr int rate = 44100;
constexpr double pi = 3.14159265358979323846;
using Pcm = std::vector<int16_t>;

Pcm signal(int seconds, int side_hz, float mid, float side) {
    Pcm x(rate * seconds * 2);
    for (int i=0; i<rate*seconds; ++i) {
        const int m = static_cast<int>(mid * std::sin(2*pi*613*i/rate));
        const int s = static_cast<int>(side * std::sin(2*pi*side_hz*i/rate));
        x[2*i] = static_cast<int16_t>(m+s);
        x[2*i+1] = static_cast<int16_t>(m-s);
    }
    return x;
}
void process(SpatialAudio& d, Pcm& x, int mode, int strength=100, bool mirror=false,
             size_t chunk=512) {
    for (size_t pos=0; pos<x.size()/2; pos+=chunk)
        d.process(&x[2*pos], std::min(chunk,x.size()/2-pos), spatial_config(mode,strength),mirror);
}
// Passive sum/difference reference projection, not a model of the receiver's
// proprietary active steering. Useful for verifying center and surround cues.
double side_rms(const Pcm& x, size_t start=rate) {
    double e=0;
    for (size_t i=start; i<x.size()/2; ++i) {
        const double s=(x[2*i]-x[2*i+1])*0.5;
        e+=s*s;
    }
    return std::sqrt(e/(x.size()/2-start));
}
void sum_exact(const Pcm& dry, const Pcm& wet) {
    assert(dry.size()==wet.size());
    for (size_t i=0; i<dry.size(); i+=2)
        assert(int(dry[i])+dry[i+1] == int(wet[i])+wet[i+1]);
}
int main() {
    SpatialAudio dsp;
    const auto dry=signal(3,1200,10000,6500);
    auto x=dry;
    process(dsp,x,STEREO);
    assert(x==dry);
    process(dsp,x,MUSIC);
    assert(x!=dry); sum_exact(dry,x);
    const double music=side_rms(x)/side_rms(dry);
    assert(music>1.10 && music<1.37);
    auto natural=dry, concert=dry, cinema=dry;
    dsp.reset(); process(dsp,natural,NATURAL);
    dsp.reset(); process(dsp,concert,CONCERT);
    dsp.reset(); process(dsp,cinema,CINEMA);
    assert(side_rms(natural)<side_rms(x) && side_rms(x)<side_rms(concert));
    assert(side_rms(cinema)>side_rms(dry));
    sum_exact(dry,concert);
    auto strong=dry, subtle=dry;
    dsp.reset(); process(dsp,strong,MUSIC,150);
    dsp.reset(); process(dsp,subtle,MUSIC,50);
    assert(side_rms(strong)>side_rms(subtle));
    auto chunks=dry;
    dsp.reset(); process(dsp,chunks,MUSIC,100,false,173);
    assert(chunks==x); // packet boundaries don't affect the result

    // Pure mono, a hard-panned instrument and pure anti-phase source are
    // respectively preserved, not widened, and not boosted again.
    auto mono=signal(2,1200,18000,0);
    const auto mono_original=mono;
    dsp.reset(); process(dsp,mono,CONCERT,150); assert(mono==mono_original);
    auto panned=signal(2,1200,0,22000);
    for(size_t i=1;i<panned.size();i+=2) panned[i]=0;
    const auto panned_original=panned;
    dsp.reset(); process(dsp,panned,CONCERT,150); assert(panned==panned_original);
    auto anti=signal(2,1200,0,22000);
    const auto anti_original=anti;
    dsp.reset(); process(dsp,anti,CONCERT,150); assert(anti==anti_original);
    auto bass=signal(3,35,10000,6500);
    const auto bass_original=bass;
    dsp.reset(); process(dsp,bass,CONCERT,150);
    const double bass_ratio=side_rms(bass)/side_rms(bass_original);
    assert(bass_ratio<1.07 && bass_ratio>0.97);
    sum_exact(bass_original,bass);
    // Mirror bypass must work even while the music processor is active.
    auto mirror=dry; process(dsp,mirror,CONCERT,150,true); assert(mirror==dry);
    auto after_mirror=dry; process(dsp,after_mirror,MUSIC); assert(after_mirror==x);

    // Extreme signed endpoints and arbitrary material cannot alter mono sum.
    std::mt19937 gen(42); std::uniform_int_distribution<int> sample(-32768,32767);
    Pcm peaks(rate*2);
    for (auto& v:peaks) v=static_cast<int16_t>(sample(gen));
    peaks[0]=-32768; peaks[1]=32767; peaks[2]=32767; peaks[3]=-32768;
    const auto original_peaks=peaks;
    dsp.reset(); process(dsp,peaks,CONCERT,150); sum_exact(original_peaks,peaks);
    // A/B ramps down, then stays truly dry. Restart has deterministic state.
    auto off=dry; process(dsp,off,STEREO);
    assert(std::equal(off.begin()+4000,off.end(),dry.begin()+4000));
    auto restart=dry; process(dsp,restart,MUSIC); assert(restart==x);
    dsp.reset(); auto reset=dry; process(dsp,reset,MUSIC); assert(reset==x);

    // Host throughput is informational, not a claim about Fire TV CPU usage.
    const auto start=std::chrono::steady_clock::now();
    for (int i=0;i<30;++i) { auto test=dry; process(dsp,test,MUSIC); }
    const auto elapsed=std::chrono::duration<double>(std::chrono::steady_clock::now()-start).count();
    std::cout<<"PowerCast spatial audio: PASS (dry and mirror bypass, exact mono sum, "
        <<"profile/strength ordering, phase and pan protection, bass, peak headroom, "
        <<"chunk invariance, transition and reset)\n"
        <<"Reference side RMS Music: "<<music<<"x; 35 Hz side RMS Concert: "<<bass_ratio
        <<"x; desktop throughput: "<<90.0/elapsed<<"x realtime\n";
}
