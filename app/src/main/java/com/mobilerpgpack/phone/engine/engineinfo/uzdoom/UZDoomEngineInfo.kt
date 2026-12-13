package com.mobilerpgpack.phone.engine.engineinfo.uzdoom

import android.os.Build
import android.system.Os
import androidx.activity.ComponentActivity
import com.mobilerpgpack.phone.engine.EngineTypes
import com.mobilerpgpack.phone.engine.engineinfo.sdl.SDL3EngineInfo
import com.mobilerpgpack.phone.engine.engineinfo.utils.Mod
import com.mobilerpgpack.phone.engine.engineinfo.utils.UZDoomModsModel
import com.mobilerpgpack.phone.engine.engineinfo.utils.behFileCanBeUsed
import com.mobilerpgpack.phone.engine.engineinfo.utils.dehFileCanBeUsed
import com.mobilerpgpack.phone.engine.engineinfo.utils.modsCanBeUsed
import com.mobilerpgpack.phone.engine.engineinfo.utils.playingRecordsFileCanBeUsed
import com.mobilerpgpack.phone.engine.engineinfo.utils.xlatFileCanBeUsed
import com.sun.jna.Native
import org.koin.core.component.get
import org.koin.core.component.inject
import org.koin.core.qualifier.named
import java.io.File
import kotlin.collections.contains

class UZDoomEngineInfo: SDL3EngineInfo(activeEngineType = EngineTypes.UZDoom) {
    private val allNativeLibraries : Array<String> by lazy { get (named(UZDoomEngineVersions.Dev.name)) }
    private val mainNativeLibrary : String by lazy { get (named(UZDoomEngineVersions.Dev.name)) }
    private val modsModel : UZDoomModsModel by inject (named(EngineTypes.UZDoom.toString()))
    private val uzDoomViewModel : UZDoomComposeSettingsViewModel by inject ()
    private val uzDoomCacheFolder : File by lazy {
        File(activity.cacheDir, "dev_uzdoom_cache")
    }
    // the ASTC chains of the BC/uncompressed textures (astccache.cpp), in the app's cache folder
    private val astcTextureCacheFolder : File by lazy {
        File(activity.cacheDir, ASTC_TEXTURE_CACHE_FOLDER_NAME)
    }
    private val pathToUZDoomUserFolder by lazy{
        super.pathToRootUserFolder + File.separator + DEV_GZDOOM_USER_FOLDER_NAME
    }
    private val enableLightShaders get() = preferencesStorage.enableLightShaders.value!!
    private val pathToUZDoomConfigsFile by lazy { pathToUZDoomUserFolder + File.separator + "uzdoom.ini" }

    override val preferencesStorage by inject <UZDoomPreferenceStorage>(named(
        EngineTypes.UZDoom.toString()))
    override val commandLineParams: String get() = preferencesStorage.uZDoomCommandLineArgsString.value!!
    override val mainLibraryName: String get() = mainNativeLibrary
    override val nativeLibraries get() = allNativeLibraries
    override val pathToResource get() = preferencesStorage.pathToUZDoomIWadFile.value!!
    override val requiredResourceExtensions = listOf(".wad", ".WAD", ".pk3",
        ".PK3", ".ipk3",".IPK3")
    override val loadGL4ES = false

    private external fun UpdateGLLiteShaderState(enableLightShaders : Boolean)
    private external fun UpdateHarmGLESVersion(glesVersion : Int)
    private external fun setPathsToFolders (pathToUserFolder : String, pathToCacheFolder : String)
    private external fun UpdateUseOpenGLESState(useOpenGLES : Boolean)
    private external fun setSpirvCrossState(enableSpirvCross : Boolean)
    private external fun setTargetFPS (targetFPS : Int)
    private external fun UZDoom_SetShaderCacheDirectory(path: String)
    // the uncompressed textures forced to ASTC or not (astccache.cpp); the BC (DXT) images are always transcoded to ASTC
    private external fun setForceASTCTextures(enable: Boolean)
    // the ASTC texture cache on or off, and its folder (astccache.cpp); taken at the first cached texture
    private external fun setTextureCacheData(enableTextureCache: Boolean, pathToTextureCacheDir: String)

    override fun initialize(activity: ComponentActivity) {
        super.initialize(activity)
        File(pathToUZDoomUserFolder, "config").mkdirs()
        File(pathToUZDoomUserFolder, "share").mkdirs()
        File(uzDoomCacheFolder, "uzdoom_cache").mkdirs()
        removeOldETC2TextureCaches()
        astcTextureCacheFolder.mkdirs()
    }

    // The ETC2 transcodes of the builds before ASTC (the launcher's folder, and the engine's own one before that):
    // nothing reads them any more: up to gl_texture_etc2_cache_mb (4 GB) of files, deleted in the background
    private fun removeOldETC2TextureCaches() {
        val oldFolders = listOf(File(activity.cacheDir, OLD_ETC2_TEXTURE_CACHE_FOLDER_NAME),
            File(uzDoomCacheFolder, OLD_ENGINE_ETC2_TEXTURE_CACHE_SUBPATH)).filter { it.exists() }
        if (oldFolders.isNotEmpty()) {
            Thread { oldFolders.forEach { it.deleteRecursively() } }.start()
        }
    }

    override fun onNativeLibrariesLoadedBeforeStart() {
        super.onNativeLibrariesLoadedBeforeStart()
        // The ASTC block size and quality (process environment, read by AstcTextures at its first texture): first,
        // before any call into the engine, so setenv never races its getenv
        preferencesStorage.astcTextureSettings.applyToEnvironment()
        val storedGLESVersion = preferencesStorage.uzDoomGLESVersion.value
        val glesVersionEnum = UZDoomGLESVersion.fromStoredName(storedGLESVersion)
        if (storedGLESVersion != glesVersionEnum.name) {
            // e.g. the removed "OpenGLES_3_2": store the version that is actually used
            preferencesStorage.setStringValue(preferencesStorage.uzDoomGLESVersionPrefsKey, glesVersionEnum.name)
        }
        val glesVersion = glesVersionEnum.value
        Native.register(UZDoomEngineInfo::class.java, mainLibraryName)
        UpdateHarmGLESVersion(glesVersion)
        UpdateGLLiteShaderState(enableLightShaders)
        setPathsToFolders(pathToUZDoomUserFolder,
            uzDoomCacheFolder.absolutePath)
        UpdateUseOpenGLESState(uzDoomViewModel.renderAPI == UZDoomRenderAPI.OpenGLES)
        if (modsModel.modsCanBeUsed && SelacoIWad.isSelaco(pathToResource)) {
            uzDoomViewModel.enableSelacoMods()
        }
        setSpirvCrossState(true)
        // Driver-specific program binaries: codeCacheDir is wiped by Android on app updates.
        UZDoom_SetShaderCacheDirectory(File(activity.codeCacheDir, "uzdoom_program_cache").absolutePath)
        preferencesStorage.apply {
            setTargetFPS(framePacingTargetFPS.value!!)
            setForceASTCTextures(forceASTCTextures.value!!)
            setTextureCacheData(enableASTCTextureCache.value!!, astcTextureCacheFolder.absolutePath)
        }
    }

    override fun buildCustomCommandLineArgs () : Collection<String>{
        return mutableListOf<String>().also {
            val pathToWadFile = preferencesStorage.pathToUZDoomIWadFile.value!!
            if (pathToWadFile.isNotEmpty() && File(pathToWadFile).exists()) {
                it += IWAD_COMMAND
                it += pathToWadFile
            }

            it += CONFIG_FILE_COMMAND
            it += pathToUZDoomConfigsFile

            it += SAVE_DIR_COMMAND
            it += pathToUZDoomUserFolder

            if (modsModel.modsCanBeUsed) {
                it += FILE_COMMAND

                modsModel.mods.forEach { mod: Mod ->
                    val pathToMod = mod.pathToMod.value
                    if (!pathToMod.isNullOrEmpty() && File(pathToMod).exists()) {
                        it += pathToMod
                    }
                }
            }

            if (modsModel.playingRecordsFileCanBeUsed) {
                it += PLAY_DEMO_COMMAND
                it += modsModel.pathToDemoFile.value!!
            }

            if (modsModel.xlatFileCanBeUsed) {
                it += XLAT_FILE_COMMAND
                it += modsModel.pathToXLatFile.value!!
            }

            if (modsModel.dehFileCanBeUsed) {
                it += DEH_COMMAND
                it += modsModel.pathToDehFile.value!!
            }

            if (modsModel.behFileCanBeUsed) {
                it += BEH_COMMAND
                it += modsModel.pathToBehFile.value!!
            }
        }
    }

    companion object {
        private const val IWAD_COMMAND = "-iwad"
        private const val FILE_COMMAND = "-file"
        private const val PLAY_DEMO_COMMAND = "-playdemo"
        private const val XLAT_FILE_COMMAND = "-xlat"
        private const val CONFIG_FILE_COMMAND = "-config"
        private const val SAVE_DIR_COMMAND = "-savedir"
        private const val DEH_COMMAND = "-deh"
        private const val BEH_COMMAND = "-bex"
        private const val ASTC_TEXTURE_CACHE_FOLDER_NAME = "uzdoom_astc_texture_cache"
        // the ETC2 caches of the builds before ASTC: the launcher's folder, and the engine's own (M_GetCachePath(true)
        // + "/etc2cache" with the cache folder given by setPathsToFolders) before that
        private const val OLD_ETC2_TEXTURE_CACHE_FOLDER_NAME = "uzdoom_etc2_texture_cache"
        private const val OLD_ENGINE_ETC2_TEXTURE_CACHE_SUBPATH = "uzdoom_cache/doom/etc2cache"

        const val DEV_GZDOOM_USER_FOLDER_NAME = "uzdoom_dev"
        const val LEGACY_GZDOOM_USER_FOLDER_NAME = "uzdoom"
    }
}