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

## Vendored submodules

Upstream pulled these in as git submodules, four of them from GameNative's GitHub organization.
They are now plain source snapshots inside this repository, so the build no longer fetches
anything from GameNative. Test-only datasets (pe-parse's corkami samples, toml11's docs theme)
were not copied.

| Path | Commit | Original source |
|---|---|---|
| `app/src/main/cpp/extras/adrenotools` | `8483dfdaa2ab` | https://github.com/Pipetto-crypto/libadrenotools.git |
| `app/src/main/cpp/lsfg-vk-android` | `437208aad429` | https://github.com/GameNative/lsfg-vk-android.git |
| `iq80-leveldb/upstream` | `5553a462991c` | https://github.com/GameNative/leveldb.git |
| `snappy-java/upstream` | `c8845f200772` | https://github.com/GameNative/snappy-java.git |
| `app/src/main/cpp/extras/adrenotools/lib/linkernsbypass` | `b10d48548d60` | https://github.com/Pipetto-crypto/liblinkernsbypass.git |
| `app/src/main/cpp/lsfg-vk-android/thirdparty/dxbc` | `78ab59a8aaeb` | https://github.com/GameNative/dxbc.git |
| `app/src/main/cpp/lsfg-vk-android/thirdparty/pe-parse` | `31ac59665036` | https://github.com/trailofbits/pe-parse |
| `app/src/main/cpp/lsfg-vk-android/thirdparty/toml11` | `be08ba2be2a9` | https://github.com/ToruNiina/toml11 |
| `app/src/main/cpp/lsfg-vk-android/thirdparty/volk` | `be3dbd49bf77` | https://github.com/zeux/volk |
| `snappy-java/upstream/android/snappy` | `dc05e0264888` | https://github.com/google/snappy.git |
| `snappy-java/upstream/android/snappy/third_party/benchmark` | `bf585a2789e3` | https://github.com/google/benchmark.git |
| `snappy-java/upstream/android/snappy/third_party/googletest` | `18f8200e3079` | https://github.com/google/googletest.git |
| `app/src/main/cpp/lsfg-vk-android/thirdparty/toml11/tests/extlib/doctest` | `ae7a13539fb7` | https://github.com/doctest/doctest.git |
| `app/src/main/cpp/lsfg-vk-android/thirdparty/toml11/tests/extlib/json` | `8c391e04fe41` | https://github.com/nlohmann/json.git |

## Network cut-off (done)

Every `api.`, `downloads.`, `relay.` and `www.gamenative.app` URL in code and asset manifests
now points at the matching `*.gamenative.invalid` host. `.invalid` never resolves (RFC 2606),
so the app cannot reach GameNative's servers even through code that has not been removed yet.
Features that depended on those servers (Optimize, AI support, best-config, compatibility
stats, shader cache sharing, recommendations, runtime downloads) fail closed until they are
deleted or pointed at Morpheus's own GitHub releases.
