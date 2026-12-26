# PowerCast 0.10.2-beta — Playback-first stability

Playback now takes priority over low latency and expensive visuals.

- Resilient is automatically selected on upgrade: 500 ms PCM prebuffer, 750 ms AAudio target (device permitting), 2-second bounded reservoir. Short bursts still play after a bounded wait.
- Longer tolerance for temporary sink stalls, adaptive growth without shrinking Resilient, and recovery after prolonged input gaps.
- Double RTP retransmission/reorder capacity and reject malformed packets without process aborts. Harden the native ALAC decoder against invalid partial-frame sizes and input/predictor bounds.
- Party uses the lighter Legacy analysis engine by default. Retains Hi-Fi Showcase, album colors, real PCM-driven lighting, sync trim, and optional Intelligence. All reactive rendering is capped at 30 FPS and reduced to 24/15 FPS under audio pressure.
- Bound pending artwork and reduce bitmap decode size to 640 pixels.
- Retain package identity, signing key, spatial settings and AAC/mirroring buffer policy.

Validation: host native writer, simulated 250 ms producer stall with exact accepted PCM, 10 simulated minutes of Party analysis, decoder bounds tests with the actual vendored ALAC codec, flush and recovery regression coverage. Physical Fire TV validation and crash-log confirmation are still pending.
