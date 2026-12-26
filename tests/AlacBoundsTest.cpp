#include "ALACDecoder.h"
#include "ALACBitUtilities.h"
#include <array>
#include <cassert>
#include <cstdint>
#include <cstring>
#include <iostream>
struct Packet {
    std::array<uint8_t,8192> bytes{};
    unsigned bit=0;
    void put(uint32_t v,unsigned n) {
        for(unsigned i=0;i<n;++i,++bit)
            bytes[bit/8] |= ((v>>(n-i-1))&1u) << (7-bit%8);
    }
    unsigned size() const {return (bit+7)/8;}
};
int main() {
    uint8_t cookie[]={0,0,1,0x60,0,16,40,10,14,2,0,0xff,0,0,0x10,0,0,2,0,0,0,0,0xac,0x44};
    ALACDecoder decoder;
    assert(decoder.Init(cookie,sizeof cookie)==0);
    std::array<int16_t,704> out{};
    const auto decode=[&](Packet &p, uint32_t &frames) {
        BitBuffer bits;
        BitBufferInit(&bits,p.bytes.data(),p.size());
        return decoder.Decode(&bits,reinterpret_cast<uint8_t*>(out.data()),352,2,&frames);
    };
    auto raw=[](uint32_t frames) {
        Packet p;
        p.put(1,3);p.put(0,4);p.put(0,12);p.put(9,4);p.put(frames,32);
        if(frames<=352)for(unsigned i=0;i<frames;i++){p.put(1234,16);p.put(4321,16);}
        p.put(7,3);
        return p;
    };
    uint32_t frames=0;
    auto valid=raw(352);
    assert(decode(valid,frames)==0 && frames==352);
    for(unsigned i=0;i<frames;i++)assert(out[i*2]==1234 && out[i*2+1]==4321);
    auto shortFrame=raw(12);
    assert(decode(shortFrame,frames)==0 && frames==12);
    for(uint32_t n:{0u,353u,65536u,0xffffffffu}){
        auto bad=raw(n);
        assert(decode(bad,frames)!=0);
    }
    auto truncated=raw(352); truncated.bit=56;
    assert(decode(truncated,frames)!=0);
    assert(decode(valid,frames)==0 && frames==352);
    std::cout<<"Real ALAC decoder bounds: PASS (valid full/partial frames, oversized and truncated packets, recovery)\n";
}
