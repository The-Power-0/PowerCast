#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
out="$(mktemp -d)"
trap 'rm -rf "$out"' EXIT
javac -d "$out" app/src/main/java/org/fireplay/{DmapMetadata,ArtworkPalette,VisualTheme,PlaybackProgress}.java tests/MetadataPaletteTest.java tests/VisualThemeProgressTest.java
java -cp "$out" MetadataPaletteTest
java -cp "$out" VisualThemeProgressTest
