#pragma once
#include "NdkMediaFormat.h"
#include <cstdint>
#include <cstddef>
#include <sys/types.h>
// Simulate unavailable AAC decoder, sufficient to exercise bounded failed
// opens. Real decoder integration/format negotiation needs Android hardware.
struct AMediaCodec {};
struct AMediaCodecBufferInfo { int32_t offset=0,size=0; };
constexpr int AMEDIA_OK=0, AMEDIACODEC_INFO_TRY_AGAIN_LATER=-1,
    AMEDIACODEC_INFO_OUTPUT_FORMAT_CHANGED=-2, AMEDIACODEC_INFO_OUTPUT_BUFFERS_CHANGED=-3;
inline AMediaCodec *AMediaCodec_createDecoderByType(const char *) { return new AMediaCodec; }
inline int AMediaCodec_configure(AMediaCodec *, AMediaFormat *, void *, void *, uint32_t) { return -1; }
inline int AMediaCodec_start(AMediaCodec *) { return AMEDIA_OK; }
inline int AMediaCodec_stop(AMediaCodec *) { return AMEDIA_OK; }
inline void AMediaCodec_delete(AMediaCodec *p) { delete p; }
inline ssize_t AMediaCodec_dequeueOutputBuffer(AMediaCodec *, AMediaCodecBufferInfo *, int64_t) { return -1; }
inline uint8_t *AMediaCodec_getOutputBuffer(AMediaCodec *, size_t, size_t *) { return nullptr; }
inline int AMediaCodec_releaseOutputBuffer(AMediaCodec *, size_t, bool) { return AMEDIA_OK; }
inline AMediaFormat *AMediaCodec_getOutputFormat(AMediaCodec *) { return AMediaFormat_new(); }
inline ssize_t AMediaCodec_dequeueInputBuffer(AMediaCodec *, int64_t) { return -1; }
inline uint8_t *AMediaCodec_getInputBuffer(AMediaCodec *, size_t, size_t *) { return nullptr; }
inline int AMediaCodec_queueInputBuffer(AMediaCodec *, size_t, off_t, size_t, uint64_t, uint32_t) { return AMEDIA_OK; }
