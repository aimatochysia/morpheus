# Wine 11.3 bionic port: Morpheus source copy

This branch is a source snapshot of the Wine 11.3 Android (bionic) port that
Morpheus builds its Wine runtime pack from. It is kept here so Morpheus never
depends on an outside repository at build time.

- Origin: https://github.com/GameNative/wine, commit f3761dbd0f86f0c79be444d379255a42b2ae4f52
  (Wine 11.3 plus Android/arm64ec patches). Imported once, on 2026-12-08, as a single
  snapshot; upstream history is not included.
- Removed from the snapshot: `.github/` (their CI workflows).
- License: LGPL-2.1-or-later, see COPYING.LIB and LICENSE. Authors are listed in AUTHORS.
- The build script lives on the main branch: runtime/wine/build-arm64ec.sh.
