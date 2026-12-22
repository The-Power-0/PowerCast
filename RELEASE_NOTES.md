## PowerCast 0.9.4 Beta — Audio & Performance Update

### Native audio engine
- **Decoupled output:** a dedicated lazy AAudio writer drains a fixed 128 KiB stereo PCM queue (about 743 ms maximum backlog; no intentional additional prebuffer). RTP/ALAC decode and the AAC decoder drain no longer perform blocking hardware writes.
- **Recovery:** handle short writes without discarding the unaccepted remainder. Reopen a failed or disconnected AAudio stream with a 250 ms to 4 second retry backoff, without restarting the AirPlay receiver. Drop stale/overflow audio during sustained failures rather than accumulating unbounded delay. Close the sink after five seconds without PCM and reopen on demand.
- **Seek/flush:** discard queued RTP and PCM, reset the AAC decoder and output generation, and invalidate the visualizer history. Lazy decoder setup reduces idle work.
- **Adaptive music buffering:** Balanced (250 ms target, default), Low latency (125 ms), and Resilient (350 ms). Grow on active-stream XRuns within device capacity up to 500 ms; gradually return toward the target after stable playback. Profile changes apply when the output next opens. The AAC/mirroring path retains its inherited 250 ms target.
- **Diagnostics:** output state, current buffer/backlog, estimated output delay, output recoveries, platform XRuns, dropped PCM, short writes, errors and decoder/input errors. On-demand snapshots, not a continuous UI poll.

### Visualizer performance and timing
- One packed stereo FFT replaces two separate transforms without cancelling opposite-phase material. Party and Atmosphere avoid 24-band conversions; Vinyl uses activity only, with no FFT.
- Automatic visual timing uses the estimated sink delay (AAudio timestamp or read counter). Configure an additional -200 to +500 ms trim, or manual 0 to 500 ms delay, in **Settings → Audio & performance**. These settings change visual timing only, never the audio.
- Existing six modes, artwork profiles, receiver names, background operation and optional DACP controls remain intact.

### Installation and beta status
Download the universal signed `PowerCast-v0.9.4-beta.apk` when the release is published and verify `SHA256SUMS`. VersionCode 904; package `com.power.powercast`, Android API 28 minimum, ARMv7/ARM64 and signing identity unchanged.

Host tests exercise buffer ordering/overflow, partial writes, retry and adaptation policy, latency bounds, packed stereo analysis, delayed history and the real writer loop with a simulated failed audio device. Android CI validates the real NDK build. Physical Fire TV audio, HDMI route recovery, thermal/CPU performance, mirroring A/V sync and Govee timing require separate testing. A hardware failure can interrupt sound; automatic recovery does not guarantee gapless playback or sender reconnection. AAudio timing estimates exclude downstream HDMI/AVR/display and acoustic latency. No new multichannel decoding or Pro Logic encoding is included because the inherited receive pipeline is stereo PCM.

Based on [FirePlay](https://github.com/jimnoneill/FirePlay) and upstream components; GPL-3.0.
