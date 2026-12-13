package com.mobilerpgpack.phone.engine.engineinfo.daikatana

import com.mobilerpgpack.phone.engine.EngineTypes
import com.mobilerpgpack.phone.engine.engineinfo.sdl.SDL3EngineInfo
import com.sun.jna.Native
import org.koin.core.component.inject
import org.koin.core.qualifier.named

// Daikatana (the restoration's v1.0 source): its fixed-function GL 2.1 renderer runs on gl4es ("OpenGL ES 2.0")
// or NG-GL4ES (OpenGL ES 3.x), ANGLE optional, frame pacing through Swappy. The game loads its own DLLs
// (physics, world, weapons, renderer, audio) from the APK's libraries.
class DaikatanaEngineInfo(mainEngineLib: String, allLibs: Array<String>) :
    SDL3EngineInfo(mainEngineLib, allLibs, EngineTypes.Daikatana) {
    private val daikatanaPreferencesStorage by inject<DaikatanaPreferencesStorage>(
        named(EngineTypes.Daikatana.name))

    override val pathToResource: String get() = daikatanaPreferencesStorage.pathToDaikatanaFolder.value!!
    override val commandLineParams get() = daikatanaPreferencesStorage.daikatanaCommandLineArgs.value!!
    override val gl4esShaderCacheFolderName = "daikatana_gl4es_cache"
    override val loadGL4ES = true
    override val supportRenderChanges = true

    // libdaikatana.so: whether a menu is open (the menus are driven by the mouse)
    private external fun MouseCursorCanBeDrawn() : Boolean
    // libdaikatana.so: whether text is typed (the console, the chat line, a menu's text field)
    private external fun AttackButtonIsEnter() : Boolean
    // libdk_platform.so (a dependency of the main library, found through it)
    private external fun setPathToResources(pathToResources: String)
    // with the on-screen controls the game reads only their virtual gamepad, without them the real pads
    private external fun updateOnScreenControlsState(onScreenControlsActive : Boolean)
    // libdk_platform.so: the frames the client draws, as many as the frame pacing settings' target (Swappy presents them)
    private external fun setTargetFPS(targetFPS : Int)
    // libdk_platform.so: the ASTC texture cache of the OpenGL ES 3.2 path on or off (its folder comes from SDL3:
    // SDL_GetAndroidCachePath, android/dk_astc.cpp); taken at the first texture
    private external fun setTextureCacheState(enableTextureCache : Boolean)

    override fun onNativeLibrariesLoadedBeforeStart() {
        super.onNativeLibrariesLoadedBeforeStart()
        // The ASTC block size and quality (process environment, read by AstcTextures at its first texture): first,
        // before any call into the engine, so setenv never races its getenv
        daikatanaPreferencesStorage.daikatanaAstcTextureSettings.applyToEnvironment()
        Native.register(DaikatanaEngineInfo::class.java, mainLibraryName)
        setPathToResources(pathToResource)
        updateOnScreenControlsState(!preferencesStorage.hideScreenControls.value!!)
        setTargetFPS(preferencesStorage.framePacingTargetFPS.value!!)
        setTextureCacheState(daikatanaPreferencesStorage.enableDaikatanaASTCTextureCache.value!!)
    }

    override fun isMouseShown() = MouseCursorCanBeDrawn()

    override val attackButtonSendsEnter: Boolean get() = AttackButtonIsEnter()
}
