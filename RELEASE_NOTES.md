## PowerCast 0.9.1 Beta — Now Playing

A new artwork-driven TV listening experience, retaining the native AirPlay receiver and original audio/video playback pipeline.

### What's new

- Artwork-derived two-color gradients, a soft artwork background and solid color mode.
- A larger, TV-safe album cover, adaptive title sizing and short artwork/background transitions.
- Persistent display settings: four brightness levels, four saturation levels, minimal interface, and optional transitions.
- Playback position and duration when valid AirPlay progress is reported. The position follows the received RTP audio clock, not a free-running timer.
- Identical artwork packets skip redundant decoding; explicitly matching album metadata can retain its artwork during track changes.
- No continuous animated backgrounds or spectrum analysis in this beta; progress checks run only while the foreground player is visible.

### Controls

Open **Display settings** from the waiting screen or Now Playing. Press Menu on the Fire TV remote to reopen the settings; in minimal mode, Select/OK works too.

### Installation and beta status

Download `PowerCast-v0.9.1-beta.apk`, verify it against `SHA256SUMS`, then install it as an in-place update over the official 0.9.0 beta. Package ID, SDK floor and existing release signing key are unchanged. Stop other AirPlay receivers using port 7000.

Progress availability and accuracy depend on sender behavior; it is a read-only estimate based on sender metadata and incoming packets. Fire TV visual layout, rapid skips, pause/seek behavior, audio/video compatibility and performance still require physical-device validation; this is a prerelease, not a verified stable build. Android build and ABI verification passed.

Based on [FirePlay](https://github.com/jimnoneill/FirePlay) and its upstream components; GPL-3.0.
