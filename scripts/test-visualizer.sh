#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
out="$(mktemp -d)"
trap 'rm -rf "$out"' EXIT
aubio=third_party/aubio-ledfx
for f in fvec.c utils/log.c nn/nn.c onset/drums.c spectral/pffft/pffft.c spectral/pffft/pffft_common.c; do
    "${CC:-cc}" -std=gnu11 -O3 -DHAVE_CONFIG_H -I"$aubio" -I"$aubio/src" -I"$aubio/src/spectral/pffft" \
        -c "$aubio/src/$f" -o "$out/$(basename "$f" .c).o"
done
ar rcs "$out/libpc_aubio.a" "$out"/*.o
common=(-Iapp/src/main/cpp -I"$aubio/src" -I"$aubio/src/spectral/pffft")
vis=(app/src/main/cpp/visualizer.cpp app/src/main/cpp/party_intelligence.cpp)

"${CXX:-g++}" -std=c++17 -O2 -Wall -Wextra -Werror -pthread "${common[@]}" \
    "${vis[@]}" tests/VisualizerTest.cpp "$out/libpc_aubio.a" -lm -o "$out/visualizer-test"
"$out/visualizer-test"

"${CXX:-g++}" -std=c++17 -O2 -Wall -Wextra -Werror -pthread "${common[@]}" \
    "${vis[@]}" tests/PartyIntelligenceTest.cpp "$out/libpc_aubio.a" -lm -o "$out/intelligence-test"
"$out/intelligence-test"

"${CXX:-g++}" -std=c++17 -O2 -Wall -Wextra -Werror -pthread -Iapp/src/main/cpp \
    tests/AudioBufferTest.cpp -o "$out/audio-buffer-test"
"$out/audio-buffer-test"

# Exercise the real thread/queue/recovery loop with host-only platform stubs.
"${CXX:-g++}" -std=c++17 -O2 -Wall -Wextra -Werror -pthread \
    -Itests/fake_android "${common[@]}" app/src/main/cpp/audio_renderer_aaudio.cpp \
    "${vis[@]}" tests/AudioWriterTest.cpp "$out/libpc_aubio.a" -lm -o "$out/audio-writer-test"
"$out/audio-writer-test"


# Original matrix-compatible DSP and passive decode projection tests.
"${CXX:-g++}" -std=c++17 -O2 -Wall -Wextra -Werror -Iapp/src/main/cpp \
    tests/SpatialAudioTest.cpp -o "$out/spatial-audio-test"
"$out/spatial-audio-test"
