#pragma once
#include <cstdint>
#include <time.h>
// Host-only test doubles. The Android CI build uses the real NDK headers.
struct AAudioStreamBuilder {};
struct AAudioStream { int buffer=11025; int64_t written=0; };
using aaudio_result_t = int32_t;
constexpr int AAUDIO_OK=0, AAUDIO_ERROR_TIMEOUT=-885, AAUDIO_ERROR_DISCONNECTED=-899;
constexpr int AAUDIO_DIRECTION_OUTPUT=0, AAUDIO_FORMAT_PCM_I16=1, AAUDIO_SHARING_MODE_SHARED=1,
    AAUDIO_PERFORMANCE_MODE_NONE=10, AAUDIO_USAGE_MEDIA=1;
aaudio_result_t AAudio_createStreamBuilder(AAudioStreamBuilder **);
void AAudioStreamBuilder_setDirection(AAudioStreamBuilder *, int);
void AAudioStreamBuilder_setFormat(AAudioStreamBuilder *, int);
void AAudioStreamBuilder_setSampleRate(AAudioStreamBuilder *, int);
void AAudioStreamBuilder_setChannelCount(AAudioStreamBuilder *, int);
void AAudioStreamBuilder_setSharingMode(AAudioStreamBuilder *, int);
void AAudioStreamBuilder_setPerformanceMode(AAudioStreamBuilder *, int);
void AAudioStreamBuilder_setUsage(AAudioStreamBuilder *, int);
void AAudioStreamBuilder_setBufferCapacityInFrames(AAudioStreamBuilder *, int);
aaudio_result_t AAudioStreamBuilder_openStream(AAudioStreamBuilder *, AAudioStream **);
aaudio_result_t AAudioStreamBuilder_delete(AAudioStreamBuilder *);
aaudio_result_t AAudioStream_requestStop(AAudioStream *);
aaudio_result_t AAudioStream_close(AAudioStream *);
aaudio_result_t AAudioStream_requestStart(AAudioStream *);
int AAudioStream_getFormat(AAudioStream *);
int AAudioStream_getSampleRate(AAudioStream *);
int AAudioStream_getChannelCount(AAudioStream *);
int AAudioStream_getFramesPerBurst(AAudioStream *);
int AAudioStream_getBufferCapacityInFrames(AAudioStream *);
int AAudioStream_setBufferSizeInFrames(AAudioStream *, int);
int AAudioStream_getBufferSizeInFrames(AAudioStream *);
int AAudioStream_getXRunCount(AAudioStream *);
int64_t AAudioStream_getFramesWritten(AAudioStream *);
int64_t AAudioStream_getFramesRead(AAudioStream *);
aaudio_result_t AAudioStream_getTimestamp(AAudioStream *, clockid_t, int64_t *, int64_t *);
aaudio_result_t AAudioStream_write(AAudioStream *, const void *, int32_t, int64_t);
