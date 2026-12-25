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

**Current beta:** `0.10.1-beta` (versionCode 1001), featuring Party Intelligence (Hip-Hop Beta) and Hi-Fi Showcase: large album artwork, premium typography, fluid 24-band perimeter contours and artwork-derived colors with synchronized chromatic beat pulses. The compositor-driven Vinyl turntable retains independent display-clock rotation. Spatial audio and the resilient native audio writer remain available. Physical Fire TV validation is pending. A successful [Build and test workflow](https://github.com/The-Power-0/PowerCast/actions/workflows/build.yml) provides a universal ARMv7/ARM64 debug APK for testing; sign in to GitHub and open the **PowerCast-debug** artifact on a successful run.

[![Build and test](https://github.com/The-Power-0/PowerCast/actions/workflows/build.yml/badge.svg)](https://github.com/The-Power-0/PowerCast/actions/workflows/build.yml)

<details>
<summary><strong>APK formats, updates and release details</strong></summary>

| Build | Purpose |
| --- | --- |
| **Official release** | `PowerCast-v0.10.1-beta.apk` from GitHub Releases. A release includes checksum verification and a persistent signing key. |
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
| Party | Hi-Fi Showcase: continuous artwork-color fluid perimeter, mirrored 24-band side contours, synchronized top/bottom chromatic pulses; black center with large album artwork and track details |

Use Menu or Select/OK in Party or minimal mode to reopen settings. **Settings → Visualizer frame rate** offers Auto (up to 60 FPS), 15, 24, 30, 45 and 60 FPS. Auto is the default for new installations/reset; previously saved frame rates are preserved. Existing users can select Auto or 60 FPS manually. Auto lowers the drawing target after sustained missed display callbacks and raises it gradually under stable conditions; the settings show the current target while a reactive mode is active, not a measured panel refresh or actual presentation FPS. A display below 60 Hz caps the target. 24/45 FPS on 60 Hz use fractional vsync cadence. The 25/50/100/150% reactivity controls persist per device. Start with Auto on all sticks and choose 30/24 FPS if needed. Party Intelligence (Hip-Hop Beta) uses actual timestamped kick/snare/hat candidates and a confidence-based tempo estimate; it never manufactures beats. The previous detector is selectable. Audio-output buffering, display timing and HDMI lighting processing affect visual sync.

Party Hi-Fi Showcase uses a continuous fluid perimeter and a black center, with large artwork on the left and adaptive, display-scaled track typography on the right. The entire 24-band spectrum shapes mirrored, smoothly connected side contours, bass at the bottom and treble at the top. Two layered paths stay inside a perimeter approximately 10% of the picture's shorter dimension. A vivid, seamless rotating gradient uses meaningful album-art hue clusters (with a coordinated fallback for neutral or missing art), driven by actual PCM energy and accelerated by real attacks. Strong kick/snare attacks expand both horizontal contours and apply an artwork-derived high-contrast chromatic accent across their outermost pixels. Hi-hat detail ripples through the upper side contours without commanding a room-wide color change. The default color hold is 90 ms, adjustable from 60–180 ms. This is intended to give HDMI light samplers such as Govee a real color change, rather than relying on brightness alone. Silence stops the palette flow and settles the contours. Use Auto or 60 FPS and 100% brightness/saturation for strong color sampling. Menu/Select reopen settings. No external Govee integration is required; actual sampling and external latency require physical verification.

### Party Intelligence (0.10.1 Beta — Playback Stability)

The approved Hi-Fi Showcase and hip-hop tuning are retained. This hotfix replaces the full-rate PFFFT and kick-classifier path with a portable fixed-storage 2048-point stereo-power FFT every 768 input frames (~17.4 ms). The unmodified, pinned [aubio-ledfx](https://github.com/LedFx/aubio-ledfx) GPL drum-onset detector supplies light spectral novelty, combined with the physical energy and relative-rise gates, independent drum cooldowns, adaptive gain and observed tempo confidence. The worker runs at background priority. Exactly one bounded pump per controller tick can analyze at most four hops, with a 3 ms cooperative time budget checked between hops; read calls only retrieve results. If the worker falls behind, old visualizer packets are discarded and analysis resets. Audio PCM is untouched. The FFT avoids PFFFT-specific SIMD alignment requirements; the heavyweight classifier and PFFFT are not called.

Playback protection monitors actual AAudio XRuns, dropped PCM and output errors once per second during Party playback. If problems accumulate, rendering falls to 30/24/15 FPS even if a higher rate is selected, and recovers in steps after 15 healthy seconds per step. The chosen FPS preference is preserved. Beat-color gradient objects are cached and reused. Govee accents remain timestamped, and the legacy engine is still selectable.

**Settings → Audio & performance → Party engine** chooses Intelligence (default for this beta) or Legacy; **Govee color hold** adjusts 60/90/120/150/180 ms independently of the existing visualizer timing trim. Start with Auto synchronization, 0 ms trim, 90 ms hold and Auto/60 FPS. If the Sync Box misses flashes, try 120 ms; if late, advance in 25 ms steps. The diagnostics report approximate BPM/confidence, analysis queue overruns and the playback-protection cap, not measured physical lighting latency. Results are calibrated with isolated and mixed synthetic test signals; actual genre accuracy, Fire TV performance and HDMI response require listening-room testing.

Dependency source, pinned revision, GPL and PFFFT license (the historical FFT source is retained but no longer linked) are retained in `third_party/aubio-ledfx/`.

The visualizer uses a nonblocking bounded native PCM tap after successful output writes. In 0.9.4, one packed 1024-point complex FFT replaces two independent channel FFTs while preserving stereo power, including opposite-phase signals. Atmosphere skips the 24 band conversions; Party and Spectrum use the complete spectrum; Vinyl needs only an activity signal and performs no FFT. Visualizer 2.0 keeps analysis on the bounded background worker (at most 30 Hz, Vinyl at most 20 Hz) and renders independently using Android Choreographer, smoothing between measurements at the target display cadence. Vinyl always targets display refresh up to 60 FPS independently of the saved rate for other modes; its compositor rotates just the cached record image. Spectrum analysis lowers with the renderer target, and only the latest due spectrum measurement is consumed. Legacy Party separately detects 10 ms PCM attacks in the accepted-output stream, queues timestamped events and uses the AAudio presentation estimate instead of Java poll time. The worker releases upcoming events to the display clock independently of FFT polling. Use Settings → Audio & performance → Visualizer delay adjustment to trim in 25 ms steps near zero (negative = earlier, positive = later). External HDMI, display, Govee and receiver latency is not included in the AAudio estimate. Static modes and hidden/video screens disable analysis and frame callbacks; reactive modes settle, stop invalidating the screen, and reduce sampling to 5 Hz when no new audio arrives. Cached gradient shaders and bounded vinyl textures avoid per-frame bitmap allocations. Short output-write gaps no longer repeatedly stop the motor, and pre-write queue overflows no longer invalidate the accepted-output spectrum. Audio diagnostics expose current-session captured/delivered frame counts, recent audio, RMS (zero for activity-only Vinyl), native Party beat count and render target. Actual Fire TV rendering throughput, GPU/thermal load, Govee response and perceived synchronization require physical testing.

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
