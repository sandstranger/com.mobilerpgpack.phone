cmake_minimum_required(VERSION 4.1)
project(openal_builder)

if (DEFINED CMAKE_BUILD_TYPE AND CMAKE_BUILD_TYPE STREQUAL "Debug")
    set(OBOE_LIBRARY "${CMAKE_SOURCE_DIR}/../oboe/build/intermediates/merged_native_libs/debug/mergeDebugNativeLibs/out/lib/${ANDROID_ABI}/liboboe.so")
else ()
    set(OBOE_LIBRARY "${CMAKE_SOURCE_DIR}/../oboe/build/intermediates/merged_native_libs/release/mergeReleaseNativeLibs/out/lib/${ANDROID_ABI}/liboboe.so")
endif ()

set(OBOE_TARGET ${OBOE_LIBRARY})
set(OBOE_INCLUDE_DIR "${CMAKE_SOURCE_DIR}/../oboe/src/main/jni/oboe/include")

# No C++20 modules: the NDK's clang 21 crashes compiling OpenAL Soft's module build (a frontend
# segfault importing them, e.g. al/effects/chorus.cpp, alc/alconfig.cpp). The sources build the same
# from headers without them.
set(ALSOFT_ENABLE_MODULES OFF CACHE BOOL "Enable use of C++20 modules when supported" FORCE)

# The mixer at -O2 whatever the app's flags (-Os): OpenAL Soft's DSP is written with C++ ranges and
# views that only cost nothing once inlined, and -Os leaves them as calls. Profiled on Mali / arm32 in
# PREY, the mixer thread spent over half its time in join_view / transform / optional / span calls and
# took a quarter of the game's CPU. add_compile_options comes after CMAKE_<LANG>_FLAGS and the build
# type's flags on the command line, so this -O2 wins in every build type.
add_compile_options(-O2)

add_subdirectory("src/main/jni/openal")

target_include_directories(OpenAL PRIVATE ${OBOE_INCLUDE_DIR})