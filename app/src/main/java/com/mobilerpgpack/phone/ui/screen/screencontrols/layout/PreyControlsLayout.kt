package com.mobilerpgpack.phone.ui.screen.screencontrols.layout

import android.view.KeyEvent
import com.mobilerpgpack.phone.R
import com.mobilerpgpack.phone.engine.EngineTypes
import com.mobilerpgpack.phone.ui.screen.EnableEditModeButton
import com.mobilerpgpack.phone.ui.screen.screencontrols.ControlsType
import com.mobilerpgpack.phone.ui.screen.screencontrols.IScreenControlsView
import com.mobilerpgpack.phone.ui.screen.screencontrols.UpdateQuickPanelVisibilityImageButton
import com.mobilerpgpack.phone.ui.screen.screencontrols.UpdateScreenControlsVisibilityImageButton
import com.mobilerpgpack.phone.ui.screen.screencontrols.sdl.KeyboardType
import com.mobilerpgpack.phone.ui.screen.screencontrols.sdl.ShowSDLKeyboardButton
import com.mobilerpgpack.phone.ui.screen.screencontrols.sdl.StickType
import com.mobilerpgpack.phone.ui.screen.screencontrols.sdl3.SDL3AttackButton
import com.mobilerpgpack.phone.ui.screen.screencontrols.sdl3.SDL3Dpad
import com.mobilerpgpack.phone.ui.screen.screencontrols.sdl3.SDL3ImageButton
import com.mobilerpgpack.phone.ui.screen.screencontrols.sdl3.SDL3MouseWheelButton
import com.mobilerpgpack.phone.ui.screen.screencontrols.sdl3.SDL3OnScreenStick
import com.mobilerpgpack.phone.ui.screen.screencontrols.sdl3.SDL3RadialWheel

// PREY's on-screen controls (openPR06). The left stick is the launcher's virtual gamepad, which the engine reads like
// a real one; the camera turns with a finger dragged over the screen. The buttons send keys the engine binds once,
// the first time it runs from the launcher, and again when that list changes (android/src/opr06_engine.cpp in the
// openPR06 submodule), on top of the game's own default.cfg: Ctrl attack, X alternate fire, Space jump, C crouch,
// Shift walk (the game always runs: in_alwaysRun), Z zoom, F the lighter, G a crawler grenade, E spirit walk, Q the
// weapon wheel, the wheel down the next weapon and up the previous one, 1-7 PREY's seven weapons (the spirit bow comes
// with spirit walk), Tab the scores, F5 / F9 quick save and load, ` the console. PREY reloads by itself: no reload key.
// The d-pad sends the arrows: in a level default.cfg binds them to move and turn, in the menus they move from item to
// item (the retained menus' MenuInput). In the menus a tap is a click where the finger is: the engine lets the mouse
// go there and puts its cursor at the touch (SDL3_ShouldRouteMenuMouse), and the attack button is the left mouse
// button; Enter while text is typed (the console, a text field). In a level a GUI on a wall is used by looking at it
// and pressing attack.
private val prey = EngineTypes.Prey
private val stickControls = ControlsType.OnScreenStick

val preyOnScreenStickControlsLayout: Collection<IScreenControlsView> = listOf(
    // the radial wheel, as the other engines' layouts have it: added from the edit mode
    SDL3RadialWheel(
        prey,
        offsetXPercent = 0.55f,
        offsetYPercent = 0.28f,
        sizePercent = 0.21f,
        controlsType = stickControls,
        isDeleted = true
    ),
    EnableEditModeButton(
        prey,
        offsetXPercent = 0.015f,
        offsetYPercent = 0.02f,
        sizePercent = 0.055f,
        controlsType = stickControls
    ),
    SDL3Dpad(
        prey,
        offsetXPercent = 0.03f,
        offsetYPercent = 0.16f,
        sizePercent = 0.16f,
        controlsType = stickControls
    ),
    SDL3OnScreenStick(
        engineType = prey,
        offsetXPercent = 0.05f,
        offsetYPercent = 0.54f,
        sizePercent = 0.21f,
        controlsType = stickControls
    ),
    SDL3OnScreenStick(
        engineType = prey,
        offsetXPercent = 0.55f,
        offsetYPercent = 0.28f,
        sizePercent = 0.21f,
        stickType = StickType.RightStick,
        controlsType = stickControls,
        isDeleted = true
    ),
    UpdateQuickPanelVisibilityImageButton(
        prey,
        offsetXPercent = 0.1f,
        offsetYPercent = 0.03f,
        sizePercent = 0.05f,
        buttonResId = R.drawable.quick_panel,
        controlsType = stickControls
    ),
    // the quick panel: the weapons by number, the scores and the console
    SDL3ImageButton(
        "weapon_1",
        prey,
        offsetXPercent = 0.16f,
        offsetYPercent = 0.03f,
        sizePercent = 0.05f,
        buttonResId = R.drawable.first_number,
        sdlKeyEvent = KeyEvent.KEYCODE_1,
        showInQuickPanel = true,
        controlsType = stickControls
    ),
    SDL3ImageButton(
        "weapon_2",
        prey,
        offsetXPercent = 0.22f,
        offsetYPercent = 0.03f,
        sizePercent = 0.05f,
        buttonResId = R.drawable.second_number,
        sdlKeyEvent = KeyEvent.KEYCODE_2,
        showInQuickPanel = true,
        controlsType = stickControls
    ),
    SDL3ImageButton(
        "weapon_3",
        prey,
        offsetXPercent = 0.28f,
        offsetYPercent = 0.03f,
        sizePercent = 0.05f,
        buttonResId = R.drawable.third_number,
        sdlKeyEvent = KeyEvent.KEYCODE_3,
        showInQuickPanel = true,
        controlsType = stickControls
    ),
    SDL3ImageButton(
        "weapon_4",
        prey,
        offsetXPercent = 0.34f,
        offsetYPercent = 0.03f,
        sizePercent = 0.05f,
        buttonResId = R.drawable.fourth_number,
        sdlKeyEvent = KeyEvent.KEYCODE_4,
        showInQuickPanel = true,
        controlsType = stickControls
    ),
    SDL3ImageButton(
        "weapon_5",
        prey,
        offsetXPercent = 0.4f,
        offsetYPercent = 0.03f,
        sizePercent = 0.05f,
        buttonResId = R.drawable.five_number,
        sdlKeyEvent = KeyEvent.KEYCODE_5,
        showInQuickPanel = true,
        controlsType = stickControls
    ),
    SDL3ImageButton(
        "weapon_6",
        prey,
        offsetXPercent = 0.46f,
        offsetYPercent = 0.03f,
        sizePercent = 0.05f,
        buttonResId = R.drawable.six_number,
        sdlKeyEvent = KeyEvent.KEYCODE_6,
        showInQuickPanel = true,
        controlsType = stickControls
    ),
    SDL3ImageButton(
        "weapon_7",
        prey,
        offsetXPercent = 0.22f,
        offsetYPercent = 0.15f,
        sizePercent = 0.05f,
        buttonResId = R.drawable.seven_number,
        sdlKeyEvent = KeyEvent.KEYCODE_7,
        showInQuickPanel = true,
        controlsType = stickControls
    ),
    SDL3ImageButton(
        "scoreboard",
        prey,
        offsetXPercent = 0.28f,
        offsetYPercent = 0.15f,
        sizePercent = 0.05f,
        buttonResId = R.drawable.analytics,
        sdlKeyEvent = KeyEvent.KEYCODE_TAB,
        showInQuickPanel = true,
        controlsType = stickControls
    ),
    SDL3ImageButton(
        "open_console",
        prey,
        offsetXPercent = 0.34f,
        offsetYPercent = 0.15f,
        sizePercent = 0.05f,
        buttonResId = R.drawable.terminal,
        sdlKeyEvent = KeyEvent.KEYCODE_GRAVE,
        showInQuickPanel = true,
        controlsType = stickControls
    ),
    // the right hand: the weapons and PREY's own abilities
    SDL3MouseWheelButton(
        "next_weapon",
        prey,
        wheelUp = false,
        offsetXPercent = 0.85f,
        offsetYPercent = 0.18f,
        sizePercent = 0.055f,
        buttonResId = R.drawable.next_weapon,
        controlsType = stickControls
    ),
    SDL3MouseWheelButton(
        "prev_weapon",
        prey,
        wheelUp = true,
        offsetXPercent = 0.85f,
        offsetYPercent = 0.32f,
        sizePercent = 0.055f,
        buttonResId = R.drawable.prev_weapon,
        controlsType = stickControls
    ),
    SDL3ImageButton(
        "alt_attack",
        prey,
        offsetXPercent = 0.93f,
        offsetYPercent = 0.32f,
        sizePercent = 0.055f,
        buttonResId = R.drawable.lunar_wand,
        sdlKeyEvent = KeyEvent.KEYCODE_X,
        controlsType = stickControls
    ),
    SDL3ImageButton(
        "grenade",
        prey,
        offsetXPercent = 0.93f,
        offsetYPercent = 0.5f,
        sizePercent = 0.055f,
        buttonResId = R.drawable.round_potion,
        sdlKeyEvent = KeyEvent.KEYCODE_G,
        controlsType = stickControls
    ),
    SDL3ImageButton(
        "spirit_walk",
        prey,
        offsetXPercent = 0.93f,
        offsetYPercent = 0.68f,
        sizePercent = 0.055f,
        buttonResId = R.drawable.dragon_orb,
        sdlKeyEvent = KeyEvent.KEYCODE_E,
        controlsType = stickControls
    ),
    // the attack button passes its touch on, so the camera turns with the finger that fires
    SDL3AttackButton(
        "attack",
        prey,
        offsetXPercent = 0.8f,
        offsetYPercent = 0.49f,
        sizePercent = 0.11f,
        buttonResId = R.drawable.attack_button,
        sdlKeyEvent = KeyEvent.KEYCODE_CTRL_LEFT,
        consumeTouchEventsByDefault = false,
        ignoreOutOfBoundsTouchEvents = true,
        controlsType = stickControls
    ),
    SDL3ImageButton(
        "weapon_wheel",
        prey,
        offsetXPercent = 0.36f,
        offsetYPercent = 0.9f,
        sizePercent = 0.055f,
        buttonResId = R.drawable.ship_wheel,
        sdlKeyEvent = KeyEvent.KEYCODE_Q,
        controlsType = stickControls
    ),
    SDL3ImageButton(
        "zoom",
        prey,
        offsetXPercent = 0.43f,
        offsetYPercent = 0.9f,
        sizePercent = 0.055f,
        buttonResId = R.drawable.zoom,
        sdlKeyEvent = KeyEvent.KEYCODE_Z,
        // a toggle by default: tapped on, tapped off, as walk and crouch
        useToggle = true,
        controlsType = stickControls
    ),
    SDL3ImageButton(
        "lighter",
        prey,
        offsetXPercent = 0.5f,
        offsetYPercent = 0.9f,
        sizePercent = 0.055f,
        buttonResId = R.drawable.torch,
        sdlKeyEvent = KeyEvent.KEYCODE_F,
        controlsType = stickControls
    ),
    // walk: the game always runs (in_alwaysRun), Shift held or toggled on slows it down
    SDL3ImageButton(
        "run",
        prey,
        offsetXPercent = 0.6f,
        offsetYPercent = 0.89f,
        sizePercent = 0.055f,
        sdlKeyEvent = KeyEvent.KEYCODE_SHIFT_LEFT,
        buttonResId = R.drawable.run,
        useToggle = true,
        controlsType = stickControls
    ),
    SDL3ImageButton(
        "crouch",
        prey,
        offsetXPercent = 0.78f,
        offsetYPercent = 0.9f,
        sizePercent = 0.055f,
        buttonResId = R.drawable.crouch,
        sdlKeyEvent = KeyEvent.KEYCODE_C,
        useToggle = true,
        controlsType = stickControls
    ),
    SDL3ImageButton(
        "jump",
        prey,
        offsetXPercent = 0.87f,
        offsetYPercent = 0.9f,
        sizePercent = 0.055f,
        buttonResId = R.drawable.jump,
        sdlKeyEvent = KeyEvent.KEYCODE_SPACE,
        controlsType = stickControls
    ),
    // the top: the menu, quick save and load, the keyboard
    SDL3ImageButton(
        "escape",
        prey,
        offsetXPercent = 0.99f,
        offsetYPercent = 0.05f,
        sizePercent = 0.065f,
        buttonResId = R.drawable.pause,
        sdlKeyEvent = KeyEvent.KEYCODE_ESCAPE,
        controlsType = stickControls
    ),
    SDL3ImageButton(
        "quick_save",
        prey,
        offsetXPercent = 0.75f,
        offsetYPercent = 0.03f,
        sizePercent = 0.05f,
        buttonResId = R.drawable.save,
        sdlKeyEvent = KeyEvent.KEYCODE_F5,
        controlsType = stickControls
    ),
    SDL3ImageButton(
        "quick_load",
        prey,
        offsetXPercent = 0.83f,
        offsetYPercent = 0.03f,
        sizePercent = 0.05f,
        buttonResId = R.drawable.load,
        sdlKeyEvent = KeyEvent.KEYCODE_F9,
        controlsType = stickControls
    ),
    ShowSDLKeyboardButton(
        KeyboardType.SDL3Keyboard,
        prey,
        offsetXPercent = 0.75f,
        offsetYPercent = 0.15f,
        sizePercent = 0.08f,
        buttonResId = R.drawable.keyboard,
        controlsType = stickControls
    ),
    UpdateScreenControlsVisibilityImageButton(
        prey,
        offsetXPercent = 0.62f,
        offsetYPercent = 0.03f,
        sizePercent = 0.05f,
        buttonResId = R.drawable.toggles,
        controlsType = stickControls
    ))
