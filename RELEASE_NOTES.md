# PowerCast 0.13.1-beta — Lightshow Performance

- Enlarged physical lighting zones: top/bottom rails span at least 8% and up to 15% of screen height during audible playback, with independently held kick and hi-hat cues; broad vertical side meters preserve gaps and vary in width, height and luminance. Keeps the four artwork colors and clean central layout.
- More visible quiet/high-frequency PCM bands and longer independent hat holds for HDMI sampling, with silence and zero intensity remaining dark.
- Replaced full-screen animated gradient shaders, overlapping translucent rails and rounded line batches with a cached color sweep and opaque pixel-aligned geometry. The parent owns the dark background; a small single-pass cover rim retains its BPM-driven gradient.
- Party now targets up to 60 FPS immediately on supported displays/settings, preserving automatic 30/24/15 FPS audio fault protection. Diagnostics include measured draw cadence, not physical panel FPS. Native playback/PCM buffering unchanged.
- Physical Govee response and sustained Fire TV performance still need on-device confirmation.
