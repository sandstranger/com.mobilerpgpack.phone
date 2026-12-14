package com.mobilerpgpack.phone.engine.engineinfo.doombfa

import android.content.Context
import android.system.Os
import androidx.activity.ComponentActivity
import com.mobilerpgpack.phone.engine.EngineTypes
import com.mobilerpgpack.phone.engine.engineinfo.sdl.SDL3EngineInfo
import com.mobilerpgpack.phone.utils.supportedRefreshRates
import com.sun.jna.Native
import org.koin.core.component.inject
import org.koin.core.parameter.parametersOf
import org.koin.core.qualifier.named
import java.io.File

class DoomBFAEngineInfo(mainEngineLib: String, allLibs: Array<String>) :
    SDL3EngineInfo(mainEngineLib, allLibs, EngineTypes.Classic_RBDOOM_3_BFG) {
    private val context : Context by inject ()
    private val homeDirectoryFolder : File by inject { parametersOf(HOME_DIRECTORY_NAME) }
    private val doomBFAPreferenceStorage by inject<DoomBFAPreferencesStorage>(
        named(EngineTypes.Classic_RBDOOM_3_BFG.name))
    private val baseGameDirName by lazy {
        preferencesStorage.run {
            val pathToModsDirectory = pathDoom3ModsDir.value!!
            val modsDir = File(pathToModsDirectory)
            val resourceRoot = runCatching { File(pathToResource).canonicalPath }.getOrNull()
            val canonicalModsPath = runCatching { modsDir.canonicalPath }.getOrNull()
            val isInsideResourceRoot = resourceRoot != null && canonicalModsPath != null &&
                canonicalModsPath.startsWith(resourceRoot.trimEnd(File.separatorChar) + File.separator)

            if (enableDoom3Mods.value!! && pathToModsDirectory.isNotEmpty() &&
                modsDir.isDirectory && isInsideResourceRoot
            ) {
                modsDir.name
            } else {
                BASE_GAME
            }
        }
    }
    private val textureCacheDir by lazy { File(context.cacheDir,"doom3_astc_texture_cache") }
    // the ETC2 levels of the builds before ASTC: nothing reads them any more
    private val oldEtc2TextureCacheDir by lazy { File(context.cacheDir,"doom3_texture_cache") }
    private var startupConfigurationInitialized = false
    @Volatile
    var isTexturesResourcesDeleting = false

    override val engineReadyToStart: Boolean get() = !isTexturesResourcesDeleting
    override val pathToResource: String get() = doomBFAPreferenceStorage.pathToDoom3Resources.value!!
    override val preferencesStorage get() = doomBFAPreferenceStorage
    override val commandLineParams: String get() = doomBFAPreferenceStorage.commandLineArgs.value!!
    override val loadGL4ES = false
    override val callExitProcessOnDestroy = true
    override val mouseButtonsEventsCanBeInvoked: Boolean get() = needToInvokeMouseButtonsEvents()

    private external fun setPathsToResources (pathToHomeFolder : String, pathToResourcesFolder : String)
    // false: the DXT images are transcoded to ASTC (Image_GL.cpp) even where the GPU takes DXT itself, always
    private external fun setHardwareDXTSupport(enableHardwareDXTSupport : Boolean)
    private external fun setGLESVersion (targetGLESVersion: Int)
    private external fun setRefreshRates(targetRefreshRates : IntArray, arraySize: Int)
    private external fun enableTexturesShrinking (enableTexturesShrinking : Boolean)
    private external fun setTextureCacheData(enableTextureCache : Boolean, pathToTextureCacheDir : String)
    private external fun updateGLSynchronizationState(enableGLSynchronization : Boolean)
    private external fun setBaseGameDir (baseGameDirName : String)

    override fun initialize(activity: ComponentActivity) {
        super.initialize(activity)
        textureCacheDir.mkdirs()
        if (oldEtc2TextureCacheDir.exists()) {
            Thread { oldEtc2TextureCacheDir.deleteRecursively() }.start()
        }
    }

    override fun onNativeLibrariesLoadedBeforeStart() {
        if (startupConfigurationInitialized) {
            return
        }
        super.onNativeLibrariesLoadedBeforeStart()
        Native.register(DoomBFAEngineInfo::class.java, mainLibraryName)
        // The ASTC block size and quality (process environment, read by AstcTextures at its first texture): first,
        // before any call into the engine (setPathsToResources lets its thread run), so setenv never races its getenv
        preferencesStorage.astcTextureSettings.applyToEnvironment()
        // DoomBFA's own OpenAL Soft config (alsoft.ini, from the assets into the home folder). OpenAL Soft reads an
        // alsoft.ini only on Windows, next to the exe; anywhere else it takes the file ALSOFT_CONF names. It reads its
        // config once, at the first OpenAL call: the engine thread makes that after setPathsToResources, so first.
        File(homeDirectoryFolder, OPENAL_CONFIG_FILE_NAME).takeIf { it.isFile }?.let {
            runCatching { Os.setenv(OPENAL_CONFIG_ENVIRONMENT_VARIABLE, it.absolutePath, true) }
        }
        // FileSystem::Init() consumes baseGameDir, so set it before SDL_main starts.
        setBaseGameDir(baseGameDirName)
        // This call releases the native startup barrier after all paths are installed.
        setPathsToResources(homeDirectoryFolder.absolutePath, pathToResource)
        preferencesStorage.apply {
            setHardwareDXTSupport(false)
            enableTexturesShrinking(enableTexturesShrinking.value!!)
            // the ASTC levels always kept on disk (TextureCache.cpp)
            setTextureCacheData(true, textureCacheDir.absolutePath)
            updateGLSynchronizationState(enableGLSynchronization.value!!)
        }
        setGLESVersion(GLES_320_VERSION)
        activity.supportedRefreshRates.toIntArray().apply {
            setRefreshRates(this, size)
        }
        startupConfigurationInitialized = true
    }

    override fun buildCustomCommandLineArgs () : Collection<String>{
        return mutableListOf<String>().also { list ->
            preferencesStorage.apply {
                list += buildCommand("r_skipInteractionFastPath", "1")
                list += buildCommand("r_useLightStencilSelect", "0")
                list += buildCommand("r_skipPostProcess",
                    disablePostProcessEffects.value!!)
                list += buildCommand("r_skipShadows", disableShadows.value!!)
                list += buildCommand("r_skipParticles", disableParticles.value!!)
                list += buildCommand("r_skipNewAmbient", disableNewAmbients.value!!)
                list += buildCommand("r_skipBlendLights", disableBlendLights.value!!)
                list += buildCommand("r_skipDynamicTextures", disableDynamicTextures.value!!)
                list += buildCommand("r_skipCopyTexture", disableCopyTextures.value!!)
                list += buildCommand("r_skipDeforms", skipDeforms.value!!)
                list += buildCommand("r_skipOverlays", disableOverlays.value!!)
                list += buildCommand("r_useLightDepthBounds", useLightDepthBounds.value!!)
                list += buildCommand("r_skipIntelWorkarounds", disableIntelWorkarounds.value!!)
                list += buildCommand("r_useShadowDepthBounds", useShadowDepthBounds.value!!)
                list += buildCommand("r_skipPrelightShadows", disablePrelightShadows.value!!)
                list += buildCommand("r_skipTranslucent", disableTranslucent.value!!)
                list += buildCommand("r_skipFogLights", disableFogLights.value!!)
                list += buildCommand("r_skipSpecular", disableSpecular.value!!)
                list += buildCommand("r_skipInteractions", disableLightInteractions.value!!)
                val cullingValue = if (simplifyCulling.value!!) "1" else "2"
                list += buildCommand("r_useLightPortalCulling", cullingValue)
                list += buildCommand("r_useLightAreaCulling", cullingValue)
                list += buildCommand("r_shadowMapImageSize", shadowMapImageSize.value!!)
                list += buildCommand("r_useStateCaching", true)
                list += buildCommand("r_skipStaticShadows", disableStaticShadows.value!!)
                list += buildCommand("r_skipDynamicShadows",
                    disableDynamicShadows.value!!)
                list += buildCommand("r_useShadowPreciseInsideTest",
                    useShadowPreciseInsideTest.value!!)
                list += buildCommand("r_lodMaterialDistance",
                    lodDistance.value!!.toString())
                list += buildCommand("r_displayRefresh",framePacingTargetFPS.value!!.toString())
                list += buildCommand("r_maxAnisotropicFiltering",
                    anisotropyLevel.value!!.toString())
                list += buildCommand(GAME_COMMAND,baseGameDirName )
            }
        }
    }

    companion object{
        private const val GAME_COMMAND = "fs_game"
        private const val BASE_GAME = "base"
        const val DEFAULT_SHADOW_IMAGE_MAP_SIZE = "256"
        const val HOME_DIRECTORY_NAME = "doombfa"
        private const val OPENAL_CONFIG_FILE_NAME = "alsoft.ini"
        private const val OPENAL_CONFIG_ENVIRONMENT_VARIABLE = "ALSOFT_CONF"
        val shadowMapImageSizes = listOf(DEFAULT_SHADOW_IMAGE_MAP_SIZE, "512", "1024")

        private fun buildCommand(commandKey : String, commandValue : String) =
            arrayOf("+set",commandKey, commandValue)

        private fun buildCommand(commandKey : String, commandValue : Boolean) =
            buildCommand(commandKey, if(commandValue) "1" else "0")
    }
}