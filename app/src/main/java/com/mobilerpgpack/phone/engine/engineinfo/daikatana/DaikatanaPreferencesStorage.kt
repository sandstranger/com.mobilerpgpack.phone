package com.mobilerpgpack.phone.engine.engineinfo.daikatana

import com.mobilerpgpack.phone.utils.PreferencesStorage
import com.mobilerpgpack.phone.utils.sharesprefs.stringPreferencesKey

class DaikatanaPreferencesStorage : PreferencesStorage() {
    val pathToDaikatanaFolderPrefsKey = stringPreferencesKey("path_to_daikatana_folder")
    val daikatanaCommandLineArgsPrefsKey = stringPreferencesKey("daikatana_command_line_args")

    // the game's folder, the one with "data" in it: the game runs there and writes its saves and configs there,
    // like the Windows release in its install folder
    val pathToDaikatanaFolder = getStringValue(pathToDaikatanaFolderPrefsKey)
    val daikatanaCommandLineArgs = getStringValue(daikatanaCommandLineArgsPrefsKey)
}
