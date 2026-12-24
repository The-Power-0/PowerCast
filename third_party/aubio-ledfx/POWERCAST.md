# PowerCast native analysis dependency

Unmodified source subset from LedFx/aubio-ledfx, pinned to commit
cf8c68cb98f5d37dc3dbf0b398b48d823f49d7a6.
https://github.com/LedFx/aubio-ledfx/tree/cf8c68cb98f5d37dc3dbf0b398b48d823f49d7a6

The GPL-3.0-or-later drum-onset detector and its dependencies are compiled
with the bundled PFFFT (separate BSD-style license in src/spectral/pffft).
PowerCast supplies its own PCM ingestion, stereo spectrum, event selection,
clock mapping, adaptive normalization and visualization. No Python runtime
or audio I/O components are used. Copyright notices and licenses retained.
The drum classifier model header is part of the upstream GPL source subset.
