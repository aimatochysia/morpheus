# Runtime packs

The app is only a launcher: Linux userland, Wine, Box64, DXVK, GPU drivers and Windows
components come as runtime packs. GameNative served them from its own servers and bundled
some in the APK; Morpheus left all of them out and must build its own from open sources.

## Where the app gets them

Every pack is a file of the GitHub release `runtime-1` of this repository (see
`ReleaseConfig.RUNTIME_TAG`), with a minisign signature `<file>.minisig` made with the
project key. `SteamService.fetchFileWithFallback` downloads both, verifies the signature
while streaming the file, and refuses anything unsigned. Folders in names become `--`
(`dxwrapper/dxvk-2.7.1.tzst` → `dxwrapper--dxvk-2.7.1.tzst`).

Nothing is published yet: hael asked for no releases until the app is fully usable, so the
`runtime-1` release is created only with hael's go-ahead.

## Minimum set for the target games (DX11, Mali tablets)

| Pack | Built from | Notes |
|---|---|---|
| `imagefs_bionic.txz` | Linux userland for Android bionic (Termux-style packages) | prefix `/data/data/app.morpheus/files/imagefs`, so no path-redirect library is needed |
| Wine/Proton (x86_64, WoW64) | Wine 10 / Proton 9 sources | built for the same prefix |
| `box86_64/box64-<ver>-bionic.tzst` | Box64 (MIT) | Android build |
| `dxwrapper/dxvk-2.x.tzst` | DXVK (zlib) | DX9-11 to Vulkan; VKD3D only if DX12 is ever wanted |
| `graphics_driver/wrapper-*.tzst` | [leegao/bionic-vulkan-wrapper](https://github.com/leegao/bionic-vulkan-wrapper) (Mesa fork, `src/vulkan/wrapper`, MIT), branch `wrapper` | uses the tablet's own Mali driver |
| BCn layer | [leegao/bcn_layer](https://github.com/leegao/bcn_layer) (MIT) | Mali has no BC texture support; this decodes BC1-7 on the GPU. Needed by most DirectX games on Mali |
| Turnip packs | Mesa (MIT) | only for Snapdragon devices |
| `wincomponents/*.tzst` | Wine builtins plus redistributable runtimes | `direct3d`, `xaudio`, `vcrun2022`, `openal` first; Microsoft redistributables are downloaded from Microsoft at install time, not re-hosted |
| `container_pattern_*.tzst`, `extras.tzst` | Morpheus's own default Wine prefix | |

## Build status (2026-12-08)

| Pack | Workflow | State |
|---|---|---|
| Termux userland (`usr/`) | `imagefs.yml` | built, about 1.2 h cold, cached afterwards |
| Wine 11.3 arm64ec | `wine-wrapper.yml`, source on branch `wine-11.3-bionic` | built |
| Vulkan wrapper (Mali) | `wine-wrapper.yml` (`runtime/wrapper/build.sh`) | built; links leegao's SPIRV-Tools fork and libadrenotools |
| DXVK 2.7.1, Box64 0.3.8 | `runtime-packs.yml` | built and signed |
| `imagefs_bionic.txz`, `wine-11.3-arm64ec.wcp` | `runtime-assemble.yml` (`runtime/assemble/assemble.sh`) | built and signed; the default prefix comes from x86_64 WineHQ 11.3 and the device-side Wine updates it on first start |

Still missing before a first device test: `extras.tzst`, `container_pattern_common`,
`wincomponents/*`, the bcn layer, the app pointing its default Wine at
`wine-11.3-arm64ec-1` and installing the `.wcp` before the first container is made, and
Steam client support for Steam games (the GameNative `lsteamclient` packs are not carried over).

Vortek: only its Wine-side client is open source ([brunodev85/vortek](https://github.com/brunodev85/vortek), LGPL-2.1); the app-side `libvortekrenderer.so` is not, so Vortek stays out.

Not carried over: Adreno vendor driver zips (Qualcomm, proprietary), `steam.tzst` with the
proprietary `libsteambootstrap` (offline play goes through Steamworks emulation instead),
Gamescope, NeuralScale, EA/Ubisoft/Rockstar helper archives.
