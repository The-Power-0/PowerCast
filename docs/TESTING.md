# PowerCast beta validation

## Automated
- Run `bash scripts/test-metadata.sh` (valid and malformed DMAP, Unicode, partial fields, bounds, dominant colors, graded palette contrast and RTP timeline math).
- Run `bash scripts/test-visualizer.sh` (packed stereo FFT and buffer lifecycle/contention, FIFO and retry/timing policy, real writer loop with host-only fake AAudio failure/short-write backend); the metadata test script runs these and the smoothing/onset, delayed-history and spatial matrix tests too. Android CI compiles against the real NDK headers.
- Run Build and test in GitHub Actions (debug APK, application ID, API floor, ARMv7 and ARM64, signature).
- Require successful host and signed Android build before publishing. An explicitly requested beta may precede physical hardware validation; label all unverified hardware checks as pending.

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
- [ ] Verify Atmosphere responds smoothly to bass/loudness; Party changes top and bottom hue simultaneously on detected attacks without timer-triggered changes or white flashes. Verify idle behavior.
- [ ] Verify Vinyl artwork rotates and settles when received audio packets stop; check cover changes.
- [ ] Compare Classic and Night CPU with reactive modes at 15/24/30 FPS; ensure animation and analysis stop on Home, mirroring, disconnect, or static mode.
- [ ] Verify brightness/saturation/reactivity/frame rate persist separately on each device; test Party with the Govee HDMI Sync Box.
- [ ] Listen for stutters or dropouts during rapid mode changes, prolonged playback and video casts. Confirm 0.9.1 can upgrade without losing receiver identity.

## 0.9.3 receiver smoke tests
- [ ] Rename each of the three sticks using Settings → Receiver settings; verify distinct advertised names, stable pairing identity across upgrades, default reset and invalid name rejection.
- [ ] Toggle automatic startup off/on; verify boot/app upgrade/periodic fallback respects the preference. Toggle auto-open off/on, then cast with app hidden; confirm audio remains available.
- [ ] Test boot before DHCP, Wi-Fi loss/rejoin, DHCP IP change, Ethernet/Wi-Fi transition and no-internet LAN. Verify truthful waiting/retrying/ready status and restored mDNS without manual restart.
- [ ] Occupy port 7000 with another receiver and then release it. Verify backoff and recovery without rapid retries or UI lockup.
- [ ] With a DACP-capable sender, test media keys and Settings → Playback controls; confirm actual sender playback changes. With unsupported and IPv6-only senders, verify failure feedback and phone controls still work.
- [ ] Connect/disconnect rapidly, switch sender, rename during playback and repeat network changes; confirm no stale token or service, no duplicate advertisements, and no crashes.
- [ ] Verify receiver has no recurring discovery work on a healthy LAN and existing 0.9.2 display preferences remain unchanged.

Automated receiver tests validate default/name bounds, retry intervals, DACP token/command validation and exact-peer address checks. Native/Android compilation does not validate physical multicast behavior or sender control support.

## 0.9.4 audio and performance smoke tests
- [ ] Install over 0.9.3 on the living room 4K Plus and both Lite sticks; confirm receiver identity, names, art and settings persist.
- [ ] Stream Apple Music for at least one hour in Classic, Party and Spectrum; inspect diagnostics for unexpected PCM drops, output errors or recoveries. XRuns can include pauses. Compare CPU/thermal load, not just synthetic FFT throughput.
- [ ] Pause for 10+ seconds and resume; verify output releases and reopens, no prolonged silence or stale samples.
- [ ] Seek, rapidly skip and switch sender; verify no stale post-flush audio or delayed visualization. Test interrupted and reconnected HDMI audio routes if feasible. Expected behavior: automatic local output recovery with a possible gap, not guaranteed seamless playback.
- [ ] Try Balanced, Low latency and Resilient profiles; stop and resume/reconnect to apply, confirm actual device buffer and audio stability, and validate adaptive response under load.
- [ ] Compare auto and manual visualizer timing against actual sound and Govee output; verify persisted trim and no delayed old visual frames after seek/disconnect.
- [ ] Mirror and cast compatible AAC-ELD content; verify A/V sync, output format and decoder lifecycle across switches. No multichannel or A/V sync guarantee.
- [ ] Test long playback mixed with rapid Home/Menu, visualizer switching, TV standby/wake, Wi-Fi loss and PowerBackdrop/PowerLauncher activity. Verify clean shutdown/reconnect on all devices.

## 0.9.5 spatial audio smoke tests
- [ ] Upgrade over 0.9.4; confirm Original stereo is default on all devices and existing preferences are preserved.
- [ ] Select Settings → Audio & performance → Spatial audio; verify each profile/strength, DPAD navigation, and persistence across receiver/app/device restart.
- [ ] Use the living-room Fire TV → Sync Box → TV → stereo PCM DAC → Pioneer VSX-D307, select standard Pro Logic, balance speakers with the receiver test tone, and disable extra TV audio processing.
- [ ] Compare Original stereo and Music at matched perceived volume; allow the wet/dry transition. Listen for vocals staying forward, intact bass, stable spatial image, and absence of exaggerated rear transients. Repeat with Natural, Concert and Cinema across genres.
- [ ] Test mono, hard-panned instruments, strongly anti-phase recordings and bass-heavy tracks; listen for unintended rear vocals, cancellation, pumping, or clipping. Existing matrix-encoded tracks should use Original stereo.
- [ ] Compare output mode changes while ALAC is playing, rapidly seek and stop/resume; confirm silence/no stale state, no playback or renderer restart.
- [ ] With enhancement enabled, mirror/cast compatible AAC-ELD; verify bypass and unchanged A/V timing.
- [ ] Run at least one hour per device with PowerBackdrop/PowerLauncher running. Compare CPU, thermals, PCM drops, XRuns and latency to Original stereo. Host throughput is not a Fire TV CPU measurement.

The host passive sum/difference projection measures encoded cues; it is not a model of the Pioneer's active steering or a substitute for physical listening. Quantify perceived loudness and compensate at the receiver for comparisons; exact mono sum does not imply exact stereo loudness.

## 0.9.6 Visualizer 2.0 smoke tests
- [ ] Upgrade over 0.9.5: existing saved FPS, audio/spatial settings, receiver identity and artwork persist. New/reset preferences choose Auto.
- [ ] Select each 15/24/30/45/60 FPS setting and Auto; measure real frame presentation on 4K Plus and both Lites during Spectrum, Atmosphere, Vinyl and Party. The settings target is not a measured FPS; inspect frame timing (e.g. adb dumpsys gfxinfo) and CPU/thermal/AAudio diagnostics.
- [ ] Test sustained rendering contention and recovery in Auto, then idle for several seconds; no continuous redraw after settling, no backlog or stuck render when casting resumes.
- [ ] Party on 720p/1080p/4K and differing display densities: ring reaches each picture edge, corners fill, center remains dark and artwork/title/artist/album fit for long titles. Confirm Govee reacts strongly; test brightness/saturation/reactivity including dark art and black/white art. Menu/Select must reopen settings.
- [ ] Cycle Party/Classic/Night/Spectrum/Vinyl/Atmosphere; layout, title alignment, artwork sizing and progress controls restore correctly outside Party. Verify DPAD focus and metadata changes.
- [ ] Spectrum bars and peak markers respond to real bands, not generated animation; reflections stay subtle. Vinyl rotates near 33⅓ RPM when steady, coasts to a stop on pause, caches disc texture and recovers on new art. Atmosphere and Party stay smooth through phase wrap.
- [ ] Verify AAudio output-delay estimate/user trim remains functional during seeking, rapid track changes, Home, video/mirroring, standby and long playback with PowerBackdrop and PowerLauncher active. Compare PCM drops, XRuns and recoveries before/after enabling 60 FPS.
- [ ] Physical layout/readability, achieved frame rate, Govee behavior and subjective quality are pending until tested on the actual TV/lighting chain.

## Known limitations
- Audio recovery retries local AAudio output, not sender reconnection. Overflow/failed writes can lose audio; bounded buffering prevents unbounded stale playback. The fake backend validates software control flow, not Fire OS hardware behavior.
- Visualizer delay is an estimate of AAudio presentation, not measured acoustic/HDMI latency; progress still derives from received RTP timestamps. AAC must decode to compatible stereo PCM16 / 44.1 kHz.
- Network recovery restores receiver availability and discovery; AirPlay senders must decide whether to reconnect. A network switch or rename can interrupt the stream.
- Playback controls require compatible sender-side DACP over IPv4 on the local network. Fire OS may intercept remote media buttons or restrict automatic starts; use the on-screen menu or manually open the receiver when necessary.

- Sender-provided DMAP and artwork packets do not carry a common track ID in this implementation.
  Cover art received immediately before a metadata change is paired using a short time window.
  Very rapid skips or reordered packets require hardware testing.
- Progress is read-only, derived from sender data and receiver RTP packet timestamps; buffering and sender pause/seek behavior can affect estimates.
- Fire OS may restrict automatic background activity launches. Manually open PowerCast if needed.
- Artwork is local and in-memory only; missing metadata is not fetched from the internet.


### Party 0.9.9 hardware sync

- [ ] On the Govee setup, play familiar tracks with clear attacks and sustained sections. Confirm both horizontal edges change together only on attacks; side rails stay contiguous, with distinct bass-to-treble meter movement and no center bleed.
- [ ] Start Auto sync, 0 ms adjustment and Auto/60 FPS. Record TV, ambient lights and receiver audio together. If hue changes lag the audible kick, reduce the adjustment in 25 ms steps; if they lead, increase it. Compare multiple tracks and report residual offset and Govee-only lag separately.
- [ ] Seek, pause/resume and switch modes during playback; old queued beat events must not replay. Check PCM beat counts and audio XRuns/drops in diagnostics.

### Hi-Fi Showcase (0.9.10)

- [ ] At 720p/1080p/4K, verify the left album artwork occupies roughly one third of screen width, with balanced right-hand metadata, generous edge insets and no clipping for long titles, CJK text or missing fields. Switch back to all other visualizers and confirm original typography, artwork and insets.
- [ ] Try vivid, monochrome and neutral covers: the perimeter uses a few coherent artwork hues, stays saturated at the exact picture edges, flows smoothly with real energy and stops flowing on silence. No center tint or discontinuous blocks.
- [ ] Confirm real kicks/snare attacks make top and bottom change to the same chromatic accent for roughly 90 ms, then blend back smoothly. Check actual Govee response on multiple tracks, and compare to the display itself before tuning delay.
- [ ] Compare measured presentation cadence and output diagnostics on Fire TV 4K Plus and Lite, with Auto/60 and 30 FPS. No new audio drops; no per-frame bitmap or full-screen glow passes.


## 0.14.0 Party matrix hardware validation
- [ ] Upgrade over 0.13.3: check Stereo remains default; any old enhanced spatial preference migrates to Surround, previous intensity survives, Bass Boost defaults off, and both new choices persist through restart.
- [ ] Settings → Audio → Audio profile: cycle Stereo, Pro Logic Surround, Pro Logic Party using the Fire TV remote. Toggle Bass Boost and 50/100/150% surround intensity during music; audio must continue without receiver reconnect or output stream restart.
- [ ] With the Pioneer VSX-D307 in Pro Logic, balance speakers with its test tone. Send stereo PCM unchanged through the Sync Box, TV and DAC; disable extra TV audio effects. Start at moderate volume. Compare center, front and both rear speakers with mono and stereo source material, and listen for steering/pumping, cancellation, excessive bass, distortion or dropouts.
- [ ] Try Stereo with Bass Boost independently on/off; check center and rear cues in both matrix profiles and confirm no bass boost when disabled. For pre-encoded matrix material, use Stereo without EQ.
- [ ] Confirm post-write visualizer timing and Govee cues with Party enabled, rapid mode changes, pause/seek, flush, and mirroring (dry bypass). Compare physical Fire TV CPU, XRuns, PCM drops and achieved frame cadence against Stereo during prolonged playback.
- [ ] Host projections are not physical decoded speaker-level measurements. The original Pro Logic rear channel is band-limited mono; equal full-band speaker volume cannot be guaranteed.

## 0.14.1 bass mode hardware validation
- [ ] Upgrade: previously enabled Bass Boost migrates to Boost; disabled/missing preference becomes Flat. Stereo/Surround/Party and intensity persist.
- [ ] Settings → Audio → Bass mode: switch Flat, Bass Boost and Bass Reduction during playback in each audio profile. Verify selection persists without restarting the output or disconnecting AirPlay.
- [ ] Compare Bass Reduction to Flat and Boost on bass-heavy music with matched receiver volume. Start moderately; stop raising the volume if any speaker or amplifier distortion occurs. Verify mid/high clarity, lower bass load and stable matrix imaging. No EQ setting guarantees safe amplifier output.
- [ ] Confirm mirror bypass and seek/flush/reset behavior, and that Party lighting remains synchronous.
