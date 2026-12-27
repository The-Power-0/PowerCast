# PowerCast 0.13.2 — High-Frequency Party Engine

- Adaptive PCM FFT hop shortened from 768 to 512 samples (11.6 ms at 44.1 kHz, ~86 measured spectra/sec when continuously receiving audio). Normal-priority analysis worker polls every 10 ms while active; bounded four-hop/3 ms processing remains off the audio and UI threads.
- Preallocated native batch queue keeps every analyzed spectrum. Timestamped presentation history interpolates real neighboring measurements on display vsync, with no added audio delay, no fabricated beat triggers, and no interpolation across silence or underruns. Future AAudio prefill bursts are retained instead of being mistaken for stale backlog.
- Fast attack/release for the spectrum and edge geometry; independent longer brightness cues retain Govee visibility. Existing four-color artwork palette and layout preserved.
- Every available full-refresh vsync can draw (up to supported 60 FPS). Sustained missed callbacks use even half-refresh rather than uneven 45 on 60 Hz TVs; audio fault fallback remains immediate with quicker recovery after clean samples. Diagnostics show PCM update Hz, queued presentation frames, reported display Hz, render target and measured draws.
- Existing resilient audio buffering, spatial processing, package and signing identity preserved. Real sustained frame rate and external HDMI/Govee timing require device validation.
