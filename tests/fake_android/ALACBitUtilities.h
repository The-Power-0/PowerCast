#pragma once
#include <cstdint>
struct BitBuffer { uint8_t *data; };
inline void BitBufferInit(BitBuffer *b, uint8_t *p, uint32_t) { b->data=p; }
