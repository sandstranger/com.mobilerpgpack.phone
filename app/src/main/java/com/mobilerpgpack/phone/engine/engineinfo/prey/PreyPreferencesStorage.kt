package com.mobilerpgpack.phone.engine.engineinfo.prey

import com.mobilerpgpack.phone.utils.PreferencesStorage
import com.mobilerpgpack.phone.utils.sharesprefs.booleanPreferencesKey
import com.mobilerpgpack.phone.utils.sharesprefs.stringPreferencesKey

class PreyPreferencesStorage : PreferencesStorage() {
    val pathToPreyFolderPrefsKey = stringPreferencesKey("path_to_prey_folder")
    val preyCommandLineArgsPrefsKey = stringPreferencesKey("prey_command_line_args")
    val useGLES3RendererPrefsKey = booleanPreferencesKey("prey_use_gles3_renderer")

    // the game's folder, the one with "base" in it (fs_basepath): only read; the saves, the config and the logs go to
    // the launcher's user folder (openpr06)
    val pathToPreyFolder = getStringValue(pathToPreyFolderPrefsKey)
    val preyCommandLineArgs = getStringValue(preyCommandLineArgsPrefsKey)
    // PREY's own OpenGL ES 3.0 tile renderer (librenderer-gles_<arch>, android/GLES3_RENDERER.md in openPR06) on the
    // driver's EGL or ANGLE's; off: the OpenGL renderer module (librenderer-gl_<arch>) on gl4es / NG-GL4ES. Off by
    // default until it draws everything the GL module does
    val useGLES3Renderer = getBooleanValue(useGLES3RendererPrefsKey, false)
}
