#include "visualizer.h"
#include <algorithm>
#include <array>
#include <atomic>
#include <cassert>
#include <cmath>
#include <iostream>
#include <thread>

constexpr float PI=3.14159265358979323846f;
using Buffer = std::array<int16_t,4096>;
Buffer tone(float hz, float amplitude=0.7f, bool opposite=false) {
    Buffer b{};
    for (int i=0;i<2048;++i) {
        int16_t v=static_cast<int16_t>(32767.0f*amplitude*std::sin(2*PI*hz*i/44100));
        b[i*2]=v; b[i*2+1]=opposite?-v:v;
    }
    return b;
}
void push(const Buffer& b) { powercast_visualizer_push(b.data(),2048); }
int peak(float *v) { return std::max_element(v,v+PC_VIS_BANDS)-v; }
void check_bounds(const float *v) {
    for(int i=0;i<PC_VIS_VALUES;++i) assert(std::isfinite(v[i]) && v[i]>=0 && v[i]<=1);
}
int main() {
    float v[PC_VIS_VALUES]{};
    auto bass=tone(80), mid=tone(1000), treble=tone(6000), opposite=tone(1000,.7f,true);
    powercast_visualizer_enable(false); push(bass);
    assert(!powercast_visualizer_read(v));
    powercast_visualizer_enable(true);
    assert(!powercast_visualizer_read(v)); // empty window
    powercast_visualizer_push(bass.data(), 100);
    assert(!powercast_visualizer_read(v)); // short window
    push(bass); assert(powercast_visualizer_read(v)); check_bounds(v);
    assert(peak(v)<6 && v[PC_VIS_BANDS+1]>.35f && v[PC_VIS_BANDS]>.3f);
    assert(!powercast_visualizer_read(v)); // no new packets
    push(mid); assert(powercast_visualizer_read(v)); check_bounds(v);
    assert(peak(v)>=11 && peak(v)<=16 && v[PC_VIS_BANDS+1]<.08f);
    push(treble); assert(powercast_visualizer_read(v)); check_bounds(v);
    assert(peak(v)>=19);
    push(opposite); assert(powercast_visualizer_read(v)); check_bounds(v);
    assert(peak(v)>=11 && peak(v)<=16 && v[PC_VIS_BANDS]>.3f);
    // Same packed FFT energy with asymmetric stereo, and ambient matches full bass/RMS.
    push(bass); assert(powercast_visualizer_read(v));
    const float full_bass = v[PC_VIS_BANDS+1], full_rms = v[PC_VIS_BANDS];
    push(bass); assert(powercast_visualizer_read(v, PC_VIS_AMBIENT));
    assert(std::abs(full_bass-v[PC_VIS_BANDS+1])<.0001f && std::abs(full_rms-v[PC_VIS_BANDS])<.0001f);
    for(int i=0;i<PC_VIS_BANDS;++i) assert(v[i]==0.f);
    auto single=bass;
    for(int i=0;i<2048;++i) single[2*i+1]=0;
    push(single); assert(powercast_visualizer_read(v));
    assert(std::abs(v[PC_VIS_BANDS+1]-full_bass/std::sqrt(2.f))<.001f);
    push(mid); assert(powercast_visualizer_read(v, PC_VIS_ACTIVITY));
    for(float value:v) assert(value==0.f);
    assert(!powercast_visualizer_read(v,PC_VIS_ACTIVITY));
    const auto old_epoch=powercast_visualizer_epoch();
    powercast_visualizer_reset();
    assert(powercast_visualizer_epoch()!=old_epoch && !powercast_visualizer_read(v,PC_VIS_ACTIVITY));
    Buffer silence{}; push(silence); assert(powercast_visualizer_read(v));
    for(float value:v) assert(value==0.f);
    powercast_visualizer_reset(); assert(!powercast_visualizer_read(v));
    push(bass); assert(powercast_visualizer_read(v)); check_bounds(v);
    powercast_visualizer_enable(false); assert(!powercast_visualizer_read(v));
    powercast_visualizer_enable(true); assert(!powercast_visualizer_read(v));
    // Producer and consumer may contend; reads can be dropped, never corrupt.
    std::atomic<bool> finished{false};
    std::thread producer([&]{
        for(int i=0;i<600;++i) { push(mid); if(i%37==0) powercast_visualizer_reset(); }
        finished=true;
    });
    while(!finished.load()) if(powercast_visualizer_read(v)) check_bounds(v);
    producer.join();
    powercast_visualizer_enable(false);
    assert(!powercast_visualizer_read(v));
    std::cout<<"PowerCast native visualizer: PASS (FFT, stereo, silence, lifecycle, contention)\n";
}
