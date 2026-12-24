# PowerCast 0.9.10 Beta — Hi-Fi Showcase

### Party: full visual redesign
- Large rounded album artwork, balanced side-by-side song typography, black center and automatic scaling for 720p, 1080p and 4K. Long titles are preflighted for a two-line fit. Other display modes retain their existing layout.
- Continuous liquid perimeter, layered bright outer rail and soft inner fluid contour. All 24 audio spectrum bands shape the sides independently; no detached bars or full-screen color fill.
- Artwork-derived hue palette extracted on the artwork worker, flowing around the perimeter with real audio energy and speeding up on detected attacks. Neutral or missing art uses a coordinated fallback.

### Govee and beat timing
- Every timely PCM attack triggers an immediate common chromatic accent on the top and bottom and expands their contours. The accent holds about 90 ms before smoothly releasing into the moving artwork palette. Bright outer HDMI pixels remain intact between hits.
- Native 10 ms PCM beat detection, estimated AAudio playout timestamps and existing manual timing trim are retained. No tempo-generated or timer-triggered beats.
- Physical HDMI processing and the external receiver chain can still add latency. Start with Auto sync, 0 ms trim, Auto/60 FPS, and adjust in 25 ms increments near zero if necessary.

### Verification
- Host regression tests cover meaningful artwork hue clusters, neutral/monochrome fallback, seam-free hue interpolation, contrasting beat color selection, timed hold/release, silence, all 24 frequency bands, safe geometry and responsive showcase proportions.
- Existing AirPlay, spatial audio, Vinyl and audio writer tests remain intact.
- Android API 28 minimum; versionCode 910; signed universal ARMv7/ARM64 APK. Actual panel frame presentation, Govee response and subjective visual appearance require Fire TV testing.

Download the signed universal APK and verify SHA256SUMS.
