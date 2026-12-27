#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
out="$(mktemp -d)"
trap 'rm -rf "$out"' EXIT
javac -d "$out" app/src/main/java/org/fireplay/{DmapMetadata,ArtworkPalette,VisualTheme,PlaybackProgress,VisualizerDynamics,ReceiverPolicy,VisualizerDelay,VisualizerPacer,PlaybackGuard,VisualizerGeometry,PartyPalette,PartyColorState,PartySignal,PartyBeatTimeline,PartyEngine,PartyLighting,PartyTempoClock,PartyEdgePalette,PartySpectrumTimeline,VinylSpinClock}.java tests/MetadataPaletteTest.java tests/VisualThemeProgressTest.java tests/VisualizerDynamicsTest.java tests/ReceiverPolicyTest.java tests/VisualizerDelayTest.java tests/VisualizerPacerTest.java tests/PartyVinylTest.java tests/PartyMotionTest.java tests/PartyEngineTest.java tests/PartyLightingTest.java tests/PartyEdgeTest.java tests/PartySpectrumTimelineTest.java
java -cp "$out" MetadataPaletteTest
java -cp "$out" VisualThemeProgressTest
java -cp "$out" VisualizerDynamicsTest
java -cp "$out" ReceiverPolicyTest
java -cp "$out" VisualizerDelayTest
java -cp "$out" VisualizerPacerTest
java -cp "$out" PartyVinylTest
java -cp "$out" PartyMotionTest
java -cp "$out" PartyEngineTest
java -cp "$out" PartyLightingTest
java -cp "$out" PartyEdgeTest
java -cp "$out" PartySpectrumTimelineTest
bash scripts/test-visualizer.sh
