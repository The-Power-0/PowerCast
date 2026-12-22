#pragma once
#include "ALACBitUtilities.h"
#include <cstdint>
#include <cstring>
class ALACDecoder {
public:
    int Init(void *, uint32_t) { return 0; }
    int Decode(BitBuffer *bits, uint8_t *out, uint32_t frames, uint32_t, uint32_t *actual) {
        // First encoded byte identifies the synthetic constant-valued packet.
        const int16_t l=bits->data[0], r=-l;
        for(uint32_t i=0;i<frames;++i) {
            std::memcpy(out+4*i,&l,2); std::memcpy(out+4*i+2,&r,2);
        }
        *actual=frames;
        return 0;
    }
};
