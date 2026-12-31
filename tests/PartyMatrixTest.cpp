#include "spatial_audio.h"
#include <algorithm>
#include <cassert>
#include <cmath>
#include <cstdint>
#include <iostream>
#include <random>
#include <vector>
using namespace pc_audio;

constexpr int rate=44100;
constexpr double pi=3.14159265358979323846;
using Pcm=std::vector<int16_t>;
static Pcm tone(double hz, int amplitude=5000, int seconds=2, bool anti=false) {
    Pcm p(rate*seconds*2);
    for (size_t i=0;i<p.size()/2;++i) {
        const auto v=static_cast<int16_t>(amplitude*std::sin(2*pi*hz*i/rate));
        p[2*i]=v; p[2*i+1]=anti?-v:v;
    }
    return p;
}
static void run(SpatialAudio& s,Pcm& p,int mode,int strength=100,int bass=BASS_FLAT,bool mirror=false,size_t chunk=337) {
    for (size_t i=0;i<p.size()/2;i+=chunk)
        s.process(p.data()+i*2,std::min(chunk,p.size()/2-i),spatial_config(mode,strength,bass),mirror);
}
struct Projection { double mid,side,correlation; };
static Projection project(const Pcm& p) {
    double m2=0,s2=0,ms=0;
    const size_t start=p.size()/4;
    for (size_t i=start;i<p.size()/2;++i) {
        const double m=(p[2*i]+p[2*i+1])*0.5;
        const double s=(p[2*i]-p[2*i+1])*0.5;
        m2+=m*m;s2+=s*s;ms+=m*s;
    }
    return {std::sqrt(m2/start),std::sqrt(s2/start),ms/(std::sqrt(m2*s2)+1e-12)};
}
int main() {
    SpatialAudio dsp;
    for (double hz : {250.,613.,1200.,3500.,6000.}) {
        const auto dry=tone(hz);
        auto party=dry, surround=dry;
        dsp.reset();run(dsp,surround,MUSIC);assert(surround==dry);
        dsp.reset();run(dsp,party,PARTY);
        const auto a=project(dry), b=project(party);
        std::cout<<hz<<" Hz party center "<<b.mid/a.mid<<"x rear/center "<<b.side/b.mid
                 <<" mid/side corr "<<b.correlation<<"\n";
        assert(b.mid>a.mid*1.65 && b.mid<a.mid*1.75);
        assert(b.side>b.mid*0.28); // mono rear cue across useful music band
        assert(std::abs(b.correlation)<0.93); // not a same-polarity pan
        auto small=dry, large=dry;
        dsp.reset();run(dsp,small,PARTY,50);
        dsp.reset();run(dsp,large,PARTY,150);
        assert(project(large).side>project(small).side*2.9);
    }
    // Bass boost is frequency selective; by itself it never widens mono.
    for (int hz : {35,80,1000,6000}) {
        auto dry=tone(hz), wet=dry;
        dsp.reset();run(dsp,wet,STEREO,100,true);
        const double gain=project(wet).mid/project(dry).mid;
        std::cout<<hz<<" Hz bass shelf "<<20*std::log10(gain)<<" dB\n";
        assert(project(wet).side==0);
        assert(hz<100 ? gain>1.30 && gain<1.60 : gain>0.99 && gain<1.04);
    }
    // Reduction is a separate shelf that leaves upper frequencies and
    // matrix phase relationships intact, in all three UI playback profiles.
    for (int mode : {STEREO,MUSIC,PARTY}) {
        for (int hz : {35,80,1000,6000}) {
            auto flat=tone(hz), cut=flat;
            dsp.reset();run(dsp,flat,mode);
            dsp.reset();run(dsp,cut,mode,100,BASS_REDUCTION);
            const double gain=project(cut).mid/project(flat).mid;
            std::cout<<mode<<" "<<hz<<" Hz reduction "<<20*std::log10(gain)<<" dB\n";
            assert(hz<100 ? gain>0.48 && gain<0.67 : gain>0.96 && gain<1.01);
            if(mode!=PARTY) assert(project(cut).side==0);
        }
    }
    // A bass-heavy, nearly full-scale recording should have measurable
    // headroom even in Party, and no saturation in stable reduced output.
    for(int mode : {STEREO,MUSIC,PARTY}) {
        auto flat=tone(35,30000), cut=flat;
        dsp.reset();run(dsp,flat,mode);
        dsp.reset();run(dsp,cut,mode,100,BASS_REDUCTION);
        std::cout<<mode<<" loud bass ratio "<<project(cut).mid/project(flat).mid<<"\n";
        assert(project(cut).mid < project(flat).mid*(mode==PARTY?0.97:0.85));
        for(size_t i=rate*2;i<cut.size();++i) assert(std::abs(int(cut[i]))<=30938);
        auto off=tone(613,5000,3), dry=off;
        run(dsp,off,STEREO);assert(std::equal(off.begin()+rate*2,off.end(),dry.begin()+rate*2));
    }
    // Boost/Reduction/Flat live switching is chunk invariant, with no
    // restart at the signed mix's zero crossing.
    auto switch_input=tone(80,18000,3), whole=switch_input, chunks=switch_input;
    dsp.reset();SpatialAudio other;
    for (int part=0;part<3;++part) {
        const int bass=(part+1)%3;
        dsp.process(whole.data()+rate*2*part,rate,spatial_config(PARTY,100,bass));
        for(int pos=0;pos<rate;pos+=337)
            other.process(chunks.data()+2*(rate*part+pos),std::min(337,rate-pos),spatial_config(PARTY,100,bass));
    }
    assert(whole==chunks);
    auto mirror_cut=switch_input;
    run(dsp,mirror_cut,PARTY,100,BASS_REDUCTION,true);assert(mirror_cut==switch_input);
    // Distinct left/right information is not thrown away; its difference
    // remains even when mid is exactly zero (anti-phase source).
    auto pure_side=tone(613,5000,2,true);
    const auto pure_side_dry=pure_side;
    dsp.reset();run(dsp,pure_side,PARTY);
    assert(project(pure_side).mid==0);
    assert(std::abs(project(pure_side).side/project(pure_side_dry).side-1.0)<0.01);
    // Arbitrary full-scale PCM: deterministic across packet boundaries,
    // linked peak protection (no overflow), mirror bypass, reset.
    std::mt19937 gen(981); std::uniform_int_distribution<int> rand(-32768,32767);
    Pcm loud(rate*2*3);
    for (auto& v:loud) v=static_cast<int16_t>(rand(gen));
    loud[0]=-32768;loud[1]=32767;
    auto wet=loud, split=loud, mirror=loud;
    dsp.reset();run(dsp,wet,PARTY,150,true);
    dsp.reset();run(dsp,split,PARTY,150,true,false,1024);
    assert(wet==split && wet!=loud);
    run(dsp,mirror,PARTY,150,true,true);assert(mirror==loud);
    auto restart=loud;run(dsp,restart,PARTY,150,true);assert(restart==wet);
    // On loud mono, center and rear projection stay finite and peak-safe.
    auto peak=tone(613,32767);dsp.reset();run(dsp,peak,PARTY,150,true);
    assert(project(peak).mid>2000 && project(peak).side>1000);
    int saturated=0;
    for(auto a:peak) if(a==32767||a==-32768) ++saturated;
    assert(saturated<static_cast<int>(peak.size()/100)); // no prolonged saturation
    // Switching off settles to exact dry; a silent stream settles to zero.
    auto off=tone(613,5000,3), dry=off;
    run(dsp,off,STEREO);
    assert(std::equal(off.begin()+rate*2,off.end(),dry.begin()+rate*2));
    Pcm silence(rate*4,0);
    run(dsp,silence,PARTY,100,true);
    assert(std::all_of(silence.begin()+rate*2,silence.end(),[](int v){return v==0;}));
    // Rapid switches, no stale mirror state and exact bypass after a reset.
    for(int i=0;i<80;++i) {
        auto block=tone(1200,31000,1);
        block.resize(352*2);
        run(dsp,block,i%3==0?PARTY:i%3==1?MUSIC:STEREO,100,i%3);
    }
    dsp.reset();auto bypass=loud;run(dsp,bypass,STEREO);assert(bypass==loud);
    std::cout<<"PowerCast Party matrix: PASS (mono surround cues, bass shelf, intensity, "
        "peak safety, phase, chunking, rapid switch, mirror bypass, dry reset)\n";
}
