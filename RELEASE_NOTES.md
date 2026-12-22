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

Use the signed universal update APK when published. Package ID, SDK floor and existing release signing key are unchanged. Stop other AirPlay receivers using port 7000.

Progress availability and accuracy depend on sender behavior; it is a read-only estimate based on sender metadata and incoming packets. Fire TV visual layout, rapid skips, pause/seek behavior, audio/video compatibility and performance require physical-device validation before a public release.

Based on [FirePlay](https://github.com/jimnoneill/FirePlay) and its upstream components; GPL-3.0.
