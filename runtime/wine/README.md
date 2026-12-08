# Wine for Morpheus

`android/` and `build-scripts/` are a one-time copy of the Android/bionic port of Wine 11.3
(GameNative/wine commit `f3761dbd0f86f0c79be444d379255a42b2ae4f52`, LGPL-2.1, one commit on top
of upstream `wine-11.3`). Morpheus builds from upstream Wine and applies these patches itself;
it does not fetch from that repository again. The only change made to the copy: the Z: drive
symlink in `dlls_ntdll_unix_server_c.patch` points at `/data/data/app.morpheus/files/imagefs/`.

`build-arm64ec.sh` is the Morpheus build; `build-scripts/` is kept for reference.
