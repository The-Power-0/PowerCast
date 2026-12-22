#pragma once
#include <cstdint>
#include <cstddef>
struct AMediaFormat {};
inline constexpr const char *AMEDIAFORMAT_KEY_SAMPLE_RATE="sample-rate", *AMEDIAFORMAT_KEY_CHANNEL_COUNT="channel-count",
    *AMEDIAFORMAT_KEY_MIME="mime", *AMEDIAFORMAT_KEY_AAC_PROFILE="aac-profile";
inline AMediaFormat *AMediaFormat_new() { return new AMediaFormat; }
inline void AMediaFormat_delete(AMediaFormat *p) { delete p; }
inline void AMediaFormat_setString(AMediaFormat *, const char *, const char *) {}
inline void AMediaFormat_setInt32(AMediaFormat *, const char *, int32_t) {}
inline void AMediaFormat_setBuffer(AMediaFormat *, const char *, void *, size_t) {}
inline bool AMediaFormat_getInt32(AMediaFormat *, const char *, int32_t *) { return false; }
inline const char *AMediaFormat_toString(AMediaFormat *) { return "fake"; }
