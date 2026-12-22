## PowerCast 0.9.3 Beta — The Receiver Update

### What's new
- **Room-specific receiver names:** Settings → Receiver settings → Receiver name. Choose a unique name for each TV or reset to the original PowerCast-XXXX name. The persistent receiver identity and pairing key are retained. Renaming restarts the receiver and may interrupt playback.
- **Automatic LAN recovery:** monitors Wi-Fi and Ethernet link/address changes, waits for a usable IPv4 LAN, recreates advertisements, and retries temporary port binding or mDNS failures with a capped 2–60 second backoff. Native receiver and discovery work are serialized off the UI thread.
- **Foreground service preferences:** start at boot/app update and periodic automatic recovery (on by default); independently choose whether a connection opens the TV display (on by default). The existing foreground service stays available when the screen is hidden; turning off automatic starts does not stop an active service.
- **Receiver status:** waiting, starting, ready and retrying states are visible on the idle screen and ongoing notification.
- **Sender playback controls:** Settings → Playback controls, or remote media play/pause, previous and next keys during audio playback. Compatible DACP senders only; no fake playback-state updates. Commands use the exact AirPlay peer IP, verified service advertisement, a bounded queue and short network timeouts.

### Performance and compatibility
All six visualizer modes, settings and native audio playback remain intact. Healthy discovery is event-driven rather than polled. Existing 0.9.2 configurations are retained. Receiver policy tests cover naming limits, retry intervals, peer validation and command/token input validation alongside the existing metadata, progress and native visualizer tests.

### Installation and beta status
Download `PowerCast-v0.9.3-beta.apk` and verify the checksum in `SHA256SUMS`. Install over official 0.9.2 beta; package ID, minimum SDK (28), dedicated release signing identity, ARMv7 and ARM64 support are unchanged.

Physical Fire TV validation remains pending, including boot/startup behavior, DHCP/link loss recovery, renaming and iPhone DACP support. Recovery makes the receiver discoverable again; it cannot force the sending device to resume a disconnected stream. Some senders do not advertise a compatible IPv4 DACP service, and Fire OS can intercept media keys or prevent background starts; use the phone and manually open PowerCast if necessary. This is a prerelease, not a hardware-certified stable build.

Based on [FirePlay](https://github.com/jimnoneill/FirePlay) and its upstream components; GPL-3.0.
