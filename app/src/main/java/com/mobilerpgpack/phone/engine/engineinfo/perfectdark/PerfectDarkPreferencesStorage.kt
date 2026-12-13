package com.mobilerpgpack.phone.engine.engineinfo.perfectdark

import com.mobilerpgpack.phone.engine.engineinfo.utils.AstcTextureSettings
import com.mobilerpgpack.phone.utils.PreferencesStorage
import com.mobilerpgpack.phone.utils.sharesprefs.booleanPreferencesKey
import com.mobilerpgpack.phone.utils.sharesprefs.enumPreferencesKey
import com.mobilerpgpack.phone.utils.sharesprefs.stringPreferencesKey

class PerfectDarkPreferencesStorage : PreferencesStorage() {
    val pathToNTSCRomPrefsKey = stringPreferencesKey("path_to_ntsc_rom")
    val pathToPalRomPrefsKey = stringPreferencesKey("path_to_pal_rom")
    val pathToJpnRomPrefsKey = stringPreferencesKey("path_to_jpn_rom")
    val skipIntroCutScenesPrefsKey = booleanPreferencesKey("skip_perfect_dark_intro")
    val romVersionPrefsKey = enumPreferencesKey<PerfectDarkRomVersions>("perfect_dark_rom_version")
    val enablePerfectDarkModsSupportPrefsKey =
        booleanPreferencesKey("enable_perfect_dark_roms_support")
    val pathToPerfectDarkModsFolderPrefsKey =
        stringPreferencesKey("path_to_perfect_dark_mods_folder")
    val commandLineArgsPrefsKey = stringPreferencesKey("perfect_dark_command_line_args")

    val commandLineArgs = getStringValue(commandLineArgsPrefsKey)
    val pathToNTSCRom = getStringValue(pathToNTSCRomPrefsKey)
    val pathToPalRom = getStringValue(pathToPalRomPrefsKey)
    val pathToJpnRom = getStringValue(pathToJpnRomPrefsKey)
    val pathToPerfectDarkModsFolder = getStringValue(pathToPerfectDarkModsFolderPrefsKey)
    val enablePerfectDarkModsSupport = getBooleanValue(enablePerfectDarkModsSupportPrefsKey, false)
    val skipIntroCutScenes = getBooleanValue(skipIntroCutScenesPrefsKey, true)
    val romVersion = getEnumValue(
        romVersionPrefsKey, PerfectDarkRomVersions::class.java,
        PerfectDarkRomVersions.DefaultRomType
    )

    // The ASTC textures (port/fast3d/gfx_astc.cpp, OpenGL ES 3.2): kept on disk or not (in SDL's cache folder), their
    // block size and quality
    val enablePerfectDarkASTCTextureCachePrefsKey = booleanPreferencesKey("enable_astc_perfect_dark_texture_cache")
    val enablePerfectDarkASTCTextureCache = getBooleanValue(enablePerfectDarkASTCTextureCachePrefsKey, true)
    val perfectDarkAstcTextureSettings by lazy { AstcTextureSettings(this, "perfect_dark") }
}