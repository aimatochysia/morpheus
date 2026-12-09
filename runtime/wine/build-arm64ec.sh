#!/bin/bash
# Builds Wine (arm64ec + aarch64 + i386 PE, aarch64 bionic Unix side) for Morpheus.
# Based on the Android build script of the Wine 11.3 bionic port (android/, build-scripts/
# in this folder, copied once from GameNative/wine f3761dbd, LGPL-2.1), changed to:
#   - build from an upstream Wine source tree
#   - link against the Morpheus userland at /data/data/app.morpheus/files/imagefs/usr
#   - install to /data/data/app.morpheus/files/imagefs/opt/wine
#   - leave out GStreamer and ALSA (PulseAudio is used for sound)
#
# Usage: build-arm64ec.sh <wine-source-dir> <userland-root> <out-dir>
#   <userland-root> holds data/data/app.morpheus/files/imagefs/usr from the imagefs workflow.
# Needs ANDROID_NDK and LLVM_MINGW (bylaws/llvm-mingw with arm64ec) in the environment.
set -euo pipefail
here="$(cd "$(dirname "$0")" && pwd)"
src="$(realpath "$1")"; root="$(realpath "$2")"; out="$(realpath -m "$3")"; mkdir -p "$out"

RUNTIME_PATH=/data/data/app.morpheus/files/imagefs/usr
deps="$root$RUNTIME_PATH"
install_dir="$root/data/data/app.morpheus/files/imagefs/opt/wine"
TOOLCHAIN="$ANDROID_NDK/toolchains/llvm/prebuilt/linux-x86_64/bin"
TARGET=aarch64-linux-android28
export PATH="$LLVM_MINGW/bin:$PATH"

cd "$src"
# Android support files and patches (the pinned tree ships the same android/ folder)
mkdir -p "$src/android" && cp -r "$here/android/." "$src/android/"   # our copy wins (Morpheus paths)
"$here/android/android_sysvshm/build-aarch64.sh" >/dev/null 2>&1 || true
"$TOOLCHAIN/$TARGET-clang" -Wall -std=gnu99 -shared -fPIC -I"$here/android/android_sysvshm" \
  -Wl,-z,max-page-size=16384 \
  -o "$deps/lib/libandroid-sysvshm.so" "$here/android/android_sysvshm/android_sysvshm.c"

patches=$(sed -n '/PATCHES=(/,/^    )/p' "$here/build-scripts/build-step-arm64ec.sh" | grep -oE '^\s+"[^"]+\.patch"' | tr -d ' "')
skipped=()
for p in $patches; do
  if git apply --check "android/patches/$p" 2>/dev/null; then
    git apply "android/patches/$p"; echo "patch applied: $p"
  elif git apply --3way "android/patches/$p" 2>/dev/null; then
    echo "patch applied (3-way): $p"
  else
    echo "::warning::patch does not apply to this Wine, skipped: $p"; skipped+=("$p")
  fi
done
printf '%s\n' "${skipped[@]}" > "$out/skipped-patches.txt" || true

# Bionic has no robust mutexes; winepulse only uses them as a hint.
sed -i 's|^\(\s*\)pthread_mutexattr_setrobust(&attr, PTHREAD_MUTEX_ROBUST);|#ifdef PTHREAD_MUTEX_ROBUST\n\1pthread_mutexattr_setrobust(\&attr, PTHREAD_MUTEX_ROBUST);\n#endif|' dlls/winepulse.drv/pulse.c

# Host tools
./autogen.sh >/dev/null 2>&1 || autoreconf -if
mkdir -p wine-tools && (cd wine-tools && ../configure -q --enable-win64 --without-x --without-gstreamer --without-vulkan --without-wayland && make -s -j"$(nproc)" __tooldeps__ nls/all)

export CC="$TOOLCHAIN/$TARGET-clang" AS="$TOOLCHAIN/$TARGET-clang" CXX="$TOOLCHAIN/$TARGET-clang++"
export AR="$TOOLCHAIN/llvm-ar" RANLIB="$TOOLCHAIN/llvm-ranlib" STRIP="$TOOLCHAIN/llvm-strip"
export DLLTOOL="$LLVM_MINGW/bin/llvm-dlltool"
export PKG_CONFIG=/usr/bin/pkg-config
export PKG_CONFIG_LIBDIR="$deps/lib/pkgconfig:$deps/share/pkgconfig"
export PKG_CONFIG_SYSROOT_DIR="$root"
export CPPFLAGS="-I$deps/include --sysroot=$TOOLCHAIN/../sysroot"
export CFLAGS="-O2 -Wno-declaration-after-statement -Wno-implicit-function-declaration -Wno-int-conversion"
export CXXFLAGS="$CFLAGS"
export CROSSCFLAGS="-O2"   # PE side: no debug info (the default -g makes the package ~3x bigger)
export LDFLAGS="-L$deps/lib -Wl,-rpath=$RUNTIME_PATH/lib -Wl,-z,max-page-size=16384"
export FREETYPE_CFLAGS="-I$deps/include/freetype2"
export PULSE_CFLAGS="-I$deps/include/pulse" PULSE_LIBS="-L$deps/lib/pulseaudio -L$deps/lib -lpulse"
export SDL2_CFLAGS="-I$deps/include/SDL2" SDL2_LIBS="-L$deps/lib -lSDL2"
export X_CFLAGS="-I$deps/include" X_LIBS="-landroid-sysvshm"

mkdir -p build && cd build
../configure \
  --enable-archs=arm64ec,aarch64,i386 --host=$TARGET \
  --prefix "$install_dir" --with-mingw=clang --with-wine-tools=../wine-tools \
  --enable-win64 --disable-win16 --enable-nls --enable-wineandroid_drv=no --disable-tests \
  --without-alsa --without-capi --without-coreaudio --without-cups --without-dbus --without-ffmpeg \
  --with-fontconfig --with-freetype --without-gettext --with-gettextpo=no --without-gphoto \
  --with-gnutls --without-gssapi --without-gstreamer --without-inotify --without-krb5 \
  --without-netapi --without-opencl --with-opengl --without-oss --without-pcap --without-pcsclite \
  --with-pthread --with-pulse --without-sane --with-sdl --without-udev --without-unwind \
  --without-usb --without-v4l2 --with-vulkan --without-wayland --without-xcomposite \
  --without-xcursor --without-xfixes --without-xinerama --without-xinput --without-xinput2 \
  --without-xrandr --without-xrender --without-xshape --with-xshm --without-xxf86vm
make -j"$(nproc)"
make install -j"$(nproc)"
# Strip what is left (unix .so files and loaders); keeps the download small.
find "$install_dir" -type f \( -name '*.so' -o -path '*/bin/*' -o -path '*-unix/*' \) -print0 \
  | xargs -0 -r "$TOOLCHAIN/llvm-strip" --strip-unneeded 2>/dev/null || true

mkdir -p "$out"
tar -C "$root/data/data/app.morpheus/files/imagefs" -cf - opt/wine usr/lib/libandroid-sysvshm.so \
  | zstd -19 -T0 -o "$out/wine-11.3-arm64ec.tzst"
du -sh "$install_dir" "$out"/*
