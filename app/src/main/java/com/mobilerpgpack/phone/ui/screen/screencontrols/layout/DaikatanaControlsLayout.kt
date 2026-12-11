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

// Daikatana's on-screen controls. The sticks are the launcher's virtual gamepad, which the engine reads like a real
// one (left stick: move, right stick: look). The buttons send the game's own keys (data/default_keys.cfg), which the
// engine also binds to these commands the first time it runs on Android (base/client/in_sdl3.cpp,
// IN_ApplyAndroidDefaults): Ctrl attack, Space jump/swim up, C crouch/swim down, Enter use, Shift run, wheel down
// the next weapon and up the previous one, 1-7 a weapon, O/K/L/; the HUD (open/cycle, previous, next, use: the
// inventory's items, the sidekicks' commands), P the sidekick commanded, F/V/M/G/N come, stay, attack, get,
// back off, Tab the scoreboard, F2 save and F3 load (the game's menus: a save takes a save gem), ` the console.
// The d-pad sends the arrows: in a level the game binds them to move and turn, in the menus they move the menu's
// cursor from control to control and the left stick's virtual pad does the same (CMenuMain::NavKey); the attack
// button is the left mouse button there and clicks where the cursor is (SDL3AttackButton).
private val daikatana = EngineTypes.Daikatana
private val stickControls = ControlsType.OnScreenStick

val daikatanaOnScreenStickControlsLayout: Collection<IScreenControlsView> = listOf(
    EnableEditModeButton(
        daikatana,
        offsetXPercent = 0.015f,
        offsetYPercent = 0.02f,
        sizePercent = 0.055f,
        controlsType = stickControls
    ),
    SDL3RadialWheel(
        daikatana,
        offsetXPercent = 0.55f,
        offsetYPercent = 0.28f,
        sizePercent = 0.21f,
        controlsType = stickControls,
        isDeleted = true
    ),
    SDL3OnScreenStick(
        engineType = daikatana,
        offsetXPercent = 0.05f,
        offsetYPercent = 0.54f,
        sizePercent = 0.21f,
        controlsType = stickControls
    ),
    SDL3Dpad(
        daikatana,
        offsetXPercent = 0.03f,
        offsetYPercent = 0.16f,
        sizePercent = 0.16f,
        controlsType = stickControls
    ),
    SDL3OnScreenStick(
        engineType = daikatana,
        offsetXPercent = 0.55f,
        offsetYPercent = 0.28f,
        sizePercent = 0.21f,
        stickType = StickType.RightStick,
        controlsType = stickControls,
        isDeleted = true
    ),
    UpdateQuickPanelVisibilityImageButton(
        daikatana,
        offsetXPercent = 0.1f,
        offsetYPercent = 0.03f,
        sizePercent = 0.05f,
        buttonResId = R.drawable.quick_panel,
        controlsType = stickControls
    ),
    // the quick panel: weapons by number, the sidekick commands, the scoreboard and the console
    SDL3ImageButton(
        "weapon_1",
        daikatana,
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
        daikatana,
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
        daikatana,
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
        daikatana,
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
        daikatana,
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
        daikatana,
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
        daikatana,
        offsetXPercent = 0.22f,
        offsetYPercent = 0.15f,
        sizePercent = 0.05f,
        buttonResId = R.drawable.seven_number,
        sdlKeyEvent = KeyEvent.KEYCODE_7,
        showInQuickPanel = true,
        controlsType = stickControls
    ),
    SDL3ImageButton(
        "sidekick_come",
        daikatana,
        offsetXPercent = 0.28f,
        offsetYPercent = 0.15f,
        sizePercent = 0.05f,
        buttonResId = R.drawable.follow,
        sdlKeyEvent = KeyEvent.KEYCODE_F,
        showInQuickPanel = true,
        controlsType = stickControls
    ),
    SDL3ImageButton(
        "sidekick_stay",
        daikatana,
        offsetXPercent = 0.34f,
        offsetYPercent = 0.15f,
        sizePercent = 0.05f,
        buttonResId = R.drawable.halt,
        sdlKeyEvent = KeyEvent.KEYCODE_V,
        showInQuickPanel = true,
        controlsType = stickControls
    ),
    SDL3ImageButton(
        "sidekick_attack",
        daikatana,
        offsetXPercent = 0.4f,
        offsetYPercent = 0.15f,
        sizePercent = 0.05f,
        buttonResId = R.drawable.crossed_pistols,
        sdlKeyEvent = KeyEvent.KEYCODE_M,
        showInQuickPanel = true,
        controlsType = stickControls
    ),
    SDL3ImageButton(
        "sidekick_get",
        daikatana,
        offsetXPercent = 0.46f,
        offsetYPercent = 0.15f,
        sizePercent = 0.05f,
        buttonResId = R.drawable.items,
        sdlKeyEvent = KeyEvent.KEYCODE_G,
        showInQuickPanel = true,
        controlsType = stickControls
    ),
    SDL3ImageButton(
        "sidekick_backoff",
        daikatana,
        offsetXPercent = 0.22f,
        offsetYPercent = 0.27f,
        sizePercent = 0.05f,
        buttonResId = R.drawable.cancel,
        sdlKeyEvent = KeyEvent.KEYCODE_N,
        showInQuickPanel = true,
        controlsType = stickControls
    ),
    SDL3ImageButton(
        "scoreboard",
        daikatana,
        offsetXPercent = 0.28f,
        offsetYPercent = 0.27f,
        sizePercent = 0.05f,
        buttonResId = R.drawable.analytics,
        sdlKeyEvent = KeyEvent.KEYCODE_TAB,
        showInQuickPanel = true,
        controlsType = stickControls
    ),
    SDL3ImageButton(
        "open_console",
        daikatana,
        offsetXPercent = 0.34f,
        offsetYPercent = 0.27f,
        sizePercent = 0.05f,
        buttonResId = R.drawable.terminal,
        sdlKeyEvent = KeyEvent.KEYCODE_GRAVE,
        showInQuickPanel = true,
        controlsType = stickControls
    ),
    // the HUD (inventory, sidekick commands): open/cycle, previous, next, use
    SDL3ImageButton(
        "hud_cycle",
        daikatana,
        offsetXPercent = 0.93f,
        offsetYPercent = 0.5f,
        sizePercent = 0.055f,
        buttonResId = R.drawable.locked_chest,
        sdlKeyEvent = KeyEvent.KEYCODE_O,
        controlsType = stickControls
    ),
    SDL3ImageButton(
        "hud_previous",
        daikatana,
        offsetXPercent = 0.36f,
        offsetYPercent = 0.9f,
        sizePercent = 0.055f,
        buttonResId = R.drawable.previous_item,
        sdlKeyEvent = KeyEvent.KEYCODE_K,
        controlsType = stickControls
    ),
    SDL3ImageButton(
        "hud_use",
        daikatana,
        offsetXPercent = 0.43f,
        offsetYPercent = 0.9f,
        sizePercent = 0.055f,
        buttonResId = R.drawable.select,
        sdlKeyEvent = KeyEvent.KEYCODE_SEMICOLON,
        controlsType = stickControls
    ),
    SDL3ImageButton(
        "hud_next",
        daikatana,
        offsetXPercent = 0.5f,
        offsetYPercent = 0.9f,
        sizePercent = 0.055f,
        buttonResId = R.drawable.next_item,
        sdlKeyEvent = KeyEvent.KEYCODE_L,
        controlsType = stickControls
    ),
    SDL3ImageButton(
        "sidekick_swap",
        daikatana,
        offsetXPercent = 0.93f,
        offsetYPercent = 0.32f,
        sizePercent = 0.055f,
        buttonResId = R.drawable.guards,
        sdlKeyEvent = KeyEvent.KEYCODE_P,
        controlsType = stickControls
    ),
    // the attack button passes its touch on, so the camera turns with the finger that fires
    SDL3AttackButton(
        "attack",
        daikatana,
        offsetXPercent = 0.8f,
        offsetYPercent = 0.49f,
        sizePercent = 0.11f,
        buttonResId = R.drawable.attack_button,
        sdlKeyEvent = KeyEvent.KEYCODE_CTRL_LEFT,
        consumeTouchEventsByDefault = false,
        ignoreOutOfBoundsTouchEvents = true,
        controlsType = stickControls
    ),
    SDL3MouseWheelButton(
        "next_weapon",
        daikatana,
        wheelUp = false,
        offsetXPercent = 0.85f,
        offsetYPercent = 0.18f,
        sizePercent = 0.055f,
        buttonResId = R.drawable.next_weapon,
        controlsType = stickControls
    ),
    SDL3MouseWheelButton(
        "prev_weapon",
        daikatana,
        wheelUp = true,
        offsetXPercent = 0.85f,
        offsetYPercent = 0.32f,
        sizePercent = 0.055f,
        buttonResId = R.drawable.prev_weapon,
        controlsType = stickControls
    ),
    SDL3ImageButton(
        "autorun",
        daikatana,
        offsetXPercent = 0.6f,
        offsetYPercent = 0.89f,
        sizePercent = 0.055f,
        sdlKeyEvent = KeyEvent.KEYCODE_SHIFT_LEFT,
        buttonResId = R.drawable.run,
        useToggle = true,
        controlsType = stickControls
    ),
    SDL3ImageButton(
        "escape",
        daikatana,
        offsetXPercent = 0.99f,
        offsetYPercent = 0.05f,
        sizePercent = 0.065f,
        buttonResId = R.drawable.pause,
        sdlKeyEvent = KeyEvent.KEYCODE_ESCAPE,
        controlsType = stickControls
    ),
    SDL3ImageButton(
        "save_game",
        daikatana,
        offsetXPercent = 0.75f,
        offsetYPercent = 0.03f,
        sizePercent = 0.05f,
        buttonResId = R.drawable.save,
        sdlKeyEvent = KeyEvent.KEYCODE_F2,
        controlsType = stickControls
    ),
    SDL3ImageButton(
        "load_game",
        daikatana,
        offsetXPercent = 0.83f,
        offsetYPercent = 0.03f,
        sizePercent = 0.05f,
        buttonResId = R.drawable.load,
        sdlKeyEvent = KeyEvent.KEYCODE_F3,
        controlsType = stickControls
    ),
    SDL3ImageButton(
        "use",
        daikatana,
        offsetXPercent = 0.93f,
        offsetYPercent = 0.68f,
        sizePercent = 0.055f,
        buttonResId = R.drawable.use,
        sdlKeyEvent = KeyEvent.KEYCODE_ENTER,
        controlsType = stickControls
    ),
    SDL3ImageButton(
        "jump",
        daikatana,
        offsetXPercent = 0.87f,
        offsetYPercent = 0.9f,
        sizePercent = 0.055f,
        buttonResId = R.drawable.jump,
        sdlKeyEvent = KeyEvent.KEYCODE_SPACE,
        controlsType = stickControls
    ),
    SDL3ImageButton(
        "crouch",
        daikatana,
        offsetXPercent = 0.78f,
        offsetYPercent = 0.9f,
        sizePercent = 0.055f,
        buttonResId = R.drawable.crouch,
        sdlKeyEvent = KeyEvent.KEYCODE_C,
        useToggle = true,
        controlsType = stickControls
    ),
    ShowSDLKeyboardButton(
        KeyboardType.SDL3Keyboard,
        daikatana,
        offsetXPercent = 0.75f,
        offsetYPercent = 0.15f,
        sizePercent = 0.08f,
        buttonResId = R.drawable.keyboard,
        controlsType = stickControls
    ),
    UpdateScreenControlsVisibilityImageButton(
        daikatana,
        offsetXPercent = 0.62f,
        offsetYPercent = 0.03f,
        sizePercent = 0.05f,
        buttonResId = R.drawable.toggles,
        controlsType = stickControls
    ))
