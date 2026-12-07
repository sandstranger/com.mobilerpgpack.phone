package com.mobilerpgpack.phone.ui.screen.screencontrols.sdl

import android.view.KeyEvent
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.changedToDown
import androidx.compose.ui.input.pointer.isOutOfBounds
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.mobilerpgpack.phone.R
import com.mobilerpgpack.phone.engine.EngineTypes
import com.mobilerpgpack.phone.engine.engineinfo.IEngineInfo
import com.mobilerpgpack.phone.ui.screen.screencontrols.ControlsType
import com.mobilerpgpack.phone.ui.screen.screencontrols.IScreenController
import com.mobilerpgpack.phone.ui.screen.screencontrols.IScreenControlsView
import com.mobilerpgpack.phone.ui.screen.screencontrols.ViewRenderRule
import com.mobilerpgpack.phone.ui.screen.screencontrols.ViewState
import com.mobilerpgpack.phone.utils.PreferencesStorage
import com.mobilerpgpack.phone.utils.getComposableValue
import org.koin.compose.koinInject
import org.koin.core.component.KoinComponent
import org.koin.core.qualifier.named
import kotlin.math.abs
import kotlin.math.min

abstract class Dpad(
    engineType: EngineTypes,
    private val offsetXPercent: Float = 0f,
    private val offsetYPercent: Float = 0f,
    private val sizePercent: Float = 0.25f,
    defaultViewRenderRule: ViewRenderRule = ViewRenderRule.Default,
    controlsType: ControlsType = ControlsType.Default,isDeleted : Boolean = false,
    consumeTouchEventsByDefault : Boolean = true,
    ignoreOutOfBoundsTouchEvents : Boolean = false,
    showInQuickPanel : Boolean = false) : KoinComponent,
    IScreenControlsView {

    private val dpadButtonState: ViewState

    // The four arrows: their pictures and key codes. Only drawn: the dpad as a whole takes the touches.
    private val dpadButtons: Collection<ViewState>

    final override var screenController: IScreenController? = null

    final override val viewState: ViewState get() = dpadButtonState

    init {
        val buttons = mutableListOf<ViewState>()
        buttons.add(
            ViewState(
                DPAD_DOWN,
                engineType,
                sdlKeyEvent = KeyEvent.KEYCODE_DPAD_DOWN,
                buttonResId = R.drawable.dpad_down
            )
        )
        buttons.add(
            ViewState(
                DPAD_UP,
                engineType,
                sdlKeyEvent = KeyEvent.KEYCODE_DPAD_UP,
                buttonResId = R.drawable.dpad_up
            )
        )
        buttons.add(
            ViewState(
                DPAD_LEFT,
                engineType,
                sdlKeyEvent = KeyEvent.KEYCODE_DPAD_LEFT,
                buttonResId = R.drawable.dpad_left
            )
        )
        buttons.add(
            ViewState(
                DPAD_RIGHT,
                engineType,
                sdlKeyEvent = KeyEvent.KEYCODE_DPAD_RIGHT,
                buttonResId = R.drawable.dpad_right
            )
        )
        dpadButtons = buttons
        dpadButtonState = ViewState(
            DPAD_ID,
            engineType,
            offsetXPercent = offsetXPercent,
            offsetYPercent = offsetYPercent,
            sizePercent = sizePercent,
            defaultViewRenderRule = defaultViewRenderRule,
            controlsType = controlsType,
            isDeletedInitialState = isDeleted,
            alwaysConsumeTouchEvents = false,
            consumeTouchEventsInitialState = consumeTouchEventsByDefault,
            touchEventsCanIgnoreOutOfBounds = true,
            ignoreOutOfBoundsTouchEventsInitialState = ignoreOutOfBoundsTouchEvents,
            showInQuickPanelInitialState = showInQuickPanel
        )
    }

    private val buttonsById: Map<String, ViewState> = dpadButtons.associateBy { it.id }

    // The fingers on the dpad and the direction each points at (null: the centre), the keys held for them.
    // Only the UI thread touches it.
    private class DpadTouches {
        val directions = HashMap<PointerId, Int?>()
        var keysDown: Set<Int> = emptySet()
    }

    @Composable
    final override fun DrawView(isEditMode: Boolean, inGame: Boolean, size: Dp) {
        // only in the game: in the editor and the settings' previews it is only drawn
        val active = inGame && !isEditMode
        val touches = remember { DpadTouches() }

        // Let go when it stops taking touches (the editor opened) or leaves the screen: the game kept the key down
        LaunchedEffect(active) {
            if (!active) {
                releaseAll(touches)
            }
        }

        DisposableEffect(Unit) {
            onDispose {
                releaseAll(touches)
            }
        }

        // The arrows on a 3x3 grid in the dpad's square, its outer ones up to its edges. They were 0.4 of it at 0.33
        // from the centre: out of the square by 3% on every side (over the neighbours, off the screen at its edge,
        // past the clamp) and over each other at the corners.
        val buttonSize = size * BUTTON_SIZE
        val offsetAmount = (size - buttonSize) / 2
        // Not in the launcher's editor: the engine's natives are not registered there, and the touch modifier's
        // mouse buttons flow threw UnsatisfiedLinkError (needToInvokeMouseButtonsEvents)
        val touchModifier = if (inGame) Modifier.dpadTouchModifier(active, touches) else Modifier

        Box(modifier = Modifier
            .fillMaxSize()
            .then(touchModifier),
            contentAlignment = Alignment.Center
        ) {
            for (button in dpadButtons) {
                val offsetX = when (button.id) {
                    DPAD_LEFT -> -offsetAmount
                    DPAD_RIGHT -> offsetAmount
                    else -> 0.dp
                }
                val offsetY = when (button.id) {
                    DPAD_UP -> -offsetAmount
                    DPAD_DOWN -> offsetAmount
                    else -> 0.dp
                }
                Image(painter = painterResource(button.buttonResId),
                    contentDescription = button.id,
                    modifier = Modifier
                        .offset(x = offsetX, y = offsetY)
                        .size(buttonSize))
            }
        }
    }

    protected abstract fun onTouchDown(keyCode: Int)

    protected abstract fun onTouchUp(keyCode: Int)

    // The whole dpad takes the touches: the direction is where the finger is from the centre, followed as it slides.
    // Each arrow was its own button, a finger kept to the one it came down on: sliding from one to the next let the
    // first go (or kept it, out of bounds ignored) and never pressed the next one.
    @Composable
    private fun Modifier.dpadTouchModifier(active: Boolean, touches: DpadTouches): Modifier {
        val preferencesStorage: PreferencesStorage = koinInject()
        val activeEngineString = remember { preferencesStorage.activeEngineString.value!! }
        val engineInfo: IEngineInfo = koinInject(named(activeEngineString))
        val mouseButtonsEventsCanBeInvoked by engineInfo.mouseButtonsEventsCanBeInvokedAsFlow.collectAsState(
            initial = false)
        val consumeTouchEvents = viewState.consumeTouchEvents.getComposableValue()
        // read by the handler as they are now: it is not restarted for them (a restart left the keys held for the
        // fingers it had)
        val consumeEvents by rememberUpdatedState(consumeTouchEvents || mouseButtonsEventsCanBeInvoked)
        val ignoreOutOfBounds by rememberUpdatedState(viewState.ignoreOutOfBoundsTouchEvents.getComposableValue())

        return this.pointerInput(active) {
            if (!active) {
                return@pointerInput
            }

            awaitPointerEventScope {
                while (true) {
                    val event = awaitPointerEvent()
                    for (change in event.changes) {
                        val tracked = change.id in touches.directions
                        when {
                            !tracked && change.changedToDown() ->
                                touches.directions[change.id] = keyAt(change.position, size)

                            !tracked -> {}

                            // lifted, or out of the dpad (unless out of bounds is ignored): let go of for good
                            !change.pressed ||
                                    (!ignoreOutOfBounds && change.isOutOfBounds(size, extendedTouchPadding)) ->
                                touches.directions.remove(change.id)

                            else -> touches.directions[change.id] = keyAt(change.position, size)
                        }

                        if (consumeEvents) {
                            change.consume()
                        }
                    }
                    updateKeys(touches)
                }
            }
        }
    }

    // The arrow a finger at this point means: the nearer axis, the side of the centre on it; none in the centre
    private fun keyAt(position: Offset, size: IntSize): Int? {
        val dx = position.x - size.width / 2f
        val dy = position.y - size.height / 2f
        val deadZone = min(size.width, size.height) * DEAD_ZONE
        if (dx * dx + dy * dy < deadZone * deadZone) {
            return null
        }
        val id = if (abs(dx) > abs(dy)) {
            if (dx > 0) DPAD_RIGHT else DPAD_LEFT
        } else {
            if (dy > 0) DPAD_DOWN else DPAD_UP
        }
        return buttonsById[id]?.sdlKeyCode?.value
    }

    // A key is down while a finger points at it: let go of the others first, then press the new ones (a slide from
    // up to right: up released, right pressed)
    private fun updateKeys(touches: DpadTouches) {
        val keys = touches.directions.values.filterNotNullTo(HashSet())
        if (keys == touches.keysDown) {
            return
        }
        touches.keysDown.forEach { if (it !in keys) onTouchUp(it) }
        keys.forEach { if (it !in touches.keysDown) onTouchDown(it) }
        touches.keysDown = keys
    }

    private fun releaseAll(touches: DpadTouches) {
        touches.directions.clear()
        updateKeys(touches)
    }

    private companion object {
        private const val DPAD_ID = "dpad"
        private const val DPAD_LEFT = "DpadLeft"
        private const val DPAD_RIGHT = "DpadRight"
        private const val DPAD_DOWN = "DpadDown"
        private const val DPAD_UP = "DpadUp"

        // an arrow's side, of the dpad's
        private const val BUTTON_SIZE = 0.4f
        // the centre without a direction (of the dpad's side): up to the arrows' inner edges
        private const val DEAD_ZONE = 0.1f
    }
}