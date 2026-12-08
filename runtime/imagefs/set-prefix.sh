#!/bin/bash
# Points a termux-packages checkout at Morpheus's prefix:
#   /data/data/app.morpheus/files/imagefs/usr
# (app id app.morpheus, rootfs at files/imagefs, as com.winlator.xenvironment.ImageFs expects).
set -euo pipefail
props="$1"
sed -i -E 's|^TERMUX_APP__PACKAGE_NAME=.*|TERMUX_APP__PACKAGE_NAME="app.morpheus"|' "$props"
sed -i -E 's|^TERMUX__ROOTFS_SUBDIR=.*|TERMUX__ROOTFS_SUBDIR="files/imagefs"|' "$props"
grep -nE '^(TERMUX_APP__PACKAGE_NAME|TERMUX__ROOTFS_SUBDIR)=' "$props"
