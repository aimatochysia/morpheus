#!/bin/bash
# Builds the bionic Vulkan wrapper ICD (leegao/bionic-vulkan-wrapper, a Mesa fork, MIT) for
# Morpheus: libvulkan_wrapper.so plus its ICD json, against the Morpheus userland for X11 WSI.
# The wrapper runs on the device's own Vulkan driver (Mali on the target tablets) and decodes
# BC textures that Mali can't sample.
#
# Usage: build.sh <userland-root> <out-dir>    (needs ANDROID_NDK)
set -euo pipefail
root="$(realpath "$1")"; out="$(realpath -m "$2")"
prefix=/data/data/app.morpheus/files/imagefs/usr
deps="$root$prefix"
TC="$ANDROID_NDK/toolchains/llvm/prebuilt/linux-x86_64"
API=28
repo="$(realpath "$(dirname "$0")/../..")"
work="$PWD/wrapper-work"; mkdir -p "$work"; cd "$work"

WRAPPER_COMMIT=3abf48704a4d9303967a0811c0dc8ff8567d613b   # branch "wrapper", pinned 2026-12-08
git init -q mesa && git -C mesa remote add origin https://github.com/leegao/bionic-vulkan-wrapper.git
git -C mesa fetch -q --depth 1 origin "$WRAPPER_COMMIT" && git -C mesa checkout -q FETCH_HEAD
git -C mesa rev-parse HEAD | tee "$out-commit.txt" || true

# SPIRV-Tools built from source instead of the static libraries checked into the fork. The
# wrapper needs leegao's SPIRV-Tools fork (Apache-2.0), which adds Mali passes such as
# CreateMaliOptimizationBarrierPass; headers at the revision its DEPS names.
fetch_at() { git init -q "$3" && git -C "$3" remote add origin "$1" && git -C "$3" fetch -q --depth 1 origin "$2" && git -C "$3" checkout -q FETCH_HEAD; }
fetch_at https://github.com/leegao/SPIRV-Tools.git 20a5b4305f22d94f78281d7fd9a185ae89590d4f SPIRV-Tools
fetch_at https://github.com/KhronosGroup/SPIRV-Headers.git 97e96f9e9defeb4bba3cfbd034dec516671dd7a3 SPIRV-Tools/external/spirv-headers
cmake -S SPIRV-Tools -B spirv-build -G Ninja -DCMAKE_BUILD_TYPE=Release \
  -DCMAKE_TOOLCHAIN_FILE="$ANDROID_NDK/build/cmake/android.toolchain.cmake" \
  -DANDROID_ABI=arm64-v8a -DANDROID_PLATFORM=android-$API -DANDROID_STL=c++_static \
  -DSPIRV_SKIP_TESTS=ON -DSPIRV_SKIP_EXECUTABLES=ON -DSPIRV_WERROR=OFF
cmake --build spirv-build --target SPIRV-Tools-static SPIRV-Tools-opt
wl=mesa/src/vulkan/wrapper
rm -rf "$wl/lib" "$wl/include/spirv-tools"
mkdir -p "$wl/lib" "$wl/include"
cp spirv-build/source/libSPIRV-Tools.a spirv-build/source/opt/libSPIRV-Tools-opt.a "$wl/lib/"
# The fork includes <spirv-tools/spirv-tools/optimizer.hpp>, i.e. the whole include/ dir as spirv-tools/.
cp -r SPIRV-Tools/include "$wl/include/spirv-tools"

# The wrapper links libadrenotools (to load custom Adreno drivers when ADRENOTOOLS_* is set; unused
# on Mali) and Termux's libandroid-shmem. Termux links these implicitly; the NDK does not.
cmake -S "$repo/app/src/main/cpp/extras/adrenotools" -B adreno-build -G Ninja -DCMAKE_BUILD_TYPE=Release \
  -DCMAKE_TOOLCHAIN_FILE="$ANDROID_NDK/build/cmake/android.toolchain.cmake" \
  -DANDROID_ABI=arm64-v8a -DANDROID_PLATFORM=android-$API -DANDROID_STL=c++_static
cmake --build adreno-build --target adrenotools linkernsbypass
mkdir -p extralib
find adreno-build -name 'libadrenotools.a' -o -name 'liblinkernsbypass.a' | xargs -I{} cp {} extralib/
ln -sf "$deps/lib/libandroid-shmem.so" extralib/libandroid-shmem.so
ls -la extralib
extra_link="'-L$work/extralib', '-ladrenotools', '-llinkernsbypass', '-landroid-shmem', '-landroid', '-llog'"

cat > cross.txt <<CROSS
[binaries]
c = '$TC/bin/aarch64-linux-android$API-clang'
cpp = '$TC/bin/aarch64-linux-android$API-clang++'
ar = '$TC/bin/llvm-ar'
strip = '$TC/bin/llvm-strip'
pkg-config = '/usr/bin/pkg-config'

[properties]
needs_exe_wrapper = true
pkg_config_libdir = ['$deps/lib/pkgconfig', '$deps/share/pkgconfig']
sys_root = '$root'

[built-in options]
# The wrapper fork targets Termux, whose clang defines __TERMUX__ (WSI, anon files, getrandom).
# Termux's headers pull in fcntl.h where the NDK's do not (wrapper_device_memory.c and others).
c_args = ['-D__TERMUX__', '-include', 'fcntl.h']
cpp_args = ['-D__TERMUX__']
c_link_args = ['-Wl,-z,max-page-size=16384', '-static-libstdc++', $extra_link]
cpp_link_args = ['-Wl,-z,max-page-size=16384', '-static-libstdc++', $extra_link]

[host_machine]
system = 'android'
cpu_family = 'aarch64'
cpu = 'aarch64'   # names the ICD file wrapper_icd.aarch64.json, which the app looks for
endian = 'little'
CROSS

export PKG_CONFIG_SYSROOT_DIR="$root"
meson setup mesa-build mesa --cross-file cross.txt \
  --prefix "$prefix" --libdir lib -Dbuildtype=release \
  -Dplatforms=x11 -Dvulkan-drivers=wrapper -Dgallium-drivers= \
  -Dopengl=false -Dglx=disabled -Degl=disabled -Dgbm=disabled -Dgles1=disabled -Dgles2=disabled \
  -Dllvm=disabled -Dshared-llvm=disabled -Dvalgrind=disabled -Dlibunwind=disabled \
  -Dzstd=disabled -Dxmlconfig=disabled -Dexpat=disabled \
  -Dplatform-sdk-version=$API -Dandroid-stub=true
ninja -C mesa-build
DESTDIR="$work/dest" ninja -C mesa-build install

mkdir -p "$out"
base="$work/dest/data/data/app.morpheus/files/imagefs"
find "$base" -type f | sed "s#$base/##"
tar -C "$base" -cf - usr/lib/libvulkan_wrapper.so usr/share/vulkan/icd.d \
  | zstd -19 -T0 -o "$out/graphics_driver--wrapper-morpheus.tzst"
