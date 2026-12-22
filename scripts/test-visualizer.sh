#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
out="$(mktemp -d)"
trap 'rm -rf "$out"' EXIT
"${CXX:-g++}" -std=c++17 -O2 -Wall -Wextra -Werror -pthread -Iapp/src/main/cpp \
    app/src/main/cpp/visualizer.cpp tests/VisualizerTest.cpp -o "$out/visualizer-test"
"$out/visualizer-test"
