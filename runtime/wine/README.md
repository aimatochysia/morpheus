# Wine for Morpheus

`android/` and `build-scripts/` are a one-time copy of the Android/bionic port of Wine 11.3
(GameNative/wine commit `f3761dbd0f86f0c79be444d379255a42b2ae4f52`, LGPL-2.1, one commit on top
of upstream `wine-11.3`). The patches only apply to the port's own Wine tree, whose base differs from upstream's
`wine-11.3` tag, so the build currently fetches that tree at the pinned commit (source only,
never a binary). Moving it into a Morpheus-owned repository is planned. The only change made to the copy: the Z: drive
symlink in `dlls_ntdll_unix_server_c.patch` points at `/data/data/app.morpheus/files/imagefs/`.

`build-arm64ec.sh` is the Morpheus build; `build-scripts/` is kept for reference.
