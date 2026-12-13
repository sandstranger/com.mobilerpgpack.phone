package com.mobilerpgpack.phone.engine.engineinfo.doomrpgseries

import androidx.activity.ComponentActivity
import com.mobilerpgpack.phone.engine.EngineTypes
import com.mobilerpgpack.phone.engine.engineinfo.sdl.SDL3EngineInfo
import com.mobilerpgpack.phone.translator.ITranslationManager
import com.quantuminventions.customkeyboard.components.keyboard.CustomKeyboardView
import com.sun.jna.Native
import org.koin.core.component.inject
import java.io.File

abstract class DoomRPGSeriesEngineInfo(
    mainEngineLib: String,
    allLibs: Array<String>,
    activeEngineType: EngineTypes) :
    SDL3EngineInfo(mainEngineLib, allLibs, activeEngineType) {
    private val translationManager: ITranslationManager by inject()
    final override val mouseButtonsEventsCanBeInvoked: Boolean = true
    override val requiredResourceExtensions = listOf(".ipa", ".IPA")
    final override val keyboardInputType = CustomKeyboardView.KeyboardType.NUMBER_DECIMAL
    final override val enableGyroscope = false
    final override val enableNGGL4ESSimpleShaderConv = true
    // The engines with ASTC textures on the OpenGL ES 3.2 path (GLAstc.cpp; Wolfenstein RPG, Doom II RPG): their cache's
    // folder in the app's cache folder. null: none (Doom RPG)
    protected open val astcTextureCacheFolderName : String? = null

    private external fun setEnableSDLTTFState (enableSDLTTF : Boolean)
    private external fun setEnableMachineTranslationState (enableMachineTranslation : Boolean)
    private external fun setPathsToResources (pathToArchive : String, pathToUserFolder : String)

    override fun initialize(activity: ComponentActivity) {
        super.initialize(activity)
        translationManager.inGame = true
        translationManager.activeEngine = engineType
    }

    override fun onNativeLibrariesLoadedBeforeStart() {
        super.onNativeLibrariesLoadedBeforeStart()
        astcTextureCacheFolderName?.let { folderName ->
            // The ASTC block size and quality (process environment, read by AstcTextures at its first texture): first,
            // before any call into the engine, so setenv never races its getenv
            preferencesStorage.doomRpgAstcTextureSettings.applyToEnvironment()
            val astcTextureCacheDir = File(activity.cacheDir, folderName)
            astcTextureCacheDir.mkdirs()
            AstcTextureCacheJnaLayer(mainLibraryName).setTextureCacheData(
                preferencesStorage.enableDoomRpgASTCTextureCache.value!!, astcTextureCacheDir.absolutePath)
        }
        Native.register(DoomRPGSeriesEngineInfo::class.java, mainLibraryName)
        val useSdlTTFForTextRendering = preferencesStorage.useSDLTTFForFontsRendering.value!!
        val enableMachineTranslation = preferencesStorage.enableGameMachineTextTranslation.value!!
        setEnableSDLTTFState(useSdlTTFForTextRendering)
        setEnableMachineTranslationState(enableMachineTranslation)
        setPathsToResources(pathToResource, preferencesStorage.pathToRootUserFolder.value!!)
    }

    override fun isMouseShown() = true

    // The ASTC texture cache on or off, and its folder (GLAstc.cpp; taken at the first texture): registered for the
    // engines that have it only (Doom RPG's library has no such function)
    private class AstcTextureCacheJnaLayer (libraryName : String) {
        external fun setTextureCacheData (enableTextureCache : Boolean, pathToTextureCacheDir : String)

        init {
            Native.register(AstcTextureCacheJnaLayer::class.java, libraryName)
        }
    }
}

