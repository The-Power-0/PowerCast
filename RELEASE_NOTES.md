# PowerCast 0.9.7 Beta — Party & Vinyl refinements

### Party: actual color changes for HDMI ambient lighting
- Replace the rotating artwork gradient and brightness pulses with distinct saturated hue changes on bass onsets. Hue transitions are smooth (150 ms), with at least 360 ms between steps so colors are held for the HDMI lighting system to sample. Sustained music still advances color based on energy; silence holds the current color.
- Four opaque, pixel-aligned edge strips, approximately 10% of the shorter screen dimension, with an explicitly black interior. Centered artwork and song information remain; settings open using Menu/Select.
- Party uses the configured brightness without beat-driven brightness modulation, and maintains strong chroma independently of the source artwork.

### Vinyl: realistic record player
- Larger turntable presentation with dark artwork-tinted backdrop, metallic platter, fine rotating groove texture, album-art label and stationary specular reflections.
- A curved metal tonearm moves inward along the grooves as valid sender playback progress advances (including seeks); without progress, it stays near the outer groove.
- Preserve smooth acceleration/coast to/from 33⅓ RPM, cached textures, adaptive up-to-60-FPS rendering and bounded activity-only analysis.

### Compatibility and validation
- VersionCode 907, Android API 28 minimum, universal ARMv7/ARM64 APK, existing package and signing identity. No changes to audio/spatial DSP, receiver or networking.
- Host regressions cover hue timing and wrap, minimum dwell, silence, exact edge pixel coverage at 720p/1080p/4K and tonearm geometry, plus previous visualizer/audio and metadata tests. Official release CI builds and verifies the signed APK.
- Actual TV layout, sustained FPS and Govee response still require physical testing. Start Party with brightness 100%, saturation 100–130%, reactivity 100% and the sync box in video synchronization mode.

Download the signed universal APK and verify using SHA256SUMS.

Based on [FirePlay](https://github.com/jimnoneill/FirePlay) and upstream components; GPL-3.0.
