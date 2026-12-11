set(ETCPACK_SOURCE_DIR "${CMAKE_CURRENT_SOURCE_DIR}/etcpak")

include_directories(${ETCPACK_SOURCE_DIR})

set(SOURCES "${ETCPACK_SOURCE_DIR}/bc7enc.cpp"
        "${ETCPACK_SOURCE_DIR}/bcdec.c"
        "${ETCPACK_SOURCE_DIR}/BlockData.cpp"
        "${ETCPACK_SOURCE_DIR}/ColorSpace.cpp"
        "${ETCPACK_SOURCE_DIR}/DataProvider.cpp"
        "${ETCPACK_SOURCE_DIR}/Debug.cpp"
        "${ETCPACK_SOURCE_DIR}/Decode.cpp"
        "${ETCPACK_SOURCE_DIR}/Dither.cpp"
        "${ETCPACK_SOURCE_DIR}/Error.cpp"
        "${ETCPACK_SOURCE_DIR}/mmap.cpp"
        "${ETCPACK_SOURCE_DIR}/ProcessDxtc.cpp"
        "${ETCPACK_SOURCE_DIR}/ProcessRGB.cpp"
        "${ETCPACK_SOURCE_DIR}/System.cpp"
        "${ETCPACK_SOURCE_DIR}/Tables.cpp"
        "${ETCPACK_SOURCE_DIR}/TaskDispatch.cpp"
        "${ETCPACK_SOURCE_DIR}/TextureHeader.cpp"
        "${ETCPACK_SOURCE_DIR}/Timing.cpp")

# etcpak's ETC2 encoders with each pixel's index chosen again against the decoder's clamped values (pure black and
# white kept exact): ProcessRGB.cpp's own CompressEtc2Rgb / CompressEtc2Rgba are compiled under other names, and
# Etc2ExactIndices.cpp, which calls them, takes theirs, so every engine's call gets it (Arx Libertatis, UZDoom,
# openPR06; they key their ETC2 caches on its revision)
set_source_files_properties("${ETCPACK_SOURCE_DIR}/ProcessRGB.cpp" PROPERTIES COMPILE_DEFINITIONS
        "CompressEtc2Rgb=etcpak_CompressEtc2Rgb;CompressEtc2Rgba=etcpak_CompressEtc2Rgba")
list(APPEND SOURCES "${CMAKE_CURRENT_SOURCE_DIR}/Etc2ExactIndices.cpp")

add_library(etcpak STATIC ${SOURCES})
