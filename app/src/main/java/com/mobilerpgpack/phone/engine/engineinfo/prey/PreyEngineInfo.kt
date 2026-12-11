package com.mobilerpgpack.phone.engine.engineinfo.prey

import com.mobilerpgpack.phone.engine.EngineTypes
import com.mobilerpgpack.phone.engine.engineinfo.sdl.SDL3EngineInfo
import com.sun.jna.Native
import org.koin.core.component.inject
import org.koin.core.qualifier.named
import java.io.File

// PREY (2006) on openPR06, the openQ4 engine with the PREY SDK's game code: arm64-v8a, armeabi-v7a, x86_64. Two
// renderer modules, the user's choice (PreyPreferencesStorage.useGLES3Renderer): PREY's own OpenGL ES 3.0 tile
// renderer (librenderer-gles_<arch>, GLSL ES 3.00, no gl4es) or the OpenGL one (librenderer-gl_<arch>: the ARB2 path)
// on gl4es ("OpenGL ES 2.0") or NG-GL4ES (OpenGL ES 3.x); ANGLE optional, frame pacing through Swappy. The engine
// opens its game and renderer modules (libgame_<arch>, librenderer-<gl|gles>_<arch>: arm64, arm32, x64) itself from
// the app's native library directory, the renderer by r_renderApi.
class PreyEngineInfo(mainEngineLib: String, allLibs: Array<String>) :
    SDL3EngineInfo(mainEngineLib, allLibs, EngineTypes.Prey) {
    private val preyPreferencesStorage by inject<PreyPreferencesStorage>(named(EngineTypes.Prey.name))

    override val pathToResource: String get() = preyPreferencesStorage.pathToPreyFolder.value!!
    override val commandLineParams get() = preyPreferencesStorage.preyCommandLineArgs.value!!
    override val gl4esShaderCacheFolderName = "prey_gl4es_cache"
    private val useGLES3Renderer get() = preyPreferencesStorage.useGLES3Renderer.value!!
    override val loadGL4ES get() = !useGLES3Renderer
    override val supportRenderChanges = true
    // the 16 MB openPR06 links its Windows executable with (/STACK:16777216): its renderer keeps a 1 MB gamma test
    // image on the stack of every 3D view, and the engine's _alloca paths size for desktop stacks
    override val mainThreadStackSize = 16L * 1024 * 1024

    // libopenpr06.so (android/src/opr06_launcher.cpp in the submodule): whether a menu is open (the menus are driven
    // by the mouse), whether the fire button sends Enter (text typed in the console or a text field, and a menu,
    // whose focused item the d-pad picks)
    private external fun MouseCursorCanBeDrawn() : Boolean
    private external fun AttackButtonIsEnter() : Boolean
    // the PREY folder (fs_basepath), the folder for the saves, the config and the logs (fs_savepath), and where the
    // game and renderer modules are
    private external fun setPathToResources(pathToResources: String)
    private external fun setPathToUserFolder(pathToUserFolder: String)
    private external fun setPathToNativeLibs(pathToNativeLibs: String)
    // with the on-screen controls the game reads only their virtual gamepad, without them the real pads
    private external fun updateOnScreenControlsState(onScreenControlsActive : Boolean)

    override fun onNativeLibrariesLoadedBeforeStart() {
        super.onNativeLibrariesLoadedBeforeStart()
        Native.register(PreyEngineInfo::class.java, mainLibraryName)
        setPathToResources(pathToResource)
        setPathToUserFolder("$pathToRootUserFolder${File.separator}$USER_FOLDER_NAME")
        setPathToNativeLibs(activity.applicationInfo.nativeLibraryDir)
        updateOnScreenControlsState(!preferencesStorage.hideScreenControls.value!!)
    }

    override fun isMouseShown() = MouseCursorCanBeDrawn()

    // r_renderApi is archived in the config: named at every start, both ways
    override fun buildCustomCommandLineArgs(): Collection<String> =
        listOf("+set", "r_renderApi", if (useGLES3Renderer) "gles" else "gl")

    override val attackButtonSendsEnter: Boolean get() = AttackButtonIsEnter()

    private companion object {
        const val USER_FOLDER_NAME = "openpr06"
    }
}
