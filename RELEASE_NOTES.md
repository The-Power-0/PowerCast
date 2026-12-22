## PowerCast 0.9.6 Beta — Visualizer 2.0

### Smoother visual rendering
- Up to 60 FPS via Android display-synchronized frame callbacks. Auto (new/reset default), 15, 24, 30, 45 and 60 FPS; existing saved rates remain unchanged.
- Auto responds to sustained missed vsync callbacks by stepping down and gradually recovering after healthy windows. The current target is visible from settings during active reactive modes; it is not a hardware FPS measurement.
- Independent bounded background audio analysis (30 Hz maximum, 20 Hz maximum for Vinyl, lower when the target falls), latest-frame handoff, time-based smoothing and zero per-frame bitmap allocations. Hidden/static/video displays stop analysis; idle visuals settle and sleep.

### Updated visuals
- **Party:** edge-to-edge reactive rectangular ring, approximately 14% of the shorter picture dimension, rich artwork-based colors and bass-reactive brightness. Dark center with centered album cover, song title, artist and album. Designed for HDMI ambient light systems such as Govee; Menu/Select opens settings.
- **Spectrum:** 24 gradient bars, smooth response, held peak markers and subtle reflections.
- **Atmosphere:** flowing artwork-inspired gradients with continuous phase motion.
- **Vinyl:** cache fine grooves and disc reflections, rotate the album-art label and smoothly accelerate/coast to/from 33⅓ RPM.
- Classic and Night remain unchanged. All audio playback, 0.9.5 spatial processing, settings, receiver and A/V timing behavior are preserved.

### Install and try
Download the universal signed `PowerCast-v0.9.6-beta.apk` and verify `SHA256SUMS`. In Settings choose **Visualizer frame rate → Auto (up to 60 FPS)** or manually select 60 FPS. Older installations keep their previous frame rate; select Auto to enable adaptive pacing. For Party choose Visualization → Party, then Menu/Select to reopen settings. Adjust reactivity, brightness and saturation to taste.

VersionCode 906; package `com.power.powercast`, Android API 28 minimum, ARMv7/ARM64 and existing signing identity unchanged.

### Validation
Host tests cover frame pacing, display cap, adaptive fallback/recovery, idle wake, independent analysis rates, Party safe geometry, peak hold and frame-rate-independent animation, plus all previous native audio/visualizer and metadata regressions. Signed Android CI verifies the APK. Actual on-screen FPS, GPU/thermal performance, Fire TV Stick Lite behavior, center layout across TV densities, Govee response and perceived visual/audio alignment require real-device verification; neither Auto nor manual 60 guarantees sustained 60 FPS.

Based on [FirePlay](https://github.com/jimnoneill/FirePlay) and upstream components; GPL-3.0.
