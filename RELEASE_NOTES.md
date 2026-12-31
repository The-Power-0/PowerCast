# PowerCast 0.13.3 — Consistent Reactivity

- Adaptive visual headroom: a slow peak envelope and soft-knee meter geometry preserve independent frequency movement on loud masters. Separate HDMI brightness envelopes retain the original lighting strength.
- Hold the last credible, accent-backed tempo for up to eight seconds through temporary detection gaps. Brief PCM scheduling gaps freeze rather than erase the sweep; sustained silence and track changes reset evidence. No synthesized beat events.
- Party Auto reduces perimeter tile count from 32 to 16 per rail before lowering FPS for persistent missed vsyncs. Recover full cadence first, then restore full detail; manual FPS and immediate audio-fault caps remain respected.
- Diagnostics now report pacing policy, detail mode, displayed/held BPM and original clipped-band count alongside PCM capture rate and measured draw cadence.
- The existing layout, palette, native analysis, resilient playback buffers, application ID and signing setup are unchanged. Physical 60 FPS and Govee response still require validation on the target Fire TV.
