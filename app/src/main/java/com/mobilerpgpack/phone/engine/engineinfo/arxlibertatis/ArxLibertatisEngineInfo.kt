package com.mobilerpgpack.phone.engine.engineinfo.arxlibertatis

import android.content.Context
import androidx.activity.ComponentActivity
import com.mobilerpgpack.phone.engine.EngineTypes
import com.mobilerpgpack.phone.engine.engineinfo.sdl.SDL3EngineInfo
import com.sun.jna.Native
import kotlinx.coroutines.launch
import org.koin.core.component.inject
import org.koin.core.qualifier.named
import java.io.File
import kotlin.collections.contains

class ArxLibertatisEngineInfo(mainEngineLib: String, allLibs: Array<String>) :
    SDL3EngineInfo(mainEngineLib, allLibs, EngineTypes.ArxLibertatis) {
    private val arxPreferenceStorage by inject<ArxLibertatisPreferenceStorage>(
        named(EngineTypes.ArxLibertatis.name))
    private val context : Context by inject ()
    private val pathToUserFolder by lazy {
        super.pathToRootUserFolder + File.separator + "ArxLibertatis"
    }
    private val textureCacheDir by lazy { File(context.cacheDir,"arx_libertatis_astc_texture_cache") }
    // the ETC2 chains of the builds before ASTC: nothing reads them any more
    private val oldEtc2TextureCacheDir by lazy { File(context.cacheDir,"axrx_libertatis_texture_cache") }
    private val glesShaderCacheDir by lazy { File(context.cacheDir,"arx_libertatis_gles_shader_cache") }

    override val pathToResource: String get() = arxPreferenceStorage.pathToArxFatalisFolder.value!!
    override val commandLineParams get() = arxPreferenceStorage.arxLibertatisCommandLineArgs.value!!
    override val targetGLESVersion= GLES_320_VERSION
    override val enableNGGL4ESSimpleShaderConv = true
    override val gl4esShaderCacheFolderName = "arx_libertatis_gl4es_cache"
    override val loadGL4ES = false
    override val supportRenderChanges = true

    private external fun updateScreenControlsHidingState (controlsHided : Boolean)
    private external fun setPathToResources (pathToResources : String)
    // the file textures compressed to ASTC (GLTexture.cpp), always on
    private external fun setTextureData(enableASTCTextureSupport: Boolean, pathToTextureCacheDir : String)

    override fun initialize(activity: ComponentActivity) {
        super.initialize(activity)
        textureCacheDir.mkdirs()
        glesShaderCacheDir.mkdirs()
        if (oldEtc2TextureCacheDir.exists()) {
            Thread { oldEtc2TextureCacheDir.deleteRecursively() }.start()
        }
    }

    override fun onNativeLibrariesLoadedBeforeStart() {
        super.onNativeLibrariesLoadedBeforeStart()
        // The ASTC block size and quality (process environment, read by AstcTextures at its first texture): first,
        // before any call into the engine, so setenv never races its getenv
        arxPreferenceStorage.astcTextureSettings.applyToEnvironment()
        Native.register(ArxLibertatisEngineInfo::class.java, mainLibraryName)
        arxPreferenceStorage.apply {
            updateScreenControlsHidingState(hideScreenControls.value!!)
            setTextureData(true, textureCacheDir.absolutePath)
        }
        setPathToResources(pathToResource)
        setGLESShaderCacheDir()
    }

    // Program binary cache of the OpenGL ES renderer. Builds of the engine without that
    // renderer do not export the function: it is registered on its own, so only the
    // cache is skipped then.
    private fun setGLESShaderCacheDir() {
        try {
            GLESShaderCacheJnaLayer.register(mainLibraryName)
            GLESShaderCacheJnaLayer.setGLESShaderCacheDir(glesShaderCacheDir.absolutePath)
        } catch (_: UnsatisfiedLinkError) {
        }
    }

    override fun buildCustomCommandLineArgs () : Collection<String>{
        return mutableListOf<String>().apply {
            val pathResource = pathToResource
            if (pathResource.isNotEmpty() && File(pathResource).exists()) {
                this += DATA_DIR_COMMAND
                this += pathResource
            }

            this += USER_DIR_COMMAND
            this += pathToUserFolder

            this += CONFIGS_DIR_COMMAND
            this += pathToUserFolder
        }
    }

    private object GLESShaderCacheJnaLayer {
        private var registered = false

        external fun setGLESShaderCacheDir(path: String)

        fun register(libraryName: String) {
            if (!registered) {
                Native.register(GLESShaderCacheJnaLayer::class.java, libraryName)
                registered = true
            }
        }
    }

    private companion object {
        private const val DATA_DIR_COMMAND = "--data-dir"
        private const val USER_DIR_COMMAND = "--user-dir"
        private const val CONFIGS_DIR_COMMAND = "--config-dir"
    }
}