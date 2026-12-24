# PowerCast 0.10.0 Beta — Audio Intelligence (Hip-Hop)

### Smarter music response
- Hi-Fi Showcase's existing artwork, typography and fluid perimeter are retained.
- New default **Intelligence (Hip-Hop Beta)** Party engine uses pinned aubio-ledfx percussion detection / kick classification with its bundled PFFFT FFT; native full-rate stereo-power analysis avoids canceling anti-phase audio.
- Kick and snare attacks drive coordinated saturated Govee color accents. Rapid hats add upper-side detail without flashing the whole room. Sustained sub-bass continues to shape the perimeter without becoming a train of false beats.
- Adaptive visualization-only gain follows loud and quiet recordings; observed rhythm intervals provide an approximate BPM and confidence, not a synthetic beat clock.
- A bounded lock-free writer-to-worker PCM queue and fixed reusable FFT storage keep analysis off the audio writer and UI; queue overload resets analysis rather than blocking playback.

### Govee and fallback
- Settings → Audio & performance → Party engine: Intelligence (Hip-Hop Beta) or Legacy.
- Govee color hold: 60, 90 (default), 120, 150 or 180 ms, with smooth return into album colors.
- Start with Auto sync, 0 ms timing adjustment and Auto/60 FPS. Adjust in 25 ms steps for actual HDMI/receiver latency.
- Audio diagnostics expose estimated BPM/confidence, accent count and analysis queue overruns. Physical Govee response and Fire TV performance require testing.

### Verification and compatibility
- Automated test signals exercise kick/snare/hat separation, sustained sub-bass, quiet events, mixed attacks, silence, monotonic playout timing, queue overrun/reset and the legacy detector. Existing AirPlay, spatial audio, audio writer and visualizer regressions remain.
- This is a beta: synthetic test results are not a real-song accuracy benchmark or proof of physical sync. Rap/hip-hop tuning is the initial target; Legacy remains available.
- Android API 28 minimum, versionCode 1000, signed universal ARMv7/ARM64 APK. Audio and other visualizer modes remain unchanged.
- aubio-ledfx GPL-3.0-or-later and bundled PFFFT license/source are provided in the repository, pinned to cf8c68cb98f5d37dc3dbf0b398b48d823f49d7a6.

Download the signed universal APK and verify SHA256SUMS.
