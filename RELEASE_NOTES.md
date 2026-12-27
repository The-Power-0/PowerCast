# PowerCast 0.11.0-beta — Party Engine

- Lounge, Social, Hype and Auto atmospheres for year-round hosting.
- Independent Party visual intensity, optional artwork colors, and smooth active-time rotation between Fluid, Spectrum and Halo perimeter looks; no extra lights required.
- Rewritten adaptive PCM analyzer: full-rate packed stereo FFT, maximum-filtered compressed band flux, locally adaptive novelty and physical drum gates, confidence-based tempo, and separate kick/snare/hat animation. No artificial beat clock.
- Fixed storage, reused FFT power, silence bypass, existing bounded worker and legacy detector fallback. Audio output buffering, spatial processing, signing and package identity unchanged.
- Use remote Menu or Select → Party Mode → Start Party Mode. The recommended analysis engine is Adaptive PCM; Legacy remains available under Audio & performance.

Method credits: Böck & Widmer (DAFx-13 SuperFlux), librosa documentation, Essentia onset tutorial; prior aubio-ledfx/PFFFT attribution retained. The compact implementation is original PowerCast code.

Host regression coverage includes synthetic percussion/tempo and vibrato, exact PCM writer, ten simulated minutes of native analysis, and eight simulated hours of hosting policy. Physical Fire TV/Govee timing, performance and long-session playback are not yet verified.
