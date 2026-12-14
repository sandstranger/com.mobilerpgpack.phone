package com.mobilerpgpack.phone.engine.engineinfo.arxlibertatis

import com.mobilerpgpack.phone.engine.engineinfo.utils.AstcTextureSettings
import com.mobilerpgpack.phone.utils.PreferencesStorage
import com.mobilerpgpack.phone.utils.sharesprefs.stringPreferencesKey

class ArxLibertatisPreferenceStorage : PreferencesStorage() {
    val pathToArxFatalisFolderPrefsKey = stringPreferencesKey("path_to_arx_fatalis_folder")
    val arxLibertatisCommandLineArgsPrefsKey = stringPreferencesKey("arx_fatalis_command_line_args")

    // the block size and quality of the file textures' ASTC (GLTexture.cpp; always compressed)
    val astcTextureSettings = AstcTextureSettings(this, "arx_libertatis")
    val pathToArxFatalisFolder = getStringValue(pathToArxFatalisFolderPrefsKey)
    val arxLibertatisCommandLineArgs = getStringValue(arxLibertatisCommandLineArgsPrefsKey)
}
