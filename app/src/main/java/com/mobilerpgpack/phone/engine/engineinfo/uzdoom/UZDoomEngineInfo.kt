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
    // the ETC2 transcodes of the BC/uncompressed textures (etc2cache.cpp), in the app's cache folder
    private val etc2TextureCacheFolder : File by lazy {
        File(activity.cacheDir, ETC2_TEXTURE_CACHE_FOLDER_NAME)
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
    // textures forced to ETC2 or not (etc2cache.cpp); the BC images the GPU cannot take are transcoded to ETC2 anyway
    private external fun setForceETC2Textures(enable: Boolean)
    // the ETC2 texture cache on or off, and its folder (etc2cache.cpp); taken at the first cached texture
    private external fun setTextureCacheData(enableTextureCache: Boolean, pathToTextureCacheDir: String)

    override fun initialize(activity: ComponentActivity) {
        super.initialize(activity)
        File(pathToUZDoomUserFolder, "config").mkdirs()
        File(pathToUZDoomUserFolder, "share").mkdirs()
        File(uzDoomCacheFolder, "uzdoom_cache").mkdirs()
        moveOldETC2TextureCache()
        etc2TextureCacheFolder.mkdirs()
    }

    // The cache was in the engine's own cache folder before the launcher gave one: moved (a rename, the same
    // file system) so that what was transcoded is kept, not left behind (up to gl_texture_etc2_cache_mb)
    private fun moveOldETC2TextureCache() {
        val oldFolder = File(uzDoomCacheFolder, OLD_ETC2_TEXTURE_CACHE_SUBPATH)
        if (oldFolder.isDirectory && !etc2TextureCacheFolder.exists()) {
            if (!oldFolder.renameTo(etc2TextureCacheFolder)) {
                oldFolder.deleteRecursively()
            }
        }
    }

    override fun onNativeLibrariesLoadedBeforeStart() {
        super.onNativeLibrariesLoadedBeforeStart()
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
            setForceETC2Textures(forceETC2Textures.value!!)
            setTextureCacheData(enableETC2TextureCache.value!!, etc2TextureCacheFolder.absolutePath)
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
        private const val ETC2_TEXTURE_CACHE_FOLDER_NAME = "uzdoom_etc2_texture_cache"
        // M_GetCachePath(true) + "/etc2cache" with the cache folder given by setPathsToFolders
        private const val OLD_ETC2_TEXTURE_CACHE_SUBPATH = "uzdoom_cache/doom/etc2cache"

        const val DEV_GZDOOM_USER_FOLDER_NAME = "uzdoom_dev"
        const val LEGACY_GZDOOM_USER_FOLDER_NAME = "uzdoom"
    }
}