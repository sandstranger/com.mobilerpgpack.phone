package com.mobilerpgpack.phone.engine.engineinfo.uzdoom

import android.content.Context
import com.mobilerpgpack.phone.engine.EngineTypes
import com.mobilerpgpack.phone.engine.engineinfo.utils.UZDoomModsModel
import com.mobilerpgpack.phone.engine.engineinfo.utils.viewmodel.IniViewModel
import com.mobilerpgpack.phone.main.KoinModulesProvider
import com.mobilerpgpack.phone.utils.Ini
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import org.koin.core.component.inject
import org.koin.core.qualifier.named

class UZDoomComposeSettingsViewModel : IniViewModel(){
    private val context : Context by inject ()
    private val scope : CoroutineScope by inject (
        named(KoinModulesProvider.MAIN_THREAD_COROUTINE_KEY))
    // the engine runs the Dev build only (UZDoomEngineInfo): a "Legacy" version left in old preferences
    // made these settings edit an ini the engine never reads
    private val uzDoomIni : Ini by lazy {
        Ini ("${UZDoomEngineInfo.DEV_GZDOOM_USER_FOLDER_NAME}/uzdoom.ini", removeSpacesBetweenSeparator = true)
    }
    @Volatile
    private var isEngineVersionSaving = false

    val uzDoomMods : UZDoomModsModel by inject (named(EngineTypes.UZDoom.toString()))

    val renderAPIAsLiveData by lazy {
        uzDoomIni.getIntValue(PREFERRED_RENDER_API)
    }
    val autoLoadBrightMapsAsLiveData by lazy {
        uzDoomIni.getBooleanValue(AUTOLOAD_BRIGHTMAPS)
    }
    val autoLoadWideScreenAsLiveData by lazy {
        uzDoomIni.getBooleanValue(AUTOLOAD_WIDESCREEN)
    }
    val autoLoadLightsAsLiveData by lazy {
        uzDoomIni.getBooleanValue(AUTOLOAD_LIGHTS)
    }

    val useOpenGLESRender get() = renderAPI == UZDoomRenderAPI.OpenGLES

    var renderAPI : UZDoomRenderAPI
        get() = UZDoomRenderAPI.fromValue(renderAPIAsLiveData.value!!)
        set(value) = uzDoomIni.setValue(PREFERRED_RENDER_API,value.value)

    var autoLoadBrightMaps : Boolean
        get() = autoLoadBrightMapsAsLiveData.value!!
        set(value) = uzDoomIni.setValue(AUTOLOAD_BRIGHTMAPS, value)

    var autoLoadWideScreen: Boolean
        get() = autoLoadWideScreenAsLiveData.value!!
        set(value) = uzDoomIni.setValue(AUTOLOAD_WIDESCREEN, value)

    var autoLoadLights : Boolean
        get() = autoLoadLightsAsLiveData.value!!
        set(value) = uzDoomIni.setValue(AUTOLOAD_LIGHTS, value)

    // Selaco loads the mods (-file, its Mods folder) only with enablemods on (d_main.cpp). Off by default, and
    // the engine turns it on by itself only at a start with no mods: a first start with the app's mods list
    // left them out silently. Written before the engine reads the ini (-config)
    fun enableSelacoMods() {
        if (!uzDoomIni.getBooleanValue(SELACO_ENABLE_MODS).value!!) {
            uzDoomIni.setValue(SELACO_ENABLE_MODS, true)
        }
    }

    override fun reloadIniFiles() {
        uzDoomIni.load()
        super.reloadIniFiles()
    }

    override fun unloadIniFiles() {
        uzDoomIni.clear()
        super.unloadIniFiles()
    }

    companion object{
        private const val AUTOLOAD_BRIGHTMAPS = "GlobalSettings.autoloadbrightmaps"
        private const val AUTOLOAD_LIGHTS = "GlobalSettings.autoloadlights"
        private const val AUTOLOAD_WIDESCREEN = "GlobalSettings.autoloadwidescreen"
        private const val SELACO_ENABLE_MODS = "GlobalSettings.enablemods"
        const val PREFERRED_RENDER_API = "GlobalSettings.vid_preferbackend"
    }
}

