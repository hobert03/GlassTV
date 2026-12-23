#!/usr/bin/env bash
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
cd "$ROOT"

GO="${GO:-/opt/homebrew/bin/go}"
ANDROID_NDK_HOME="${ANDROID_NDK_HOME:-/opt/homebrew/share/android-ndk}"
API="${ANDROID_API:-24}"
TC="$ANDROID_NDK_HOME/toolchains/llvm/prebuilt/darwin-x86_64/bin"
READELF="$TC/llvm-readelf"

[[ -x "$GO" ]] || { echo "go not found at $GO" >&2; exit 1; }

build_abi() {
  local abi="$1"
  local goarch="$2"
  local goarm="${3:-}"
  local cc="$4"
  local out="$ROOT/build/$abi"
  local so="$out/libmydouyin_core.so"

  [[ -x "$cc" ]] || { echo "clang not found at $cc" >&2; exit 1; }
  mkdir -p "$out"

  echo "==> Building trimmed 3-platform Go core (YouTube, Douyin, Hongguo) for $abi (API $API)"
  if [[ -n "$goarm" ]]; then
    CGO_ENABLED=1 GOOS=android GOARCH="$goarch" GOARM="$goarm" CC="$cc" \
      "$GO" build -trimpath -buildmode=c-shared \
      -ldflags "-s -w -extldflags=-Wl,-z,max-page-size=16384,--pack-dyn-relocs=android" \
      -o "$so" ./cmd/tvcore
  else
    CGO_ENABLED=1 GOOS=android GOARCH="$goarch" CC="$cc" \
      "$GO" build -trimpath -buildmode=c-shared \
      -ldflags "-s -w -extldflags=-Wl,-z,max-page-size=16384,--pack-dyn-relocs=android" \
      -o "$so" ./cmd/tvcore
  fi
  rm -f "$out/libmydouyin_core.h"

  "$READELF" --dyn-syms -W "$so" | awk '$5=="GLOBAL" && $7!="UND" {print $8}' | grep '^Java_' | sort
  echo "==> Built $(du -h "$so" | cut -f1) -> $so"
}

build_abi "armeabi-v7a" "arm" "7" "$TC/armv7a-linux-androideabi${API}-clang"
build_abi "arm64-v8a" "arm64" "" "$TC/aarch64-linux-android${API}-clang"
