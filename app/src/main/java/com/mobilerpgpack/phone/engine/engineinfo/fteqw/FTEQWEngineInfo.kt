package com.mobilerpgpack.phone.engine.engineinfo.fteqw

import androidx.activity.ComponentActivity
import com.mobilerpgpack.phone.engine.EngineTypes
import com.mobilerpgpack.phone.engine.engineinfo.sdl.SDL3EngineInfo
import com.mobilerpgpack.phone.main.FTEQW_MAIN_ENGINE_LIB
import com.sun.jna.Native
import org.koin.core.component.get
import org.koin.core.component.inject
import org.koin.core.parameter.parametersOf
import org.koin.core.qualifier.named
import java.io.File
import kotlin.collections.contains

class FTEQWEngineInfo : SDL3EngineInfo( EngineTypes.FTEQW){

    private val homeDirFile : File by inject { parametersOf(FTEQW_CONFIGS_DIR) }

    private val gameType get() = fteQWPrefsStorage.activeFTEQWGame.value!!

    private val fteQWPrefsStorage : FTEQWPreferencesStorage by inject (named(EngineTypes.FTEQW.name))

    private val quake2GameType get() = preferencesStorage.quake2GameType.value!!

    private val pathToModsDirectory : String get() {
        return when (gameType) {
            FTEQWGames.Quake -> fteQWPrefsStorage.pathToQuake1ModsDir.value!!
            FTEQWGames.Quake2 -> fteQWPrefsStorage.pathToQuake2ModsDir.value!!
            FTEQWGames.Hexen2 -> fteQWPrefsStorage.pathToHexen2ModsDir.value!!
            FTEQWGames.CustomGame -> fteQWPrefsStorage.pathToCustomGameModsDir.value!!
        }
    }

    private val pathToBaseGameDirectory : String get() {
        return when (gameType) {
            FTEQWGames.Quake -> fteQWPrefsStorage.pathToQuake1BaseDir.value!!
            FTEQWGames.Quake2 -> fteQWPrefsStorage.pathToQuake2BaseDir.value!!
            FTEQWGames.Hexen2 -> fteQWPrefsStorage.pathToHexen2BaseDir.value!!
            FTEQWGames.CustomGame -> fteQWPrefsStorage.pathToCustomGameBaseDir.value!!
        }
    }

    private val pathToManifest : String get() {
        return when (gameType) {
            FTEQWGames.Quake -> fteQWPrefsStorage.pathToQuake1Manifest.value!!
            FTEQWGames.Quake2 -> fteQWPrefsStorage.pathToQuake2Manifest.value!!
            FTEQWGames.Hexen2 -> fteQWPrefsStorage.pathToHexen2Manifest.value!!
            FTEQWGames.CustomGame -> fteQWPrefsStorage.pathToCustomGameManifest.value!!
        }
    }

    override val mainLibraryName: String = FTEQW_MAIN_ENGINE_LIB

    override val supportRenderChanges = true

    override val nativeLibraries: Array<String> by lazy {
        mutableListOf<String>().run {
            this += super.nativeLibraries
            this += get <Array<String>>(named(preferencesStorage.quake2GameType.value!!.name))
            toTypedArray()
        }
    }

    override val mouseButtonsEventsCanBeInvoked = false

    override val loadGL4ES = false

    override val preferencesStorage get() = fteQWPrefsStorage

    override val commandLineParams: String get() = fteQWPrefsStorage.commandLineArgs.value!!

    override val useGyroscope: Boolean get() = !needToInvokeMouseButtonsEvents()

    override val pathToResource : String get() {
        return when (gameType) {
            FTEQWGames.Quake -> fteQWPrefsStorage.pathToQuake1.value!!
            FTEQWGames.Quake2 -> fteQWPrefsStorage.pathToQuake2.value!!
            FTEQWGames.Hexen2 -> fteQWPrefsStorage.pathToHexen2.value!!
            FTEQWGames.CustomGame -> fteQWPrefsStorage.pathToCustomGame.value!!
        }
    }

    val attackWithLeftMouseButton : Boolean get() = gameType.attackWithLeftMouseButton

    // a menu (engine, menuqc) or a csqc interface is driving the mouse cursor
    val menuUsesMouse : Boolean get() = needToInvokeMouseButtonsEvents()

    private external fun setPathsToResources (pathToHomeDirectory : String, pathToBaseDirectory : String,
                                              dllDefaultPath : String)
    private external fun setUIScale (uiScale : Float)
    private external fun setQuake2LibraryName (targetLibraryName : String)
    private external fun setTargetFPS(targetFPS : Int)
    // native C ABI in libftedroid (engine/gl/gl_shadercache.c): where linked GLSL program binaries are kept.
    // Must be set before the renderer starts; no GL work happens in it.
    private external fun FTE_SetShaderCacheDirectory(path : String)
    // libftedroid (engine/client/image_astcenc.cpp): the ASTC texture cache of the OpenGL ES 3.2 renderer on or off, and
    // its folder; taken at the first texture
    private external fun setTextureCacheData (enableTextureCache : Boolean, pathToTextureCacheDir : String)

    override fun initialize(activity: ComponentActivity) {
        super.initialize(activity)
        if (!homeDirFile.exists()){
            homeDirFile.mkdirs()
        }
    }

    override fun onNativeLibrariesLoadedBeforeStart() {
        super.onNativeLibrariesLoadedBeforeStart()
        // The ASTC block size and quality (process environment, read by AstcTextures at its first texture): first,
        // before any call into the engine, so setenv never races its getenv
        fteQWPrefsStorage.fteqwAstcTextureSettings.applyToEnvironment()
        Native.register(FTEQWEngineInfo::class.java, mainLibraryName)
        setPathsToResources(homeDirFile.absolutePath,pathToBaseGameDirectory,
            activity.applicationInfo.nativeLibraryDir)
        preferencesStorage.apply {
            setUIScale(fteqwUIScale.value!!)
            setTargetFPS(framePacingTargetFPS.value!!)
        }
        // the code cache dir is emptied by Android on every app update, which is exactly when the
        // generated GLSL changes; the engine also keys every binary on the GL driver and build.
        File(activity.codeCacheDir, SHADER_CACHE_DIR).also {
            if (!it.exists()) {
                it.mkdirs()
            }
            FTE_SetShaderCacheDirectory(it.absolutePath)
        }
        // the ASTC textures of the OpenGL ES 3.2 renderer, in the app's cache folder
        File(activity.cacheDir, ASTC_TEXTURE_CACHE_DIR).also {
            it.mkdirs()
            setTextureCacheData(fteQWPrefsStorage.enableFTEQWASTCTextureCache.value!!, it.absolutePath)
        }
        setQuake2LibraryName(getQuake2NativeLibraryName() + ".so")
    }

    override fun buildCustomCommandLineArgs () : Collection<String>{
        return mutableListOf<String>().apply {
            this += HOME_DIR_COMMAND
            this += homeDirFile.absolutePath

            val pathToResources = pathToResource

            if (pathToResources.isNotEmpty() && File(pathToResources).exists()){
                this += BASE_DIR_COMMAND
                this += pathToResources
            }

            val quake2GameType = preferencesStorage.quake2GameType.value!!

            if (gameType == FTEQWGames.Quake2 &&
                quake2GameType != Quake2Games.Quake2 && quake2GameType.isPathToGameDirectoryExists()){
                this += BASE_GAME_COMMAND
                this += quake2GameType.directoryName
            }
            else if (pathToBaseGameDirectory.isNotEmpty()) {
                File(pathToBaseGameDirectory).also {
                    if (it.exists()){
                        this += BASE_GAME_COMMAND
                        this += it.name
                    }
                }
            }

            // before the mods directory: the engine searches the last -game first
            if (gameType == FTEQWGames.CustomGame) {
                val customGameName = fteQWPrefsStorage.customGameName.value!!.trim()

                if (customGameName.isNotEmpty()) {
                    this += GAME_COMMAND
                    this += customGameName
                }
            }

            val pathToModsDirectory = pathToModsDirectory

            if (pathToModsDirectory.isNotEmpty() && pathToModsDirectory.startsWith(pathToResource)) {
                File(pathToModsDirectory).also {
                    if (preferencesStorage.enableFTEQWModsSupport.value!! &&
                        it.exists()
                    ) {
                        this += GAME_COMMAND
                        this += it.name
                    }
                }
            }

            val pathToManifest = pathToManifest

            // the manifest switch turned off still ran the game from the manifest picked before
            if (fteQWPrefsStorage.enableManifestSupport.value!! &&
                pathToManifest.isNotEmpty() && pathToManifest.startsWith(pathToResource)) {
                File(pathToManifest).also {
                    if (it.exists()){
                        this += MANIFEST_COMMAND
                        this += it.name
                    }
                }
            }

            if (gameType.commandLineArg.isNotEmpty()) {
                this += gameType.commandLineArg
            }
        }
    }

    private fun Quake2Games.isPathToGameDirectoryExists () =
        File(pathToResource + File.separator + directoryName).exists()

    private fun getQuake2NativeLibraryName () : String {
        return quake2GameType.run {
            if (this != Quake2Games.Quake2 && this.isPathToGameDirectoryExists()) this.nativeLibraryName else
                Quake2Games.Quake2.nativeLibraryName
        }
    }

    private companion object {
        private const val HOME_DIR_COMMAND = "-homedir"
        private const val BASE_DIR_COMMAND = "-basedir"
        private const val BASE_GAME_COMMAND = "-basegame"
        private const val GAME_COMMAND = "-game"
        private const val MANIFEST_COMMAND = "-manifest"
        private const val FTEQW_CONFIGS_DIR = "FTEQW"
        private const val SHADER_CACHE_DIR = "fteqw_glsl_cache"
        private const val ASTC_TEXTURE_CACHE_DIR = "fteqw_astc_texture_cache"
    }
}