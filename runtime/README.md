# Runtime pack sources

`.github/workflows/runtime-packs.yml` builds each pack from an upstream open-source release
and signs it with the Morpheus minisign key. Versions are set in the workflow. See
`docs/RUNTIME.md` for the full list and what is still missing.

| Pack | Upstream | License |
|---|---|---|
| `dxwrapper--dxvk-<ver>.tzst` | https://github.com/doitsujin/dxvk releases | zlib |
| `box86_64--box64-<ver>-bionic.tzst` | https://github.com/ptitSeb/box64 tags, built with the NDK | MIT |
