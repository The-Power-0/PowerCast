#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
tmp="$(mktemp -d)"
trap 'rm -rf "$tmp"' EXIT
git -C "$tmp" init -q
git -C "$tmp" remote add origin https://github.com/KDAB/android_openssl
git -C "$tmp" fetch --depth 1 origin b71f1470962019bd89534a2919f5925f93bc5779
git -C "$tmp" checkout -q FETCH_HEAD
for abi in armeabi-v7a arm64-v8a; do
  mkdir -p "third_party/android_openssl/ssl_3/$abi"
  cp "$tmp/ssl_3/$abi/"*.a "third_party/android_openssl/ssl_3/$abi/"
done
