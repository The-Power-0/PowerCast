# PowerCast 0.14.1 — Bass Reduction

- Replace Bass Boost on/off with a persistent Bass mode selector: Flat, Bass Boost (+4 dB), and Bass Reduction (-6 dB low shelf, ~175 Hz). Available independently in Stereo, Pro Logic Surround and Pro Logic Party.
- Reduction cuts bass before the Party matrix and linked peak limiter, reducing low-frequency amplifier demand and leaving mids/highs largely intact. Boost and Reduction cannot be enabled at the same time. Live flat/boost/reduction transitions ramp through zero without restarting the receiver; prior Boost preference migrates automatically.
- Added frequency-response, loud-bass, live switching, chunk invariance, dry/mirror bypass and real writer partial-write/flush regression coverage. The existing sample-peak limiter, buffer, visualizer, package and signing identity are preserved.
- This is preventive EQ, not a measurement of receiver output or a guarantee against amplifier or speaker clipping at high volume. Physical listening/calibration is pending; turn down the receiver if audible distortion persists.
