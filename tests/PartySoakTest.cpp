#include "visualizer.h"
#include "party_intelligence.h"
#include <algorithm>
#include <array>
#include <atomic>
#include <cassert>
#include <cmath>
#include <cstdint>
#include <iostream>
#include <thread>

namespace {
constexpr int Rate=44100, Hop=512;
void consume(uint64_t &snapshots,uint64_t &events){
    float values[PC_VIS_VALUES];int64_t timing[2],details[4];
    if(powercast_visualizer_read(values,PC_VIS_PARTY,timing)){
        for(float v:values)assert(std::isfinite(v)&&v>=0&&v<=1);
        if(timing[1]>0)assert(timing[1]-timing[0]==200);
        ++snapshots;
    }
    for(int i=0;i<8 && powercast_visualizer_read_beat(timing,details);++i){
        assert(details[0]>0&&details[0]<16&&details[1]>=0&&details[1]<=1000);
        ++events;
    }
}
}

int main(){
    powercast_visualizer_enable(true,true,true);
    powercast_visualizer_reset();
    std::array<int16_t,Hop*2> packet{};
    float levels[PC_VIS_VALUES];int64_t timing[2],details[4];
    for(int i=0;i<8;++i)powercast_visualizer_push(packet.data(),Hop,10000+18*i,10200+18*i);
    // Reads don't process the queue, even when called repeatedly.
    for(int i=0;i<128;i++){
        assert(!powercast_visualizer_read_beat(timing,details));
        assert(!powercast_visualizer_read(levels,PC_VIS_PARTY,timing));
    }
    powercast_visualizer_pump();
    if(powercast_visualizer_read(levels,PC_VIS_PARTY,timing))
        assert(timing[0]<=10000+18*3);
    for(int i=0;i<128;i++)assert(!powercast_visualizer_read(levels,PC_VIS_PARTY,timing));
    for(int i=0;i<4;++i)powercast_visualizer_pump();
    assert(powercast_visualizer_read(levels,PC_VIS_PARTY,timing));
    assert(timing[0]==10000+18*7-23);

    // A real burst of eight 512-frame hops must preserve *every* FFT
    // snapshot, not just the last result produced by each worker tick.
    powercast_visualizer_reset();
    std::array<int16_t,8*Hop*2> burst{};
    for(size_t i=0;i<burst.size();++i)burst[i]=int16_t((i%97)*66-3000);
    const int64_t tail=30000;
    powercast_visualizer_push(burst.data(),8*Hop,tail,tail+700);
    float batch[8*PC_VIS_VALUES];int64_t times[16];
    int captured=0;int64_t previous=-1;
    for(int p=0;p<4;p++){
        powercast_visualizer_pump();
        int n=powercast_visualizer_read_party_batch(batch,times,8);
        for(int i=0;i<n;i++){
            const int64_t at=times[i*2];
            if(previous>=0)assert(at-previous>=11&&at-previous<=12);
            assert(times[i*2+1]-at==700);
            for(int k=0;k<PC_VIS_VALUES;k++)assert(std::isfinite(batch[i*PC_VIS_VALUES+k]));
            previous=at;captured++;
        }
    }
    assert(captured==5&&previous==tail-23);
    assert(powercast_visualizer_read_party_batch(batch,times,8)==0);
    powercast_visualizer_reset();
    assert(powercast_visualizer_read_party_batch(batch,times,8)==0);
    std::cout<<"Party batch PASS: every 11.6ms FFT hop retained through burst writes and epoch reset\n";

    // A 370ms AAudio prefill burst has future hardware deadlines and
    // must not be discarded by the old backlog-length-only heuristic.
    std::array<int16_t,32*Hop*2> prefill{};
    for(size_t i=0;i<prefill.size();++i)prefill[i]=int16_t((i%89)*50-2000);
    auto overrunBefore=powercast_visualizer_overruns();
    powercast_visualizer_push(prefill.data(),32*Hop,40000,40750);
    int retained=0;
    for(int i=0;i<16;++i){
        powercast_visualizer_pump();
        retained+=powercast_visualizer_read_party_batch(batch,times,8);
    }
    assert(retained==29&&powercast_visualizer_overruns()==overrunBefore);
    std::cout<<"Party prefill PASS: 370ms AAudio burst retained for future presentation\n";

    // Ten minutes of deterministic non-musical broadband/low-band test
    // samples, with realistic ALAC/AAC/short-write sizes, silence, seeks,
    // and suspended CPU worker periods. No file or music is used.
    uint64_t snapshots=0,events=0;
    uint32_t random=7;
    int64_t base=0,nextPump=0;
    powercast_visualizer_reset();
    const auto before=powercast_visualizer_overruns();
    std::array<int16_t,512*2> pcm{};
    while(base<600LL*Rate){
        const int frames=std::min<int64_t>((base%3==0?352:base%3==1?480:512),600LL*Rate-base);
        for(int i=0;i<frames;++i){
            random=random*1664525u+1013904223u;
            int phase=int((base+i)%735);
            int sign=phase<367?1:-1;
            int fade=int((base+i)%22050);
            int value=(fade<1500?sign*(1500-fade)*12:0)+int(random>>20)-2048;
            if((base+i)/(Rate*5)%6==5)value=0;
            pcm[2*i]=int16_t(value);pcm[2*i+1]=int16_t(-value);
        }
        base+=frames;
        const int64_t now=100000+base*1000/Rate;
        powercast_visualizer_push(pcm.data(),frames,now,now+200);
        if(base/Rate%30==20)continue; // queue may overflow; audio writer must keep going
        if(base>=nextPump){
            powercast_visualizer_pump();
            consume(snapshots,events);
            nextPump=base+Rate*16/1000;
        }
        if(base/Rate!=(base-frames)/Rate && base/Rate%17==0)powercast_visualizer_reset();
    }
    assert(snapshots>20000&&events>100);
    assert(powercast_visualizer_overruns()>before);

    // Writer and worker overlap while the main/controller changes modes
    // and invalidates epochs. All buffers are fixed. No worker wait on writer.
    std::atomic<bool> done{false};
    std::thread producer([&]{
        for(int i=0;i<60000;++i){
            const int64_t at=1000000+i*12LL;
            powercast_visualizer_push(pcm.data(),352,at,at+200);
            if((i%31)==0)std::this_thread::yield();
        }
        done.store(true);
    });
    std::thread consumer([&]{
        uint64_t frames=0,hits=0;
        while(!done.load()){
            powercast_visualizer_pump();
            // Mode switches can route reads to the legacy path, whose
            // presentation fallback has different rounding. Only check finite data.
            float v[PC_VIS_VALUES];int64_t t[2],d[4];
            if(powercast_visualizer_read(v,PC_VIS_PARTY,t)){
                for(float f:v)assert(std::isfinite(f)&&f>=0&&f<=1);
                ++frames;
            }
            for(int i=0;i<8&&powercast_visualizer_read_beat(t,d);++i)++hits;
            std::this_thread::yield();
        }
        (void)frames;(void)hits;
    });
    for(int i=0;i<1000;++i){
        powercast_visualizer_enable(true,true,i%3!=0);
        powercast_visualizer_reset();
        if(i%4==0)powercast_visualizer_enable(false);
        std::this_thread::yield();
    }
    producer.join();consumer.join();
    powercast_visualizer_enable(false);
    std::cout<<"Party stability PASS: 10 simulated minutes, "<<snapshots<<" spectra, "<<events
             <<" attacks; bounded pump, suspended worker, concurrent mode/epoch churn\n";
}
