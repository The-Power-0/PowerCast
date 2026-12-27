#include "visualizer.h"
#include "party_intelligence.h"
#include <algorithm>
#include <array>
#include <cassert>
#include <cmath>
#include <cstdint>
#include <iostream>
#include <vector>
#include <chrono>

constexpr float Pi=3.141592653589793f;
constexpr int RATE=44100,HOP=512;
struct Hit{int ms,kind;};
struct Result{std::vector<Hit> hits;int bpm=0,confidence=0;float maxSpectrum=0;};
Result run(int duration,int scenario,float gain=1.f,bool opposite=true,bool advanced=true){
    powercast_visualizer_enable(true,true,advanced);
    powercast_visualizer_reset();
    Result out;
    uint32_t rng=42;
    float previousNoise=0;
    std::array<int16_t,HOP*2> packet{};
    const int length=duration*RATE/1000;
    int64_t t[2],detail[4];
    for(int base=0;base<length;){
        int n=std::min(HOP,length-base);
        for(int i=0;i<n;++i){
            int frame=base+i;float ms=frame*1000.f/RATE;
            rng=rng*1664525u+1013904223u;float noise=float(int32_t(rng))/2147483648.f;
            float hf=noise-previousNoise;previousNoise=noise;
            float v=0;
            if(scenario==0){ // isolated signal tests: 808-like sustained low tone
                if(ms>100&&ms<duration-300)v=.30f*std::sin(2*Pi*48.f*frame/RATE);
            }else if(scenario==1){ // isolated bass attacks of different strength
                for(int hit=500;hit<duration-300;hit+=500){
                    float age=(ms-hit)*.001f;
                    if(age>=0&&age<.14f)v+=.65f*std::exp(-age*25)*std::sin(2*Pi*(55*age+1.8f*(1-std::exp(-age*30))));
                }
            }else if(scenario==2){ // high frequency test impulses, no bass
                for(int hit=500;hit<duration-300;hit+=125){
                    float age=(ms-hit)*.001f;
                    if(age>=0&&age<.026f)v+=.11f*std::exp(-age*100)*hf*std::sin(2*Pi*10500*age);
                }
            }else if(scenario==3){ // snare-like broad noise test impulses
                for(int hit=500;hit<duration-300;hit+=500){
                    float age=(ms-hit)*.001f;
                    if(age>=0&&age<.09f)v+=.23f*std::exp(-age*45)*(noise+.5f*std::sin(2*Pi*220*age));
                }
            }else if(scenario==4){ // superimposed test tones/noise, not a music track
                if(ms>100&&ms<duration-300)v=.14f*std::sin(2*Pi*48.f*frame/RATE);
                for(int hit=500;hit<duration-300;hit+=500){
                    float age=(ms-hit)*.001f;
                    if(age>=0&&age<.12f)v+=.55f*std::exp(-age*30)*std::sin(2*Pi*(55*age+1.8f*(1-std::exp(-age*30))));
                }
                for(int hit=750;hit<duration-300;hit+=500){
                    float age=(ms-hit)*.001f;
                    if(age>=0&&age<.065f)v+=.22f*std::exp(-age*45)*(noise+.6f*std::sin(2*Pi*220*age));
                }
                for(int hit=500;hit<duration-300;hit+=125){
                    float age=(ms-hit)*.001f;
                    if(age>=0&&age<.026f)v+=.10f*std::exp(-age*100)*hf*std::sin(2*Pi*10500*age);
                }
            }else if(scenario==5){ // sustained frequency modulation; not repeated attacks
                if(ms>100&&ms<duration-300){
                    float t=frame/float(RATE);
                    v=.20f*std::sin(2*Pi*440.f*t+.9f*std::sin(2*Pi*5.f*t));
                }
            }else if(scenario==6 || scenario==7){ // tempo changes across test sessions
                int interval=scenario==6?667:400;
                for(int hit=500;hit<duration-300;hit+=interval) {
                    float age=(ms-hit)*.001f;
                    if(age>=0&&age<.12f)v+=.48f*std::exp(-age*28)*std::sin(2*Pi*(50*age+1.8f*(1-std::exp(-age*30))));
                }
            }
            packet[2*i]=static_cast<int16_t>(std::clamp(v*gain,-.98f,.98f)*32767);
            packet[2*i+1]=opposite?-packet[2*i]:packet[2*i];
        }
        base+=n;
        const int64_t accepted=10000+base*1000LL/RATE;
        powercast_visualizer_push(packet.data(),n,accepted,accepted+200);
        powercast_visualizer_pump();
        while(powercast_visualizer_read_beat(t,detail)){
            assert(t[1]-t[0]==200); assert(detail[1]>=0&&detail[1]<=1000);
            out.hits.push_back({int(t[0]-10000),int(detail[0])});out.bpm=int(detail[2]);out.confidence=int(detail[3]);
        }
        float v[PC_VIS_VALUES];if(powercast_visualizer_read(v,PC_VIS_PARTY,t)){
            for(float f:v)assert(std::isfinite(f)&&f>=0&&f<=1);
            out.maxSpectrum=std::max(out.maxSpectrum,*std::max_element(v,v+24));
        }
    }
    powercast_visualizer_enable(false);
    return out;
}
int count(const Result &r,int mask,int after=0){int n=0;for(auto h:r.hits)if((h.kind&mask)&&h.ms>after)++n;return n;}
int main(){
    auto start=std::chrono::steady_clock::now();
    auto bass=run(3000,0);
    auto kick=run(5000,1),hat=run(3000,2),snare=run(3000,3);
    auto quiet=run(5000,1,.18f),silence=run(3000,0,0.f);
    auto legacy=run(5000,1,1.f,true,false);
    auto mixed=run(5000,4);
    auto vibrato=run(5000,5);
    auto slow=run(8000,6),fast=run(5000,7);
    auto veryQuiet=run(5000,1,.08f,false);
    auto mono=run(5000,1,1.f,false);
    assert(count(vibrato,PC_ACCENT,350)<=1);
    assert(slow.bpm>=85&&slow.bpm<=95&&slow.confidence>=500);
    assert(fast.bpm>=145&&fast.bpm<=155&&fast.confidence>=500);
    assert(count(veryQuiet,PC_ACCENT)>=7);
    assert(count(mono,PC_ACCENT)==count(kick,PC_ACCENT));
    for(auto h:kick.hits)if(h.kind&PC_ACCENT){
        int target=((h.ms+250)/500)*500;
        assert(std::abs(h.ms-target)<=35);
    }

    for(auto p:std::vector<std::pair<const char*,Result*>>{{"bass",&bass},{"kick",&kick},{"hat",&hat},{"snare",&snare},{"quiet kick",&quiet},{"silence",&silence},{"legacy",&legacy},{"mixed",&mixed}}){
        std::cout<<p.first<<" hits="<<p.second->hits.size()<<" accents="<<count(*p.second,PC_ACCENT)<<" BPM="<<p.second->bpm<<" confidence="<<p.second->confidence<<" spectrum="<<p.second->maxSpectrum<<"\n";
        for(auto h:p.second->hits){std::cout<<h.ms<<":"<<h.kind<<" ";}std::cout<<"\n";
    }
    assert(silence.hits.empty()&&silence.maxSpectrum==0);
    assert(count(bass,PC_ACCENT,350)<=1);
    assert(count(hat,PC_HAT)>=12);
    assert(count(hat,PC_ACCENT)<=2);
    assert(count(kick,PC_ACCENT)>=6);
    assert(count(snare,PC_SNARE)>=3);
    assert(count(quiet,PC_ACCENT)>=4);
    assert(kick.bpm>=110&&kick.bpm<=130&&kick.confidence>=500);
    assert(count(mixed,PC_ACCENT)>=10 && count(mixed,PC_ACCENT)<=22);
    assert(count(mixed,PC_HAT)>=12);
    // No analysis worker: writer queue may overflow, but must never block
    // playback or publish events from before a seek or mode transition.
    powercast_visualizer_enable(true,true,true);
    std::array<int16_t,HOP*2> zero{};
    auto before=powercast_visualizer_overruns();
    for(int i=0;i<100;++i)powercast_visualizer_push(zero.data(),HOP,20000+i*12,20200+i*12);
    assert(powercast_visualizer_overruns()>before);
    powercast_visualizer_reset();
    int64_t times[2],details[4];
    assert(!powercast_visualizer_read_beat(times,details));
    for(int i=0;i<8;++i){powercast_visualizer_push(zero.data(),HOP,30000+i*12,30200+i*12);powercast_visualizer_pump();}
    float levels[PC_VIS_VALUES];assert(powercast_visualizer_read(levels,PC_VIS_PARTY,times));
    for(float v:levels)assert(v==0);
    powercast_visualizer_enable(false);
    auto elapsed=std::chrono::duration_cast<std::chrono::milliseconds>(std::chrono::steady_clock::now()-start).count();
    std::cout<<"Intelligence tests PASS, host elapsed "<<elapsed<<" ms\n";
}
