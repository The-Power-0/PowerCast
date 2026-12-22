#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
out="$(mktemp -d)"
trap 'rm -rf "$out"' EXIT
"${CXX:-g++}" -std=c++17 -O2 -Wall -Wextra -Werror -pthread -Iapp/src/main/cpp \
    app/src/main/cpp/visualizer.cpp tests/VisualizerTest.cpp -o "$out/visualizer-test"
"$out/visualizer-test"

"${CXX:-g++}" -std=c++17 -O2 -Wall -Wextra -Werror -pthread -Iapp/src/main/cpp \
    tests/AudioBufferTest.cpp -o "$out/audio-buffer-test"
"$out/audio-buffer-test"

# Exercise the real thread/queue/recovery loop with host-only platform stubs.
"${CXX:-g++}" -std=c++17 -O2 -Wall -Wextra -Werror -pthread \
    -Itests/fake_android -Iapp/src/main/cpp app/src/main/cpp/audio_renderer_aaudio.cpp \
    app/src/main/cpp/visualizer.cpp tests/AudioWriterTest.cpp -o "$out/audio-writer-test"
"$out/audio-writer-test"


# Original matrix-compatible DSP and passive decode projection tests.
"${CXX:-g++}" -std=c++17 -O2 -Wall -Wextra -Werror -Iapp/src/main/cpp \
    tests/SpatialAudioTest.cpp -o "$out/spatial-audio-test"
"$out/spatial-audio-test"
