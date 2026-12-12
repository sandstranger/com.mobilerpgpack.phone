package com.mobilerpgpack.phone.engine.engineinfo.uzdoom

import com.mobilerpgpack.phone.utils.PreferencesStorage
import com.mobilerpgpack.phone.utils.sharesprefs.booleanPreferencesKey
import com.mobilerpgpack.phone.utils.sharesprefs.enumPreferencesKey
import com.mobilerpgpack.phone.utils.sharesprefs.stringPreferencesKey

class UZDoomPreferenceStorage : PreferencesStorage() {
    val enableLightShadersPrefsKey = booleanPreferencesKey("enable_uzdoom_light_shaders")
    val pathToUZDoomIWadFilePrefsKey = stringPreferencesKey("path_to_uzdoom_iwad_file")
    val uZDoomCommandLineArgsPrefsKey = stringPreferencesKey("uzdoom_command_line_args")
    val uzDoomGLESVersionPrefsKey = stringPreferencesKey("uzdoom_modern_gles_version")
    val enableSpirvCrossPrefsKey = booleanPreferencesKey("enable_spirv_cross_for_shaders")
    val forceETC2TexturesPrefsKey = booleanPreferencesKey("uzdoom_force_etc2_textures")
    val enableETC2TextureCachePrefsKey = booleanPreferencesKey("uzdoom_enable_etc2_texture_cache")
    val uzDoomEngineVersionPrefsKey = enumPreferencesKey<UZDoomEngineVersions>(
        "uzdoom_engine_version")

    val enableSpirvCross = getBooleanValue(enableSpirvCrossPrefsKey, true);
    val pathToUZDoomIWadFile = getStringValue(pathToUZDoomIWadFilePrefsKey)
    val enableLightShaders = getBooleanValue(enableLightShadersPrefsKey)
    // the textures compressed to ETC2 (a quarter of the memory) on the OpenGL ES renderers, as the engine does by
    // default; the BC (DXT) images - Selaco's - become ETC2 anyway where the GPU has no DXT
    val forceETC2Textures = getBooleanValue(forceETC2TexturesPrefsKey, false)
    // the ETC2 transcodes kept on disk (etc2cache.cpp): an image is transcoded once, not at every load
    val enableETC2TextureCache = getBooleanValue(enableETC2TextureCachePrefsKey, true)
    val uzDoomGLESVersion = getStringValue(
        uzDoomGLESVersionPrefsKey,
        UZDoomGLESVersion.OpenGLES_3_0.toString()
    )
    val uZDoomCommandLineArgsString = getStringValue(uZDoomCommandLineArgsPrefsKey)
    val uzDoomEngineVersion= getEnumValue(uzDoomEngineVersionPrefsKey,
        UZDoomEngineVersions::class.java, UZDoomEngineVersions.Dev)
}