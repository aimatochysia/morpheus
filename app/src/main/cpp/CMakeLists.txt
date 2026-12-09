# Morpheus native libraries, built from source by the Android Gradle plugin.
#
# GameNative shipped these as prebuilt .so files in jniLibs/; Morpheus builds every one it can
# from the sources in this tree (see docs/NATIVE.md for what is built, what is missing and why).
cmake_minimum_required(VERSION 3.22.1)

project(Morpheus C CXX)

set(CMAKE_C_FLAGS "${CMAKE_C_FLAGS} -O2 -Wno-unused-function -Wimplicit-function-declaration")
set(CMAKE_SHARED_LINKER_FLAGS_RELEASE "${CMAKE_SHARED_LINKER_FLAGS_RELEASE} -s")
# 16 KB pages for every shared library (Android 15+ devices, Play requirement for 64-bit).
set(CMAKE_SHARED_LINKER_FLAGS "${CMAKE_SHARED_LINKER_FLAGS} -Wl,-z,max-page-size=16384 -Wl,-z,common-page-size=16384")

set(MORPHEUS_ROOT ${CMAKE_CURRENT_SOURCE_DIR}/../../../..)

# libsnappyjava.so (leveldb compression for JavaSteam's depot cache)
add_subdirectory(${MORPHEUS_ROOT}/snappy-java/upstream/android ${CMAKE_BINARY_DIR}/snappyjava)

# Shared dependencies
include(extras/adrenotools-patched.cmake)
add_subdirectory(virglrenderer)
add_subdirectory(lsfg-vk-android/thirdparty/dxbc EXCLUDE_FROM_ALL)

# libwinlator.so: SysV shared memory, X connector, ALSA output
add_library(winlator SHARED
            winlator/sysvshared_memory.c
            winlator/xconnector_epoll.c
            winlator/alsa_client.c
            winlator/wine_registry_editor.c)
target_link_libraries(winlator log android aaudio)

# libwinlator_11.so: X drawables and Vulkan capability probe
add_library(winlator_11 SHARED
            winlator/drawable.c
            winlator/gpu_helper.c)
target_link_libraries(winlator_11 log android jnigraphics dl m)

# libvulkan_renderer.so: Vulkan presenter for the X server, with Lossless Scaling frame generation
file(GLOB _glslc_dir ${ANDROID_NDK}/shader-tools/*)
find_program(GLSLC glslc HINTS ${_glslc_dir} REQUIRED)
foreach(_stage vert frag)
    add_custom_command(
        OUTPUT ${CMAKE_CURRENT_BINARY_DIR}/window_${_stage}.h
        COMMAND ${CMAKE_COMMAND} -DGLSLC=${GLSLC}
                -DINPUT=${CMAKE_CURRENT_SOURCE_DIR}/winlator/window.${_stage}
                -DOUTPUT=${CMAKE_CURRENT_BINARY_DIR}/window_${_stage}.h
                -DVAR=window_${_stage}_code
                -P ${CMAKE_CURRENT_SOURCE_DIR}/cmake/EmbedSpirv.cmake
        DEPENDS ${CMAKE_CURRENT_SOURCE_DIR}/winlator/window.${_stage}
                ${CMAKE_CURRENT_SOURCE_DIR}/cmake/EmbedSpirv.cmake)
endforeach()

file(GLOB _lsfg_sources lsfg/*.c lsfg/*.cpp)
add_library(vulkan_renderer SHARED
            winlator/vulkan_jni.cpp
            winlator/VulkanRendererContext.cpp
            winlator/VulkanRendererScanout.cpp
            winlator/VulkanRendererLsfg.cpp
            ${_lsfg_sources}
            ${CMAKE_CURRENT_BINARY_DIR}/window_vert.h
            ${CMAKE_CURRENT_BINARY_DIR}/window_frag.h)
target_include_directories(vulkan_renderer PRIVATE
                           ${CMAKE_CURRENT_BINARY_DIR}
                           ${CMAKE_CURRENT_SOURCE_DIR}/winlator
                           ${CMAKE_CURRENT_SOURCE_DIR}/lsfg)
set_target_properties(vulkan_renderer PROPERTIES CXX_STANDARD 17 CXX_STANDARD_REQUIRED ON)
target_compile_options(vulkan_renderer PRIVATE -fvisibility=hidden)
target_link_libraries(vulkan_renderer log android vulkan adrenotools dxbc dl atomic)

# libextras.so: GPU image and Vulkan device queries, custom driver loading via adrenotools
add_library(extras SHARED extras/gpu_image.c extras/vulkan.c)
target_link_libraries(extras log android EGL GLESv2 GLESv3 adrenotools)

# libevshim.so: virtual SDL joysticks inside Wine (SDL2 headers only; SDL itself is dlopen'ed)
add_library(evshim SHARED evshim/evshim.c)
set_target_properties(evshim PROPERTIES C_STANDARD 11)
target_include_directories(evshim PRIVATE third_party)
target_compile_options(evshim PRIVATE -fvisibility=hidden -O3)
target_link_libraries(evshim log dl)

# libxconnectorpatch.so
add_library(xconnectorpatch SHARED xconnectorpatch/xconnectorpatch.c)
target_link_libraries(xconnectorpatch log)

# libasurface_renderer.so and libahbimage.so: AHardwareBuffer presentation path
add_library(asurface_renderer SHARED
            asurfacerenderer/asurface_jni.cpp
            asurfacerenderer/ASurfaceRendererContext.cpp
            asurfacerenderer/blit_converter.cpp)
set_target_properties(asurface_renderer PROPERTIES CXX_STANDARD 17 CXX_STANDARD_REQUIRED ON)
target_compile_options(asurface_renderer PRIVATE -O3 -fvisibility=hidden)
target_link_libraries(asurface_renderer log android dl atomic EGL GLESv3)

add_library(ahbimage SHARED asurfacerenderer/ahbimage.c)
target_compile_definitions(ahbimage PRIVATE EGL_EGLEXT_PROTOTYPES GL_GLEXT_PROTOTYPES)
target_link_libraries(ahbimage log android EGL GLESv2)

# libgnaffinity.so: pins game threads to big cores
add_library(gnaffinity SHARED gnaffinity/jni/gnaffinity.c)
set_target_properties(gnaffinity PROPERTIES C_VISIBILITY_PRESET hidden)
