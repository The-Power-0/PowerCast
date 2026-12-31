#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
out="$(mktemp -d)"
trap 'rm -rf "$out"' EXIT
aubio=third_party/aubio-ledfx
san=()
if [[ "${PC_SANITIZE:-0}" == 1 ]]; then
    san=(-g -fsanitize=address,undefined -fno-omit-frame-pointer)
    export ASAN_OPTIONS="${ASAN_OPTIONS:-detect_leaks=0}"
fi
for f in fvec.c utils/log.c nn/nn.c onset/drums.c; do
    "${CC:-cc}" -std=gnu11 -O2 "${san[@]}" -DHAVE_CONFIG_H -I"$aubio" -I"$aubio/src" \
        -c "$aubio/src/$f" -o "$out/$(basename "$f" .c).o"
done
ar rcs "$out/libpc_aubio.a" "$out"/*.o
common=(-Iapp/src/main/cpp -I"$aubio/src")
vis=(app/src/main/cpp/visualizer.cpp app/src/main/cpp/party_intelligence.cpp)

"${CXX:-g++}" -std=c++17 -O2 "${san[@]}" -Wall -Wextra -Werror -pthread "${common[@]}" \
    "${vis[@]}" tests/VisualizerTest.cpp "$out/libpc_aubio.a" -lm -o "$out/visualizer-test"
"$out/visualizer-test"

"${CXX:-g++}" -std=c++17 -O2 "${san[@]}" -Wall -Wextra -Werror -pthread "${common[@]}" \
    "${vis[@]}" tests/PartyIntelligenceTest.cpp "$out/libpc_aubio.a" -lm -o "$out/intelligence-test"
"$out/intelligence-test"

"${CXX:-g++}" -std=c++17 -O2 "${san[@]}" -Wall -Wextra -Werror -pthread "${common[@]}" \
    "${vis[@]}" tests/PartySoakTest.cpp "$out/libpc_aubio.a" -lm -o "$out/party-soak-test"
"$out/party-soak-test"

"${CXX:-g++}" -std=c++17 -O2 "${san[@]}" -Wall -Wextra -Werror -pthread -Iapp/src/main/cpp \
    tests/AudioBufferTest.cpp -o "$out/audio-buffer-test"
"$out/audio-buffer-test"

# Exercise the real thread/queue/recovery loop with host-only platform stubs.
"${CXX:-g++}" -std=c++17 -O2 "${san[@]}" -Wall -Wextra -Werror -pthread \
    -Itests/fake_android "${common[@]}" app/src/main/cpp/audio_renderer_aaudio.cpp \
    "${vis[@]}" tests/AudioWriterTest.cpp "$out/libpc_aubio.a" -lm -o "$out/audio-writer-test"
"$out/audio-writer-test"


# Original matrix-compatible DSP and passive decode projection tests.
"${CXX:-g++}" -std=c++17 -O2 "${san[@]}" -Wall -Wextra -Werror -Iapp/src/main/cpp \
    tests/SpatialAudioTest.cpp -o "$out/spatial-audio-test"

"$out/spatial-audio-test"

# Party full-mix quadrature projection and independent bass boost.
"${CXX:-g++}" -std=c++17 -O2 "${san[@]}" -Wall -Wextra -Werror -Iapp/src/main/cpp \
    tests/PartyMatrixTest.cpp -o "$out/party-matrix-test"
"$out/party-matrix-test"


# Exercise the real vendored codec, not just the deterministic Android stub.
alac=third_party/alac/codec
for f in ALACBitUtilities.c EndianPortable.c ag_dec.c dp_dec.c matrix_dec.c; do
    "${CC:-cc}" -std=gnu11 -O2 "${san[@]}" -DTARGET_OS_GENERIC=1 -DTARGET_RT_LITTLE_ENDIAN=1 \
        -I"$alac" -c "$alac/$f" -o "$out/${f%.c}.o"
done
"${CXX:-g++}" -std=c++17 -O2 "${san[@]}" -DTARGET_OS_GENERIC=1 -DTARGET_RT_LITTLE_ENDIAN=1 -I"$alac" \
    "$alac/ALACDecoder.cpp" tests/AlacBoundsTest.cpp \
    "$out/ALACBitUtilities.o" "$out/EndianPortable.o" "$out/ag_dec.o" "$out/dp_dec.o" "$out/matrix_dec.o" -o "$out/alac-bounds-test"
"$out/alac-bounds-test"
