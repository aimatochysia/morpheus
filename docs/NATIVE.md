# Native libraries

GameNative shipped its native code as prebuilt `.so` files in `jniLibs/`. Morpheus left all of
them out (see [FORK.md](FORK.md)) and builds what it can from source with
`app/src/main/cpp/CMakeLists.txt`, which the Android Gradle plugin runs for every build.

## Built from source

| Library | Source | Used for |
|---|---|---|
| `libwinlator.so` | `cpp/winlator` | SysV shared memory, X11 socket connector, ALSA audio out |
| `libwinlator_11.so` | `cpp/winlator/drawable.c`, `gpu_helper.c` | X11 drawing, Vulkan version probe |
| `libvulkan_renderer.so` | `cpp/winlator`, `cpp/lsfg` | Vulkan presenter, Lossless Scaling frame generation (needs the user's own `Lossless.dll`) |
| `libvirglrenderer.so` | `cpp/virglrenderer` | VirGL OpenGL path |
| `libextras.so` | `cpp/extras` + adrenotools | custom Vulkan driver loading, GPU queries |
| `libevshim.so` | `cpp/evshim` + SDL2 2.30.0 headers (zlib) | virtual game controllers in Wine |
| `libxconnectorpatch.so` | `cpp/xconnectorpatch` | X connector fast path |
| `libasurface_renderer.so`, `libahbimage.so` | `cpp/asurfacerenderer` | AHardwareBuffer presentation |
| `libgnaffinity.so` | `cpp/gnaffinity` | big-core thread pinning |
| `libhook_impl.so`, `libmain_hook.so`, `libfile_redirect_hook.so`, `libgsl_alloc_hook.so` | adrenotools (built as its dependencies) | custom driver loading hooks |
| `libsnappyjava.so` | `snappy-java/upstream/android` | Steam depot cache compression |
| `libc++_shared.so` | NDK | C++ runtime |

`drawable.c` was missing from the GameNative import (its `.gitignore` excluded it). It is
restored from Winlator (brunodev85, LGPL-2.1) and matches the `com.winlator.xserver.Drawable`
JNI signatures.

## Not built yet

| Library | Status | Plan |
|---|---|---|
| `libvortekrenderer.so` | no source (closed, from Winlator 10) | Mali path uses the open Vulkan wrapper driver instead; Vortek option to be hidden |
| `libgamenative_drm.so` | no source | Gamescope display mode; hide the option |
| `libredirect*.so` | proprietary | likely not needed: Morpheus builds its own runtime packs, so they can be built for `/data/data/app.morpheus` directly (same length as `com.winlator`). The Android 15 exec workaround it also did is avoided by the targetSdk-28 legacy build |
| `libsteambootstrap.so` | proprietary | open Steamworks emulation for offline play |
| `libkgslshim.so` | proprietary | Adreno-only (Quest 3); drop |
| `libgncounters.so` | source here, needs ARM libGPUCounters (MIT) | vendor libGPUCounters, then build (Mali GPU counters) |
| `libgnoverlay.so`, `lib7zx.so`, `libgndownload.so` | source here (`gnoverlay`, `sevenzx`, `gn-download` Rust) | wire into the build next |
| `libpulse*`, `libsndfile`, `libltdl` | third-party, not in tree | build PulseAudio 13 for Android in the runtime pack build |
| `libproot*.so` | source here | not needed with the bionic launcher; revisit if glibc containers are kept |
| `libxrimmersive.so`, `libopenxr_loader.so` | Quest XR only | out of scope for tablets |
| `libfossilize_*`, `liblsfg-vk-layer.so`, `libcomet.so`, `libpatchelf.so`, `libgamenative_dns_v4mapped.so` | mixed | review one by one |
