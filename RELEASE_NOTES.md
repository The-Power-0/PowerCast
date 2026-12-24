# PowerCast 0.9.8 Beta — Beat bands & smooth Vinyl

### Party
- Top and bottom edge strips change to strongly contrasting hues on detected bass/RMS transients and expand with the beat.
- Mirrored side equalizers use actual 24-band spectrum data grouped into 12 bands per side, bass at the bottom and treble at the top. Band energy changes both color and width.
- All animated color stays within the outer 10% edge safe zone; album artwork and track metadata stay centered on black.
- More sensitive relative onset detection for quiet tracks, with slower color movement during sustained music and no new hue steps during silence.

### Vinyl
- Rotate a cached record/album-art image as a separate composited layer, leaving the deck, platter, reflections and tonearm stationary. This avoids redrawing the entire turntable each frame.
- Independent monotonic display-clock motor at 33⅓ RPM, consistent real-time rotation through skipped frames, smooth acceleration/coast. Always target display refresh up to 60 FPS for Vinyl; the saved rate still controls other modes.
- Hold audio activity through short bursts/gaps, preventing repeated motor acceleration and deceleration while audio plays.

### Reliability and verification
- Prevent pre-write FIFO drops from resetting the accepted-PCM visualizer history; real flushes and output recovery still reset it. No change to spatial DSP or playback queue behavior.
- Audio & performance → Audio diagnostics includes visualizer capture/delivery counts, recent audio, RMS (zero for Vinyl activity-only mode) and frame target.
- Host regression suite checks quiet audio, beat hue changes, independent bass/treble response, silence, safe edge dimensions, stable motor rate through skipped frames, and native visualization history across FIFO overflows.
- VersionCode 908, Android API 28 minimum, universal ARMv7/ARM64 APK, same application ID and release signing key. Physical Fire TV presentation FPS and Govee response require hardware testing.

Download the signed universal APK and verify SHA256SUMS.
