/*
 * armeabi-v7a only (astcencsources/CMakeLists.txt puts this folder first on astcenc's include path there):
 * astc-encoder's NEON backend is AArch64 only (vaddvq, vqtbl, vdivq, vrndnq, vsqrtq...), so on ARMv7 the codec is
 * built with its SSE4.1 backend and this <immintrin.h> maps the SSE2..SSE4.1 intrinsics it uses to ARMv7 NEON through
 * sse2neon (third_party/sse2neon). AVX, F16C and the x86 gathers stay off (ASTCENC_AVX=0, ASTCENC_F16C=0,
 * ASTCENC_X86_GATHERS=0); popcount takes __builtin_popcountll on a non-x86 target (astcenc_vecmathlib_sse_4.h).
 *
 * The precise variants: ARMv7 has no vector divide or square root, sse2neon's default is one Newton-Raphson step
 * (~12 bits) - the codec's error metric and endpoint math want the ~24 bits of two steps; min/max as x86 does them
 * with NaN, which the codec's clamps count on.
 */
#ifndef MOBILERPGPACK_ASTCENC_SSE2NEON_IMMINTRIN_H
#define MOBILERPGPACK_ASTCENC_SSE2NEON_IMMINTRIN_H

#define SSE2NEON_PRECISE_MINMAX 1
#define SSE2NEON_PRECISE_DIV 1
#define SSE2NEON_PRECISE_SQRT 1
#include "sse2neon.h"

#endif
