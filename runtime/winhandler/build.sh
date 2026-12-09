#!/bin/bash
# Builds winhandler.exe and wfm.exe (aarch64 Windows, native under arm64ec Wine).
# Usage: build.sh <out-dir>    (needs llvm-mingw's aarch64-w64-mingw32-clang in PATH)
set -euo pipefail
here="$(cd "$(dirname "$0")" && pwd)"; out="$(realpath -m "$1")"; mkdir -p "$out"
cc=aarch64-w64-mingw32-clang
$cc -O2 -Wall -mwindows -o "$out/winhandler.exe" "$here/winhandler.c" -lws2_32 -lpsapi -lshell32 -luser32
$cc -O2 -Wall -mwindows -o "$out/wfm.exe" "$here/wfm.c" -lshell32
aarch64-w64-mingw32-strip "$out"/*.exe
ls -l "$out"
