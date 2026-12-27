#pragma once
#include <cstdint>
// One writer (AAudio), one analysis consumer (serialized even during session transitions).
// Events are actual observed attacks only. Kind bits may be combined.
enum PcPartyKind { PC_KICK=1, PC_SNARE=2, PC_HAT=4, PC_ACCENT=8 };
void pc_party_push(const void *pcm,int frames,int64_t accepted,int64_t presented,uint32_t epoch);
void pc_party_pump(uint32_t epoch);
int pc_party_spectra(float *values,int64_t *timing,int capacity,uint32_t epoch);
bool pc_party_spectrum(float *values,int64_t *timing,uint32_t epoch);
bool pc_party_event(int64_t *timing,int64_t *details,uint32_t epoch);
uint32_t pc_party_overruns();
