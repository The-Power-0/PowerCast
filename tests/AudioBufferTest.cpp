#include "audio_buffer.h"
#include <array>
#include <cassert>
#include <deque>
#include <iostream>
#include <random>
#include <utility>
using namespace pc_audio;

int main() {
    // Ring wrapping, oldest-drop behavior and unaligned input.
    PcmRing<8> ring;
    std::array<int16_t,24> in{};
    for (int i=0; i<12; ++i) { in[2*i]=static_cast<int16_t>(i); in[2*i+1]=static_cast<int16_t>(-i); }
    std::array<int16_t,24> out{};
    assert(ring.push(in.data(),6)==0 && ring.size()==6);
    assert(ring.pop(out.data(),4)==4 && out[6]==3 && out[7]==-3);
    assert(ring.push(in.data()+12,6)==0 && ring.size()==8);
    assert(ring.pop(out.data(),8)==8 && out[0]==4 && out[14]==11 && out[15]==-11);
    assert(ring.push(in.data(),12)==4 && ring.size()==8);
    assert(ring.pop(out.data(),8)==8 && out[0]==4 && out[14]==11);
    assert(ring.push(in.data(),7)==0);
    assert(ring.push(in.data()+14,4)==3);
    assert(ring.pop(out.data(),8)==8 && out[0]==3 && out[14]==10);
    std::array<uint8_t,49> unaligned{};
    std::memcpy(unaligned.data()+1,in.data(),48);
    assert(ring.push(unaligned.data()+1,6)==0 && ring.pop(out.data(),6)==6);
    assert(std::memcmp(in.data(),out.data(),24)==0);
    assert(ring.push(in.data(),3)==0 && ring.clear()==3 && ring.size()==0);
    assert(ring.pop(out.data(),12)==0);

    // Randomized producer/consumer model: verify exact order and both channels.
    PcmRing<64> random_ring;
    std::deque<std::pair<int16_t,int16_t>> model;
    std::mt19937 rng(228);
    std::array<int16_t,200> block{};
    for (int i=0; i<12000; ++i) {
        if ((rng() & 1) == 0) {
            size_t n = rng()%100;
            size_t expected = 0;
            for (size_t j=0;j<n;++j) {
                const auto l=static_cast<int16_t>(rng()), r=static_cast<int16_t>(rng());
                block[2*j]=l; block[2*j+1]=r;
                model.emplace_back(l,r);
                if(model.size()>64) { model.pop_front(); ++expected; }
            }
            assert(random_ring.push(block.data(),n)==expected);
        } else {
            const size_t requested=rng()%100;
            const size_t expected=std::min(requested,model.size());
            assert(random_ring.pop(block.data(),requested)==expected);
            for(size_t j=0;j<expected;++j) {
                assert(block[2*j]==model.front().first && block[2*j+1]==model.front().second);
                model.pop_front();
            }
        }
        assert(random_ring.size()==model.size());
    }

    // Short writes must never replay accepted samples or drop the remainder.
    WriteProgress w(352);
    assert(w.accept(100)==WriteProgress::CONTINUE && w.offset==100);
    assert(w.accept(0)==WriteProgress::CONTINUE && w.offset==100);
    assert(w.accept(99)==WriteProgress::CONTINUE && w.offset==199);
    assert(w.accept(153)==WriteProgress::COMPLETE && w.offset==352);
    WriteProgress stalled(10);
    for (int i=0; i<19; ++i) assert(stalled.accept(0)==WriteProgress::CONTINUE);
    assert(stalled.accept(0)==WriteProgress::RECOVER);
    WriteProgress reset(10);
    for (int i=0; i<19; ++i) assert(reset.accept(0)==WriteProgress::CONTINUE);
    assert(reset.accept(1)==WriteProgress::CONTINUE && reset.no_progress==0);
    assert(reset.accept(-899)==WriteProgress::RECOVER && reset.offset==1);
    WriteProgress invalid(5);
    assert(invalid.accept(6)==WriteProgress::RECOVER && invalid.offset==0);
    assert(retry_ms(1)==250 && retry_ms(2)==500 && retry_ms(3)==1000 &&
           retry_ms(4)==2000 && retry_ms(5)==4000 && retry_ms(100)==4000);

    // Adaptive profiles are bounded by the device's actual capacity.
    assert(base_frames(BALANCED,false,192,RATE)==15435);
    assert(base_frames(LOW_LATENCY,false,192,RATE)==5512);
    assert(base_frames(RESILIENT,false,192,RATE)==33075);
    assert(base_frames(RESILIENT,true,192,RATE)==11025);
    assert(base_frames(RESILIENT,false,192,2048)==2048);
    assert(base_frames(BALANCED,false,192,0)==0);
    assert(grown_frames(11025,192,RATE)==11907);
    assert(grown_frames(43900,192,RATE)==44100);
    assert(grown_frames(2000,192,2048)==2048);
    assert(shrunk_frames(11500,11025,192)==11308);
    assert(shrunk_frames(11100,11025,192)==11025);

    assert(prebuffer_frames(RESILIENT,false)==22050);
    assert(prebuffer_frames(BALANCED,false)==8820);
    assert(prebuffer_frames(RESILIENT,true)==0);
    assert(prebuffer_frames(LOW_LATENCY,false)==0);
    assert(prebuffer_timeout_ms(RESILIENT)==800);
    // Timestamp/presentation estimate, including unavailable/invalid counters.
    assert(delay_ms(44100,33075)==250);
    assert(delay_ms(100,200)==0);
    assert(delay_ms(100,-1)==-1);
    assert(delay_ms(1000000,0)==1000);
    assert(timestamp_delay_ms(44100,22050,1000000000LL,1250000000LL)==250);
    assert(timestamp_delay_ms(44100,0,1,3000000000LL)==-1);
    assert(timestamp_delay_ms(44100,0,2000000000LL,1000000000LL)==-1);
    std::cout << "PowerCast audio buffer/recovery: PASS (FIFO, overflow, randomized order, partial writes, retry, adaptation, timing)\n";
}

