package com.mobilerpgpack.phone.ui.screen.screencontrols.sdl3

import android.view.KeyEvent
import android.view.MotionEvent
import com.mobilerpgpack.phone.engine.EngineTypes
import com.mobilerpgpack.phone.engine.engineinfo.IEngineInfo
import com.mobilerpgpack.phone.ui.screen.screencontrols.ControlsType
import com.mobilerpgpack.phone.ui.screen.screencontrols.ViewRenderRule
import com.mobilerpgpack.phone.ui.screen.screencontrols.ViewState.Companion.NOT_EXISTING_RES
import com.mobilerpgpack.phone.ui.screen.screencontrols.sdl.SDLImageButton
import com.mobilerpgpack.phone.ui.screen.screencontrols.sdl.SDLScreenController.Companion.LEFT_MOUSE_BUTTON_ID
import org.koin.core.component.inject
import org.koin.core.qualifier.named
import org.libsdl3.app.SDLActivity
import org.libsdl3.app.SDLActivity.onNativeKeyDown
import org.libsdl3.app.SDLActivity.onNativeKeyUp

// The attack button: its key in a level, Enter while the game takes typed text (its console, a text field:
// IEngineInfo.attackButtonSendsEnter) to send the line, the left mouse button where the game's mouse drives a
// menu (IEngineInfo.mouseButtonsEventsCanBeInvoked): there it clicks where the menu's cursor is, wherever the
// d-pad and the sticks put it. A press is released as what it was pressed as, if a menu came or went in between.
class SDL3AttackButton(
    id: String,
    engineType: EngineTypes,
    offsetXPercent: Float = 0f,
    offsetYPercent: Float = 0f,
    sizePercent: Float = 0.13f,
    alpha: Float = 0.65f,
    sdlKeyEvent: Int = 0,
    buttonResId: Int = NOT_EXISTING_RES,
    useToggle: Boolean = false,
    defaultViewRenderRule: ViewRenderRule = ViewRenderRule.Default,
    controlsType: ControlsType = ControlsType.Default, isDeleted : Boolean = false,
    consumeTouchEventsByDefault : Boolean = true,
    ignoreOutOfBoundsTouchEvents : Boolean = false,
    showInQuickPanel : Boolean = false) :
    SDLImageButton(id, engineType, offsetXPercent, offsetYPercent, sizePercent,
        alpha,sdlKeyEvent, buttonResId, useToggle = useToggle,
        defaultViewRenderRule = defaultViewRenderRule, controlsType, isDeleted, consumeTouchEventsByDefault,
        ignoreOutOfBoundsTouchEvents, showInQuickPanel) {

    private val engineInfo : IEngineInfo by inject(named(engineType.name))
    private enum class Press { Key, Enter, Mouse }
    private var pressedAs = Press.Key

    override fun onTouchDown(keyCode: Int) {
        pressedAs = when {
            engineInfo.attackButtonSendsEnter -> Press.Enter
            engineInfo.mouseButtonsEventsCanBeInvoked -> Press.Mouse
            else -> Press.Key
        }
        when (pressedAs) {
            Press.Key -> onNativeKeyDown(keyCode)
            Press.Enter -> onNativeKeyDown(KeyEvent.KEYCODE_ENTER)
            Press.Mouse -> SDLActivity.onVirtualMouse(LEFT_MOUSE_BUTTON_ID, MotionEvent.ACTION_DOWN)
        }
    }

    override fun onTouchUp(keyCode: Int) {
        when (pressedAs) {
            Press.Key -> onNativeKeyUp(keyCode)
            Press.Enter -> onNativeKeyUp(KeyEvent.KEYCODE_ENTER)
            Press.Mouse -> SDLActivity.onVirtualMouse(LEFT_MOUSE_BUTTON_ID, MotionEvent.ACTION_UP)
        }
        pressedAs = Press.Key
    }

    // a press passed on to the touch screen would move a menu's cursor onto this button, or turn the camera behind
    // the console
    override fun consumesPress() = engineInfo.mouseButtonsEventsCanBeInvoked || engineInfo.attackButtonSendsEnter
}
