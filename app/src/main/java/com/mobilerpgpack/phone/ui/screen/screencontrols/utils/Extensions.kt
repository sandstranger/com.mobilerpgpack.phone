package com.mobilerpgpack.phone.ui.screen.screencontrols.utils

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.retain.retain
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.BlendModeColorFilter
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.changedToDown
import androidx.compose.ui.input.pointer.changedToUp
import androidx.compose.ui.input.pointer.isOutOfBounds
import androidx.compose.ui.input.pointer.pointerInput
import com.mobilerpgpack.phone.engine.engineinfo.IEngineInfo
import com.mobilerpgpack.phone.ui.screen.screencontrols.ViewState
import com.mobilerpgpack.phone.utils.PreferencesStorage
import com.mobilerpgpack.phone.utils.getComposableValue
import org.koin.compose.koinInject
import org.koin.core.qualifier.named

@Composable
fun Modifier.onTouchDown(
    isEditMode: Boolean, ignoreConsuming: Boolean = false,
    onTouchDown: () -> Unit
): Modifier {
    val preferencesStorage: PreferencesStorage = koinInject()
    val activeEngineString = remember { preferencesStorage.activeEngineString.value!! }
    val engineInfo: IEngineInfo = koinInject(named(activeEngineString))
    val mouseButtonsEventsCanBeInvoked by engineInfo.mouseButtonsEventsCanBeInvokedAsFlow.collectAsState(
        initial = false
    )
    var pointerId by remember { mutableStateOf<PointerId?>(null) }
    val ignoreConsuming = remember(ignoreConsuming) { ignoreConsuming }
    // the handler outlives compositions: the action as it is now
    val currentOnTouchDown by rememberUpdatedState(onTouchDown)

    LaunchedEffect(isEditMode, mouseButtonsEventsCanBeInvoked) {
        pointerId = null
    }

    DisposableEffect(Unit) {
        onDispose {
            pointerId = null
        }
    }

    return this.pointerInput(isEditMode, mouseButtonsEventsCanBeInvoked) {
        // the editor moves views: a touch there did the action (isEditMode was only a key)
        if (isEditMode) {
            return@pointerInput
        }
        awaitPointerEventScope {
            while (true) {
                val event = awaitPointerEvent()
                for (change in event.changes) {
                    change.apply {
                        when{
                            changedToDown() && pointerId == null -> {
                                pointerId = id
                                currentOnTouchDown()
                            }

                            (changedToUp() || isOutOfBounds(size, extendedTouchPadding) ||
                                    !pressed) && pointerId == id -> {
                                pointerId = null
                            }
                        }

                        if (!ignoreConsuming) {
                            consume()
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun Modifier.touchListenerModifier(
    isEditMode: Boolean, viewState: ViewState, changeItemColor: Boolean = true,
    onTouchDown: () -> Unit = {}, onTouchUp: () -> Unit = {},
    onColorFilterChanged : (colorFilter : BlendModeColorFilter?) -> Unit = {},
    consumePress : () -> Boolean = { false }): Modifier {
    var inToggleMode by remember { mutableStateOf(false) }
    var isPressed by remember { mutableStateOf(false) }
    val isEditMode by remember(isEditMode) { mutableStateOf(isEditMode) }
    val viewState = remember { viewState }
    val preferencesStorage: PreferencesStorage = koinInject()
    val activeEngineString = remember { preferencesStorage.activeEngineString.value!! }
    val engineInfo: IEngineInfo = koinInject(named(activeEngineString))
    val mouseButtonsEventsCanBeInvoked by engineInfo.mouseButtonsEventsCanBeInvokedAsFlow.collectAsState(
        initial = false
    )
    val ignoreOutOfBoundsTouchEvents =viewState.ignoreOutOfBoundsTouchEvents.getComposableValue()
    val consumeTouchEvents =viewState.consumeTouchEvents.getComposableValue()
    val useViewAsToggle = viewState.useViewAsToggle.getComposableValue()
    var pointerId by remember { mutableStateOf<PointerId?>(null) }
    val sdlKeyCode = viewState.sdlKeyCode.getComposableValue()
    val yellowColorFilter = retain { BlendModeColorFilter(Color.Yellow, BlendMode.SrcAtop) }
    // The actions as they are now: the handler and the effects outlive compositions. The dispose's release was the
    // first composition's onTouchUp, with the key code of then: after the key was changed in the editor, a button
    // held while the controls went away left its new key down.
    val currentOnTouchDown by rememberUpdatedState(onTouchDown)
    val currentOnTouchUp by rememberUpdatedState(onTouchUp)
    val currentOnColorFilterChanged by rememberUpdatedState(onColorFilterChanged)
    val currentConsumePress by rememberUpdatedState(consumePress)

    fun clearResources() {
        pointerId = null
        if (inToggleMode || isPressed) {
            currentOnTouchUp()
        }
        isPressed = false
        inToggleMode = false
    }

    LaunchedEffect(isEditMode, mouseButtonsEventsCanBeInvoked, consumeTouchEvents,
        ignoreOutOfBoundsTouchEvents, useViewAsToggle, sdlKeyCode) {
        clearResources()
    }

    LaunchedEffect(inToggleMode, isEditMode, useViewAsToggle) {
        currentOnColorFilterChanged(if (inToggleMode && !isEditMode && useViewAsToggle) yellowColorFilter else null)
    }

    DisposableEffect(Unit) {
        onDispose {
            clearResources()
        }
    }

    return this.pointerInput(
        isEditMode, mouseButtonsEventsCanBeInvoked,
        consumeTouchEvents, ignoreOutOfBoundsTouchEvents, useViewAsToggle,
        sdlKeyCode
    ) {
        if (isEditMode) {
            return@pointerInput
        }

        awaitPointerEventScope {
            // asked when a press starts, keeps that whole press from reaching the touch screen behind the view
            var consumeCurrentPress = false
            while (true) {
                val event = awaitPointerEvent()
                val consumeEvents = consumeTouchEvents || mouseButtonsEventsCanBeInvoked
                for (change in event.changes) {
                    change.apply {
                        val isCurrentPress = pointerId == id
                        when{
                            changedToDown() && pointerId == null -> {
                                pointerId = id
                                if (!useViewAsToggle) {
                                    isPressed = true
                                    currentOnTouchDown()
                                } else {
                                    if (!inToggleMode) {
                                        currentOnTouchDown()
                                    } else {
                                        currentOnTouchUp()
                                    }
                                    inToggleMode = !inToggleMode
                                }
                                consumeCurrentPress = currentConsumePress()
                            }

                            (changedToUp() || (isOutOfBounds(size, extendedTouchPadding) && !ignoreOutOfBoundsTouchEvents) ||
                                        !pressed) && pointerId == id -> {
                                pointerId = null
                                if (!useViewAsToggle) {
                                    isPressed = false
                                    currentOnTouchUp()
                                }
                            }
                        }

                        if (consumeEvents || (consumeCurrentPress && (isCurrentPress || pointerId == id))) {
                            consume()
                        }
                    }
                }
            }
        }
    }
}