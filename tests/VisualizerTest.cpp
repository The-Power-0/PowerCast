#include "visualizer.h"
#include "party_beat.h"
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
    // Party continuously analyzes real accepted samples even if no FFT/UI
    // reads occur. Transient timestamps survive bursty writes/slow UI.
    powercast_visualizer_enable(true,true);
    powercast_visualizer_reset();
    constexpr int test_rate=44100, duration=4*test_rate;
    const int hits[]={550,1050,1450,1900,2400};
    std::array<int16_t,512*2> packet{};
    for(int base=0;base<duration;){
        int length=std::min(512,duration-base);
        for(int i=0;i<length;i++){
            int n=base+i;
            float ms=n*1000.0f/test_rate;
            float val=ms>=100 && ms<3100 ? .025f*std::sin(2*PI*95*n/test_rate):0;
            for(int t:hits){
                float age=(ms-t)/1000.f;
                if(age>=0 && age<.11f)
                    val+=.28f*std::exp(-age*30)*std::sin(2*PI*75*age);
            }
            packet[2*i]=int16_t(val*32767); packet[2*i+1]=-packet[2*i];
        }
        base+=length;
        int64_t accepted=10000+base*1000LL/test_rate;
        powercast_visualizer_push(packet.data(),length,accepted,accepted+250);
    }
    int64_t event[2]{};
    int found=0, unexpected=0;
    while(powercast_visualizer_read_beat(event)){
        assert(event[1]-event[0]==250);
        int time=int(event[0]-10000);
        if(time>=90 && time<=150)continue; // actual initial tone onset
        bool match=false;
        for(int t:hits) if(time>=t-12 && time<=t+35){match=true;break;}
        if(match) found++; else { ++unexpected; std::cerr<<"Unexpected onset "<<time<<" ms\n"; }
    }
    std::cerr<<"Detected "<<found<<" of 5 test transients, extras "<<unexpected<<"\n";
    assert(found==5 && unexpected==0);
    // A constant tone is not a stream of beats, including sub-bass
    // whose RMS changes slightly depending on the alignment of 10ms bins.
    for(float frequency:{30.f,40.f,60.f,100.f,250.f,1000.f}) {
        PartyBeat detector;
        for(int i=0;i<22050*2;i++){
            float val=.02f*std::sin(2*PI*frequency*i/22050);
            bool hit=detector.sample(val,-val);
            if(i>22050/3) assert(!hit);
        }
    }
    // Very quiet isolated attacks must still trigger reliably, and silence
    // must not fabricate events. Test both low and high frequency bursts.
    for(float frequency:{85.f,2100.f}){
        PartyBeat detector;
        int quiet_hits=0;
        for(int i=0;i<22050*2;i++){
            int phase=i%5512; // separate isolated test bursts ~250ms apart
            float val=phase<500?.004f*std::sin(2*PI*frequency*phase/22050):0;
            if(detector.sample(val,val))quiet_hits++;
        }
        assert(quiet_hits==8);
    }
    // Party still computes a full spectrum, with timestamp of window center.
    push(bass); assert(powercast_visualizer_read(v,PC_VIS_PARTY,event)); assert(peak(v)<6);
    powercast_visualizer_reset();
    assert(!powercast_visualizer_read_beat(event));
    powercast_visualizer_enable(true,false);
    assert(!powercast_visualizer_read_beat(event));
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
