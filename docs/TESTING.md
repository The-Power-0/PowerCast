# PowerCast beta validation

## Automated
- Run `bash scripts/test-metadata.sh` (valid and malformed DMAP, Unicode, partial fields, bounds, dominant colors, graded palette contrast and RTP timeline math).
- Run `bash scripts/test-visualizer.sh` (native stereo FFT and buffer lifecycle/contention); the metadata test script runs this and the smoothing/onset tests too.
- Run Build and test in GitHub Actions (debug APK, application ID, API floor, ARMv7 and ARM64, signature).
- Do not tag a release until the build and hardware smoke tests are ready.

## Fire TV smoke test (repeat on each target)
- [ ] Install and open; verify PowerCast mark and 16:9 launcher tile.
- [ ] Ensure the old FirePlay service is stopped; verify port 7000 is available.
- [ ] Verify three distinct names simultaneously in iPhone AirPlay picker.
- [ ] Cast Apple Music; verify audio, correct title/artist/album and cover.
- [ ] Change tracks, same album and different albums; verify artwork/color match and no stale art after disconnect.
- [ ] Test near-white, black, transparent, monochrome, and colorful covers; verify text contrast and long titles.
- [ ] Test gradients, soft artwork and solid mode at all brightness/saturation settings; verify Govee lighting and TV-safe margins.
- [ ] Press Menu or Display settings, change preferences, close/reopen/reboot; verify settings persist.
- [ ] Toggle minimal interface; verify header/progress hide and Select/OK or Menu reopens settings.
- [ ] Toggle transitions off; verify artwork and text updates are immediate without flicker.
- [ ] Test sender-provided progress, pause/resume, skip and forward/back seek, silent passages and absent/invalid progress; verify position does not invent time or retain a previous song timeline.
- [ ] Verify CPU is idle on static displays except the 1 Hz progress update; stop UI updates when Home is pressed or during mirroring.
- [ ] Cast sender without metadata/artwork; verify clean fallback and uninterrupted audio.
- [ ] Skip rapidly; artwork must not regress to a previous track.
- [ ] Disconnect/reconnect, press Home and reopen; verify UI restores current state.
- [ ] Test mirroring and video from a supported source; verify video surface remains visible.
- [ ] Reboot each stick; confirm receiver re-advertises and audio starts again.
- [ ] Confirm CPU, memory and thermal behavior on the Lite after prolonged playback.
- [ ] Try all six visualizer modes, switching from playback and waiting screens; verify the app never loses remote focus. In Party, Menu and Select/OK must reopen settings.
- [ ] Verify Spectrum bars respond to bass, mids and treble (including stereo out-of-phase material), not a random animation.
- [ ] Verify Atmosphere and Party respond smoothly to bass and loudness, dim when playback pauses, and never hard-flash.
- [ ] Verify Vinyl artwork rotates and settles when received audio packets stop; check cover changes.
- [ ] Compare Classic and Night CPU with reactive modes at 15/24/30 FPS; ensure animation and analysis stop on Home, mirroring, disconnect, or static mode.
- [ ] Verify brightness/saturation/reactivity/frame rate persist separately on each device; test Party with the Govee HDMI Sync Box.
- [ ] Listen for stutters or dropouts during rapid mode changes, prolonged playback and video casts. Confirm 0.9.1 can upgrade without losing receiver identity.

## Known limitations
- Sender-provided DMAP and artwork packets do not carry a common track ID in this implementation.
  Cover art received immediately before a metadata change is paired using a short time window.
  Very rapid skips or reordered packets require hardware testing.
- Progress is read-only, derived from sender data and receiver RTP packet timestamps; buffering and sender pause/seek behavior can affect estimates.
- Fire OS may restrict automatic background activity launches. Manually open PowerCast if needed.
- Artwork is local and in-memory only; missing metadata is not fetched from the internet.
