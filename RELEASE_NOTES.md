## PowerCast 0.9.2 Beta — The Visualizer Update

Six TV-first listening modes, powered by artwork palettes and actual decoded audio rather than randomized equalizer animation.

### What's new
- **Classic:** the 0.9.1 Now Playing experience; existing preferences are retained.
- **Atmosphere:** slow, flowing album-palette glows that respond gently to the audio.
- **Vinyl:** a 33⅓ RPM record using the current album cover as its center label. Rotation follows incoming audio packets.
- **Spectrum:** a live 24-band frequency display from decoded stereo audio, alongside track information.
- **Night:** dim, compact artwork and metadata; no continuous animation or audio-analysis worker.
- **Party:** full-screen album-colored, bass/beat-reactive glows tailored to HDMI ambient-light systems, without hard flashes.

Open **Display settings → Visualization** (or press Menu); in Party or minimal mode, press Select/OK to return to settings. Choose 15, 24 or 30 FPS and 25/50/100/150% reactivity. Brightness, saturation and background preferences remain available. Settings are stored per Fire TV; Classic is the default and 24 FPS is the reactive-mode default. Consider 15 FPS for Fire TV Stick Lite.

### Performance and compatibility
- A fixed rolling stereo PCM buffer receives only frames accepted by the audio output. The producer uses a nonblocking try-lock and drops visual data if busy; no locks waiting on the audio thread, no PCM modifications, no per-packet JNI, and no FFT on the audio or main threads.
- The background worker computes 24 frequency bands and stereo RMS plus bass energy from a 1024-point FFT. Graphics use reusable native Android drawing primitives, no video or WebView.
- Classic, Night, disconnects, video/mirroring and background activities turn off analysis. When a reactive mode is visible but no new audio arrives, the display settles and polling falls to 5 Hz.
- Native FFT and concurrency, palette/contrast, playback clock and visualizer smoothing tests are part of CI.

### Installation and beta status
Download `PowerCast-v0.9.2-beta.apk` and verify against `SHA256SUMS`. Install over the official 0.9.1 beta; the package ID, minimum SDK, dedicated signing certificate and ARMv7/ARM64 support are unchanged. No separate audio-capture permission or external service is needed.

Physical Fire TV testing of frame pacing, thermal impact, remote focus, transitions, pauses, Govee lighting and mirroring remains pending. Beat detection is an approximate bass-onset heuristic, not a BPM tracker; the visual timing follows audio submitted to the output, so buffering/display/lighting delays can affect sync. The inherited AAC path is analyzed only for compatible 44.1 kHz stereo PCM16. Sender metadata availability varies. This is a prerelease, not a stable or hardware-certified build.

Based on [FirePlay](https://github.com/jimnoneill/FirePlay) and its upstream components; GPL-3.0.
