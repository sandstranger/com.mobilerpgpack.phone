package com.mobilerpgpack.phone.engine.engineinfo.utils

import android.system.Os
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.LiveData
import com.mobilerpgpack.phone.R
import com.mobilerpgpack.phone.ui.items.prefsitems.DrawHorizontalDivider
import com.mobilerpgpack.phone.ui.items.prefsitems.ListPreferenceItem
import com.mobilerpgpack.phone.utils.PreferencesStorage
import com.mobilerpgpack.phone.utils.sharesprefs.stringPreferencesKey

/**
 * The ASTC texture compression of an engine (Arx Libertatis, UZDoom, RBDOOM-3-BFG, openPR06, Doom 64, Wolfenstein RPG and
 * Doom II RPG): the block footprint of the world's textures and astc-encoder's quality preset, kept per engine (keys
 * "<prefix>_astc_block_size" and "<prefix>_astc_quality").
 *
 * The engines' shared encoder (app/src/main/jni/astcencsources/AstcTextures) reads them from the process environment
 * once, at its first use: [applyToEnvironment] sets them before the engine starts, so every native library of the
 * process (openPR06's renderer module too) sees the same values.
 */
class AstcTextureSettings(private val storage: PreferencesStorage, prefix: String) {
    val blockSizePrefsKey = stringPreferencesKey("${prefix}_astc_block_size")
    val qualityPrefsKey = stringPreferencesKey("${prefix}_astc_quality")

    val blockSize: LiveData<String> = storage.getStringValue(blockSizePrefsKey, DEFAULT_BLOCK_SIZE)
    val quality: LiveData<String> = storage.getStringValue(qualityPrefsKey, DEFAULT_QUALITY)

    fun setBlockSize(value: String) {
        if (value in BLOCK_SIZES) {
            storage.setStringValue(blockSizePrefsKey, value)
        }
    }

    fun setQuality(value: String) {
        if (value in QUALITIES) {
            storage.setStringValue(qualityPrefsKey, value)
        }
    }

    // Before the engine's native code runs (onNativeLibrariesLoadedBeforeStart)
    fun applyToEnvironment() {
        val block = blockSize.value?.takeIf { it in BLOCK_SIZES } ?: DEFAULT_BLOCK_SIZE
        val preset = quality.value?.takeIf { it in QUALITIES } ?: DEFAULT_QUALITY
        Os.setenv(BLOCK_SIZE_ENV, block, true)
        Os.setenv(QUALITY_ENV, preset, true)
    }

    companion object {
        // read by AstcTextures.cpp (GetSettings)
        const val BLOCK_SIZE_ENV = "MOBILERPGPACK_ASTC_BLOCK"
        const val QUALITY_ENV = "MOBILERPGPACK_ASTC_QUALITY"

        // the 14 standard 2D ASTC LDR footprints (8 bits a texel at 4x4 down to 0.89 at 12x12)
        val BLOCK_SIZES = listOf("4x4", "5x4", "5x5", "6x5", "6x6", "8x5", "8x6", "8x8",
            "10x5", "10x6", "10x8", "10x10", "12x10", "12x12")
        // astc-encoder's presets, the fastest first
        val QUALITIES = listOf("fastest", "fast", "medium", "thorough")

        const val DEFAULT_BLOCK_SIZE = "4x4"
        // (45.0 dB at 4x4 on the 17 test images; "fast" gives 45.9 dB at 1.5 times the first load)
        const val DEFAULT_QUALITY = "fastest"
    }
}

/** The two settings of [AstcTextureSettings], a divider between them and none after (what follows brings its own). */
@Composable
fun AstcTextureSettingsItems(settings: AstcTextureSettings) {
    ListPreferenceItem(
        stringResource(R.string.astc_block_size),
        settings.blockSize,
        AstcTextureSettings.BLOCK_SIZES
    ) {
        settings.setBlockSize(it)
    }
    DrawHorizontalDivider()
    ListPreferenceItem(
        stringResource(R.string.astc_quality),
        settings.quality,
        AstcTextureSettings.QUALITIES
    ) {
        settings.setQuality(it)
    }
}
