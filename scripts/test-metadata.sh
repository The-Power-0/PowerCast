#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
out="$(mktemp -d)"
trap 'rm -rf "$out"' EXIT
javac -d "$out" app/src/main/java/org/fireplay/{DmapMetadata,ArtworkPalette,VisualTheme,PlaybackProgress,VisualizerDynamics,ReceiverPolicy,VisualizerDelay}.java tests/MetadataPaletteTest.java tests/VisualThemeProgressTest.java tests/VisualizerDynamicsTest.java tests/ReceiverPolicyTest.java tests/VisualizerDelayTest.java
java -cp "$out" MetadataPaletteTest
java -cp "$out" VisualThemeProgressTest
java -cp "$out" VisualizerDynamicsTest
java -cp "$out" ReceiverPolicyTest
java -cp "$out" VisualizerDelayTest
bash scripts/test-visualizer.sh
