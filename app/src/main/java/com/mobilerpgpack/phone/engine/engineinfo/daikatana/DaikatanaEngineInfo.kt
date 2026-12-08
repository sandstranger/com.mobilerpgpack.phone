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

    // libdk_platform.so (a dependency of the main library, found through it)
    private external fun setPathToResources(pathToResources: String)

    override fun onNativeLibrariesLoadedBeforeStart() {
        super.onNativeLibrariesLoadedBeforeStart()
        Native.register(DaikatanaEngineInfo::class.java, mainLibraryName)
        setPathToResources(pathToResource)
    }
}
