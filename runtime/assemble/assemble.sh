#!/bin/bash
# Assembles the runtime downloads from the CI build artifacts.
# Usage: assemble.sh <in-dir> <out-dir>
#   in/userland/imagefs-userland-aarch64.tzst   usr/...            (imagefs.yml)
#   in/wine/wine-11.3-arm64ec.tzst              opt/wine/..., usr/lib/libandroid-sysvshm.so
#   in/wrapper/graphics_driver--wrapper-morpheus.tzst   usr/lib/libvulkan_wrapper.so, usr/share/vulkan/icd.d
#   in/prefix/prefixPack.txz                    .wine/...
set -euo pipefail
in="$(realpath "$1")"; out="$(realpath -m "$2")"
work="$(mktemp -d)"; mkdir -p "$out"
WINE_VERSION=11.3-arm64ec

# imagefs_bionic.txz: unpacked into files/imagefs by ImageFsInstaller
fs="$work/imagefs"; mkdir -p "$fs"
zstd -dc "$in/userland/imagefs-userland-aarch64.tzst" | tar -C "$fs" -xf -
zstd -dc "$in/wrapper/graphics_driver--wrapper-morpheus.tzst" | tar -C "$fs" -xf -
zstd -dc "$in/wine/wine-$WINE_VERSION.tzst" | tar -C "$work" -xf - usr/lib/libandroid-sysvshm.so opt/wine
mv "$work/usr/lib/libandroid-sysvshm.so" "$fs/usr/lib/"
mkdir -p "$fs/tmp" "$fs/home/xuser" "$fs/opt" "$fs/etc" "$fs/usr/tmp"
test -f "$fs/usr/share/vulkan/icd.d/wrapper_icd.aarch64.json"
test -f "$fs/usr/lib/libvulkan_wrapper.so"
tar -C "$fs" --owner=0 --group=0 -cf - . | xz -T0 -9 > "$out/imagefs_bionic.txz"

# wine-11.3-arm64ec.wcp: content package for ContentsManager (tar.xz with profile.json)
wcp="$work/wcp"; mv "$work/opt/wine" "$wcp"
cp "$in/prefix/prefixPack.txz" "$wcp/"
# The bionic Wine build installs bin/ and lib/ under an ABI folder; the app expects them at the top.
if [ -d "$wcp/arm64-v8a" ]; then
  for d in "$wcp/arm64-v8a"/*; do mv "$d" "$wcp/"; done
  rmdir "$wcp/arm64-v8a"
fi
# The app starts <package>/bin/wine; this build only installs the loader under lib/wine/aarch64-unix.
for f in wine wine-preloader; do
  if [ ! -e "$wcp/bin/$f" ] && [ -f "$wcp/lib/wine/aarch64-unix/$f" ]; then
    cp -p "$wcp/lib/wine/aarch64-unix/$f" "$wcp/bin/$f"
  fi
done
test -x "$wcp/bin/wine" || { echo "bin/wine missing"; exit 1; }
test -d "$wcp/lib/wine/aarch64-windows" || { echo "lib/wine/aarch64-windows missing"; exit 1; }
cat > "$wcp/profile.json" <<JSON
{
  "type": "Wine",
  "versionName": "$WINE_VERSION",
  "versionCode": 1,
  "description": "Wine 11.3 arm64ec for Morpheus (bionic, LGPL-2.1+)",
  "files": [],
  "wine": { "binPath": "bin", "libPath": "lib", "prefixPack": "prefixPack.txz" }
}
JSON
tar -C "$wcp" --owner=0 --group=0 -cf - . | xz -T0 -9 > "$out/wine-$WINE_VERSION.wcp"

ls -l "$out"
rm -rf "$work"
