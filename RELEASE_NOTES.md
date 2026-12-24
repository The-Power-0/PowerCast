# PowerCast 0.9.9 Beta — Party rebuild & PCM beat timing

### Party redesign
- One cohesive chromatic palette. The top and bottom strips change together on detected percussive attacks and briefly expand, then rest at the new hue until another attack.
- Eight mirrored frequency meters, continuous outer side rails, rounded inward ends, and subtle analogous meter colors. Black center and centered artwork/track metadata remain.
- No timer-driven color cycling, arbitrary rainbow offsets, or long hue transitions. Real frequency energy drives meter width.

### Synchronization
- Analyze continuous accepted stereo PCM in 10 ms blocks, capturing kick and sharp attacks independently of the FFT sampling and screen rate.
- Schedule beat events and spectrum windows using their sample timestamps and the estimated AAudio playout clock. Preserve a timestamped beat queue instead of losing short peaks when newer spectrum frames arrive.
- More granular timing adjustments: Settings → Audio & performance → Visualizer delay adjustment (negative makes visuals earlier; positive makes them later). Auto remains the recommended baseline.
- Other visualizer rendering, Vinyl motion, AirPlay, spatial DSP and audio buffering remain intact.

### Verification
- Host tests cover percussive bursts, quiet attacks, sustained tones, real onset deadlines, dropped spectrum frames, no fabricated beat events, silence, safe edge geometry and native writer recovery.
- Android API 28 minimum; versionCode 909; universal ARMv7/ARM64 APK with the existing package and release signing key.
- This is a beta. Actual Govee color sampling and the latency of the display, HDMI, optical DAC and receiver chain still require in-room testing; AAudio timestamps cannot measure that external processing.

Download the signed universal APK and verify SHA256SUMS.
