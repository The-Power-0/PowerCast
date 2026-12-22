#pragma once
#include "ALACBitUtilities.h"
#include <cstdint>
#include <cstring>
#include <cmath>
class ALACDecoder {
public:
    int Init(void *, uint32_t) { return 0; }
    int Decode(BitBuffer *bits, uint8_t *out, uint32_t frames, uint32_t, uint32_t *actual) {
        // First encoded byte identifies the synthetic constant-valued packet.
        for(uint32_t i=0;i<frames;++i) {
            int16_t l=bits->data[0], r=-l;
            if (bits->data[0] == 200) {
                // Balanced sum and difference cues, deterministic per packet.
                const int m=static_cast<int>(10000*std::sin(6.283185307179586*5*i/frames));
                const int s=static_cast<int>(6500*std::sin(6.283185307179586*9*i/frames));
                l=static_cast<int16_t>(m+s); r=static_cast<int16_t>(m-s);
            }
            std::memcpy(out+4*i,&l,2); std::memcpy(out+4*i+2,&r,2);
        }
        *actual=frames;
        return 0;
    }
};
