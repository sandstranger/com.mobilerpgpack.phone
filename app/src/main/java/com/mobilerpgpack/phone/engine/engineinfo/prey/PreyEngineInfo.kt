package com.mobilerpgpack.phone.engine.engineinfo.prey

import com.mobilerpgpack.phone.engine.EngineTypes
import com.mobilerpgpack.phone.engine.engineinfo.sdl.SDL3EngineInfo
import com.sun.jna.Native
import org.koin.core.component.inject
import org.koin.core.qualifier.named
import java.io.File

// PREY (2006) on openPR06, the openQ4 engine with the PREY SDK's game code: arm64-v8a, armeabi-v7a, x86_64. Its
// renderer is PREY's own OpenGL ES 3.2 tile renderer (librenderer-gles_<arch>: GLSL ES 3.20, PREY's ARB programs
// rewritten, no gl4es), on the driver's EGL or ANGLE's, frame pacing through Swappy. The engine opens its game and
// renderer modules (libgame_<arch>, librenderer-gles_<arch>: arm64, arm32, x64) itself from the app's native library
// directory.
class PreyEngineInfo(mainEngineLib: String, allLibs: Array<String>) :
    SDL3EngineInfo(mainEngineLib, allLibs, EngineTypes.Prey) {
    private val preyPreferencesStorage by inject<PreyPreferencesStorage>(named(EngineTypes.Prey.name))

    override val pathToResource: String get() = preyPreferencesStorage.pathToPreyFolder.value!!
    override val commandLineParams get() = preyPreferencesStorage.preyCommandLineArgs.value!!
    override val loadGL4ES = false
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
    private external fun setTargetFPS(targetFPS : Int)

    override fun onNativeLibrariesLoadedBeforeStart() {
        super.onNativeLibrariesLoadedBeforeStart()
        // The ASTC block size and quality (process environment, read by AstcTextures at its first texture): first,
        // before any call into the engine, so setenv never races its getenv
        preyPreferencesStorage.astcTextureSettings.applyToEnvironment()
        Native.register(PreyEngineInfo::class.java, mainLibraryName)
        setPathToResources(pathToResource)
        setPathToUserFolder("$pathToRootUserFolder${File.separator}$USER_FOLDER_NAME")
        setPathToNativeLibs(activity.applicationInfo.nativeLibraryDir)
        updateOnScreenControlsState(!preferencesStorage.hideScreenControls.value!!)
        // the frames the engine makes, as many as the frame pacing settings' target (Swappy presents them)
        setTargetFPS(preferencesStorage.framePacingTargetFPS.value!!)
    }

    override fun isMouseShown() = MouseCursorCanBeDrawn()

    // r_renderApi is archived in the config (an older one may name the OpenGL module, gone from the app)
    override fun buildCustomCommandLineArgs(): Collection<String> = listOf("+set", "r_renderApi", "gles")

    override val attackButtonSendsEnter: Boolean get() = AttackButtonIsEnter()

    private companion object {
        const val USER_FOLDER_NAME = "openpr06"
    }
}
