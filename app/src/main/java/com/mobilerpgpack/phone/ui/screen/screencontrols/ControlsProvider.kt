package com.mobilerpgpack.phone.ui.screen.screencontrols

import com.mobilerpgpack.phone.engine.EngineTypes
import com.mobilerpgpack.phone.utils.PreferencesStorage
import org.koin.core.component.KoinComponent
import org.koin.core.component.get

// isViewInUse: whether a view of the layout is for what the engine runs now (an engine for several games, as FTEQW,
// shows each game the buttons it has use for; one layout, so the buttons they share keep one place)
class ControlsProvider (engineType: EngineTypes,
                        private val controls : Map<ControlsType,Collection<IScreenControlsView>>,
                        private val isViewInUse : (IScreenControlsView) -> Boolean = { true }) : KoinComponent {

    private val preferencesStorage : PreferencesStorage = get()
    private val activeControlTypePrefsKey = "${engineType.name.lowercase()}_active_controls_type"
    private val blockTouchCameraEventsPrefsKey = "${engineType.name.lowercase()}_block_touch_camera_events"

    val activeControlsType = preferencesStorage.getEnumValue(activeControlTypePrefsKey,
        ControlsType::class.java, if (controls.containsKey(ControlsType.Default))
            ControlsType.Default else ControlsType.OnScreenStick)

    // a saved type this engine has no layout for (one it had before) was a NullPointerException on entering a
    // game: its first layout is drawn instead, and the saved type corrected
    val controlsToDraw get() = (activeControlsType.value?.let { controls[it] } ?: controls.values.first()).filter(isViewInUse)

    init {
        val saved = activeControlsType.value
        if (saved != null && !controls.containsKey(saved) && controls.isNotEmpty()) {
            setControlsTypeValue(controls.keys.first())
        }
    }

    val blockTouchCameraEventsWhenOnScreenStickActive =
        preferencesStorage.getBooleanValue(blockTouchCameraEventsPrefsKey,false)

    val drawControlsTypesInMenu get() = controls.size > 1

    fun setControlsTypeValue (controlsType: ControlsType){
        preferencesStorage.setEnumValue(activeControlTypePrefsKey, controlsType)
    }

    fun setBlockTouchCameraEventsValue (blockTouchEvents : Boolean){
        preferencesStorage.setBooleanValue(blockTouchCameraEventsPrefsKey, blockTouchEvents)
    }
}