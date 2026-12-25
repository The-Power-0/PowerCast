#include "party_intelligence.h"
#include "visualizer.h"
#include <algorithm>
#include <array>
#include <atomic>
#include <cmath>
#include <cstring>
#include <chrono>
#include <mutex>
#include "types.h"
#include "fvec.h"
#include "cvec.h"
#include "onset/drums.h"


namespace {
constexpr int Rate=44100, Hop=768, N=2048, Bins=N/2+1, Capacity=64;
constexpr int MaxHopsPerPump=4, MaxBacklog=12, RetainBacklog=4;
constexpr int QuietHops=Rate*175/100/Hop;
constexpr int OnsetLookbackMs=(N/2-Hop/2)*1000/Rate;
constexpr float Pi=3.14159265358979323846f;
struct Packet { std::array<int16_t,Hop*2> pcm{}; uint32_t epoch=0,seq=0; int64_t accepted=0,presented=0; };
// Only producer writes head/partial; only worker writes tail. Neither resets
// the other's cursor. Publication release/acquire protects each packet.
std::array<Packet,Capacity> queue{};
std::atomic<uint32_t> head{0},tail{0},overruns{0};
Packet partial;
uint32_t producerEpoch=0, sequence=0; int partialFrames=0;
struct Event { int64_t accepted=0,presented=0; int kind=0,strength=0,bpm=0,confidence=0; };
float unit(float v){return std::clamp(v,0.f,1.f);}
float db(float v){return 20.f*std::log10(std::max(v,1e-7f));}
float coef(float seconds){return 1.f-std::exp(-float(Hop)/Rate/seconds);}

// Confidence is derived from observed kick/snare intervals, not a master clock.
// Fold subdivisions onto the 70-180 BPM range; never synthesize an event.
struct Rhythm {
    float period=0,confidence=0; int64_t last=0;
    void feed(int64_t at){
        if(last>0){
            float dt=float(at-last);
            if(dt>=95 && dt<=1800){
                while(dt<333.33f)dt*=2;
                while(dt>857.14f)dt*=.5f;
                if(period<=0){period=dt;confidence=.12f;}
                else {
                    float err=std::abs(dt-period)/period;
                    if(err<.15f){period+=(dt-period)*.18f;confidence=unit(confidence+.14f);}
                    else if(err<.27f){period+=(dt-period)*.10f;confidence=unit(confidence-.035f);}
                    else {confidence=unit(confidence-.13f);if(confidence<.15f)period=dt;}
                }
            }else if(dt>1800){period=confidence=0;}
        }
        last=at;
    }
    bool aligned(int64_t at)const{
        if(confidence<.50f||period<=0||last<=0)return false;
        float phase=std::abs(float(at-last)/period);
        return std::abs(phase-std::round(phase))<.16f;
    }
    int bpm()const{return period>0?int(std::round(60000.f/period)):0;}
};

// All state below is consumer-owned, protected from an old HandlerThread
// briefly overlapping a new one. The audio writer never takes this mutex.
class Engine {
    aubio_drums_t *drums=new_aubio_drums(N,Hop,Rate);
    // Scalar radix-2 kernel, fixed storage and precomputed twiddles. No
    // ABI-specific SIMD alignment requirements or per-window scratch allocation.
    std::array<float,N> re{},im{};
    std::array<float,N/2> cosine{},sine{};
    std::array<unsigned,N> reversed{};
    std::array<float,N> left{},right{},win{};
    std::array<float,Bins> magnitude{},phase{};
    std::array<float,6> drum{};
    std::array<float,PC_VIS_VALUES> spectrum{};
    std::array<Event,64> events{};
    int ehead=0,ecount=0,cursor=0,filled=0,quiet=0;
    uint32_t generation=0,lastSeq=0;bool haveSeq=false,fresh=false,initialized=false;
    int64_t accepted=0,presented=0,lastMajor=-10000,lastKick=-10000,lastSnare=-10000,lastHat=-10000;
    float loud=-27.f,bassBase=0,bodyBase=0,rattleBase=0,hatBase=0;
    Rhythm rhythm;
    struct Pending { int64_t a=0,p=0; int kind=0;float strength=0; };
    std::array<Pending,2> pending{};int ppos=0;
    void emit(Event event){
        if(ecount==int(events.size())){ehead=(ehead+1)%events.size();--ecount;}
        events[(ehead+ecount)%events.size()]=event;++ecount;
    }
    void resetState(uint32_t epoch){
        generation=epoch;haveSeq=false;fresh=false;initialized=false;
        ehead=ecount=cursor=filled=quiet=ppos=0;accepted=presented=0;lastMajor=lastKick=lastSnare=lastHat=-10000;
        loud=-27.f;bassBase=bodyBase=rattleBase=hatBase=0;rhythm={};pending={};left.fill(0);right.fill(0);spectrum.fill(0);
        if(drums) aubio_drums_reset(drums);
    }
    void process(const Packet &p){
        float ls=0,rs=0;
        for(int i=0;i<Hop;++i){
            float l=p.pcm[2*i]/32768.f,r=p.pcm[2*i+1]/32768.f;
            left[cursor]=l;right[cursor]=r;cursor=(cursor+1)&(N-1); ls+=l*l;rs+=r*r;
        }
        filled=std::min(N,filled+Hop);
        float hopRms=std::sqrt((ls+rs)/(2*Hop));
        if(filled<N)return;
        // Pack stereo into a complex FFT so opposite-phase audio still has
        // its true power. Use the same portable butterfly math as Legacy.
        for(int i=0;i<N;++i){
            const int at=(cursor+i)&(N-1),j=reversed[i];
            re[j]=left[at]*win[i]; im[j]=right[at]*win[i];
        }
        for(int len=2;len<=N;len<<=1){
            const int half=len/2,stride=N/len;
            for(int i=0;i<N;i+=len)for(int j=0;j<half;++j){
                int k=j*stride,a=i+j,b=a+half;
                float tr=re[b]*cosine[k]-im[b]*sine[k],ti=re[b]*sine[k]+im[b]*cosine[k];
                re[b]=re[a]-tr;im[b]=im[a]-ti;re[a]+=tr;im[a]+=ti;
            }
        }
        for(int k=0;k<Bins;++k){
            const int j=(N-k)&(N-1);
            magnitude[k]=std::sqrt((re[k]*re[k]+im[k]*im[k]+re[j]*re[j]+im[j]*im[j])*.25f);
        }
        const float norm=4.f/N;
        float sum=0,weighted=0;for(int i=0;i<N;++i){float pwr=left[i]*left[i]+right[i]*right[i];sum+=pwr;weighted+=pwr*win[(i+N-cursor)&(N-1)]*win[(i+N-cursor)&(N-1)];}
        const float rms=std::sqrt(sum/(2*N)),winRms=std::sqrt(weighted/(.75f*N));
        // Slow whole-program AGC for display only; does not alter PCM or erase dynamics.
        if(rms>.00035f){
            const float target=std::clamp(db(rms),-52.f,-8.f);
            if(!initialized){loud=target;initialized=true;}else loud+=(target-loud)*coef(target>loud?.6f:3.f);
        }
        const float gainDb=std::clamp(-24.f-loud,-12.f,24.f);
        constexpr float edges[PC_VIS_BANDS+1]={21,43,65,86,108,140,180,230,290,370,470,600,760,970,1230,1560,1980,2510,3180,4030,5100,6460,8180,10000,16000};
        for(int i=0;i<PC_VIS_BANDS;++i){
            int lo=std::max(1,int(std::ceil(edges[i]*N/Rate))),hi=std::max(lo,int(std::ceil(edges[i+1]*N/Rate))-1);
            float energy=0,peak=0;
            for(int k=lo;k<=hi;++k){float v=magnitude[k]*norm;peak=std::max(peak,v);energy+=v*v;}
            float v=.65f*peak+.35f*std::sqrt(energy/(hi-lo+1));
            spectrum[i]=rms>.0002f?unit((db(v)+gainDb+60.f)/60.f):0.f;
        }
        float bass=0;for(int k=2;k<=7;++k)bass=std::max(bass,magnitude[k]*norm);
        spectrum[24]=rms;spectrum[25]=unit(bass);fresh=true;
        accepted=p.accepted-23;presented=p.presented>0?p.presented-23:0;
        if(hopRms<.0002f){if(++quiet>=QuietHops){if(quiet==QuietHops){if(drums)aubio_drums_reset(drums);pending={};rhythm={};bassBase=bodyBase=rattleBase=hatBase=0;}quiet=std::min(quiet,QuietHops+1);return;}}
        else quiet=0;
        // Causal, adaptive bass novelty (not periodic 808 level). Library
        // supplies SuperFlux-style kick/snare/hat novelty.
        auto band=[&](int lo,int hi){
            float sum=0;for(int k=lo;k<=hi;k++){float v=magnitude[k]*norm;sum+=v*v;}return std::sqrt(sum);
        };
        float body=band(7,18),rattle=band(93,278),hat=band(372,696);
        float bassRise=std::max(0.f,bass-bassBase);
        float bodyRise=std::max(0.f,body-bodyBase),rattleRise=std::max(0.f,rattle-rattleBase),hatRise=std::max(0.f,hat-hatBase);
        auto follow=[](float &base,float value){base+=(value-base)*coef(value>base?.035f:.14f);};
        follow(bassBase,bass);follow(bodyBase,body);follow(rattleBase,rattle);follow(hatBase,hat);
        cvec_t grain{Bins,magnitude.data(),phase.data()};
        fvec_t out{6,drum.data()};
        // Only the light spectral-flux detector; avoid the expensive
        // classifier and its sample-rate biquads on TV SoCs. Physical
        // novelty gates below also provide a detector if allocation fails.
        if(drums)aubio_drums_do(drums,&grain,&out);
        auto hitStrength=[](float s){return s>0.f?unit(.30f+.28f*std::log2(std::max(1.f,s))):0.f;};
        const float k=hitStrength(drum[0]),s=hitStrength(drum[1]),h=hitStrength(drum[2]);
        // Spectral leakage and tiny numerical fluctuations are not drum hits.
        // Require physical band energy and a relative rise as well as aubio's
        // novelty threshold, especially when an 808 is sustained.
        const bool lowOK=bass>std::max(.00045f,winRms*.15f)&&bassRise>std::max(.00025f,bass*.12f);
        const bool snareOK=body>std::max(.0005f,winRms*.11f)&&rattle>std::max(.0006f,winRms*.055f)
            &&bodyRise>std::max(.00025f,body*.10f)&&rattleRise>std::max(.00025f,rattle*.08f)
            &&body>std::max(hat,rattle)*.48f;
        const bool hatOK=hat>std::max(.0005f,winRms*.065f)&&hatRise>std::max(.00025f,hat*.20f);
        // Use the library's novelty plus a physical fast-rise candidate.
        // The latter handles rapid repeated attacks when the novelty curve
        // stays elevated between hits. The per-class cooldown is independent.
        int kinds=((k>0||lowOK)?PC_KICK:0)|((s>0||snareOK)?PC_SNARE:0)|((h>0||hatOK)?PC_HAT:0);
        const int physical=(lowOK?PC_KICK:0)|(snareOK?PC_SNARE:0)|(hatOK?PC_HAT:0);
        float strength=std::max({k,s,h,physical?.5f:0.f});
        Pending current{p.accepted-OnsetLookbackMs,p.presented>0?p.presented-OnsetLookbackMs:0,kinds,strength};
        pending[ppos]=current;ppos=(ppos+1)%2;
        auto prior=pending[ppos];if(prior.a<=0||!prior.kind||(hopRms<.00015f&&quiet>=QuietHops))return;
        int kind=prior.kind & physical;
        // Use the confirmation frame's energy (the trailing Hann window
        // captures the attack more fully after one hop).
        if((prior.kind&PC_KICK)&&lowOK&&(bassRise>std::max(.0006f,bass*.20f)))kind|=PC_KICK;
        else kind&=~PC_KICK;
        if(prior.a-lastKick<100)kind&=~PC_KICK;
        if(prior.a-lastSnare<105)kind&=~PC_SNARE;
        if(prior.a-lastHat<62)kind&=~PC_HAT;
        if(kind&PC_KICK)lastKick=prior.a;
        if(kind&PC_SNARE)lastSnare=prior.a;
        if(kind&PC_HAT)lastHat=prior.a;
        bool strong=(kind&(PC_KICK|PC_SNARE))!=0;
        if(!kind)return;
        bool aligned=strong&&rhythm.aligned(prior.a);
        if(strong && prior.a-lastMajor>=95){
            rhythm.feed(prior.a);
            lastMajor=prior.a;
            kind|=PC_ACCENT;
        }
        strength=strong?std::max(.55f,prior.strength):std::min(.40f,prior.strength);
        if(aligned)strength=std::min(1.f,strength+.18f);
        emit({prior.a,prior.p,kind,int(strength*1000),rhythm.bpm(),int(rhythm.confidence*1000)});
    }
public:
    Engine(){
        for(int i=0,j=0;i<N;++i){
            win[i]=.5f-.5f*std::cos(2*Pi*i/(N-1));reversed[i]=j;
            int bit=N>>1;for(;bit&&(j&bit);bit>>=1)j^=bit;j^=bit;
        }
        for(int i=0;i<N/2;++i){cosine[i]=std::cos(-2*Pi*i/N);sine[i]=std::sin(-2*Pi*i/N);}
    }
    ~Engine(){if(drums)del_aubio_drums(drums);}
    bool drain(uint32_t epoch){
        if(epoch!=powercast_visualizer_epoch())return false;
        if(epoch!=generation)resetState(epoch);
        uint32_t t=tail.load(std::memory_order_relaxed),h=head.load(std::memory_order_acquire);
        // Don't chase stale frames if the worker was suspended. Reset
        // envelope and rhythm on a gap instead of inventing catch-up beats.
        if(h-t>MaxBacklog){
            overruns.fetch_add(h-t-RetainBacklog,std::memory_order_relaxed);
            t=h-RetainBacklog;tail.store(t,std::memory_order_release);resetState(epoch);
        }
        const auto deadline=std::chrono::steady_clock::now()+std::chrono::milliseconds(3);
        int budget=MaxHopsPerPump;
        while(t!=h && budget-->0){
            if(epoch!=powercast_visualizer_epoch())return false;
            Packet p=queue[t%Capacity];
            if(static_cast<int32_t>(p.epoch-epoch)>0)return false;
            ++t;tail.store(t,std::memory_order_release);
            if(p.epoch!=epoch)continue;
            if(haveSeq&&p.seq!=lastSeq+1)resetState(epoch);
            haveSeq=true;lastSeq=p.seq;process(p);
            if(std::chrono::steady_clock::now()>=deadline)break;
        }
        return epoch==powercast_visualizer_epoch();
    }
    bool read(float *values,int64_t *timing,uint32_t epoch){
        if(epoch!=generation || !fresh)return false;
        std::copy(spectrum.begin(),spectrum.end(),values);fresh=false;
        if(timing){timing[0]=accepted;timing[1]=presented;}
        return true;
    }
    bool event(int64_t *timing,int64_t *details,uint32_t epoch){
        if(epoch!=generation || !ecount)return false;
        Event e=events[ehead];ehead=(ehead+1)%events.size();--ecount;
        timing[0]=e.accepted;timing[1]=e.presented;
        if(details){details[0]=e.kind;details[1]=e.strength;details[2]=e.bpm;details[3]=e.confidence;}
        return true;
    }
};
std::mutex worker;
Engine &engine(){static Engine e;return e;}
}
void pc_party_push(const void *pcm,int frames,int64_t accepted,int64_t presented,uint32_t epoch){
    if(!pcm||frames<=0)return;
    if(producerEpoch!=epoch){producerEpoch=epoch;partialFrames=0;sequence=0;}
    const auto *bytes=static_cast<const uint8_t*>(pcm);
    for(int i=0;i<frames;){
        int n=std::min(Hop-partialFrames,frames-i);
        std::memcpy(partial.pcm.data()+partialFrames*2,bytes+4*i,n*4);
        partialFrames+=n;i+=n;
        if(partialFrames==Hop){
            partial.epoch=epoch;partial.seq=sequence++;
            int64_t ago=(frames-i)*1000LL/Rate;
            partial.accepted=accepted-ago;partial.presented=presented>0?presented-ago:0;
            uint32_t h=head.load(std::memory_order_relaxed);
            if(h-tail.load(std::memory_order_acquire)<Capacity){queue[h%Capacity]=partial;head.store(h+1,std::memory_order_release);}
            else overruns.fetch_add(1,std::memory_order_relaxed);
            partialFrames=0;
        }
    }
}
// Exactly one bounded drain per controller tick. Repeated reads never trigger more FFTs.
void pc_party_pump(uint32_t epoch){
    std::unique_lock<std::mutex> guard(worker,std::try_to_lock);
    if(guard.owns_lock())engine().drain(epoch);
}
bool pc_party_spectrum(float *values,int64_t *timing,uint32_t epoch){
    std::unique_lock<std::mutex> guard(worker,std::try_to_lock);
    return guard.owns_lock()&&epoch==powercast_visualizer_epoch()&&engine().read(values,timing,epoch);
}
bool pc_party_event(int64_t *timing,int64_t *details,uint32_t epoch){
    std::unique_lock<std::mutex> guard(worker,std::try_to_lock);
    return guard.owns_lock()&&epoch==powercast_visualizer_epoch()&&engine().event(timing,details,epoch);
}
uint32_t pc_party_overruns(){return overruns.load(std::memory_order_relaxed);}
