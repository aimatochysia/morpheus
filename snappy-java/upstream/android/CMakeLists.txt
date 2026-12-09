# Builds libsnappyjava.so for Android with 16KB ELF alignment.
#
# The .so in the published jar is 4KB-aligned; Play requires 16KB for 64-bit libs. Upstream's
# Makefile cross-compiles via a Docker toolchain (CROSS_ROOT/CROSS_PREFIX) that an Android Gradle
# build can't drive, so this builds the same JNI translation unit with the NDK instead.
#
# Java half still comes from src/main/java. Keep this branch on the snappy-java tag matching it.

cmake_minimum_required(VERSION 3.22.1)
project(snappyjava CXX)

set(CMAKE_CXX_STANDARD 11)
set(CMAKE_CXX_STANDARD_REQUIRED ON)
set(CMAKE_POSITION_INDEPENDENT_CODE ON)

# snappy 1.1.10 declares cmake_minimum_required(VERSION 3.1), which CMake 4 refuses.
set(CMAKE_POLICY_VERSION_MINIMUM 3.5 CACHE STRING "" FORCE)

# snappy's NEON probe passes on armeabi-v7a, but V128_Shuffle then uses vqtbl1q_u8 / vminvq_u8 /
# vmaxvq_u8, which are AArch64-only, so the 32-bit build doesn't compile. Skip the probe there.
if(ANDROID_ABI STREQUAL "armeabi-v7a")
    set(SNAPPY_HAVE_NEON 0 CACHE INTERNAL "" FORCE)
    set(SNAPPY_HAVE_NEON_CRC32 0 CACHE INTERNAL "" FORCE)
endif()

set(SNAPPY_BUILD_TESTS OFF CACHE BOOL "" FORCE)
set(SNAPPY_BUILD_BENCHMARKS OFF CACHE BOOL "" FORCE)
set(SNAPPY_FUZZING_BUILD OFF CACHE BOOL "" FORCE)
set(SNAPPY_INSTALL OFF CACHE BOOL "" FORCE)

# google/snappy, pinned as the android/snappy submodule at tag 1.1.10 (the version in
# src/main/resources/org/xerial/snappy/VERSION). add_subdirectory so its own CMake does the
# Android feature detection and generates snappy-stubs-public.h.
add_subdirectory(snappy ${CMAKE_CURRENT_BINARY_DIR}/snappy EXCLUDE_FROM_ALL)

add_library(snappyjava SHARED
    ${CMAKE_CURRENT_SOURCE_DIR}/../src/main/java/org/xerial/snappy/SnappyNative.cpp
)

target_include_directories(snappyjava PRIVATE
    ${CMAKE_CURRENT_SOURCE_DIR}/../src/main/java/org/xerial/snappy
    ${CMAKE_CURRENT_SOURCE_DIR}/snappy
    ${CMAKE_CURRENT_BINARY_DIR}/snappy
)

# -fvisibility=hidden matches upstream's Makefile: only the JNIEXPORT entry points are exported, so
# the statically linked snappy symbols can't collide with another snappy in the process.
target_compile_options(snappyjava PRIVATE -O2 -fvisibility=hidden)

target_link_libraries(snappyjava PRIVATE snappy)

target_link_options(snappyjava PRIVATE
    "-Wl,-z,max-page-size=16384"
    "-Wl,-z,common-page-size=16384"
)

# BitShuffleNative not built: needs the separate bitshuffle sources, no caller in GameNative.
