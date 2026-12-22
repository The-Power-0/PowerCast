#pragma once
#include <cstdint>

// Fixed-size FFT output: 24 bands, stereo RMS, linear bass amplitude.
constexpr int PC_VIS_BANDS = 24;
constexpr int PC_VIS_VALUES = PC_VIS_BANDS + 2;

// Disabled mode is an atomic flag check only. Producer never waits, allocates,
// calls JNI, or performs an FFT. Consumer analysis happens off the UI thread.
void powercast_visualizer_enable(bool enabled);
void powercast_visualizer_reset();
void powercast_visualizer_push(const void *stereo_pcm16, int frames);
bool powercast_visualizer_read(float *values);
