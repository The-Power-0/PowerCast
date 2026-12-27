#include "party_intelligence.h"
#include "visualizer.h"
#include <algorithm>
#include <array>
#include <atomic>
#include <cmath>
#include <cstring>
#include <chrono>
#include <mutex>


namespace {
constexpr int Rate=44100, Hop=512, N=2048, Bins=N/2+1, Capacity=128;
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
// Compact log-spectrum novelty. Inspired by the SuperFlux local frequency
// maximum (Böck & Widmer, DAFx 2013), combined with adaptive band-envelope
// rise gates and a high-frequency novelty cue. Original implementation;
// no per-bin logarithm, model, lookahead buffer or third-party runtime.
struct Novelty {
    std::array<float,PC_VIS_BANDS> previous{};
    std::array<float,4> mean{},deviation{},value{};
    bool ready=false;
    void update(const std::array<float,PC_VIS_BANDS>& level){
        value.fill(0);
        if(!ready){previous=level;ready=true;return;}
        constexpr int starts[]={0,6,15,21}, ends[]={6,15,21,24};
        for(int g=0;g<4;++g){
            float total=0;
            for(int i=starts[g];i<ends[g];++i){
                float ref=previous[i];
                // Keep narrow sub-bass bands independent, but reject a
                // spectral peak simply moving one band in the mid/highs.
                if(g>0){
                    if(i>starts[g])ref=std::max(ref,previous[i-1]*.96f);
                    if(i+1<ends[g])ref=std::max(ref,previous[i+1]*.96f);
                }
                total+=std::max(0.f,level[i]-ref);
            }
            float flux=total/(ends[g]-starts[g]);
            float threshold=mean[g]*1.5f+deviation[g]*1.2f+.055f;
            value[g]=std::max(0.f,flux-threshold);
            // Learn the floor slowly and clip the contribution of big
            // transients so a single drop doesn't mask the next beat.
            float clipped=std::min(flux,mean[g]+.55f);
            float difference=std::abs(clipped-mean[g]);
            mean[g]+=(clipped-mean[g])*.029f;
            deviation[g]+=(difference-deviation[g])*.029f;
        }
        previous=level;
    }
};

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
    // Scalar radix-2 kernel, fixed storage and precomputed twiddles. No
    // ABI-specific SIMD alignment requirements or per-window scratch allocation.
    std::array<float,N> re{},im{};
    std::array<float,N/2> cosine{},sine{};
    std::array<unsigned,N> reversed{};
    std::array<float,N> left{},right{},win{};
    std::array<float,Bins> power{};
    std::array<float,PC_VIS_BANDS> logBands{};
    Novelty novelty;
    std::array<float,PC_VIS_VALUES> spectrum{};
    std::array<Event,64> events{};
    // Preserve every analyzed hop until a bounded batch read. The previous
    // latest-only mailbox discarded intermediate features during bursty writes.
    struct Snapshot { std::array<float,PC_VIS_VALUES> values; int64_t a,p; };
    std::array<Snapshot,32> snapshots{};
    int shead=0,scount=0;
    void publishSpectrum(){
        fresh=true;
        if(scount==int(snapshots.size())){shead=(shead+1)%snapshots.size();--scount;}
        snapshots[(shead+scount)%snapshots.size()]={spectrum,accepted,presented};
        ++scount;
    }
    int ehead=0,ecount=0,cursor=0,filled=0,quiet=0;
    uint32_t generation=0,lastSeq=0;bool haveSeq=false,fresh=false,initialized=false;
    int64_t accepted=0,presented=0,lastMajor=-10000,lastKick=-10000,lastSnare=-10000,lastHat=-10000;
    float loud=-27.f,bassBase=0,bodyBase=0,rattleBase=0,hatBase=0,rmsBase=0;
    Rhythm rhythm;
    struct Pending { int64_t a=0,p=0; int kind=0;float strength=0; };
    std::array<Pending,2> pending{};int ppos=0;
    void emit(Event event){
        if(ecount==int(events.size())){ehead=(ehead+1)%events.size();--ecount;}
        events[(ehead+ecount)%events.size()]=event;++ecount;
    }
    void resetState(uint32_t epoch){
        generation=epoch;haveSeq=false;fresh=false;initialized=false;
        ehead=ecount=shead=scount=cursor=filled=quiet=ppos=0;accepted=presented=0;lastMajor=lastKick=lastSnare=lastHat=-10000;
        loud=-27.f;bassBase=bodyBase=rattleBase=hatBase=rmsBase=0;rhythm={};novelty={};pending={};left.fill(0);right.fill(0);spectrum.fill(0);
    }
    void process(const Packet &p){
        float ls=0,rs=0;
        for(int i=0;i<Hop;++i){
            float l=p.pcm[2*i]/32768.f,r=p.pcm[2*i+1]/32768.f;
            left[cursor]=l;right[cursor]=r;cursor=(cursor+1)&(N-1); ls+=l*l;rs+=r*r;
        }
        filled=std::min(N,filled+Hop);
        float hopRms=std::sqrt((ls+rs)/(2*Hop));
        // Once a full window contains inaudible PCM, bypass the FFT.
        // Keep the playout clock and zero snapshot current without asking
        // the renderer or audio writer to do more work.
        if(hopRms<.00015f) quiet=std::min(quiet+1,QuietHops+1);
        else quiet=0;
        if(quiet==QuietHops){
            pending={};rhythm={};novelty={};bassBase=bodyBase=rattleBase=hatBase=rmsBase=0;
        }
        if(filled<N)return;
        if(quiet>=((N+Hop-1)/Hop)){
            spectrum.fill(0);
            accepted=p.accepted-23;presented=p.presented>0?p.presented-23:0;publishSpectrum();
            pending={};
            return;
        }
        // Pack stereo into a complex FFT so opposite-phase audio still has
        // its true power. Use the same portable butterfly math as Legacy.
        float sum=0,weighted=0;
        for(int i=0;i<N;++i){
            const int at=(cursor+i)&(N-1),j=reversed[i];
            const float l=left[at],r=right[at],w=win[i];
            re[j]=l*w; im[j]=r*w;
            sum+=l*l+r*r;weighted+=re[j]*re[j]+im[j]*im[j];
        }
        for(int len=2;len<=N;len<<=1){
            const int half=len/2,stride=N/len;
            for(int i=0;i<N;i+=len)for(int j=0;j<half;++j){
                int k=j*stride,a=i+j,b=a+half;
                float tr=re[b]*cosine[k]-im[b]*sine[k],ti=re[b]*sine[k]+im[b]*cosine[k];
                re[b]=re[a]-tr;im[b]=im[a]-ti;re[a]+=tr;im[a]+=ti;
            }
        }
        constexpr float normalization=4.f/(N*N);
        // All bands use power directly. Square roots only at the 24
        // presentation bands and four physical onset bands, rather than
        // each of the 1025 FFT bins.
        for(int k=1;k<Bins;++k){
            const int j=(N-k)&(N-1);
            power[k]=(re[k]*re[k]+im[k]*im[k]+re[j]*re[j]+im[j]*im[j])*normalization;
        }
        const float rms=std::sqrt(sum/(2*N)),winRms=std::sqrt(weighted/(.75f*N));
        // Slow whole-program AGC for display only; does not alter PCM or erase dynamics.
        if(rms>.00035f){
            const float target=std::clamp(db(rms),-52.f,-8.f);
            if(!initialized){loud=target;initialized=true;}else {static const float attack=coef(.6f),release=coef(3.f);loud+=(target-loud)*(target>loud?attack:release);}
        }
        const float gainDb=std::clamp(-24.f-loud,-12.f,24.f);
        constexpr float edges[PC_VIS_BANDS+1]={21,43,65,86,108,140,180,230,290,370,470,600,760,970,1230,1560,1980,2510,3180,4030,5100,6460,8180,10000,16000};
        for(int i=0;i<PC_VIS_BANDS;++i){
            int lo=std::max(1,int(std::ceil(edges[i]*N/Rate))),hi=std::max(lo,int(std::ceil(edges[i+1]*N/Rate))-1);
            float energy=0,peak=0;
            for(int k=lo;k<=hi;++k){float v=power[k];peak=std::max(peak,v);energy+=v;}
            float v=.65f*std::sqrt(peak)+.35f*std::sqrt(energy/(hi-lo+1));
            // One compressed spectral representation, before display AGC.
            // Dynamic gain changes therefore cannot manufacture onsets.
            const float level=db(v);
            logBands[i]=std::max(0.f,(level+74.f)*.11512925f);
            spectrum[i]=rms>.0002f?unit((level+gainDb+60.f)/60.f):0.f;
        }
        float bass=0;for(int k=2;k<=7;++k)bass=std::max(bass,power[k]);bass=std::sqrt(bass);
        spectrum[24]=rms;spectrum[25]=unit(bass);
        accepted=p.accepted-23;presented=p.presented>0?p.presented-23:0;publishSpectrum();

        // Multiband log flux plus physical envelopes. High-band flux
        // contributes to cymbal detail but alone cannot command a full
        // perimeter accent. Mid/high confirmation helps acoustic percussion.
        novelty.update(logBands);
        auto band=[&](int lo,int hi){
            float total=0;for(int k=lo;k<=hi;k++)total+=power[k];return std::sqrt(total);
        };
        float body=band(7,18),rattle=band(93,278),hat=band(372,696);
        float bassRise=std::max(0.f,bass-bassBase);
        float bodyRise=std::max(0.f,body-bodyBase),rattleRise=std::max(0.f,rattle-rattleBase),hatRise=std::max(0.f,hat-hatBase);
        float rmsRise=std::max(0.f,winRms-rmsBase);
        static const float fast=coef(.035f),slow=coef(.14f);
        auto follow=[&](float &base,float value){base+=(value-base)*(value>base?fast:slow);};
        follow(bassBase,bass);follow(bodyBase,body);follow(rattleBase,rattle);follow(hatBase,hat);follow(rmsBase,winRms);
        const auto &flux=novelty.value;
        const bool lowOK=bass>std::max(.00045f,winRms*.15f)&&bassRise>std::max(.00025f,bass*.12f);
        const bool snareOK=body>std::max(.0005f,winRms*.11f)&&rattle>std::max(.0006f,winRms*.055f)
            &&bodyRise>std::max(.00025f,body*.10f)&&rattleRise>std::max(.00025f,rattle*.08f)
            &&body>std::max(hat,rattle)*.48f;
        const bool hatOK=hat>std::max(.0005f,winRms*.065f)&&hatRise>std::max(.00025f,hat*.20f);
        const int physical=(lowOK?PC_KICK:0)|(snareOK?PC_SNARE:0)|(hatOK?PC_HAT:0);
        // An adaptive novelty candidate must be supported by physical
        // energy. Strong envelope rises cover quiet attacks and fast
        // rolls that keep the flux floor elevated.
        const bool kickCandidate=lowOK&&(flux[0]>.025f||bassRise>bass*.22f);
        const bool snareCandidate=snareOK&&(flux[1]+flux[2]>.055f||bodyRise>body*.18f);
        const bool hatCandidate=hatOK&&(flux[2]+flux[3]>.045f||hatRise>hat*.32f);
        int kinds=(kickCandidate?PC_KICK:0)|(snareCandidate?PC_SNARE:0)|(hatCandidate?PC_HAT:0);
        // Strength reflects both novelty and relative energy rise instead
        // of presenting every beat at maximum brightness.
        float strength=unit(.28f+.23f*std::max({flux[0],flux[1],flux[2],flux[3]})
               +.42f*std::max({bassRise/std::max(bass,.0005f),bodyRise/std::max(body,.0005f),
                   rattleRise/std::max(rattle,.0005f),hatRise/std::max(hat,.0005f),
                   rmsRise/std::max(winRms,.0005f)}));
        Pending current{p.accepted-OnsetLookbackMs,p.presented>0?p.presented-OnsetLookbackMs:0,kinds,strength};
        pending[ppos]=current;ppos=(ppos+1)%2;
        auto prior=pending[ppos];if(prior.a<=0||!prior.kind)return;
        int kind=prior.kind & physical;
        // Very short cymbal attacks can end before the confirmation hop.
        // The candidate already passed physical and novelty gates; do not
        // require a second high-band rise.
        kind|=prior.kind&PC_HAT;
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
    bool drain(uint32_t epoch){
        if(epoch!=powercast_visualizer_epoch())return false;
        if(epoch!=generation)resetState(epoch);
        uint32_t t=tail.load(std::memory_order_relaxed),h=head.load(std::memory_order_acquire);
        // Don't chase stale frames if the worker was suspended. Reset
        // envelope and rhythm on a gap instead of inventing catch-up beats.
        if(h-t>MaxBacklog){
            // AAudio can accept hundreds of ms in a burst. Future playout
            // packets are NOT stale just because several hops arrived at
            // once. Compare the oldest deadline with the newest accepted
            // monotonic clock, and discard only overdue work.
            const int64_t cutoff=queue[(h-1)%Capacity].accepted-80;
            const uint32_t original=t;
            while(h-t>RetainBacklog){
                const auto &oldest=queue[t%Capacity];
                const int64_t deadline=oldest.presented>0?oldest.presented:oldest.accepted;
                if(oldest.epoch==epoch && deadline>=cutoff)break;
                ++t;
            }
            if(t!=original){
                overruns.fetch_add(t-original,std::memory_order_relaxed);
                tail.store(t,std::memory_order_release);resetState(epoch);
            }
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
    int readBatch(float *values,int64_t *timing,int capacity,uint32_t epoch){
        if(epoch!=generation||capacity<=0)return 0;
        int n=std::min(capacity,scount);
        for(int i=0;i<n;++i){
            const auto &s=snapshots[shead];
            std::copy(s.values.begin(),s.values.end(),values+i*PC_VIS_VALUES);
            timing[2*i]=s.a;timing[2*i+1]=s.p;
            shead=(shead+1)%snapshots.size();--scount;
        }
        return n;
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

int pc_party_spectra(float *values,int64_t *timing,int capacity,uint32_t epoch){
    if(!values||!timing||capacity<=0)return 0;
    std::unique_lock<std::mutex> guard(worker,std::try_to_lock);
    if(!guard.owns_lock()||epoch!=powercast_visualizer_epoch())return 0;
    int n=engine().readBatch(values,timing,capacity,epoch);
    return epoch==powercast_visualizer_epoch()?n:0;
}
