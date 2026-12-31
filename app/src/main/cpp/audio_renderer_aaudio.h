#pragma once
#include <stdint.h>

#ifdef __cplusplus
extern "C" {
#endif

void fireplay_audio_init();
void fireplay_audio_shutdown();
void fireplay_audio_flush();
void fireplay_audio_push_alac(const uint8_t *encoded, int encoded_len);
void fireplay_audio_push_aac_eld(const uint8_t *encoded, int encoded_len);
void fireplay_audio_set_profile(int profile);
void fireplay_audio_set_spatial(int mode, int strength, int bass_boost);
int fireplay_audio_delay_ms();
// state, xruns, recoveries, dropped PCM frames, short writes, output errors,
// queued PCM frames, actual sink buffer frames, estimated output delay (ms),
// decoder errors, AAC input drops. Read only when diagnostics are requested.
#define PC_AUDIO_STATS 11
void fireplay_audio_stats(int64_t stats[PC_AUDIO_STATS]);

#ifdef __cplusplus
}
#endif
