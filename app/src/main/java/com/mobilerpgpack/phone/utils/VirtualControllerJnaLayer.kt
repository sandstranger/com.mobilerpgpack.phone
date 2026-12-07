package com.mobilerpgpack.phone.utils

import com.mobilerpgpack.phone.engine.engineinfo.IEngineInfo
import com.mobilerpgpack.phone.main.KoinModulesProvider
import com.sun.jna.Native
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.koin.core.component.KoinComponent
import org.koin.core.component.get
import org.koin.core.component.inject
import org.koin.core.qualifier.named

internal class VirtualControllerJnaLayer : KoinComponent {
    @Volatile
    private var jnaWasInit = false
    @Volatile
    private var joystickRegistered = false
    @Volatile
    private var joystickRegisteredInSDL = false

    private val scope : CoroutineScope by inject (
        named(KoinModulesProvider.BACKGROUND_THREAD_COROUTINE_KEY))
    private val preferencesStorage : PreferencesStorage by inject ()

    // 1: the controller is there; 0: SDL could not make it yet (SDL3VirtualController.c)
    private external fun createVirtualController() : Int
    private external fun destroyVirtualController()
    private external fun setVirtualAxis(axisX : Int, axisXValue : Float,
                                        axisY : Int, axisYValue : Float)

    fun initializeJna (virtualControllerLibraryName : String) {
        if (!jnaWasInit) {
            jnaWasInit = true
            Native.register(VirtualControllerJnaLayer::class.java, virtualControllerLibraryName)
        }
    }

    // The last value asked for each stick axis (UI thread). A controller made after the touch that asked for it (the
    // first one, a re-init) is given them: it started centred, the push lost until the finger moved again (never,
    // held still).
    private val axisValues = FloatArray(STICK_AXES)

    // The callers are on the UI thread (the sticks' touch handlers); the flags order the background work: a create
    // runs only with no controller (joystickRegistered off, set after a destroy is done), a destroy only after the
    // create is done (joystickRegisteredInSDL), so the two never run at once, nor an axis update with a destroy.
    fun initializeVirtualControllerAsync (){
        if (!joystickRegistered) {
            joystickRegistered = true
            scope.launch {
                if (createVirtualController() != 0) {
                    // On the UI thread, as the axis updates: none comes in between, nor after it an older value
                    withContext(Dispatchers.Main) {
                        joystickRegisteredInSDL = true
                        for (axis in 0 until STICK_AXES step 2) {
                            setVirtualAxis(axis, axisValues[axis], axis + 1, axisValues[axis + 1])
                        }
                    }
                } else {
                    // SDL could not make it (its joysticks not up yet: the stick touched while the engine starts).
                    // It was taken for made: the stick did nothing for the whole game. Tried again by a later touch
                    delay(CREATE_RETRY_DELAY_MS)
                    joystickRegistered = false
                }
            }
        }
    }

    fun destroyVirtualControllerAsync (engineInfo: IEngineInfo){
        if (joystickRegisteredInSDL && engineInfo.needToReInitGameControllers){
            joystickRegisteredInSDL = false
            scope.launch {
                destroyVirtualController()
                joystickRegistered = false
            }
        }
    }

    fun setControllerAxis(axisX : Int, axisXValue : Float, axisY : Int, axisYValue : Float){
        axisValues[axisX] = axisXValue
        axisValues[axisY] = axisYValue
        if (joystickRegisteredInSDL){
            setVirtualAxis(axisX, axisXValue, axisY, axisYValue)
        }
    }

    private companion object {
        private const val CREATE_RETRY_DELAY_MS = 500L
        // The two sticks' x and y (StickType). Not the triggers, the axes after them: SDL keeps those at
        // SDL_JOYSTICK_AXIS_MIN at rest, a 0 there is a trigger half pressed
        private const val STICK_AXES = 4
    }
}