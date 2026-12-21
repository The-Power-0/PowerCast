## PowerCast 0.9.0 Beta

The first public prerelease of PowerCast, an independently maintained FirePlay fork in The Power ecosystem.

### What's included

- Native AirPlay receiver for compatible iPhone audio sources, including Apple Music.
- Now Playing display with sender-provided artwork, title, artist and album.
- Dominant album-art color backgrounds with automatic text contrast and a branded fallback.
- Stable, distinct receiver names for multiple Fire TVs on one network.
- Native ARMv7 and ARM64 support in one standalone APK.
- Coordinated red Vinyl Cast branding and Home Assistant ADB launch support.

### Installation

Download `PowerCast-v0.9.0-beta.apk` and verify it against `SHA256SUMS`. Sideload it on Fire OS 7 or newer (Android 9 / API 28+), stop FirePlay or another receiver on port 7000, and open PowerCast. Select the unique receiver name in the iPhone's AirPlay picker.

This release uses a dedicated persistent signing key. Debug builds may need to be uninstalled before installing the official APK.

### Beta status

CI validates the build, metadata tests, APK signature, supported ABIs and minimum SDK. Real-world Fire TV playback, artwork transitions and long-running stability still require testing. Sender-provided metadata and artwork availability vary. FairPlay DRM-protected video is not supported.

Based on [FirePlay](https://github.com/jimnoneill/FirePlay) and its upstream components; GPL-3.0.
