#!/usr/bin/env bash
set -euo pipefail

TAG="${1:-}"
if [ -z "$TAG" ]; then
  echo "Usage: $0 <tag>" >&2
  exit 1
fi

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
SRC_DIR="$ROOT_DIR/app/build/outputs/apk/release"
OUT_DIR="$ROOT_DIR/build/release-apks"

mkdir -p "$OUT_DIR"
rm -f "$OUT_DIR"/*.apk

UNIVERSAL_OUT="$OUT_DIR/ZeroInterruptClicker-${TAG}.apk"
ARM64_OUT="$OUT_DIR/ZeroInterruptClicker-${TAG}-arm64-v8a.apk"
X86_64_OUT="$OUT_DIR/ZeroInterruptClicker-${TAG}-x86_64.apk"

cp "$SRC_DIR/app-universal-release.apk" "$UNIVERSAL_OUT"
cp "$SRC_DIR/app-arm64-v8a-release.apk" "$ARM64_OUT"
cp "$SRC_DIR/app-x86_64-release.apk" "$X86_64_OUT"

printf '%s\n' "$UNIVERSAL_OUT" "$ARM64_OUT" "$X86_64_OUT"
