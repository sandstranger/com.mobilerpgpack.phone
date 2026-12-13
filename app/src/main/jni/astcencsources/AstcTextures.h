/*
 * ASTC LDR texture compression for the app's engines (Arx Libertatis, UZDoom, RBDOOM-3-BFG, openPR06): ARM's
 * astc-encoder (the astc-encoder submodule next to this file) behind one small interface, as etcpak was before it.
 *
 * Standard 2D ASTC LDR only (KHR_texture_compression_astc_ldr; core in OpenGL ES 3.2): the 14 footprints 4x4 to 12x12,
 * linear or sRGB decoding. No HDR, no 3D, no sliced 3D, no supercompressed formats.
 *
 * Every call is thread safe. A large image is compressed by the calling thread and the shared worker threads together
 * (astcenc hands its blocks out dynamically, so the caller finishes alone when the workers are busy elsewhere); the
 * codec contexts are made once per configuration and reused.
 *
 * The launcher's choice comes in through the process environment, read once (any library of the process sees it):
 *   MOBILERPGPACK_ASTC_BLOCK    "WxH", the footprint of the world textures (default 4x4)
 *   MOBILERPGPACK_ASTC_QUALITY  fastest | fast | medium | thorough (default fastest): astcenc's presets
 */
#ifndef MOBILERPGPACK_ASTC_TEXTURES_H
#define MOBILERPGPACK_ASTC_TEXTURES_H

#include <cstddef>
#include <cstdint>

namespace astctex {

// An ASTC 2D block footprint in texels
struct Footprint {
    int x = 4;
    int y = 4;
    bool operator==(const Footprint &o) const { return x == o.x && y == o.y; }
    bool operator!=(const Footprint &o) const { return !(*this == o); }
};

// What the texels are, which decides astcenc's profile, error metric and channel use
enum class Content : int {
    Color = 0,       // sampled through a linear (UNORM) ASTC format: astcenc's LDR profile
    ColorSRGB = 1,   // sampled through an sRGB ASTC format (the GPU linearizes): astcenc's LDR sRGB profile
    NormalXY = 2,    // a tangent space normal map, X in red, Y in green: stored as luminance X + alpha Y
                     // (astcenc's normal map mode); sampled X from .r, Y from .a, Z rebuilt by the shader
    ColorAlpha = 3   // colour whose alpha is tested or blended (sprites, masked walls, interface art with
                     // transparency): a linear format as Color, the alpha's errors weighed 4 times the colour's
                     // (astcenc's own weights let a 4x4 block of a sprite's edge miss its alpha by up to 186 of 255).
                     // EncodeCheckedAlpha checks what comes out.
};

// The byte order of the 4 byte texels handed in
enum class Order : int { RGBA = 0, BGRA = 1 };

// --- the GL side (no GL headers needed) -----------------------------------------------------------------------------

// whether x * y is one of the 14 standard 2D footprints
bool IsFootprint(int x, int y);
// its place among them (0 for 4x4 .. 13 for 12x12, the order of the GL formats), -1 for none
int FootprintIndex(Footprint f);
// GL_COMPRESSED_RGBA_ASTC_<x>x<y>_KHR, or GL_COMPRESSED_SRGB8_ALPHA8_ASTC_<x>x<y>_KHR; 0 for no footprint
uint32_t GLFormat(Footprint f, bool srgb);
// the footprint and colour space of a GL ASTC 2D LDR format; false for any other format
bool FromGLFormat(uint32_t glFormat, Footprint *f, bool *srgb);
inline bool IsGLFormat(uint32_t glFormat) { return FromGLFormat(glFormat, nullptr, nullptr); }

// Whether the context decodes ASTC LDR: OpenGL ES 3.2 (core), or GL_KHR_texture_compression_astc_ldr in the
// extension list (OpenGL ES 3.0/3.1, OpenGL ES 2.0, desktop GL). 'extensions' is the space separated list (glGetString),
// or nullptr when the caller reads glGetStringi: ask HasExtension for each name then.
bool ContextDecodesASTC(int esMajor, int esMinor, bool isES, const char *extensions);
bool HasExtension(const char *list, const char *name);

// --- sizes ------------------------------------------------------------------------------------------------------------

// blocks of a w x h level (whole blocks, 16 bytes each): ceil(w / f.x) * ceil(h / f.y) * 16
size_t LevelSize(int w, int h, Footprint f);
// levels [0, levels) of a w x h image, each half the one before (1 at least)
size_t ChainSize(int w, int h, int levels, Footprint f);
// the levels of a w x h image down to 1x1
int FullMipLevels(int w, int h);

// --- the launcher's settings --------------------------------------------------------------------------------------------

// The world textures' footprint (MOBILERPGPACK_ASTC_BLOCK)
Footprint WorldFootprint();
// The footprint of what is looked at 1:1 or is no colour at all: interface, fonts, normal maps. Always 4x4, the
// highest quality ASTC has; a larger block smears text and normals.
inline Footprint DetailFootprint() { return Footprint{4, 4}; }
// astcenc's preset (MOBILERPGPACK_ASTC_QUALITY), 0 fastest .. 3 thorough
int QualityLevel();
const char *QualityName();
// What the caches key the compressed data on, besides the data and the GL format (which names the footprint): the
// encoder's version, this interface's revision and the quality. Bump the revision in AstcTextures.cpp whenever the
// same input would give other blocks.
uint32_t EncoderRevision();
// one line for the engines' logs: "ASTC: astcenc 5.7.1 (NEON), world 6x6, interface 4x4, quality fast, 7 threads"
const char *Describe();

// --- compression ----------------------------------------------------------------------------------------------------

// One w x h image, rows 'pitch' bytes apart (0: w * 4), into LevelSize(w, h, f) bytes at 'out'. opaque: the alpha is
// taken as 255 whatever it holds (ignored for NormalXY). Any size: the edge blocks are padded by astcenc itself.
// False on an error (out of memory, a footprint that is none): the caller uploads something else then.
bool Encode(const uint8_t *pixels, int w, int h, size_t pitch, Order order, Footprint f, Content content, bool opaque,
            uint8_t *out);

// A mip chain: the image is level 0, each next level the 2x2 box filtered one before it (an odd edge's last texel
// counts twice), levels [0, levels) one after the other at 'out' (ChainSize bytes). levelOffsets (levels + 1 entries,
// may be null) gets where each level starts and the end.
bool EncodeChain(const uint8_t *pixels, int w, int h, size_t pitch, Order order, int levels, Footprint f,
                 Content content, bool opaque, uint8_t *out, size_t *levelOffsets = nullptr);

// An image whose transparency must survive (Content::ColorAlpha): compressed at the launcher's quality, decoded again
// with astcenc's decoder (what the GPU decodes) and every texel's alpha compared with the source's. Over maxAlphaError,
// compressed once more at "medium" (unless the launcher's quality is that or higher) and checked again. False when the
// alpha still misses by more, or on an error: the caller uploads the image uncompressed then. On Doom 64's 2626 PNG
// textures with alpha, 4x4: "fastest" missed by more than 16 in 38 of them, "medium" by 9 at most.
// alphaError (may be null) gets the largest alpha error of the blocks at 'out'; retried whether "medium" was needed.
// alphaFloor (0: none): every fully transparent texel (alpha 0) of the source must decode below it, whatever
// maxAlphaError allows - an alpha test or a discard at that threshold keeps the transparent texels out (a mip level's
// soft alpha may then be checked with a looser maxAlphaError). A texel crossing it counts as an error of 256.
bool EncodeCheckedAlpha(const uint8_t *pixels, int w, int h, size_t pitch, Order order, Footprint f, int maxAlphaError,
                        uint8_t *out, int *alphaError = nullptr, bool *retried = nullptr, int alphaFloor = 0);

// Whether every texel of the image has alpha 255
bool IsOpaque(const uint8_t *pixels, int w, int h, size_t pitch);

// The next mip level of an RGBA / BGRA image (2x2 box filter, the same as EncodeChain's): dst is max(1, w / 2) x
// max(1, h / 2), tightly packed
void Downsample(const uint8_t *src, int w, int h, size_t pitch, uint8_t *dst);

// --- memory --------------------------------------------------------------------------------------------------------------

// The codec contexts no compression is using and the scratch buffers given back (low memory, a level loaded).
// Returns the bytes freed, about.
size_t ReleaseMemory();

// The stats of the compressions since the last call: images, texels and the wall time spent in them
struct Stats {
    uint32_t images = 0;
    uint64_t texels = 0;
    double ms = 0;
};
Stats TakeStats();

}  // namespace astctex

#endif
