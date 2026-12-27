<div align="center">

<img src="docs/artwork/powercast-banner.svg" alt="PowerCast — red vinyl, chrome Power lightning bolt and AirPlay signal artwork" width="640" />

# PowerCast

**Music on Fire TV, cast from your iPhone — with album artwork, track information and a screen that takes on the color of your music.**

[![Download](https://img.shields.io/badge/Download-0.10.1%20Beta-E51D3D?style=for-the-badge&logo=github&logoColor=white)](#download)
[![Now Playing](https://img.shields.io/badge/Feature-Now%20Playing-DC1734?style=for-the-badge)](#now-playing)
[![Fire OS](https://img.shields.io/badge/Fire%20OS-7%20%2F%208-30303B?style=for-the-badge)](#compatibility)
[![GPLv3](https://img.shields.io/badge/License-GPLv3-B81440?style=for-the-badge)](LICENSE)

*An independently maintained, GPL-3.0-licensed fork of [FirePlay](https://github.com/jimnoneill/FirePlay). Part of [The Power](https://github.com/The-Power-0) software family. Not affiliated with Apple or Amazon.*

[Download](#download) · [Features](#features) · [Now Playing](#now-playing) · [Multi-room](#multi-room-discovery) · [Home Assistant](#home-assistant--automations) · [Setup & compatibility](#compatibility)

</div>

---

## Start here

PowerCast is the **Fire TV AirPlay receiver**. Your iPhone remains the music player; PowerCast receives the audio and turns your television into a dedicated Now Playing screen. It runs standalone, without a separate Apple Music Android app, Home Assistant integration or cloud artwork service.

| What you want to do | Where to start |
| --- | --- |
| Play Apple Music from an iPhone on your TV | [Download](#download) and follow [installation](#installation). |
| See the album cover, track and artist on your TV | [Now Playing](#now-playing). |
| Choose between several Fire TVs in your home | [Multi-room discovery](#multi-room-discovery). |
| Add PowerCast to a Home Assistant dashboard | [Home Assistant actions](#home-assistant--automations). |
| Verify your Fire TV is supported | [Compatibility](#compatibility). |

## Download

**[PowerCast GitHub Releases](https://github.com/The-Power-0/PowerCast/releases)** — download the official signed APK and SHA-256 checksum.

**Current release:** `0.13.2` (versionCode 1302), featuring Party Engine with Lounge, Social, Hype and energy-adaptive Auto atmospheres, smoothly rotating perimeter looks, and a rewritten low-overhead PCM analyzer. The resilient playback buffer, package identity and existing signing key are preserved. Physical Fire TV validation is pending. A successful [Build and test workflow](https://github.com/The-Power-0/PowerCast/actions/workflows/build.yml) provides a universal ARMv7/ARM64 debug APK for testing; sign in to GitHub and open the **PowerCast-debug** artifact on a successful run.

[![Build and test](https://github.com/The-Power-0/PowerCast/actions/workflows/build.yml/badge.svg)](https://github.com/The-Power-0/PowerCast/actions/workflows/build.yml)

<details>
<summary><strong>APK formats, updates and release details</strong></summary>

| Build | Purpose |
| --- | --- |
| **Official release** | `PowerCast-v0.13.2.apk` from GitHub Releases. A release includes checksum verification and a persistent signing key. |
| **Development artifact** | `app-debug.apk` inside the workflow's PowerCast-debug download. Intended for testing, not a stable update channel. |

Both APK variants target Android 9 (API 28) and include `armeabi-v7a` and `arm64-v8a` native libraries. No APK bundle or split installer is needed.

A matching package ID and signing certificate are required for an in-place update. A development APK may use a different signing key from an official release. If Android reports `INSTALL_FAILED_UPDATE_INCOMPATIBLE`, uninstalling an existing PowerCast installation may be necessary and will delete its local app data.

</details>

## Features

| | |
| --- | --- |
| **Native AirPlay playback** | Receive compatible sender audio through UxPlay, native ALAC/AAC-ELD decoding and a dedicated, recoverable AAudio writer; no Flutter or WebView. |
| **Now Playing** | Display the current song title, artist, album and cover art supplied by the sender. |
| **Adaptive artwork color** | Choose an album gradient, soft artwork or solid color background with configurable brightness and saturation (0.9.1). |
| **Visualizer** | Six modes, optimized packed stereo FFT, output-delay compensation, album-palette glows, spinning vinyl and configurable reactivity/frame rate. |
| **Multi-room discovery** | Custom room names, stable per-install identities and automatic LAN rediscovery when Wi-Fi/Ethernet changes. |
| **TV-first design** | Landscape layout, large readable track information, custom launcher tile and a branded fallback when artwork is unavailable. |
| **Resource-conscious processing** | Bounded artwork payloads, downsampled decoding on a background worker, stale-result rejection and no continuous metadata polling. |
| **Home Assistant ready** | Launch using an existing Android TV ADB integration. No dedicated Home Assistant service or updater is required. |
| **Inherited video path** | Retains FirePlay's MediaCodec video and mirroring implementation; compatibility is sender- and device-dependent. |

## Now Playing

**See the music, not just the source app.**

Start playback on your iPhone, select your PowerCast receiver in AirPlay, and keep controlling music from your phone. PowerCast displays the sender-provided track and album details; the background follows the current artwork's dominant color rather than being tied to the app's red branding.

| Sender provides | PowerCast displays |
| --- | --- |
| Track metadata | Title, artist and album |
| Cover artwork | Album cover and an artwork-derived background |
| No cover artwork | PowerCast emblem and a fallback color |
| No song metadata | Receiver state without invented track information |

Artwork and metadata availability depend on the sending app and the AirPlay session. PowerCast does not scrape lyrics, use your streaming account credentials or query a third-party metadata database.

### Visualizer (0.9.2 beta)

Open **Settings → Visualization** using the TV remote. Classic preserves the 0.9.1 experience and existing preferences.

| Mode | Experience |
| --- | --- |
| Classic | Static artwork, metadata and selected background |
| Atmosphere | Layered, smoothly drifting artwork-colored gradients |
| Vinyl | Turntable with a composited rotating record and album-art label, fixed reflections, metal platter and progress-driven tonearm; independent display-clock acceleration to 33⅓ RPM and coast-down |
| Spectrum | 24 gradient frequency bars with peak hold, soft reflections and track information |
| Night | Compact, low-brightness artwork and metadata, no animation |
| Party | Party Studio: bass and hi-hat edge rails, 24 independent vertical side meters, screenwide lower spectrum, and a tempo-driven four-swatch album gradient |

### Party Engine — hosting controls

Open the TV **Settings → Party** page and turn Party Mode on (or choose Party Mode in Display → Visualization). Menu or Select/OK on the playback screen opens the new full-screen control center. Use Up/Down to navigate, Right/Left to adjust values, OK to select, and Back to return to the category rail or close. Settings apply in place. Exit Party Mode restores the previous visualization.

- **Lounge:** subdued movement and accents for dinner or conversation.
- **Social (default):** balanced color and percussion response for gatherings.
- **Hype:** independent bass and hi-hat rails, 12 separated vertical meter segments on each physical HDMI edge, and a 24-band lower spectrum. Four artwork-derived swatches rotate continuously around the artwork and perimeter at a confidence-gated estimated tempo. Social and Lounge use restrained energy.
- **Auto:** smoothly adapts to sustained PCM energy and observed onset density over several seconds. No predicted beat flashes.
- **Visual intensity:** 0–100%; separate from audio volume and the other visualization modes.
- **Automatic look rotation:** smoothly morphs between Fluid perimeter, Spectrum emphasis and Soft halo after 45 seconds of audible playback; turn it off to select a fixed look. Rotation pauses during silence.
- **Album artwork colors:** on by default; turn off for the coordinated built-in palette.

Party Studio reserves a distinct lower spectrum band beneath a rounded album cover and editorial track details, with a progress timeline when the sender exposes it. The bottom rail responds to low-frequency energy and timed kicks; the top responds to high-frequency energy and independently queued hi-hat attacks. The two side banks and lower spectrum use actual FFT bands. Broad, edge-anchored HDMI zones use an opaque precomputed four-color sweep palette with an audio-dependent luminance floor. A four-color rotating gradient follows measured tempo (eight beats per revolution in Hype, slower in quieter profiles), stops in silence, and does not invent lighting triggers. Monochrome artwork yields its own shades or repeated colors. Three looks vary the lighting emphasis without restarting playback. The Govee bass hold (60–180 ms) and output-clock timing trim remain available. No additional RGB lights or Home Assistant are required.

### Adaptive PCM analysis (0.11.0)

A single packed 2048-point stereo FFT at 44.1 kHz, 768-sample hop, preserves opposite-phase stereo and full-band information. The new fixed-storage analyzer fuses log-band positive spectral flux, a local-frequency maximum to suppress moving-tone/vibrato artifacts, adaptive novelty statistics, and physical kick/snare/hat energy/rise gates. A confidence-scored interval tracker estimates tempo without inventing rhythmic events. Display AGC is separated from raw onset measurements. FFT-bin power is reused across bands; the hot path avoids per-bin square roots/logarithms and no longer invokes the previous aubio detector. Full inaudible windows skip the FFT. Time-stamped events retain the estimated output presentation clock.

**Settings → Audio → Party analysis** selects Adaptive PCM (new default) or the retained low-cost Legacy detector. Party targets the supported/requested cadence immediately (up to 60 FPS); other modes stay capped at 30. Audio faults still reduce visual workload immediately. The 30/24/15 FPS pressure protection and bounded 3 ms/four-hop analysis budget remain, with quicker Party recovery after clean audio checks. Adaptive PCM now measures a 512-sample hop (~86 Hz), transfers each hop in bounded batches, and interpolates real playout-timestamped neighbors at display vsync. Future prefill bursts are retained rather than treated as stale. The worker discards stale analysis rather than delaying audio. Silence settles the renderer. Diagnostics show hosting profile, look, BPM, confidence, overruns, render cap and measured Party draw cadence (not HDMI scanout FPS). External HDMI/Govee latency and actual Fire TV sustained rendering require device testing.

**Research and credits:** the local-frequency maximum concept is based on Sebastian Böck and Gerhard Widmer, *Maximum Filter Vibrato Suppression for Onset Detection*, DAFx-13 (2013), as described in [librosa's SuperFlux example](https://librosa.org/doc-playground/latest/auto_examples/plot_superflux.html). Combining spectral-flux and energy novelty follows the approach discussed in the [Essentia onset detection tutorial](https://essentia.upf.edu/tutorial_rhythm_onsetdetection.html). PowerCast's compact detector is original C++ rather than a port of these libraries. Prior [aubio-ledfx](third_party/aubio-ledfx/) and PFFFT source, revision and license notices are retained for historical attribution; the new analysis hot path does not call them.

The visualizer uses a nonblocking bounded native PCM tap after successful output writes. In 0.9.4, one packed 1024-point complex FFT replaces two independent channel FFTs while preserving stereo power, including opposite-phase signals. Atmosphere skips the 24 band conversions; Party and Spectrum use the complete spectrum; Vinyl needs only an activity signal and performs no FFT. Non-Party and legacy modes keep analysis on a bounded background worker (at most 30 Hz, Vinyl at most 20 Hz); Adaptive Party uses 11.6 ms hops and a 10 ms worker cadence. All modes keep analysis off the UI thread and render independently using Android Choreographer at the target display cadence. Vinyl follows the playback-first display cap; its compositor rotates just the cached record image. Spectrum analysis lowers with the renderer target, and only the latest due spectrum measurement is consumed. Legacy Party separately detects 10 ms PCM attacks in the accepted-output stream, queues timestamped events and uses the AAudio presentation estimate instead of Java poll time. The worker releases upcoming events to the display clock independently of FFT polling. Use Settings → Audio → Timing adjustment to trim in 25 ms steps near zero (negative = earlier, positive = later). External HDMI, display, Govee and receiver latency is not included in the AAudio estimate. Static modes and hidden/video screens disable analysis and frame callbacks; reactive modes settle, stop invalidating the screen, and reduce sampling to 5 Hz when no new audio arrives. Cached gradient shaders and bounded vinyl textures avoid per-frame bitmap allocations. Short output-write gaps no longer repeatedly stop the motor, and pre-write queue overflows no longer invalidate the accepted-output spectrum. Audio diagnostics expose current-session captured/delivered frame counts, measured analysis cadence, recent audio, RMS (zero for activity-only Vinyl), native Party beat count and render target. Actual Fire TV rendering throughput, GPU/thermal load, Govee response and perceived synchronization require physical testing.

### Spatial audio (0.9.5 beta)

Open **Settings → Audio & performance → Spatial audio**. This optional native music processor is designed for matrix-surround receivers such as the first-generation Pioneer VSX-D307. Connect the TV/DAC/receiver using stereo PCM and select normal Pro Logic on the receiver. The default is **Original stereo** (exact dry PCM). Select a profile and intensity during playback; changes ramp without restarting the receiver.

| Profile | Intended sound |
| --- | --- |
| Original stereo | Unmodified decoded stereo |
| Natural | Modest ambience enhancement |
| Music | Balanced spatial enhancement |
| Concert | Stronger existing room and stereo ambience |
| Cinema | Moderately strong ambience with stronger transient protection |

Intensity: 50%, 100% (default), 150%. Try Music at 100%, then Natural if the sound is too rear-heavy. Profiles and intensity persist per device. Return to Original stereo for conventional two-speaker playback or already-matrixed material.

The processor analyzes channel balance, mid/side energy and transients, shapes only the added stereo-difference contribution (roughly 180 Hz–6.5 kHz), and injects it in opposite polarity on the two channels. The dry summed signal is preserved exactly; linked headroom bounds prevent digital clipping from the added ambience. Mono, hard-panned, and strongly opposite-phase material are protected, with smoothly changing gain and a ~40 ms wet/dry transition. There is no artificial reverb, new codec, additional buffering, or lookahead. Processing is performed once per PCM block on the existing AAudio writer, outside codec and queue locks; seek/flush/reopen reset its state. Only the ALAC path is processed: AAC (including mirroring) remains bit-exact dry.

This is **original stereo matrix-compatible enhancement**, not a licensed Dolby Surround encoder, a discrete four-/five-channel upmixer, stem separation, or Dolby Atmos. Ordinary stereo can already activate Pro Logic; the additional phase-opposed ambience is intended to improve immersion, not guarantee separation. The passive software sum/difference reference tests verify cues and invariants; the Pioneer has active steering that must be validated by listening on real equipment. No automatic receiver calibration, center-width control, or loudness matching is included yet. Prefer lossless PCM, disable downstream stereo widening/virtual surround, and match receiver volume when comparing.

### Audio & performance (0.9.4 beta)

Open **Settings → Audio & performance**. The native audio writer starts on the first audio input and opens hardware only when decoded PCM arrives. A fixed 32,768-frame stereo PCM FIFO (128 KiB, about 743 ms maximum) separates decoding from blocking AAudio writes. It drains immediately and is not an additional prebuffer target. Partial writes retry the unaccepted remainder. Sustained output failure causes bounded retries (250 ms to 4 seconds) and can discard stale or oldest audio to prevent unlimited delay. The receiver remains available; there may be an audible gap while hardware recovers. On sender flush/seek, queued PCM and codec/sink state are reset. After five seconds without PCM, the hardware output closes and reopens automatically on new audio.

| Music buffer profile | Requested starting size |
| --- | --- |
| Balanced (default) | 250 ms |
| Low latency | 125 ms |
| Resilient | 350 ms |

The actual AAudio buffer is device-dependent. For ALAC music, measured platform XRuns grow the buffer conservatively (up to 500 ms within device capacity), then sustained stable output lets it shrink toward its configured target. Changes apply the next time the audio output opens; AAC mirroring keeps the inherited 250 ms target to avoid intentional A/V timing changes. The 0.9.4 buffer update does not alter PCM; the optional 0.9.5 spatial processor above is independent of the buffer profile. There is no new resampler or multichannel codec.

**Visualizer sync:** automatic mode estimates sink presentation delay from AAudio timestamps or consumption counters and delays the visual history accordingly; apply a -200 to +500 ms trim. Manual mode accepts 0 to 500 ms. This compensates the graphics only, not sender audio/mirroring timing. The estimate is not a measurement of TV/HDMI/AVR/Govee or acoustic delay.

**Audio diagnostics:** read output state, sink buffer size, queued PCM, estimated output delay, recoveries, platform XRuns, handled short writes, errors and dropped frames. The snapshot is on demand; XRuns can include intentional pauses. No always-on diagnostic UI polling.

### Display settings

Open **Settings** from the idle screen or Now Playing, or use Menu on your Fire TV remote. When minimal mode is enabled, press Select/OK or Menu to access settings again.

- **Album gradient:** a multi-color background derived from the cover.
- **Soft artwork:** a very small, filtered copy of the art fills the screen; no video or full-screen blur rendering.
- **Solid color:** a single artwork-derived background.
- Choose brightness (25/50/75/100%), saturation (0/70/100/130%), transitions and minimal interface. Preferences persist on each Fire TV.
- Progress/duration appear only when the sender supplies valid RTP progress. The display estimates position from received audio timestamps and does not provide seeking controls. It may freeze pending a fresh sender report after a seek or pause.

<details>
<summary><strong>How the native receiver handles updates</strong></summary>

AirPlay's DMAP metadata and cover-art callbacks are surfaced from the inherited C/C++ receiver into the Kotlin interface. The app parses bounded metadata, decodes cover art on a background worker and computes its dominant color with a quantized histogram. The UI uses automatically contrasting text for dark or light covers.

The receiver doesn't need to re-render a video background or periodically poll the sender. In 0.9.1, it extracts a second distinct artwork color, uses a tiny filtered artwork thumbnail for the soft background option, and animates only short transitions. Identical artwork packets skip decoding. A once-per-second UI update reads the native RTP clock only while valid progress is visible; actual audio/video decoding is unchanged. Real hardware testing is still needed to verify rapid track transitions, artwork arrival order, timeline accuracy and long-running performance.

</details>

<div align="center">

**YOUR IPHONE** → **AIRPLAY OVER YOUR LAN** → **POWERCAST ON YOUR FIRE TV**

</div>

## Multi-room discovery

Install PowerCast independently on each Fire TV. Each installation advertises a receiver name with a unique suffix, such as `PowerCast-XXXX`. Open **Settings → Receiver settings → Receiver name** to choose a unique room name (e.g. PowerCast Living Room, PowerCast Bedroom or PowerCast Game Room). Saving or resetting the name restarts the receiver; the installation ID and pairing key are preserved.

The foreground service monitors Wi-Fi and Ethernet link changes and rebuilds the advertisements and receiver when the LAN address changes. Temporary bind or discovery failures retry at 2, 4, 8, 16, 32 and then 60 second intervals. No constant network polling is needed when callbacks are available and discovery is healthy.

**Start at boot / automatic recovery** controls boot, app-update and periodic WorkManager starts (15-minute best-effort fallback). **Open TV display when casting** controls automatic foreground activity launch without stopping the audio receiver. Both are on by default. Turning off automatic starts does not stop an already-running receiver. Fire OS can restrict background service or activity starts; open the app manually if needed.

### Remote playback controls

During audio playback, use the media buttons on a supported remote or **Settings → Playback controls** for previous track, play/pause and next track. These are best-effort DACP commands, only when the sender supplies credentials and advertises a matching IPv4 DACP service on the LAN. PowerCast validates the source IP and does not persist credentials or follow HTTP redirects. If the sender does not support this feature, continue controlling playback from the iPhone. Fire OS may intercept hardware media keys; the on-screen menu is an alternative. No sender auto-reconnection or multi-room audio sync is guaranteed.

- No shared central receiver server.
- No duplicate default receiver identity across devices.
- No automatic synchronization or room-to-room handoff claim: selecting multiple simultaneous AirPlay destinations depends on sender and protocol compatibility.

PowerCast and FirePlay use the same receiver port (7000). They can have separate app IDs on the same Fire TV, but their receiver services must not run at the same time.

## Compatibility

PowerCast targets **Fire OS 7 and Fire OS 8**, with Android 9 / API 28 as its minimum supported SDK.

| Device | Platform | Native ABI | Validation |
| --- | --- | --- | --- |
| Fire TV Stick Lite (AFTSS) | Fire OS 7 / Android 9 | ARMv7 | Build target; hardware validation pending |
| Fire TV Stick 4K Plus (AFTMA08C15) | Fire OS 8 / Android 11 | ARMv7 | Build target; hardware validation pending |
| Other compatible Android TV devices | Android 9+ | ARMv7 or ARM64 | Build target; hardware validation pending |

FirePlay's existing receiver has been tested upstream on Fire OS 7, but PowerCast requires independent hardware testing. The native libraries, application ID, SDK floor and APK signature are checked by CI. That does not establish that every sender or playback format is supported. FairPlay DRM-protected video is not supported.

## Installation

1. Put your iPhone and Fire TV on the same network, with local multicast/mDNS traffic permitted.
2. Stop FirePlay or another receiver already using port 7000.
3. Enable ADB debugging on the Fire TV, then sideload a compatible PowerCast APK.
4. Open PowerCast once, note its receiver name and select that receiver from the AirPlay picker on the iPhone.

<details>
<summary><strong>ADB installation and app launch</strong></summary>

APK filenames below are examples; use the name of the signed release or development APK you actually downloaded.

~~~bash
adb connect <fire-tv-ip>:5555
adb install -r <powercast-apk>
adb shell am start -n com.power.powercast/org.fireplay.MainActivity
~~~

If Fire OS restricts launching a background activity automatically, open PowerCast manually from your launcher.

</details>

## Home Assistant & automations

PowerCast works with the **existing Android TV ADB integration**. Use a dashboard button or automation to launch it when you want a music display.

~~~yaml
action: androidtv.adb_command
target:
  entity_id: media_player.your_fire_tv
data:
  command: am start -n com.power.powercast/org.fireplay.MainActivity
~~~

| Identifier | Value |
| --- | --- |
| Application package | `com.power.powercast` |
| Launch component | `com.power.powercast/org.fireplay.MainActivity` |
| Receiver | Local AirPlay, port 7000 |

PowerCast receives music independently of Home Assistant. No new custom integration or automatic updater is required.

## Development

The application retains FirePlay's native C/C++ receiver and Kotlin Android architecture.

<details>
<summary><strong>Build from source, tests and signing</strong></summary>

Requirements: JDK 17, Gradle 8.7, Android SDK 34, NDK 27.3.13750724 and CMake 3.22.1.

~~~bash
git clone https://github.com/The-Power-0/PowerCast.git
cd PowerCast
bash scripts/test-metadata.sh
bash scripts/fetch-openssl.sh
gradle :app:assembleDebug --no-daemon
~~~

Debug output: `app/build/outputs/apk/debug/app-debug.apk`.

The [build workflow](https://github.com/The-Power-0/PowerCast/actions/workflows/build.yml) runs JVM metadata, palette, timeline and dynamics tests plus native FFT/concurrency tests, compiles the APK, verifies both ABIs and validates the package, minimum Android SDK and signature. See [TESTING.md](docs/TESTING.md) for the physical-device test checklist.

Official release tags must match the Gradle version. Maintainers can also dispatch the release workflow from `main` with the exact versionName. Releases use the repository's persistent `PC_RELEASE_SIGNING` secret and publish SHA-256 checksums. See [release documentation](docs/releasing.md) for the maintainer procedure. Never commit a signing key or password.

</details>

## The Power ecosystem

PowerCast is the music receiver in the same Fire TV-focused software family.

| Project | Purpose |
| --- | --- |
| [PowerPlay](https://github.com/The-Power-0/PowerPlay) | Plex playback, PowerShuffle and TV audio calibration. |
| [PowerLink](https://github.com/The-Power-0/PowerLink) | Home Assistant companion for PowerPlay and room-to-room playback. |
| [PowerLauncher](https://github.com/The-Power-0/PowerLauncher) | Native customizable Fire TV home screen. |
| [PowerBackdrop](https://github.com/The-Power-0/PowerBackdrop) | Centralized wallpaper management in Home Assistant. |
| **PowerCast** | Native AirPlay music receiver and artwork-driven Now Playing screen. |

See [brand assets](branding/README.md) for the coordinated Vinyl Cast artwork and editable vector masters.

## Credits & license

PowerCast is based on [FirePlay](https://github.com/jimnoneill/FirePlay) by Jamey O'Neill and contributors. The native receiver derives from [UxPlay](https://github.com/FDH2/UxPlay) and also uses Apple's open-source [ALAC decoder](https://github.com/macosforge/alac), [libplist](https://github.com/libimobiledevice/libplist), [KDAB/android_openssl](https://github.com/KDAB/android_openssl) and [JmDNS](https://github.com/jmdns/jmdns).

Original project history and third-party licensing remain in the repository. PowerCast is an independent interoperability project and does not attempt to circumvent DRM.

Licensed under **GPL-3.0**. See [LICENSE](LICENSE).

[Report an issue](https://github.com/The-Power-0/PowerCast/issues) · [View the changelog](CHANGELOG.md) · [View source](https://github.com/The-Power-0/PowerCast)
