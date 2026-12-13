package com.mobilerpgpack.phone.engine.engineinfo.daikatana

import com.mobilerpgpack.phone.engine.engineinfo.utils.AstcTextureSettings
import com.mobilerpgpack.phone.utils.PreferencesStorage
import com.mobilerpgpack.phone.utils.sharesprefs.booleanPreferencesKey
import com.mobilerpgpack.phone.utils.sharesprefs.stringPreferencesKey

class DaikatanaPreferencesStorage : PreferencesStorage() {
    val pathToDaikatanaFolderPrefsKey = stringPreferencesKey("path_to_daikatana_folder")
    val daikatanaCommandLineArgsPrefsKey = stringPreferencesKey("daikatana_command_line_args")

    // the game's folder, the one with "data" in it: the game runs there and writes its saves and configs there,
    // like the Windows release in its install folder
    val pathToDaikatanaFolder = getStringValue(pathToDaikatanaFolderPrefsKey)
    val daikatanaCommandLineArgs = getStringValue(daikatanaCommandLineArgsPrefsKey)

    // The ASTC textures of the OpenGL ES 3.2 path (base/ref_gl/gl_astc.cpp, android/dk_astc.cpp): kept on disk or not
    // (in SDL's cache folder), their block size and quality (the OpenGL ES 2.0 path keeps its textures RGBA)
    val enableDaikatanaASTCTextureCachePrefsKey = booleanPreferencesKey("enable_astc_daikatana_texture_cache")
    val enableDaikatanaASTCTextureCache = getBooleanValue(enableDaikatanaASTCTextureCachePrefsKey, true)
    val daikatanaAstcTextureSettings by lazy { AstcTextureSettings(this, "daikatana") }
}
