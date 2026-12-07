# Fork record

Morpheus is a one-time hard fork of [GameNative](https://github.com/utkarshdalal/GameNative)
(GPL-3.0). It does not track, merge from, or download anything from GameNative after this point.

| | |
|---|---|
| Upstream repository | https://github.com/utkarshdalal/GameNative |
| Upstream commit | `9b6794910ce9c0adb77ae8055a43b95e69d1a85b` |
| Upstream commit date | 2026-12-06 |
| Imported | 2026-12-07, source files only, as a single commit |
| License | GPL-3.0 (see `LICENSE`); upstream notices kept in `THIRD_PARTY_NOTICES` |

Upstream's README, FAQ, roadmap, contributing guide and privacy policy are kept unchanged
in `docs/upstream/` for attribution. Upstream copyright notices in source files are kept.

## What was left out, and why

Only source code, build scripts and UI resources were imported. Every prebuilt binary and
archive was left out, because the repository is public and a binary may only be
redistributed once its license is confirmed. Upstream's `THIRD_PARTY_NOTICES` declares
several of them proprietary ("all rights reserved"), which Morpheus may not redistribute:

- `app/src/main/assets/redirect.tzst` and `app/src/modern/assets/libredirect-bionic-wx-minimal.so`
  (`libredirect`: path rewriting and Android 15 exec workaround)
- `app/src/main/jniLibs/*/libsteambootstrap.so` (real Steam client login shim)
- `app/src/main/jniLibs/*/libkgslshim.so` (Turnip on locked-down kernels, Quest 3)
- Qualcomm Adreno driver packages (`*_adpkg.zip`, `SD8Elite_*.zip`)
- The signing keystore (`keystore`)

Each of these must be rebuilt from open source, written fresh for Morpheus, or dropped.
The full list of left-out files with sizes is in [`excluded-binaries.tsv`](excluded-binaries.tsv).

## Upstream services Morpheus must stop using

GameNative downloads its Linux/Wine image, graphics drivers, Windows components and launcher
helpers from `downloads.gamenative.app`, and calls `api.gamenative.app` and
`relay.gamenative.app` for accounts, the paid "Optimize" feature, AI support chat, shader
caches and telemetry. Morpheus will host its own runtime packs (built from open sources)
and remove the account, payment (RevenueCat), Optimize, AI support and telemetry code.
