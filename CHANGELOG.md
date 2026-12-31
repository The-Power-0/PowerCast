# PowerCast changelog

## [0.14.1] — 2026-12-31

- Replace Bass Boost on/off with a persistent Bass mode selector: Flat, Bass Boost (+4 dB), and Bass Reduction (-6 dB low shelf, ~175 Hz). Available independently in Stereo, Pro Logic Surround and Pro Logic Party.
- Reduction cuts bass before the Party matrix and linked peak limiter, reducing low-frequency amplifier demand and leaving mids/highs largely intact. Boost and Reduction cannot be enabled at the same time. Live flat/boost/reduction transitions ramp through zero without restarting the receiver; prior Boost preference migrates automatically.
- Added frequency-response, loud-bass, live switching, chunk invariance, dry/mirror bypass and real writer partial-write/flush regression coverage. The existing sample-peak limiter, buffer, visualizer, package and signing identity are preserved.
- This is preventive EQ, not a measurement of receiver output or a guarantee against amplifier or speaker clipping at high volume. Physical listening/calibration is pending; turn down the receiver if audible distortion persists.

## [0.14.0] — 2026-12-31

- Three music playback profiles in Settings → Audio → Audio profile: Stereo (bit-exact when Bass Boost is off), Pro Logic Surround (the established matrix ambience engine), and Pro Logic Party (experimental all-channel stereo-style matrix).
- Party creates a full center mix and a strong opposite-polarity, quadrature-phase rear cue from the combined stereo music, even for mono input. It preserves the original left/right direct contribution in the encoded signal and uses a fixed 127-frame (~2.9 ms) alignment delay only in Party; it does not change the stereo PCM transport or add a lookahead buffer.
- Independent Bass Boost toggle adds a low shelf of up to +4 dB, centered around the lower bass range, in all three profiles. A common-channel peak limiter with a -0.5 dBFS sample-peak ceiling and smooth recovery protects stereo phase relationships during enhanced playback.
- Live 40 ms profile and bass transitions, persistent settings, 50/100/150% surround intensity, and immediate bit-exact mirroring bypass. Existing stereo defaults remain stereo; old enhanced presets migrate to Pro Logic Surround. Bass Boost defaults off.
- Home receiver, app ID, persistent signing and resilient output/visualizer infrastructure unchanged. Host reference projection verifies center/rear cues and bass response, not the Pioneer's proprietary active steering, physical speaker loudness, HDMI behavior or real Fire TV performance. Those checks remain pending on hardware; Party is not discrete 5.1 or guaranteed equal speaker output.

## [0.13.3] — 2026-12-31

- Adaptive visual headroom: a slow peak envelope and soft-knee meter geometry preserve independent frequency movement on loud masters. Separate HDMI brightness envelopes retain the original lighting strength.
- Hold the last credible, accent-backed tempo for up to eight seconds through temporary detection gaps. Brief PCM scheduling gaps freeze rather than erase the sweep; sustained silence and track changes reset evidence. No synthesized beat events.
- Party Auto reduces perimeter tile count from 32 to 16 per rail before lowering FPS for persistent missed vsyncs. Recover full cadence first, then restore full detail; manual FPS and immediate audio-fault caps remain respected.
- Diagnostics now report pacing policy, detail mode, displayed/held BPM and original clipped-band count alongside PCM capture rate and measured draw cadence.
- The existing layout, palette, native analysis, resilient playback buffers, application ID and signing setup are unchanged. Physical 60 FPS and Govee response still require validation on the target Fire TV.

## [0.13.2] — 2026-12-27

- Adaptive PCM FFT hop shortened from 768 to 512 samples (11.6 ms at 44.1 kHz, ~86 measured spectra/sec when continuously receiving audio). Normal-priority analysis worker polls every 10 ms while active; bounded four-hop/3 ms processing remains off the audio and UI threads.
- Preallocated native batch queue keeps every analyzed spectrum. Timestamped presentation history interpolates real neighboring measurements on display vsync, with no added audio delay, no fabricated beat triggers, and no interpolation across silence or underruns. Future AAudio prefill bursts are retained instead of being mistaken for stale backlog.
- Fast attack/release for the spectrum and edge geometry; independent longer brightness cues retain Govee visibility. Existing four-color artwork palette and layout preserved.
- Every available full-refresh vsync can draw (up to supported 60 FPS). Sustained missed callbacks use even half-refresh rather than uneven 45 on 60 Hz TVs; audio fault fallback remains immediate with quicker recovery after clean samples. Diagnostics show PCM update Hz, queued presentation frames, reported display Hz, render target and measured draws.
- Existing resilient audio buffering, spatial processing, package and signing identity preserved. Real sustained frame rate and external HDMI/Govee timing require device validation.

## [0.13.1-beta] — 2026-12-27

- Enlarged physical lighting zones: top/bottom rails span at least 8% and up to 15% of screen height during audible playback, with independently held kick and hi-hat cues; broad vertical side meters preserve gaps and vary in width, height and luminance. Keeps the four artwork colors and clean central layout.
- More visible quiet/high-frequency PCM bands and longer independent hat holds for HDMI sampling, with silence and zero intensity remaining dark.
- Replaced full-screen animated gradient shaders, overlapping translucent rails and rounded line batches with a cached color sweep and opaque pixel-aligned geometry. The parent owns the dark background; a small single-pass cover rim retains its BPM-driven gradient.
- Party now targets up to 60 FPS immediately on supported displays/settings, preserving automatic 30/24/15 FPS audio fault protection. Diagnostics include measured draw cadence, not physical panel FPS. Native playback/PCM buffering unchanged.
- Physical Govee response and sustained Fire TV performance still need on-device confirmation.

## [0.13.0-beta] — 2026-12-27

- Party Studio: independent bass/kick and treble/hi-hat edge rails, 12 separately animated vertical side segments on each edge, and a wide 24-band lower spectrum. Dedicated playout-time kick/hat event histories prevent unrelated drums from replacing their cues.
- New artwork-focused composition, rounded cover, rotating album halo, updated typography and optional sender-provided progress timeline. Extract four representative RGB swatches on the existing artwork worker, preserving neutral and monochrome covers.
- Tempo-driven continuous gradient rotation uses confident adaptive PCM BPM or a stable observed-accent interval fallback; one revolution per eight beats in Hype. Silence freezes rotation.
- Fixed-storage batched meter drawing and 30-to-60 FPS audio-pressure protection retained; no native PCM/buffer changes. Real Fire TV and HDMI validation pending.

## [0.12.1-beta] — 2026-12-27

- Replace thin side beams, spectrum ladders and overlapping moving outlines with broad, soft-edge album-color lighting fields. Kick and snare accents expand and brighten the real HDMI sampling edges while the center stays dark.
- Cycle only extracted artwork swatches on real PCM accents with eased transitions; monochrome art remains one hue, neutral art gets a restrained neutral wash, missing art uses the fallback.
- Simplify Party rendering to four cached gradient quads per frame; start at 30 FPS and unlock 60 on healthy audio, with immediate 30/24/15 fallback and bounded native analysis unchanged.
- Extend host coverage for palette fidelity, beat contrast, safe edge bounds, palette wrap and playback-first high-refresh behavior. Physical Fire TV and Govee testing remain pending.

## [0.12.0-beta] — 2026-12-27

- Replace nested settings lists with a full-screen TV control center: persistent category rail, explicit D-pad focus, inline left/right settings, and direct access to all Party, Display, Audio, Receiver, Playback and Diagnostics options.
- Add Hype stage lighting with PCM-driven top/bottom spectrum ladders, colored edge beams, a traveling real-accent contour, and a cached dark artwork-color wash; Social and Lounge keep their restrained presentation.
- Preserve audio engine, settings storage, receiver behavior and playback-first frame limits. Extend profile tests for stage isolation and zero intensity. Physical UI/Govee and sustained rendering validation remain pending.

## [0.11.0-beta] — 2026-12-27

- Add Party Engine hosting profiles: Lounge, Social, Hype, adaptive Auto; independent intensity, fixed/rotating perimeter looks and album palette toggle.
- Fuse compressed multiband spectral novelty and physical drum energy/rise; reuse FFT-bin power, bypass full silent windows, avoid per-bin magnitude/log processing and retain the Legacy detector.
- Keep playout-clock synchronization, existing audio buffering and 30/24/15 FPS protection. Separate low-band and percussion motion; smooth active-time look rotation and settle true silence.
- Add host coverage for tempo changes, quiet attacks, vibrato rejection, stereo invariance, and eight simulated hours of hosting policy. Physical hardware validation remains pending.

## [0.10.2-beta] — 2026-12-26

### Playback-first stability
- Upgrade existing installations to Resilient: 500 ms actual PCM prebuffer, 750 ms AAudio target (hardware permitting), two-second bounded queue, longer transient write tolerance and no automatic buffer shrink. Mirroring retains its existing timing policy.
- Double RTP reorder capacity; drop malformed/allocation-failed packets rather than asserting; guard ALAC frame lengths, predictor bounds and relative bitstream limits before dangerous operations.
- Upgrade Party to Legacy by default, preserve the Showcase and artwork palette, cap reactive visuals to 30 FPS with 24/15 FPS fault fallback. Intelligence remains optional.
- Coalesce artwork payloads before main-thread dispatch and reduce decoded artwork size to 640 px.
- Add real-time-paced writer jitter, startup/flush prebuffer and real ALAC bounds regression coverage. Fire TV soak testing and crash-log confirmation remain required.

## [0.10.1-beta] — 2026-12-24

### Playback stability hotfix
- Respond to reported skips and eventual crashes in 0.10.0-beta: replace the PFFFT/classifier hot path with a portable fixed-storage stereo FFT and light aubio onset detection, at ~57 hops/sec instead of ~86.
- Run Party analysis at background priority; one cooperative 3 ms / four-hop pump per tick. Event and spectrum reads cannot trigger extra analysis. Drop stale visualization data, never output PCM.
- Audio-pressure protection caps Party rendering at 30/24/15 FPS on output faults, recovers slowly, and preserves the selected rate. Cache beat-color shaders instead of constructing native gradients on every beat.
- Preserve the Hi-Fi Showcase, album colors, timestamped kick/snare/hat response, Govee hold and timing settings, and Legacy engine.
- Add ten-minute simulated playback soak, backlog/epoch/concurrency tests, active audio-writer PCM equality checks and playback-cap tests. Physical Fire TV confirmation and crash log analysis remain pending.

## [0.10.0-beta] — 2026-12-24

- Add native Party Intelligence (Hip-Hop Beta): pinned aubio-ledfx drum onset/kick classification and PFFFT full-rate stereo FFT, dedicated nonblocking PCM hop queue, adaptive display gain and evidence-based tempo confidence.
- Separate kick/snare accents from rapid hi-hat ripples, suppress sustained 808 retriggers, and keep Hi-Fi Showcase layout and palette.
- Keep Legacy engine as selectable fallback; adjustable 60–180 ms Govee pulse hold, existing audio sync/trim and diagnostics.
- Add isolated/mixed impulse, quiet gain, sustained bass, silence, queue overflow/reset, typed deadline/pulse regression tests.

## [0.9.10-beta] — 2026-12-24

- Rebuild Party as Hi-Fi Showcase: large left-side album artwork, display-scaled editorial typography, adaptive two-line titles and a black, uncluttered center. Restore the original layout when leaving Party.
- Replace bars and rectangular slabs with two seamless fluid perimeter contours driven by all 24 spectrum bands. Keep the maximum extent inside the edge safe zone and preserve a bright outer rail for HDMI sampling.
- Extract meaningful hues from the album artwork on the existing artwork worker; interpolate saturated colors around a seamless sweep gradient. Real PCM energy moves the palette and actual timestamped attacks accelerate it. Silence stops the flow.
- Synchronize the top and bottom chromatic pulse on each detected attack. Hold a contrasting artwork-derived accent for about 90 ms, then ease back into the gradient; expand the horizontal contours at the same deadline. Preserve the AAudio timestamp estimate and manual sync trim.
- Add host regression coverage for palette extraction, monochrome fallback, pulse timing, contrast, 24-band geometry and 720p/1080p/4K showcase proportions. Physical Fire TV/Govee visual quality and external latency still need room testing.

## [0.9.9-beta] — 2026-12-24

- Rebuild Party around one coordinated palette: synchronized top/bottom chromatic beats, thick continuous side rails and eight mirrored frequency meters. No rainbow-per-band effects or timer-driven color changes. Center stays black.
- Detect actual percussive attacks in continuous accepted PCM at 10 ms granularity. Queue their timestamps independently of FFT reads and render them on the estimated AAudio playout clock; retain manual calibration with finer 25 ms steps.
- Preserve full stereo FFT analysis, independent display pacing, existing spatial/audio buffering and Vinyl compositor behavior. Add regression cases for quiet attacks, sustained tones, bursty polling, no invented color changes and timestamped events.
- The estimated output clock does not measure external HDMI, Govee, TV, DAC or receiver processing. Verify timing and visual response on actual Fire TV hardware.

## [0.9.8-beta] — 2026-12-24

- Party: replace the solid outline with beat-reactive top and bottom hue/width bands and mirrored 12-band frequency equalizers along the sides. Keep all graphics inside the edge safe zone, with centered album artwork and metadata.
- Switch Party to full PCM spectrum analysis; use relative bass/RMS onsets, quieter signal detection, strong hue contrast, and energy-paced fallback for sustained music.
- Vinyl: use separate static deck, composited record image, and stationary tonearm/reflection layers. Rotate the record at display refresh up to 60 FPS with an independent monotonic 33⅓ RPM motor; existing frame-rate preference still applies to other modes.
- Hold playback activity through short AAudio/worker scheduling gaps; preserve accepted PCM analysis history during unrelated pre-write FIFO overflows. Explicit flushes/reopens still clear history. Add visualization capture/delivery, RMS and target diagnostics.
- Add quiet-signal, chromatic beat, equalizer, edge geometry, burst tolerance, display-clock and native overflow regression tests. Physical Fire TV/Govee verification remains pending.

## [0.9.7-beta] — 2026-12-22

- Rebuild Party for HDMI ambient lighting: large saturated hue changes on detected bass onsets, energy-paced color progression between beats, short smooth transitions and a minimum dwell at stable brightness.
- Draw four opaque edge bands (10% of the shorter dimension) over an explicitly black center, eliminating full-screen color fills or gradient bleed. Keep centered artwork and metadata.
- Redesign Vinyl as a dark turntable with a larger record, textured rotating grooves and album label, stationary reflections, metal platter and a playback-progress-driven tonearm. Retain native vsync pacing and idle behavior.
- Add hue timing, edge pixel coverage and tonearm geometry regression tests; physical Govee and Fire TV verification remains pending.

## [0.9.6-beta] — 2026-12-22

- Visualizer 2.0: display-synchronized frame scheduling up to 60 FPS; separate bounded audio analysis from smooth UI animation. Manual 15/24/30/45/60 FPS and adaptive Auto with conservative rate fallback/recovery.
- Party mode now animates only a thick edge-to-edge rectangular ring for HDMI ambient lighting. Album cover and track details are centered inside the dark interior.
- Upgrade Spectrum with cached gradient bars, held peaks and reflections; Atmosphere with smooth drifting color fields; Vinyl with cached fine grooves, light reflections and natural acceleration/coast-down.
- Keep the existing visualizer timing history, all six modes, receiver settings and audio processing. Stop frame callbacks when idle/hidden, preserve saved frame rates, and default new/reset settings to Auto.
- Add host pacing, display cap, adaptive fallback and recovery, geometry, peak decay and frame-rate-independent motion tests. Physical Fire TV/Govee testing remains pending.

## [0.9.5-beta] — 2026-12-22

- Add optional adaptive, Pro Logic-compatible stereo music enhancement with Original stereo, Natural, Music, Concert and Cinema profiles and three intensity levels.
- Preserve exact mono sum, bound linked stereo peaks, protect bass, hard-panned and anti-phase material, and smooth profile changes without adding a new buffer or thread.
- Process ALAC PCM once on the native writer; preserve exact AAC/mirroring bypass and reset state on flush/reopen. Default off; settings persist per device.
- Add passive sum/difference quality checks, host DSP regression and native writer partial-write/flush tests. Subjective listening, receiver active steering and Fire TV resource usage remain unverified.

## [0.9.4-beta] — 2026-12-22

- Isolate the AAudio sink from RTP/codec callbacks with a fixed PCM FIFO and a lazy, single-owner hardware writer.
- Handle partial writes, timeouts and disconnected output streams with capped retry backoff; release output after five seconds without PCM and flush receiver/decoder/sink state on sender seeks.
- Add adaptive music buffer profiles (Balanced, Low latency, Resilient) and on-demand output diagnostics; keep AAC mirroring on the existing buffer target.
- Estimate audio-output latency to align reactive graphics, with automatic/manual sync and per-device delay trim.
- Replace two stereo FFTs with one packed complex FFT, skip frequency-band conversions outside Spectrum and disable FFT for Vinyl.
- Add host FIFO/retry/timing regression tests and a simulated native output-device failure/reopen test; Fire TV hardware validation remains pending.

## [0.9.3-beta] — 2026-12-21

- Add configurable AirPlay receiver names while preserving the per-install identity and pairing key.
- Monitor LAN changes and recover discovery automatically with bounded retry backoff; move receiver start/stop and mDNS off the UI thread.
- Add boot/recovery and automatic display-launch preferences, plus receiver status feedback.
- Add optional DACP playback controls and remote media keys for compatible senders, with verified peer matching, bounded requests and no token persistence.
- Preserve all six visualization modes; add receiver policy regression tests. Physical Fire TV validation remains pending.

## [0.9.2-beta] — 2026-12-21

- Add six display modes: Classic, Atmosphere, Vinyl, Spectrum, Night and Party.
- Add nonblocking decoded PCM sampling, native stereo FFT, adaptive bass-onset detection and smooth graphics.
- Persist per-device visualization mode, 15/24/30 FPS and reactivity controls; retain existing display settings.
- Stop analysis in static modes, while hidden or mirroring; decay and throttle sampling on idle.
- Add native FFT/contended-buffer and dynamics regression tests. Hardware validation remains pending.

## [0.9.1-beta] — 2026-12-21

- Redesign the Now Playing layout with artwork-driven gradients, soft artwork and solid backgrounds.
- Persist brightness, saturation, minimal UI and transition preferences; settings accessible from a TV remote.
- Show valid sender progress using wrap-safe RTP clock snapshots, with reset protection and no timer while the UI is hidden.
- Use brief artwork crossfades and metadata transitions; deduplicate identical artwork and retain matching album art.
- Keep native audio/video decoding, package identity, signing configuration and both ARM ABIs intact.

## [0.9.0-beta] — 2026-12-21

- Initial public beta: universal, persistently signed ARMv7/ARM64 APK, with SHA-256 verification and versionCode 900.
- Release automation supports a validated manual dispatch or exact version tag. Physical Fire TV testing is pending.

## [0.1.0-beta.1] — development

- Coordinate the PowerCast visual identity with the Power family: shared lightning bolt, electric-red vinyl mark, silver/red wordmark, navy README and Fire TV banners, and matching launcher/idle assets. Reorganize the README around downloads, features, controls, compatibility and setup.

- Initial independently maintained PowerCast fork of FirePlay.
- AirPlay DMAP track details and sender-provided album artwork.
- Artwork-derived background and automatic text contrast.
- Native UI, asynchronous bounded artwork decoding, stable per-install receiver identity.
- Red Vinyl Cast application branding, ARMv7/ARM64 builds and signed-release workflow.
- Hardware validation pending; see docs/TESTING.md.

## Upstream FirePlay history

# Changelog

Format follows [Keep a Changelog](https://keepachangelog.com/en/1.1.0/).
Versions follow [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [Unreleased]

## [0.2.0] 2026-05-16

Screen mirroring aspect ratio and multi-session fixes.

* Preserve iPhone aspect ratio during screen mirroring instead of
  stretching to fill the TV. The SurfaceView is now dynamically resized
  based on the source dimensions reported by the mirror protocol.
* Fix reconnection bug where only the first user to mirror could use it.
  Subsequent connections failed silently because the native window
  reference was released on disconnect. The codec is now torn down
  independently of the Surface lifecycle.
* Stop blocking the Fire TV's native Android mirroring (Miracast). When
  an AirPlay session ends, FirePlay moves itself to the background so
  the system Miracast receiver and normal Fire TV UI can function.

## [0.1.4] 2026-04-21

CI fixes. No runtime behavior change.

* Release builds now succeed on their own task instead of the workflow
  silently falling back to `assembleDebug`. Release APKs are signed
  with the debug keystore, which keeps them sideloadable on Fire TV.
  F-Droid rebuilds from source and signs with its own key.
* Disabled the `ExpiredTargetSdkVersion` and `OldTargetApi` lint checks
  for release builds. `targetSdk = 28` is intentional here because the
  app targets Fire OS 7 specifically. The Google Play requirement does
  not apply.
* Legal posture section added to the README making the DRM-respecting,
  no-Apple-code, clean-room interoperability stance explicit.

## [0.1.3] 2026-04-21

First automated release built by CI. No runtime changes from 0.1.2.

* Added `.github/workflows/release.yml`. Tag pushes now produce a
  signed-on-the-fly APK plus its SHA256 and attach them to a GitHub
  Release.
* `CHANGELOG.md` and `docs/releasing.md` spell out the SemVer release
  process going forward.
* README rewritten in a plain human voice.
* F-Droid metadata updated to track `v0.1.3`.

## [0.1.2] 2026-04-16

* Splash screen survives a Fire TV reboot and continues to draw
  correctly on cold start.

## [0.1.1] 2026-04-16

* Buffered SPS and PPS and configured CSD-0 on Surface arrival so
  video survives a reboot mid-stream.
* Mapped UxPlay DEBUG logs into Android INFO so they show up in
  `logcat` without needing verbose filters.

## [0.1.0] 2026-04-16

First public tagged build. What works on Fire OS 7.7.1 (AFTGAZL) paired
with iOS 18:

* Apple Music playback (ALAC, AAC-ELD).
* Photos, both stills and the short H.264 clips the iPhone generates.
* AirPlay video casts with sound (H.264 + AAC-ELD).
* Auto-launch when the iPhone connects, including after a cold boot.
* SurfaceView video path using AMediaCodec with zero CPU copy.
* SRP-6a pairing and FairPlay emulation from vendored UxPlay.
* JmDNS-based Bonjour advertisement, since NsdManager was too flaky
  for Apple clients.

Known gaps: no iPhone screen mirroring from Control Center, and no
DRM-protected casts (Netflix, Disney+, etc.) because those require a
FairPlay license Apple doesn't grant to non-certified receivers.

[Unreleased]: https://github.com/jimnoneill/FirePlay/compare/v0.2.0...HEAD
[0.2.0]: https://github.com/jimnoneill/FirePlay/releases/tag/v0.2.0
[0.1.4]: https://github.com/jimnoneill/FirePlay/releases/tag/v0.1.4
[0.1.3]: https://github.com/jimnoneill/FirePlay/releases/tag/v0.1.3
[0.1.2]: https://github.com/jimnoneill/FirePlay/releases/tag/v0.1.2
[0.1.1]: https://github.com/jimnoneill/FirePlay/releases/tag/v0.1.1
[0.1.0]: https://github.com/jimnoneill/FirePlay/releases/tag/v0.1.0

