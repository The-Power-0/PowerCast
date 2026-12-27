#pragma once
#include <cstdint>

// Fixed-size FFT output: 24 bands, stereo RMS, linear bass amplitude.
constexpr int PC_VIS_BANDS = 24;
constexpr int PC_VIS_VALUES = PC_VIS_BANDS + 2;
enum PcVisAnalysis { PC_VIS_SPECTRUM = 0, PC_VIS_AMBIENT = 1, PC_VIS_ACTIVITY = 2, PC_VIS_PARTY = 3 };

// Disabled mode is an atomic flag check only. Producer never waits, allocates,
// calls JNI, or performs an FFT. Consumer analysis happens off the UI thread.
void powercast_visualizer_enable(bool enabled, bool beats = false, bool intelligent = false);
bool powercast_visualizer_beats_enabled();
bool powercast_visualizer_is_enabled();
void powercast_visualizer_reset();
void powercast_visualizer_push(const void *stereo_pcm16, int frames,
    int64_t accepted_ms = 0, int64_t presentation_ms = 0);
uint32_t powercast_visualizer_epoch();
void powercast_visualizer_pump();
int powercast_visualizer_read_party_batch(float *values,int64_t *timing,int capacity);
bool powercast_visualizer_read(float *values, int analysis = PC_VIS_SPECTRUM, int64_t *timing = nullptr);
// Returns one ordered event: accepted PCM time and estimated presentation time.
bool powercast_visualizer_read_beat(int64_t *timing, int64_t *details = nullptr);
uint32_t powercast_visualizer_overruns();
