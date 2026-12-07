package com.mobilerpgpack.phone.ui.screen.screencontrols.sdl

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.changedToDown
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.mobilerpgpack.phone.engine.EngineTypes
import com.mobilerpgpack.phone.engine.engineinfo.IEngineInfo
import com.mobilerpgpack.phone.ui.screen.screencontrols.ControlsType
import com.mobilerpgpack.phone.ui.screen.screencontrols.IScreenController
import com.mobilerpgpack.phone.ui.screen.screencontrols.IScreenControlsView
import com.mobilerpgpack.phone.ui.screen.screencontrols.ViewRenderRule
import com.mobilerpgpack.phone.ui.screen.screencontrols.ViewState
import com.mobilerpgpack.phone.utils.PreferencesStorage
import com.mobilerpgpack.phone.utils.VirtualControllerJnaLayer
import org.koin.core.component.KoinComponent
import org.koin.core.component.get
import org.koin.core.qualifier.named
import kotlin.math.abs
import kotlin.math.min

abstract class SDLOnScreenStick(engineType: EngineTypes,
                                stickType : StickType = StickType.LeftStick,
                                private val offsetXPercent: Float = 0f,
                                private val offsetYPercent: Float = 0f,
                                private val sizePercent: Float = 0.13f,
                                private val alpha: Float = 0.65f,
                                defaultViewRenderRule: ViewRenderRule = ViewRenderRule.Default,
                                controlsType: ControlsType = ControlsType.Default,
                                isDeleted : Boolean = false,
                                showInQuickPanel : Boolean = false) : IScreenControlsView, KoinComponent {

    private val axisX = stickType.value * 2
    private val axisY = stickType.value * 2 + 1
    private val controllerJnaLayer : VirtualControllerJnaLayer by lazy {
        get <VirtualControllerJnaLayer>().apply { initializeJna(virtualControllerLibraryName) }
    }

    protected val engineInfo by lazy {
        val preferencesStorage : PreferencesStorage = get()
        get <IEngineInfo> (named(preferencesStorage.activeEngineString.value!!))
    }

    final override var screenController: IScreenController? = null

    protected abstract val virtualControllerLibraryName : String

    final override val viewState: ViewState = ViewState(
        if (stickType == StickType.LeftStick) LEFT_STICK_ID else RIGHT_STICK_ID,
        engineType,
        offsetXPercent = offsetXPercent,
        offsetYPercent = offsetYPercent,
        sizePercent = sizePercent,
        alpha = alpha,
        defaultViewRenderRule = defaultViewRenderRule,
        controlsType = controlsType,
        isDeletedInitialState = isDeleted,
        showInQuickPanelInitialState = showInQuickPanel)

    @Composable
    override fun DrawView(isEditMode: Boolean, inGame: Boolean, size: Dp) = DrawStick(isEditMode, inGame)

    @Composable
    private fun DrawStick(isEditMode: Boolean, inGame: Boolean) {
        // Only in the game: in the editor and in the settings' preview the stick is only drawn
        val active = inGame && !isEditMode
        // Where the finger holding the stick is (the canvas' px); unspecified when none is
        var finger by remember { mutableStateOf(Offset.Unspecified) }

        fun release() {
            if (finger.isSpecified) {
                finger = Offset.Unspecified
                releaseStick()
            }
        }

        // The stick let go when it stops taking touches (the editor opened) or leaves the screen: else the game keeps
        // the last push, the player walking on with no finger on the stick
        LaunchedEffect(active) {
            if (!active) {
                release()
            }
        }

        DisposableEffect(Unit) {
            onDispose {
                release()
            }
        }

        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    clip = false
                    compositingStrategy = CompositingStrategy.ModulateAlpha
                }
                .minimumInteractiveComponentSize()
                .pointerInput(active) {
                    if (!active) {
                        return@pointerInput
                    }

                    awaitPointerEventScope {
                        var dragId: PointerId? = null
                        fun moveTo(position: Offset) {
                            finger = position
                            val axes = StickGeometry(size.width.toFloat(), size.height.toFloat(),
                                STROKE_WIDTH.toPx()).axes(position)
                            moveStick(axes.x, axes.y)
                        }

                        while (true) {
                            val event = awaitPointerEvent()
                            // The holding finger first: one lifted and another put down in the same event, the new
                            // one takes the stick
                            event.changes.firstOrNull { it.id == dragId }?.let { change ->
                                if (!change.pressed) {
                                    dragId = null
                                    release()
                                } else if (change.position != finger) {
                                    moveTo(change.position)
                                }
                            }

                            if (dragId == null) {
                                // The push sent on the touch itself too: with the finger then held still (no moves)
                                // the knob was drawn pushed and the game got nothing
                                event.changes.firstOrNull { it.changedToDown() }?.let { change ->
                                    dragId = change.id
                                    moveTo(change.position)
                                }
                            }

                            event.changes.forEach { it.consume() }
                        }
                    }
                }
        ) {
            val strokeWidth = STROKE_WIDTH.toPx()
            val geometry = StickGeometry(size.width, size.height, strokeWidth)

            drawCircle(
                color = Color.Gray,
                radius = geometry.outerRadius,
                center = geometry.center,
                style = Stroke(width = strokeWidth)
            )

            val heldAt = finger
            if (heldAt.isSpecified) {
                drawCircle(
                    color = Color.Gray,
                    radius = geometry.knobRadius,
                    center = geometry.knobCenter(heldAt),
                    style = Stroke(width = strokeWidth)
                )
            }
        }
    }

    private fun moveStick(x: Float, y: Float) {
        controllerJnaLayer.apply {
            destroyVirtualControllerAsync(engineInfo)
            initializeVirtualControllerAsync()
            setControllerAxis(axisX, getAxisValue(x), axisY, getAxisValue(y))
        }
    }

    // Only the axes: a let go needs no controller made, nor remade (a new one starts centred)
    private fun releaseStick() = controllerJnaLayer.setControllerAxis(axisX, 0f, axisY, 0f)

    private fun getAxisValue (sourceValue: Float) = when {
        abs(sourceValue) < STICK_DEAD_ZONE -> 0f
        sourceValue > 0 -> (sourceValue * STICK_SCALE).coerceAtMost(1f)
        else -> (sourceValue * STICK_SCALE).coerceAtLeast(-1f)
    }

    // The stick's circles, one for the drawing and the touches (the canvas' size, in px)
    private class StickGeometry(width: Float, height: Float, strokeWidth: Float) {
        private val minDim = min(width, height)
        val center = Offset(width / 2f, height / 2f)
        val outerRadius = minDim / 2f - strokeWidth
        val knobRadius = minDim / 5f
        // The finger this far from the centre is a full push: the knob's edge on the ring
        private val fullPushRadius = (outerRadius - knobRadius).coerceAtLeast(1f)
        // The knob drawn a bit past the ring, as far as the canvas goes
        private val maxKnobDistance = min(fullPushRadius + knobRadius * KNOB_OVERSHOOT,
            minDim / 2f - knobRadius).coerceAtLeast(0f)

        fun knobCenter(finger: Offset): Offset {
            val push = finger - center
            val distance = push.getDistance()
            return if (distance > maxKnobDistance) center + push * (maxKnobDistance / distance) else finger
        }

        // The push as the stick's axes, its length 0..1 in every direction, as a gamepad's round stick. Each axis was
        // clamped on its own: off the axes the push went past 1 (1.2 on a diagonal), the player faster that way
        fun axes(finger: Offset): Offset {
            val push = (finger - center) / fullPushRadius
            val length = push.getDistance()
            return if (length > 1f) push / length else push
        }
    }

    private companion object{
        private const val STICK_DEAD_ZONE = 0.05f
        private const val STICK_SCALE = 1.0f
        private const val KNOB_OVERSHOOT = 0.3f
        private val STROKE_WIDTH = 2.dp
        private const val LEFT_STICK_ID = "left_onscreen_stick"
        private const val RIGHT_STICK_ID = "right_onscreen_stick"
    }
}
