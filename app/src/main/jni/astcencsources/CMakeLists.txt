# ASTC LDR texture compression for the app's engines (Arx Libertatis, UZDoom, RBDOOM-3-BFG, openPR06), as etcpak was:
# ARM's astc-encoder (submodule astc-encoder, tag 5.7.1, Apache 2.0) built as a library, and AstcTextures (the
# interface the engines call: contexts, the worker threads, mip chains, the launcher's settings).
#
# Targets: astcenc (the codec alone) and astctex (AstcTextures, PUBLIC include dir; links astcenc). The engines link
# astctex and include "AstcTextures.h"; ASTC_TEXTURES_INCLUDE_DIR names this folder for those that need the path.

set(ASTCENC_SOURCE_DIR "${CMAKE_CURRENT_SOURCE_DIR}/astc-encoder/Source")
set(ASTC_TEXTURES_INCLUDE_DIR "${CMAKE_CURRENT_SOURCE_DIR}" CACHE INTERNAL "AstcTextures.h")

file(GLOB ASTCENC_SOURCES "${ASTCENC_SOURCE_DIR}/astcenc_*.cpp")
list(FILTER ASTCENC_SOURCES EXCLUDE REGEX "astcenccli_")
add_library(astcenc STATIC ${ASTCENC_SOURCES})
set_target_properties(astcenc PROPERTIES CXX_STANDARD 17 CXX_STANDARD_REQUIRED ON POSITION_INDEPENDENT_CODE ON)
target_include_directories(astcenc PUBLIC "${ASTCENC_SOURCE_DIR}")

# The SIMD backend per ABI (astcenc checks nothing at run time):
#   arm64-v8a   NEON (astcenc_vecmathlib_neon_4.h: AArch64 intrinsics - vaddvq, vqtbl, vdivq, vrndnq, vsqrtq)
#   armeabi-v7a the SSE4.1 backend on ARMv7 NEON through sse2neon (sse2neon_shim/immintrin.h): astcenc's own NEON
#               backend is AArch64 only (ASTCENC_NEON is set for __aarch64__ alone)
#   x86_64      SSE4.1 + POPCNT (the Android x86_64 ABI guarantees SSE4.2 and POPCNT)
#   x86         SSE2 (the Android x86 ABI has SSSE3, not SSE4.1)
if(NOT DEFINED SSE2NEON_INCLUDE_DIR)
    set(SSE2NEON_INCLUDE_DIR "${CMAKE_SOURCE_DIR}/third_party/sse2neon")
endif()
if(ANDROID_ABI STREQUAL "arm64-v8a" OR (NOT ANDROID AND CMAKE_SYSTEM_PROCESSOR MATCHES "^(aarch64|arm64|ARM64)$"))
    set(ASTCENC_ISA_DEFINES ASTCENC_NEON=1 ASTCENC_SVE=0 ASTCENC_SSE=0 ASTCENC_AVX=0 ASTCENC_POPCNT=0 ASTCENC_F16C=0)
    set(ASTCENC_ISA_FLAGS "")
    set(ASTCTEX_ISA_NAME "NEON")
elseif(ANDROID_ABI STREQUAL "armeabi-v7a")
    if(NOT EXISTS "${SSE2NEON_INCLUDE_DIR}/sse2neon.h")
        message(FATAL_ERROR "astcencsources: sse2neon.h not found in ${SSE2NEON_INCLUDE_DIR} (third_party/sse2neon)")
    endif()
    set(ASTCENC_ISA_DEFINES ASTCENC_NEON=0 ASTCENC_SVE=0 ASTCENC_SSE=41 ASTCENC_AVX=0 ASTCENC_POPCNT=1 ASTCENC_F16C=0
        ASTCENC_X86_GATHERS=0)
    set(ASTCENC_ISA_FLAGS -mfpu=neon)
    # (BEFORE: this <immintrin.h> ahead of any other on the path)
    target_include_directories(astcenc BEFORE PRIVATE "${CMAKE_CURRENT_SOURCE_DIR}/sse2neon_shim" "${SSE2NEON_INCLUDE_DIR}")
    set(ASTCTEX_ISA_NAME "SSE4.1 via sse2neon on ARMv7 NEON")
elseif(ANDROID_ABI STREQUAL "x86_64" OR (NOT ANDROID AND CMAKE_SYSTEM_PROCESSOR MATCHES "^(x86_64|AMD64|amd64)$"))
    set(ASTCENC_ISA_DEFINES ASTCENC_NEON=0 ASTCENC_SVE=0 ASTCENC_SSE=41 ASTCENC_AVX=0 ASTCENC_POPCNT=1 ASTCENC_F16C=0
        ASTCENC_X86_GATHERS=0)
    set(ASTCENC_ISA_FLAGS -msse4.1 -mpopcnt)
    set(ASTCTEX_ISA_NAME "SSE4.1")
elseif(ANDROID_ABI STREQUAL "x86")
    set(ASTCENC_ISA_DEFINES ASTCENC_NEON=0 ASTCENC_SVE=0 ASTCENC_SSE=20 ASTCENC_AVX=0 ASTCENC_POPCNT=0 ASTCENC_F16C=0
        ASTCENC_X86_GATHERS=0)
    set(ASTCENC_ISA_FLAGS -msse2)
    set(ASTCTEX_ISA_NAME "SSE2")
else()
    set(ASTCENC_ISA_DEFINES ASTCENC_NEON=0 ASTCENC_SVE=0 ASTCENC_SSE=0 ASTCENC_AVX=0 ASTCENC_POPCNT=0 ASTCENC_F16C=0)
    set(ASTCENC_ISA_FLAGS "")
    set(ASTCTEX_ISA_NAME "no SIMD backend")
endif()

target_compile_definitions(astcenc PRIVATE ${ASTCENC_ISA_DEFINES}
    # 2D blocks only (12x12 = 144 texels at most): the block tables of a context are ~10 MB instead of ~14.3 MB for
    # the 3D 6x6x6 blocks astcenc sizes them for by default
    ASTCENC_BLOCK_MAX_TEXELS=144
    # no bit-exact output across SIMD backends (a device runs one ABI): fused multiply-adds allowed, as astcenc's own
    # ASTCENC_INVARIANCE=OFF build
    ASTCENC_NO_INVARIANCE=1
    # astcenc's asserts are for its own development (they sit in the inner loops)
    NDEBUG)
# Optimized whatever the build type: a Debug build's -O0 makes the codec 10-20 times slower, minutes per level load.
# (The target's options come after CMAKE_CXX_FLAGS_<CONFIG> on the command line, the last -O counts.)
target_compile_options(astcenc PRIVATE -O2 -ffp-contract=fast -fno-math-errno ${ASTCENC_ISA_FLAGS}
    -Wno-unused-command-line-argument)

add_library(astctex STATIC "${CMAKE_CURRENT_SOURCE_DIR}/AstcTextures.cpp")
set_target_properties(astctex PROPERTIES CXX_STANDARD 17 CXX_STANDARD_REQUIRED ON POSITION_INDEPENDENT_CODE ON)
target_include_directories(astctex PUBLIC "${CMAKE_CURRENT_SOURCE_DIR}")
target_compile_definitions(astctex PRIVATE "ASTCTEX_ISA_NAME=\"${ASTCTEX_ISA_NAME}\"")
target_compile_options(astctex PRIVATE -O2)
target_link_libraries(astctex PRIVATE astcenc)
if(ANDROID)
    target_link_libraries(astctex PRIVATE log)
endif()
find_package(Threads)
if(Threads_FOUND)
    target_link_libraries(astctex PRIVATE Threads::Threads)
endif()
