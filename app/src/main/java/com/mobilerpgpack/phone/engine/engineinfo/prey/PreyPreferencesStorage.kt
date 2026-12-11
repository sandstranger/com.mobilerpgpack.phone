package com.mobilerpgpack.phone.engine.engineinfo.prey

import com.mobilerpgpack.phone.utils.PreferencesStorage
import com.mobilerpgpack.phone.utils.sharesprefs.stringPreferencesKey

class PreyPreferencesStorage : PreferencesStorage() {
    val pathToPreyFolderPrefsKey = stringPreferencesKey("path_to_prey_folder")
    val preyCommandLineArgsPrefsKey = stringPreferencesKey("prey_command_line_args")

    // the game's folder, the one with "base" in it (fs_basepath): only read; the saves, the config and the logs go to
    // the launcher's user folder (openpr06)
    val pathToPreyFolder = getStringValue(pathToPreyFolderPrefsKey)
    val preyCommandLineArgs = getStringValue(preyCommandLineArgsPrefsKey)
}
