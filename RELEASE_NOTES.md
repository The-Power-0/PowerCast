## PowerCast 0.9.5 Beta — Spatial Audio Update

### Adaptive music enhancement
- Optional native, original stereo-matrix-compatible processor for legacy surround receivers (including first-generation Pro Logic).
- Original stereo (default), Natural, Music, Concert and Cinema profiles; 50%, 100% and 150% intensity.
- Analyze stereo balance, mid/side energy and transients. Enhance existing stereo ambience in a shaped frequency band while protecting mono, hard-panned instruments, bass and already anti-phase content.
- Preserve the decoded mono sum exactly, constrain the added ambience to available linked stereo headroom, and ramp mode changes to avoid abrupt level jumps.
- No added audio queue, lookahead, audio thread, artificial reverb, codec or resampler. Process each ALAC PCM block exactly once, even when AAudio accepts partial writes. AAC/mirroring remains dry.
- Preferences persist per Fire TV. Existing artwork, six visualizers, adaptive buffering, diagnostics and receiver controls are unchanged.

### Try it
Open **Settings → Audio & performance → Spatial audio**. Set **Music** with 100% intensity on a stereo PCM route and enable normal Pro Logic on your receiver. Try Natural for subtle ambience or Concert for more. Switch to Original stereo for an on-the-fly bypass. Allow the short transition and compare at the same perceived volume.

### Installation
Universal signed `PowerCast-v0.9.5-beta.apk`; verify `SHA256SUMS`. VersionCode 905, package `com.power.powercast`, Android API 28 minimum, ARMv7/ARM64 and the existing signing identity are unchanged.

### Beta validation and limitations
Host tests validate bypass, mono-sum invariance, reference difference-channel gain, panning and anti-phase protection, bass, headroom, profile/intensity ordering, chunk invariance, resets, and the real writer's partial-write/flush path. Android release CI builds and verifies the APK. Physical Fire TV performance, receiver steering, loudness matching and subjective sound quality remain unverified. The reference projection is not a full Pro Logic decoder. This is stereo enhancement, not a licensed Dolby encoder, independent rear channels, discrete 5.1, or Atmos. No calibration wizard or source separation in this beta.

Based on [FirePlay](https://github.com/jimnoneill/FirePlay) and upstream components; GPL-3.0.
