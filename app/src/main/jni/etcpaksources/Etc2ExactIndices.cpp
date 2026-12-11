/*
 * etcpak's ETC2 encoders, with each pixel's index chosen again against the values the decoder makes of its block.
 *
 * etcpak picks a pixel's modifier by the luma of its difference from the block's base colour, unclamped: a black pixel
 * on a black base takes +2 as readily as -2, which the decoder clamps to the 0 it is. Pure black came out 2/255 and
 * pure white 253: unseen under an alpha blend, not under the blends that add the colour whatever the alpha - PREY's
 * crosshairs (gl_one_minus_dst_color, gl_one_minus_src_alpha) drew their transparent square grey once the gamma
 * lifted it, an additive sprite gets a haze. So after etcpak every pixel's colour index (individual, differential, T
 * and H blocks; planar ones have none) is chosen again against the block's clamped colours, and its EAC alpha index
 * against the block's clamped alphas, etcpak's kept on a tie: never worse, black and white exact wherever the block's
 * values reach them.
 *
 * etcpak's own CompressEtc2Rgb / CompressEtc2Rgba are compiled as etcpak_CompressEtc2Rgb / etcpak_CompressEtc2Rgba
 * (ProcessRGB.cpp's compile definitions in the CMakeLists that builds this): these take their names, so every caller
 * gets them. The same file is in the app's etcpak (app/src/main/jni/etcpaksources: Arx Libertatis, UZDoom, openPR06)
 * and in Classic-RBDOOM-3-BFG/neo/libs/etcpak-exact (its own etcpak, neo/libs/etcpak). The engines that keep ETC2 on
 * disk key it on this encoder's revision: bump theirs when what this makes changes.
 */
#include <stddef.h>
#include <stdint.h>

#include "ProcessRGB.hpp"

void etcpak_CompressEtc2Rgb( const uint32_t* src, uint64_t* dst, uint32_t blocks, size_t width, bool useHeuristics );
void etcpak_CompressEtc2Rgba( const uint32_t* src, uint64_t* dst, uint32_t blocks, size_t width, bool useHeuristics );

namespace
{

const int Modifiers[8][4] = { { 2, 8, -2, -8 }, { 5, 17, -5, -17 }, { 9, 29, -9, -29 }, { 13, 42, -13, -42 },
    { 18, 60, -18, -60 }, { 24, 80, -24, -80 }, { 33, 106, -33, -106 }, { 47, 183, -47, -183 } };
const int Distances[8] = { 3, 6, 11, 16, 23, 32, 41, 64 };
const int AlphaModifiers[16][8] = { { -3, -6, -9, -15, 2, 5, 8, 14 }, { -3, -7, -10, -13, 2, 6, 9, 12 },
    { -2, -5, -8, -13, 1, 4, 7, 12 }, { -2, -4, -6, -13, 1, 3, 5, 12 }, { -3, -6, -8, -12, 2, 5, 7, 11 },
    { -3, -7, -9, -11, 2, 6, 8, 10 }, { -4, -7, -8, -11, 3, 6, 7, 10 }, { -3, -5, -8, -11, 2, 4, 7, 10 },
    { -2, -6, -8, -10, 1, 5, 7, 9 }, { -2, -5, -8, -10, 1, 4, 7, 9 }, { -2, -4, -8, -10, 1, 3, 7, 9 },
    { -2, -5, -7, -10, 1, 4, 6, 9 }, { -3, -4, -7, -10, 2, 3, 6, 9 }, { -1, -2, -3, -10, 0, 1, 2, 9 },
    { -4, -6, -8, -9, 3, 5, 7, 8 }, { -3, -5, -7, -9, 2, 4, 6, 8 } };

inline int Clamp255( int v )
{
    return v < 0 ? 0 : ( v > 255 ? 255 : v );
}

inline int Extend4( int x )
{
    return ( x << 4 ) | x;
}

inline int Extend5( int x )
{
    return ( x << 3 ) | ( x >> 2 );
}

inline int Signed3( int x )
{
    return ( x & 4 ) != 0 ? x - 8 : x;
}

inline void SetColour( int* colour, int r, int g, int b )
{
    colour[0] = r;
    colour[1] = g;
    colour[2] = b;
}

inline void Offset( int* out, const int* colour, int by )
{
    for( int c = 0; c < 3; c++ )
    {
        out[c] = Clamp255( colour[c] + by );
    }
}

// The pixel (x, y) of a block's source: etcpak's pixels, B, G, R, A in memory, rowPixels apart
inline const uint8_t* Pixel( const uint8_t* source, size_t rowPixels, int x, int y )
{
    return source + ( (size_t)y * rowPixels + (size_t)x ) * 4;
}

// One ETC2 colour block (8 bytes in the GL order: big endian)
void RefineColour( uint8_t* block, const uint8_t* source, size_t rowPixels )
{
    const int b0 = block[0];
    const int b1 = block[1];
    const int b2 = block[2];
    const int b3 = block[3];
    const bool differential = ( b3 & 2 ) != 0;
    const bool flip = ( b3 & 1 ) != 0;

    // palette[subblock][index]: the colours the decoder makes (T and H blocks: one palette for the whole block)
    int palette[2][4][3];
    bool onePalette = false;
    int base1[3] = { 0, 0, 0 };
    int base2[3] = { 0, 0, 0 };
    if( !differential )
    {
        SetColour( base1, Extend4( b0 >> 4 ), Extend4( b1 >> 4 ), Extend4( b2 >> 4 ) );
        SetColour( base2, Extend4( b0 & 15 ), Extend4( b1 & 15 ), Extend4( b2 & 15 ) );
    }
    else
    {
        const int r = b0 >> 3;
        const int g = b1 >> 3;
        const int b = b2 >> 3;
        const int r2 = r + Signed3( b0 & 7 );
        const int g2 = g + Signed3( b1 & 7 );
        const int bl2 = b + Signed3( b2 & 7 );
        if( r2 < 0 || r2 > 31 )
        {
            // T: the first colour; the second one, and the second one +- the distance
            int c1[3];
            int c2[3];
            SetColour( c1, Extend4( ( ( ( b0 >> 3 ) & 3 ) << 2 ) | ( b0 & 3 ) ), Extend4( b1 >> 4 ), Extend4( b1 & 15 ) );
            SetColour( c2, Extend4( b2 >> 4 ), Extend4( b2 & 15 ), Extend4( b3 >> 4 ) );
            const int d = Distances[( ( ( b3 >> 2 ) & 3 ) << 1 ) | ( b3 & 1 )];
            Offset( palette[0][0], c1, 0 );
            Offset( palette[0][1], c2, d );
            Offset( palette[0][2], c2, 0 );
            Offset( palette[0][3], c2, -d );
            onePalette = true;
        }
        else if( g2 < 0 || g2 > 31 )
        {
            // H: both colours +- the distance, whose low bit is the colours' order
            const int r1 = ( b0 >> 3 ) & 15;
            const int g1 = ( ( b0 & 7 ) << 1 ) | ( ( b1 >> 4 ) & 1 );
            const int bb1 = ( b1 & 8 ) | ( ( b1 & 3 ) << 1 ) | ( b2 >> 7 );
            const int rr2 = ( b2 >> 3 ) & 15;
            const int gg2 = ( ( b2 & 7 ) << 1 ) | ( b3 >> 7 );
            const int bb2 = ( b3 >> 3 ) & 15;
            const int first = ( r1 << 8 ) | ( g1 << 4 ) | bb1;
            const int second = ( rr2 << 8 ) | ( gg2 << 4 ) | bb2;
            const int d = Distances[( b3 & 4 ) | ( ( b3 & 1 ) << 1 ) | ( first >= second ? 1 : 0 )];
            int c1[3];
            int c2[3];
            SetColour( c1, Extend4( r1 ), Extend4( g1 ), Extend4( bb1 ) );
            SetColour( c2, Extend4( rr2 ), Extend4( gg2 ), Extend4( bb2 ) );
            Offset( palette[0][0], c1, d );
            Offset( palette[0][1], c1, -d );
            Offset( palette[0][2], c2, d );
            Offset( palette[0][3], c2, -d );
            onePalette = true;
        }
        else if( bl2 < 0 || bl2 > 31 )
        {
            return;     // planar: a gradient, no indices
        }
        else
        {
            SetColour( base1, Extend5( r ), Extend5( g ), Extend5( b ) );
            SetColour( base2, Extend5( r2 ), Extend5( g2 ), Extend5( bl2 ) );
        }
    }
    if( !onePalette )
    {
        const int* table1 = Modifiers[( b3 >> 5 ) & 7];
        const int* table2 = Modifiers[( b3 >> 2 ) & 7];
        for( int i = 0; i < 4; i++ )
        {
            Offset( palette[0][i], base1, table1[i] );
            Offset( palette[1][i], base2, table2[i] );
        }
    }

    // the indices: pixel x * 4 + y's bit in the high (bytes 4, 5) and the low (bytes 6, 7) planes
    uint32_t high = ( (uint32_t)block[4] << 8 ) | block[5];
    uint32_t low = ( (uint32_t)block[6] << 8 ) | block[7];
    for( int x = 0; x < 4; x++ )
    {
        for( int y = 0; y < 4; y++ )
        {
            const int bit = x * 4 + y;
            const int sub = onePalette ? 0 : ( flip ? ( y >= 2 ? 1 : 0 ) : ( x >= 2 ? 1 : 0 ) );
            const uint8_t* pixel = Pixel( source, rowPixels, x, y );
            const int current = (int)( ( ( ( high >> bit ) & 1 ) << 1 ) | ( ( low >> bit ) & 1 ) );
            int best = current;
            int bestError = -1;
            for( int pass = 0; pass < 5; pass++ )
            {
                // etcpak's index first, so that a tie keeps it
                const int index = pass == 0 ? current : pass - 1;
                if( pass > 0 && index == current )
                {
                    continue;
                }
                const int dr = palette[sub][index][0] - pixel[2];
                const int dg = palette[sub][index][1] - pixel[1];
                const int db = palette[sub][index][2] - pixel[0];
                const int error = 38 * dr * dr + 76 * dg * dg + 14 * db * db;     // etcpak's luma weights
                if( bestError < 0 || error < bestError )
                {
                    bestError = error;
                    best = index;
                }
            }
            high = ( high & ~( 1u << bit ) ) | ( (uint32_t)( best >> 1 ) << bit );
            low = ( low & ~( 1u << bit ) ) | ( (uint32_t)( best & 1 ) << bit );
        }
    }
    block[4] = (uint8_t)( high >> 8 );
    block[5] = (uint8_t)high;
    block[6] = (uint8_t)( low >> 8 );
    block[7] = (uint8_t)low;
}

// One EAC alpha block (8 bytes in the GL order): the base, the multiplier and table, sixteen 3 bit indices
void RefineAlpha( uint8_t* block, const uint8_t* source, size_t rowPixels )
{
    const int base = block[0];
    const int multiplier = block[1] >> 4;
    if( multiplier == 0 )
    {
        return;     // every index gives the base
    }
    const int* table = AlphaModifiers[block[1] & 15];
    int values[8];
    for( int i = 0; i < 8; i++ )
    {
        values[i] = Clamp255( base + table[i] * multiplier );
    }
    uint64_t indices = 0;
    for( int i = 2; i < 8; i++ )
    {
        indices = ( indices << 8 ) | block[i];
    }
    for( int x = 0; x < 4; x++ )
    {
        for( int y = 0; y < 4; y++ )
        {
            const int shift = 45 - 3 * ( x * 4 + y );
            const int alpha = Pixel( source, rowPixels, x, y )[3];
            const int current = (int)( ( indices >> shift ) & 7 );
            int best = current;
            int bestError = ( values[current] - alpha ) * ( values[current] - alpha );
            for( int index = 0; index < 8; index++ )
            {
                const int error = ( values[index] - alpha ) * ( values[index] - alpha );
                if( error < bestError )
                {
                    bestError = error;
                    best = index;
                }
            }
            indices = ( indices & ~( (uint64_t)7 << shift ) ) | ( (uint64_t)best << shift );
        }
    }
    for( int i = 7; i >= 2; i-- )
    {
        block[i] = (uint8_t)indices;
        indices >>= 8;
    }
}

// The blocks as etcpak read them: width / 4 in a row of src, width the rows' stride; each of RGB8's 8 bytes or of
// RGBA8's 16 (the EAC alpha, then the colour)
void Refine( const uint32_t* src, uint64_t* dst, uint32_t blocks, size_t width, bool rgba )
{
    const size_t blocksWide = width / 4;
    if( blocksWide == 0 )
    {
        return;
    }
    const uint8_t* pixels = (const uint8_t*)src;
    uint8_t* out = (uint8_t*)dst;
    for( uint32_t index = 0; index < blocks; index++ )
    {
        const size_t bx = index % blocksWide;
        const size_t by = index / blocksWide;
        const uint8_t* source = pixels + ( by * 4 * width + bx * 4 ) * 4;
        if( rgba )
        {
            RefineAlpha( out + (size_t)index * 16, source, width );
            RefineColour( out + (size_t)index * 16 + 8, source, width );
        }
        else
        {
            RefineColour( out + (size_t)index * 8, source, width );
        }
    }
}

}

void CompressEtc2Rgb( const uint32_t* src, uint64_t* dst, uint32_t blocks, size_t width, bool useHeuristics )
{
    if( blocks == 0 )
    {
        return;
    }
    etcpak_CompressEtc2Rgb( src, dst, blocks, width, useHeuristics );
    Refine( src, dst, blocks, width, false );
}

void CompressEtc2Rgba( const uint32_t* src, uint64_t* dst, uint32_t blocks, size_t width, bool useHeuristics )
{
    if( blocks == 0 )
    {
        return;
    }
    etcpak_CompressEtc2Rgba( src, dst, blocks, width, useHeuristics );
    Refine( src, dst, blocks, width, true );
}
