package com.mobilerpgpack.phone.engine.engineinfo.perfectdark

import androidx.activity.ComponentActivity
import com.mobilerpgpack.phone.engine.EngineTypes
import com.mobilerpgpack.phone.engine.engineinfo.sdl.SDL3EngineInfo
import com.mobilerpgpack.phone.utils.PreferencesStorage
import com.sun.jna.Native
import org.koin.core.component.get
import org.koin.core.component.inject
import org.koin.core.parameter.parametersOf
import org.koin.core.qualifier.named
import java.io.File
import kotlin.collections.contains

class PerfectDarkEngineInfo : SDL3EngineInfo
    ("", emptyArray(), EngineTypes.PerfectDark) {
    private val homeDirectory : File by inject { parametersOf(PERFECT_DARK_FOLDER_NAME) }
    private val savesDirectory : File by inject { parametersOf(PERFECT_DARK_FOLDER_NAME +
            File.separator + SAVE_FOLDER_NAME) }
    private val perfectDarkPreferencesStorage : PerfectDarkPreferencesStorage by inject (
        named(EngineTypes.PerfectDark.name))
    private val pathToModsDirectory by lazy {
        if (perfectDarkPreferencesStorage.enablePerfectDarkModsSupport.value!!) perfectDarkPreferencesStorage
            .pathToPerfectDarkModsFolder.value!! else ""
    }
    private val romVersion get() = perfectDarkPreferencesStorage.romVersion.value!!

    override val preferencesStorage: PreferencesStorage get() = perfectDarkPreferencesStorage
    override val commandLineParams by lazy { perfectDarkPreferencesStorage.commandLineArgs.value!! }
    override val requiredResourceExtensions = listOf(".z64", ".Z64")
    override val mainLibraryName: String by lazy { romVersion.mainLibraryName }
    override val nativeLibraries by lazy {
        mutableListOf<String>().run {
            this += super.nativeLibraries
            this += get<Array<String>> (named(romVersion.name))
            toTypedArray()
        }
    }
    override val pathToResource get() =
        when (romVersion) {
            PerfectDarkRomVersions.NTSC -> perfectDarkPreferencesStorage.pathToNTSCRom.value!!
            PerfectDarkRomVersions.PAL -> perfectDarkPreferencesStorage.pathToPalRom.value!!
            PerfectDarkRomVersions.JPN -> perfectDarkPreferencesStorage.pathToJpnRom.value!!
        }
    override val loadGL4ES = false

    private external fun setPathToHomeDirectory (pathToHomeDirectory : String)
    private external fun setTargetFPS (targetFPS : Int)
    // port/fast3d/gfx_astc.cpp: the ASTC texture cache on or off (its folder comes from SDL3:
    // SDL_GetAndroidCachePath); taken at the first texture
    private external fun setTextureCacheState (enableTextureCache : Boolean)

    override fun initialize(activity: ComponentActivity) {
        super.initialize(activity)
        homeDirectory.mkdirs()
        savesDirectory.mkdirs()
    }

    override fun onNativeLibrariesLoadedBeforeStart() {
        super.onNativeLibrariesLoadedBeforeStart()
        // The ASTC block size and quality (process environment, read by AstcTextures at its first texture): first,
        // before any call into the engine, so setenv never races its getenv
        perfectDarkPreferencesStorage.perfectDarkAstcTextureSettings.applyToEnvironment()
        Native.register(PerfectDarkEngineInfo::class.java, mainLibraryName)
        setPathToHomeDirectory(homeDirectory.absolutePath)
        setTargetFPS(preferencesStorage.framePacingTargetFPS.value!!)
        setTextureCacheState(perfectDarkPreferencesStorage.enablePerfectDarkASTCTextureCache.value!!)
    }

    override fun buildCustomCommandLineArgs () : Collection<String>{
        return mutableListOf<String>().apply{
            val pathToRom = pathToResource
            if (pathToRom.isNotEmpty() && File(pathToRom).exists()){
                this +=ROM_FILE_COMMAND
                this +=pathToRom
            }

            this +=PORTABLE_COMMAND

            val enableMods = perfectDarkPreferencesStorage.enablePerfectDarkModsSupport.value!!
                    && pathToModsDirectory.isNotEmpty() && File(pathToModsDirectory).exists()

            if (enableMods){
                this += MODS_DIR_COMMAND
                this += pathToModsDirectory
            }

            this += BASE_DIR_COMMAND
            this += homeDirectory.absolutePath

            this += SAVE_DIR_COMMAND
            this += savesDirectory.absolutePath

            if (perfectDarkPreferencesStorage.skipIntroCutScenes.value!!){
                this += SKIP_INTROS_COMMAND
            }

            // "+" made a new list that was dropped: --gl-version went without its value (the engine took the
            // next argument for it, or tried the desktop GL contexts first)
            this += GL_VERSION_COMMAND
            this += OPENGL_ES_3_0_VERSION
        }
    }

    private companion object{
        private const val OPENGL_ES_3_0_VERSION = "3.0es"
        private const val GL_VERSION_COMMAND = "--gl-version"
        private const val SKIP_INTROS_COMMAND = "--skip-intro"
        private const val PORTABLE_COMMAND = "--portable"
        private const val ROM_FILE_COMMAND = "--rom-file"
        private const val BASE_DIR_COMMAND = "--basedir"
        private const val SAVE_DIR_COMMAND = "--savedir"
        private const val MODS_DIR_COMMAND = "--moddir"
        private const val PERFECT_DARK_FOLDER_NAME = "perfect_dark"
        private const val SAVE_FOLDER_NAME = "saves"
    }
}