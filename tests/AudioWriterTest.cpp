#include "audio_renderer_aaudio.h"
#include "spatial_audio.h"
#include "visualizer.h"
#include "ALACDecoder.h"
#include "aaudio/AAudio.h"
#include <algorithm>
#include <atomic>
#include <cassert>
#include <chrono>
#include <iostream>
#include <mutex>
#include <thread>
#include <vector>
using namespace std::chrono_literals;

namespace {
std::atomic<int> opened{0}, closed{0}, fail_open{0}, fail_write{0}, short_once{0}, zero_writes{0};
std::mutex capture_lock;
std::atomic<bool> paced{false};
std::vector<int16_t> captured;
int take(std::atomic<int>& counter) {
    int n=counter.load();
    while(n>0 && !counter.compare_exchange_weak(n,n-1)) {}
    return n>0;
}
template<class Predicate> void wait_for(Predicate test) {
    const auto until=std::chrono::steady_clock::now()+5s;
    while (!test() && std::chrono::steady_clock::now()<until) std::this_thread::sleep_for(3ms);
    assert(test());
}
size_t count() { std::lock_guard<std::mutex> lock(capture_lock); return captured.size()/2; }
int64_t stat(int index) { int64_t s[PC_AUDIO_STATS]{}; fireplay_audio_stats(s); return s[index]; }
void push(uint8_t marker) { fireplay_audio_push_alac(&marker,1); }
}
aaudio_result_t AAudio_createStreamBuilder(AAudioStreamBuilder **p) { *p=new AAudioStreamBuilder; return 0; }
#define SETTER(name) void AAudioStreamBuilder_set##name(AAudioStreamBuilder *, int) {}
SETTER(Direction) SETTER(Format) SETTER(SampleRate) SETTER(ChannelCount) SETTER(SharingMode)
SETTER(PerformanceMode) SETTER(Usage) SETTER(BufferCapacityInFrames)
#undef SETTER
aaudio_result_t AAudioStreamBuilder_openStream(AAudioStreamBuilder *, AAudioStream **p) {
    if(take(fail_open)) return AAUDIO_ERROR_DISCONNECTED;
    *p=new AAudioStream; ++opened; return AAUDIO_OK;
}
aaudio_result_t AAudioStreamBuilder_delete(AAudioStreamBuilder *p) { delete p; return 0; }
aaudio_result_t AAudioStream_requestStart(AAudioStream *) { return 0; }
aaudio_result_t AAudioStream_requestStop(AAudioStream *) { return 0; }
aaudio_result_t AAudioStream_close(AAudioStream *p) { delete p; ++closed; return 0; }
int AAudioStream_getFormat(AAudioStream *) { return AAUDIO_FORMAT_PCM_I16; }
int AAudioStream_getSampleRate(AAudioStream *) { return 44100; }
int AAudioStream_getChannelCount(AAudioStream *) { return 2; }
int AAudioStream_getFramesPerBurst(AAudioStream *) { return 192; }
int AAudioStream_getBufferCapacityInFrames(AAudioStream *) { return 44100; }
int AAudioStream_setBufferSizeInFrames(AAudioStream *p,int n) { return p->buffer=n; }
int AAudioStream_getBufferSizeInFrames(AAudioStream *p) { return p->buffer; }
int AAudioStream_getXRunCount(AAudioStream *) { return 0; }
int64_t AAudioStream_getFramesWritten(AAudioStream *p) { return p->written; }
int64_t AAudioStream_getFramesRead(AAudioStream *p) { return std::max<int64_t>(0,p->written-441); }
aaudio_result_t AAudioStream_getTimestamp(AAudioStream *,clockid_t,int64_t *,int64_t *) { return -1; }
aaudio_result_t AAudioStream_write(AAudioStream *p,const void *src,int32_t frames,int64_t) {
    if(take(fail_write)) return AAUDIO_ERROR_DISCONNECTED;
    if(take(zero_writes)) return AAUDIO_ERROR_TIMEOUT;
    if(take(short_once)) frames=std::min(frames,100);
    const auto *samples=static_cast<const int16_t *>(src);
    {
        std::lock_guard<std::mutex> lock(capture_lock);
        captured.insert(captured.end(),samples,samples+2*frames);
    }
    p->written+=frames;
    // Avoid an unrealistic busy loop, but no device sleep in the RTP caller.
    if(paced.load()) std::this_thread::sleep_for(std::chrono::microseconds(frames*1000000LL/44100));
    else std::this_thread::sleep_for(1ms);
    return frames;
}

int main() {
    fireplay_audio_init();
    assert(opened.load()==0); // idle service does not open an output device
    fireplay_audio_set_profile(1);
    short_once=1; zero_writes=2;
    push(11); push(22); push(33);
    wait_for([]{ return count()==3*352 && stat(0)==2; });
    assert(stat(4)==1 && stat(3)==0 && stat(5)==0);
    assert(stat(7)==5512 && stat(8)>=0);
    {
        std::lock_guard<std::mutex> lock(capture_lock);
        for(int i=0;i<3*352;++i) {
            const int16_t value=static_cast<int16_t>(11+11*(i/352));
            assert(captured[2*i]==value && captured[2*i+1]==-value);
        }
    }

    // Actual writer loop: one disconnected write, first reopen fails,
    // next open accepts fresh audio. The receiver session remains active.
    fail_write=1; fail_open=1;
    push(44);
    wait_for([]{ return stat(0)==3 && stat(5)>=1; });
    // Keep feeding real-time PCM while backed off.
    for(int i=0;i<10;++i) { push(55); std::this_thread::sleep_for(90ms); }
    wait_for([]{ return stat(2)>=1 && stat(0)==2 && count()>1056; });
    assert(opened.load()>=2 && stat(3)>=352 && stat(5)>=2);
    fireplay_audio_flush();
    const int before=opened.load();
    push(66);
    wait_for([&]{ return opened.load()>before && stat(0)==2; });
    fireplay_audio_shutdown();
    assert(opened.load()==closed.load() && stat(0)==0 && stat(6)==0);
    const size_t previous=count();
    push(77);
    std::this_thread::sleep_for(20ms);
    assert(count()==previous); // no resurrection after teardown

    fireplay_audio_init();
    assert(stat(5)==0 && stat(2)==0);
    // Stub rejects AAC configure; repeated packets within the backoff don't
    // repeatedly open a failing codec or start an output thread.
    uint8_t marker=1;
    for(int i=0;i<20;++i) fireplay_audio_push_aac_eld(&marker,1);
    assert(stat(9)==1 && stat(10)==19);
    push(88);
    wait_for([&]{ return count()>previous && stat(0)==2; });
    fireplay_audio_shutdown();
    assert(opened.load()==closed.load());
    // Process real decoded blocks once before partial writes. Compare every
    // accepted stereo sample with an independent instance fed the same input.
    constexpr int packets=32;
    std::vector<int16_t> expected(352*2*packets);
    ALACDecoder decoder;
    uint8_t encoded=200;
    BitBuffer bits;
    BitBufferInit(&bits,&encoded,1);
    for (int i=0;i<packets;++i) {
        uint32_t decoded=0;
        decoder.Decode(&bits,reinterpret_cast<uint8_t*>(expected.data()+i*704),352,2,&decoded);
        assert(decoded==352);
    }
    const auto unprocessed=expected;
    for (int test=0; test<3; ++test) {
        const int mode = test == 0 ? pc_audio::MUSIC : pc_audio::PARTY;
        const int bass = test == 0 ? pc_audio::BASS_FLAT : test == 1 ? pc_audio::BASS_BOOST : pc_audio::BASS_REDUCTION;
        expected = unprocessed;
        pc_audio::SpatialAudio reference;
        reference.process(expected.data(),expected.size()/2,pc_audio::spatial_config(mode,100,bass));
        assert(expected!=unprocessed);
        const auto start=count();
        fireplay_audio_set_spatial(mode,100,bass);
        fireplay_audio_init();
        short_once=1; zero_writes=2;
        for (int i=0;i<packets;++i) push(200);
        wait_for([&]{return count()==start+352*packets;});
        {
            std::lock_guard<std::mutex> lock(capture_lock);
            assert(std::equal(expected.begin(),expected.end(),captured.begin()+start*2));
        }
        fireplay_audio_flush();
        const auto after_flush=count();
        for (int i=0;i<packets;++i) push(200);
        wait_for([&]{return count()==after_flush+352*packets;});
        {
            std::lock_guard<std::mutex> lock(capture_lock);
            assert(std::equal(expected.begin(),expected.end(),captured.begin()+after_flush*2));
        }
        fireplay_audio_shutdown();
        fireplay_audio_set_spatial(pc_audio::STEREO,100,0);
        assert(opened.load()==closed.load());
    }
    // Stress the post-write tap with pre-write FIFO overflow: queued
    // discards cannot reset its epoch; real flushes must still reset it.
    powercast_visualizer_enable(true);
    fireplay_audio_init();
    const auto before_burst=count();
    for(int i=0;i<12;++i) push(90);
    wait_for([&]{return count()>=before_burst+12*352;});
    const auto epoch=powercast_visualizer_epoch();
    for(int i=0;i<600;++i) push(90);
    wait_for([]{return stat(3)>0;});
    assert(powercast_visualizer_epoch()==epoch);
    fireplay_audio_flush();
    assert(powercast_visualizer_epoch()!=epoch);
    fireplay_audio_shutdown();
    powercast_visualizer_enable(false);
    assert(opened.load()==closed.load());
    // Active Party worker, output stalls and short writes. Exercise the
    // real post-write tap and compare every accepted sample byte for byte.
    powercast_visualizer_enable(true,true,true);
    fireplay_audio_init();
    std::atomic<bool> analyze{true};
    std::thread analyser([&]{
        float levels[PC_VIS_VALUES];int64_t timing[2],details[4];
        while(analyze.load()){
            powercast_visualizer_pump();
            powercast_visualizer_read(levels,PC_VIS_PARTY,timing);
            for(int i=0;i<8&&powercast_visualizer_read_beat(timing,details);++i){}
            std::this_thread::sleep_for(1ms);
        }
    });
    const auto before_party=count();
    short_once=1;zero_writes=2;
    for(int i=0;i<400;i++){
        push(static_cast<uint8_t>(1+i%199));
        if(i%13==0)powercast_visualizer_reset();
        std::this_thread::sleep_for(2ms);
    }
    wait_for([&]{return count()==before_party+400*352;});
    analyze.store(false);analyser.join();
    {
        std::lock_guard<std::mutex> lock(capture_lock);
        for(int i=0;i<400*352;++i){
            int16_t value=static_cast<int16_t>(1+(i/352)%199);
            assert(captured[2*before_party+2*i]==value&&captured[2*before_party+2*i+1]==-value);
        }
    }
    assert(stat(3)==0&&stat(5)==0);
    fireplay_audio_shutdown();powercast_visualizer_enable(false);
    assert(opened.load()==closed.load());
    // Playback-first profile: actual prebuffer, bounded wait on short tails,
    // and flush while prebuffering (no old-session audio resurrection).
    fireplay_audio_set_profile(2);
    fireplay_audio_init();
    auto stableStart=count();
    auto stableOpen=opened.load();
    for(int i=0;i<20;++i)push(42);
    std::this_thread::sleep_for(80ms);
    assert(count()==stableStart && opened.load()==stableOpen);
    for(int i=20;i<64;++i)push(42);
    wait_for([&]{return count()==stableStart+64*352;});
    assert(stat(7)==33075 && stat(3)==0);
    fireplay_audio_flush();
    for(int i=0;i<5;++i)push(43);
    fireplay_audio_flush();
    auto tailStart=count();
    push(44);
    std::this_thread::sleep_for(60ms);
    assert(count()==tailStart);
    wait_for([&]{return count()==tailStart+352;});
    assert(stat(3)==0);
    fireplay_audio_shutdown();
    assert(opened.load()==closed.load());
    // A real-time-paced sink with a 250ms producer scheduling outage.
    // The prebuffer must absorb the gap without dropping/reordering PCM.
    paced=true;
    fireplay_audio_init();
    auto jitterStart=count();
    for(int i=0;i<70;++i)push(65);
    wait_for([&]{return count()>jitterStart;});
    std::this_thread::sleep_for(250ms);
    assert(count()>jitterStart+8000 && stat(6)>0);
    for(int i=0;i<45;++i)push(66);
    wait_for([&]{return count()==jitterStart+115*352;});
    {
        std::lock_guard<std::mutex> lock(capture_lock);
        for(int i=0;i<115*352;i++){
            auto v=i<70*352?65:66;
            assert(captured[2*(jitterStart+i)]==v && captured[2*(jitterStart+i)+1]==-v);
        }
    }
    assert(stat(3)==0 && stat(5)==0);
    fireplay_audio_shutdown();paced=false;
    std::cout<<"Resilient prebuffer and 250ms scheduling gap: PASS (exact PCM)\n";
    std::cout<<"Party active writer: PASS (400 decoded packets, exact PCM, concurrent analysis and resets)\n";
    std::cout<<"PowerCast simulated audio writer: PASS (lazy start, ordered short writes, timeout, disconnect/reopen, flush, teardown, AAC retry, spatial writer and flush, visualization epoch on overflow)\n";
}

