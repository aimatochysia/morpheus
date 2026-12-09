#!/bin/bash
# Builds the native libraries that are not part of CMakeLists.txt into src/main/jniLibs/arm64-v8a:
#   libgndownload.so (Rust: Steam/GOG/Epic/Amazon downloads), lib7zx.so (7z extractor),
#   libgnoverlay.so (in-game overlay hooks).
# Needs ANDROID_NDK_HOME (NDK 27.3) and rustup. CI runs it before Gradle.
set -euo pipefail
HERE="$(cd "$(dirname "$0")" && pwd)"
APP="$(cd "$HERE/../../.." && pwd)"
NDK="${ANDROID_NDK_HOME:?set ANDROID_NDK_HOME}"
HOST="$(ls "$NDK/toolchains/llvm/prebuilt" | head -n 1)"
BIN="$NDK/toolchains/llvm/prebuilt/$HOST/bin"
API=26
OUT="$APP/src/main/jniLibs/arm64-v8a"
mkdir -p "$OUT"

# lib7zx.so (an executable named .so so Android extracts it with the app)
(cd "$HERE/sevenzx"
 SRC="sevenzx.c lzma/7zAlloc.c lzma/7zArcIn.c lzma/7zBuf.c lzma/7zBuf2.c lzma/7zCrc.c lzma/7zCrcOpt.c lzma/7zDec.c lzma/7zStream.c lzma/Bcj2.c lzma/Bra.c lzma/Bra86.c lzma/BraIA64.c lzma/CpuArch.c lzma/Delta.c lzma/Lzma2Dec.c lzma/LzmaDec.c lzma/Ppmd7.c lzma/Ppmd7Dec.c"
 "$BIN/aarch64-linux-android$API-clang" -O2 -D_7ZIP_PPMD_SUPPPORT -Wl,-z,max-page-size=16384 -o "$OUT/lib7zx.so" $SRC
 "$BIN/llvm-strip" "$OUT/lib7zx.so")

# libgnoverlay.so
"$BIN/clang" --target=aarch64-linux-android29 -std=gnu11 -O2 -fPIC -shared -fvisibility=hidden \
  -U_FORTIFY_SOURCE -D_FORTIFY_SOURCE=0 -o "$OUT/libgnoverlay.so" \
  "$HERE/gnoverlay/gnoverlay_core.c" "$HERE/gnoverlay/gnoverlay_hooks.c" -ldl -llog \
  -Wl,-z,max-page-size=16384 -Wl,-z,common-page-size=16384 -Wl,--no-undefined
"$BIN/llvm-strip" --strip-unneeded "$OUT/libgnoverlay.so"

# libgndownload.so
rustup target add aarch64-linux-android >/dev/null
export CC_aarch64_linux_android="$BIN/aarch64-linux-android$API-clang"
export AR_aarch64_linux_android="$BIN/llvm-ar"
export CARGO_TARGET_AARCH64_LINUX_ANDROID_LINKER="$BIN/aarch64-linux-android$API-clang"
export CARGO_TARGET_AARCH64_LINUX_ANDROID_RUSTFLAGS="-C link-arg=-Wl,-z,max-page-size=16384"
(cd "$HERE/gn-download/rust" && cargo build --release --locked --target aarch64-linux-android --lib)
cp "$HERE/gn-download/rust/target/aarch64-linux-android/release/libgndownload.so" "$OUT/"
ls -l "$OUT"
