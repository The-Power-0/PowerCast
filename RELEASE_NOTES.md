# PowerCast 0.10.1 Beta — Playback Stability

Hotfix for periodic skips and eventual crashes reported with 0.10.0-beta. Playback is the priority; the approved Hi-Fi Showcase remains intact.

- Lighter hip-hop analysis: portable fixed-storage stereo FFT (~57 hops/sec), aubio spectral flux and physical kick/snare/hat gates. Replaces the PFFFT / heavyweight kick-classifier hot path.
- Background-priority worker with one bounded pump per tick, at most four hops and a cooperative 3 ms budget; result reads do not run more FFTs. Stale analysis drops are isolated from playback.
- Audio playback protection automatically caps Party rendering at 30/24/15 FPS if XRuns, dropped PCM or output errors accumulate and gradually restores the desired frame rate during healthy playback.
- Reuse a fixed bank of beat-color gradients. Preserve album colors, fluid perimeter, Govee pulses, sync trim and spatial audio.
- Native regression tests include ten minutes of simulated playback, queue overload/reset, concurrent mode changes and exact accepted PCM with Party running. Signed universal ARMv7/ARM64 APK, versionCode 1001.

Start with Party Intelligence, Auto FPS, Balanced audio buffering and your existing Govee settings. If the problem persists, select Legacy in Settings → Audio & performance → Party engine and collect the Fire TV crash log and Audio diagnostics. The hotfix addresses plausible software causes; neither the specific device crash nor physical playback has yet been reproduced on hardware.

Download the signed universal APK and verify SHA256SUMS.
