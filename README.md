<div align="center">

<img src="docs/artwork/powercast-banner.svg" alt="PowerCast red vinyl and wireless signal artwork" width="640" />

# PowerCast

**AirPlay for Fire TV — music, album artwork and a TV-sized now-playing experience.**

[![Build and test](https://github.com/The-Power-0/PowerCast/actions/workflows/build.yml/badge.svg)](https://github.com/The-Power-0/PowerCast/actions/workflows/build.yml)
[![Fire OS](https://img.shields.io/badge/Fire%20OS-7%20%2F%208-30303B?style=for-the-badge)](#compatibility)
[![Architecture](https://img.shields.io/badge/ARM-v7%20%2F%2064-CC1935?style=for-the-badge)](#compatibility)
[![GPLv3](https://img.shields.io/badge/License-GPLv3-CC1935?style=for-the-badge)](LICENSE)

*An independently maintained fork of [FirePlay](https://github.com/jimnoneill/FirePlay), part of the [Power ecosystem](https://github.com/The-Power-0). Not affiliated with Apple or Amazon.*

[Download](#download) · [Features](#features) · [Compatibility](#compatibility) · [Installation](#installation) · [Build](#build) · [Credits](#credits)

</div>

---

## Start here

PowerCast is a standalone AirPlay receiver for Fire TV and compatible Android TV devices. Cast audio from your iPhone, with the title, artist, album and artwork filling the television. The background follows the dominant color of the cover, with automatically contrasting text.

No Apple Music Android APK, account login inside PowerCast, cloud artwork lookup, server, or Home Assistant integration is required to receive audio.

## Features

- **Now Playing:** song title, artist, album and cover art supplied by the AirPlay sender.
- **Adaptive artwork color:** cover-art histogram sets the full-screen background; text adapts to light or dark covers.
- **Native playback:** inherits FirePlay's UxPlay receiver, ALAC and AAudio path, and MediaCodec video path. No Flutter, web view, or metadata polling.
- **Multi-room discovery:** a stable per-install receiver identity and a unique PowerCast name are advertised over mDNS.
- **TV-first:** responsive landscape layout, large text, fallback mark for missing artwork, and Fire TV launcher icon and tile.
- **Resource-conscious:** bounded image payloads, downsampled decoding on one background worker, stale artwork result rejection, and a lightweight UI.

Metadata and artwork availability depends on the source app and AirPlay session; PowerCast does not invent missing song information or bypass protected content.

## Download

See [GitHub Releases](https://github.com/The-Power-0/PowerCast/releases) for official signed APKs when published. The initial development version is **0.1.0-beta.1**. No official release is assumed to exist until a tested APK is published.

Development builds, when available, are attached to successful [Build and test workflow runs](https://github.com/The-Power-0/PowerCast/actions/workflows/build.yml). Debug signatures are not guaranteed to match signed releases.

## Compatibility

| Device | OS/API | ABI | Status |
| --- | --- | --- | --- |
| Fire TV Stick Lite (AFTSS) | Fire OS 7 / Android 9 (API 28) | armeabi-v7a | Targeted, hardware testing pending |
| Fire TV Stick 4K Plus (AFTMA08C15) | Fire OS 8 / Android 11 (API 30) | armeabi-v7a | Targeted, hardware testing pending |
| Compatible Android TV | API 28+ | arm64-v8a or armeabi-v7a | Build target, hardware testing pending |

FirePlay's upstream receiver has been tested on Fire OS 7. PowerCast's new UI and full receiver behavior on these exact devices must be verified separately. Upstream video/mirroring is retained, but it is not a promise of support for every AirPlay sender or format. FairPlay DRM-protected video is not supported.

## Installation

1. Ensure your Fire TV and iPhone are on the same network, with local multicast/mDNS traffic permitted.
2. Stop or uninstall FirePlay or another receiver using port 7000 on the same device. PowerCast has a different app ID, but cannot share its receiver port.
3. Enable ADB debugging and sideload the official APK.

```bash
adb connect <fire-tv-ip>:5555
adb install -r PowerCast-v0.1.0-beta.1.apk
adb shell am start -n com.power.powercast/org.fireplay.MainActivity
```

Open PowerCast once and note the receiver name shown on the TV. Open Music on the iPhone, tap AirPlay, and select the matching `PowerCast-XXXX` receiver. The suffix is generated per installation. Use the same steps for each Fire Stick.

### Home Assistant

PowerCast uses the application package `com.power.powercast` and its inherited Android activity namespace `org.fireplay`. Existing Android TV ADB integrations can launch the app:

```yaml
action: androidtv.adb_command
target:
  entity_id: media_player.living_room_fire_tv_stick_4k_plus
data:
  command: am start -n com.power.powercast/org.fireplay.MainActivity
```

No automatic updater or Home Assistant custom component is required. Only add one if useful in your installation.

## Build

The project retains the upstream native C/C++ receiver and Kotlin Android app. Build with JDK 17, Gradle 8.7, Android SDK 34, NDK 27.3.13750724, and CMake 3.22.1.

```bash
bash scripts/test-metadata.sh
bash scripts/fetch-openssl.sh
gradle :app:assembleDebug --no-daemon
```

The debug APK is at `app/build/outputs/apk/debug/app-debug.apk`. GitHub Actions checks the application ID, minimum SDK, both native ABIs and APK signature.

Official tags matching `vX.Y.Z` (including prerelease suffixes) use the persistent `PC_RELEASE_SIGNING` GitHub Actions secret, a JSON object with Base64 `keystore`, `password`, optional `key_password` and optional `alias` (defaults to `powercast`). Keep that key private and backed up. The release workflow refuses to overwrite a release and publishes verified checksums. It must be configured before publishing a signed release.

### Validation

See [device test checklist](docs/TESTING.md). The JVM metadata and palette tests exercise valid/invalid DMAP payloads, Unicode, incomplete updates, nesting bounds and dominant-color selection.

## Power ecosystem

| Project | Purpose |
| --- | --- |
| [PowerPlay](https://github.com/The-Power-0/PowerPlay) | Native-TV-focused Plex playback |
| [PowerLink](https://github.com/The-Power-0/PowerLink) | Home Assistant playback handoffs |
| [PowerLauncher](https://github.com/The-Power-0/PowerLauncher) | Fire TV home screen |
| [PowerCast](https://github.com/The-Power-0/PowerCast) | AirPlay audio and now-playing display |

The editable, approved red Vinyl Cast logo is in [branding/powercast.svg](branding/powercast.svg). Raster launcher resources are derived from that vector.

## Credits

PowerCast is based on [FirePlay](https://github.com/jimnoneill/FirePlay) by Jamey O'Neill. The native protocol is derived from [UxPlay](https://github.com/FDH2/UxPlay) under GPL-3.0. It also uses Apple's open-source [ALAC decoder](https://github.com/macosforge/alac), [libplist](https://github.com/libimobiledevice/libplist), [KDAB/android_openssl](https://github.com/KDAB/android_openssl), and [JmDNS](https://github.com/jmdns/jmdns). Their corresponding licensing and attribution remain intact in the source tree. Original FirePlay history remains available through Git.

PowerCast is an interoperability project, not an Apple or Amazon product. It is not intended to circumvent DRM.

## License

GPL-3.0. See [LICENSE](LICENSE).
