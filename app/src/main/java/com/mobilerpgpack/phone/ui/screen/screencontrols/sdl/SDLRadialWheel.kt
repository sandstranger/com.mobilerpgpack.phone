@file:Suppress("COMPOSE_APPLIER_CALL_MISMATCH")

package com.mobilerpgpack.phone.ui.screen.screencontrols.sdl

import android.graphics.Paint
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.changedToDown
import androidx.compose.ui.input.pointer.changedToUp
import androidx.compose.ui.input.pointer.isOutOfBounds
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.mobilerpgpack.phone.engine.EngineTypes
import com.mobilerpgpack.phone.engine.engineinfo.IEngineInfo
import com.mobilerpgpack.phone.ui.screen.screencontrols.ControlsType
import com.mobilerpgpack.phone.ui.screen.screencontrols.IScreenController
import com.mobilerpgpack.phone.ui.screen.screencontrols.IScreenControlsView
import com.mobilerpgpack.phone.ui.screen.screencontrols.ViewRenderRule
import com.mobilerpgpack.phone.ui.screen.screencontrols.ViewState
import com.mobilerpgpack.phone.utils.IKeyCodesProvider
import com.mobilerpgpack.phone.utils.PreferencesStorage
import com.mobilerpgpack.phone.utils.getComposableValue
import org.koin.compose.koinInject
import org.koin.core.qualifier.named
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

abstract class SDLRadialWheel(
    engineType: EngineTypes,
    private val offsetXPercent: Float = 0f,
    private val offsetYPercent: Float = 0f,
    private val sizePercent: Float = 0.25f,
    defaultViewRenderRule: ViewRenderRule = ViewRenderRule.Default,
    controlsType: ControlsType = ControlsType.Default,
    isDeleted: Boolean = false,
    consumeTouchEventsByDefault: Boolean = true,
    ignoreOutOfBoundsTouchEvents: Boolean = true,
    showInQuickPanel: Boolean = false) : IScreenControlsView {

    override var screenController: IScreenController? = null

    override val viewState: ViewState = ViewState(
        "radial_wheel",
        engineType,
        offsetXPercent = offsetXPercent,
        offsetYPercent = offsetYPercent,
        sizePercent = sizePercent,
        defaultViewRenderRule = defaultViewRenderRule,
        controlsType = controlsType,
        isDeletedInitialState = isDeleted,
        alwaysConsumeTouchEvents = false,
        sdlKeyEvent = Int.MIN_VALUE,
        consumeTouchEventsInitialState = consumeTouchEventsByDefault,
        touchEventsCanIgnoreOutOfBounds = true,
        ignoreOutOfBoundsTouchEventsInitialState = ignoreOutOfBoundsTouchEvents,
        showInQuickPanelInitialState = showInQuickPanel
    )

    @Composable
    override fun DrawView(isEditMode: Boolean, inGame: Boolean, size: Dp) = DrawRadialWheel(isEditMode, inGame)

    protected abstract fun onItemSelected(keyCode : Int)

    @Composable
    private fun DrawRadialWheel(isEditMode: Boolean, inGame: Boolean) {
        val backgroundColor = Color.LightGray
        val selectedColor = Color.White
        var selectedIndex by remember { mutableIntStateOf(NO_ITEM) }
        var showRadialMenu by remember { mutableStateOf(isEditMode) }
        val keyCodesProvider = koinInject<IKeyCodesProvider>()
        var pointerId by remember { mutableStateOf<PointerId?>(null) }
        val preferencesStorage: PreferencesStorage = koinInject()
        val activeEngineString = preferencesStorage.activeEngineString.getComposableValue()
        val engineInfo: IEngineInfo = koinInject(named(activeEngineString))
        val ignoreOutOfBoundsTouchEvents = viewState.ignoreOutOfBoundsTouchEvents.getComposableValue()
        val consumeTouchEvents = viewState.consumeTouchEvents.getComposableValue()
        // one paint for the labels (one was made for every label of every frame)
        val textPaint = remember {
            Paint().apply {
                isAntiAlias = true
                textAlign = Paint.Align.CENTER
            }
        }

        @Composable
        fun getMouseEventsCanBeInvokedFlow () : Boolean {
            if (inGame){
                val mouseButtonsEventsCanBeInvoked by engineInfo.mouseButtonsEventsCanBeInvokedAsFlow.collectAsState(
                    initial = false
                )
                return mouseButtonsEventsCanBeInvoked
            }
            return false
        }

        val mouseButtonsEventsCanBeInvoked = getMouseEventsCanBeInvokedFlow()
        // Read by the handler as they are now: it is no longer restarted for them. It was, and the effect below that
        // closes the wheel ran after it: a wheel opened in between was closed at once.
        val consumeEvents by rememberUpdatedState(consumeTouchEvents || mouseButtonsEventsCanBeInvoked)
        val ignoreOutOfBounds by rememberUpdatedState(ignoreOutOfBoundsTouchEvents)

        fun clearResources(){
            pointerId = null
            selectedIndex = NO_ITEM
            showRadialMenu = false
        }

        LaunchedEffect(isEditMode, mouseButtonsEventsCanBeInvoked, consumeTouchEvents,
            ignoreOutOfBoundsTouchEvents) {
            clearResources()
            showRadialMenu = isEditMode
        }

        DisposableEffect(Unit) {
            onDispose {
                clearResources()
            }
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .minimumInteractiveComponentSize()
                .pointerInput(isEditMode, inGame) {
                    if (isEditMode || !inGame){
                        return@pointerInput
                    }
                    awaitPointerEventScope {
                        while (true) {
                            val event = awaitPointerEvent()
                            val geometry = WheelGeometry(size.width.toFloat(), size.height.toFloat())

                            for (change in event.changes) {
                                val tracked = pointerId
                                when {
                                    // The closed wheel's button, read from the touch box' own size: it was a rect
                                    // kept from the closed wheel's last layout (stale after a resize while open).
                                    tracked == null && change.changedToDown() && geometry.inButton(change.position) -> {
                                        pointerId = change.id
                                        showRadialMenu = true
                                        // nothing chosen yet: the finger is in the centre. The item was taken from
                                        // the angle of the touch around the centre, near it a random one, chosen on
                                        // a mere tap.
                                        selectedIndex = geometry.itemAt(change.position)
                                    }

                                    change.id != tracked -> {}

                                    change.changedToUp() || (!ignoreOutOfBounds &&
                                            change.isOutOfBounds(size, extendedTouchPadding)) -> {
                                        val chosen = selectedIndex
                                        clearResources()
                                        // let go in the centre: closed, nothing chosen
                                        if (chosen != NO_ITEM) {
                                            onItemSelected(keyCodesProvider.getKeyCode(ITEM_LABELS[chosen].first()))
                                        }
                                    }

                                    // the system took the touch (a cancel: not pressed, the up consumed): closed,
                                    // nothing chosen. It chose the item under the finger.
                                    !change.pressed -> clearResources()

                                    change.positionChanged() -> selectedIndex = geometry.itemAt(change.position)
                                }

                                if (consumeEvents && (tracked != null || pointerId != null)) {
                                    change.consume()
                                }
                            }
                        }
                    }
                }
        ) {
            if (showRadialMenu) {
                Canvas(Modifier.fillMaxSize()) {
                    val thinStroke = 2.dp.toPx()
                    val thickStroke = 4.dp.toPx()
                    val minDim = size.minDimension
                    // the chosen item's thick line inside the view too (half of it was out)
                    val radius = minDim / 2f - thickStroke / 2f
                    val selected = selectedIndex

                    drawCircle(backgroundColor, radius, center = center, style = Stroke(width = thinStroke))

                    // All the items in the background colour, then the chosen one over them. Its neighbours were left
                    // out instead (their lines over its own): their far edges and arcs were missing.
                    for (i in 0 until ITEMS_COUNT) {
                        drawItem(i, radius, backgroundColor, thinStroke)
                    }
                    if (selected != NO_ITEM) {
                        drawItem(selected, radius, selectedColor, thickStroke)
                    }

                    // the centre, where letting go chooses nothing
                    drawCircle(backgroundColor, minDim * BUTTON_SIZE / 2f, center = center,
                        style = Stroke(width = thinStroke))

                    for (i in 0 until ITEMS_COUNT) {
                        val isSelected = i == selected
                        val mid = Math.toRadians((-90f + i * ANGLE_PER_ITEM + ANGLE_PER_ITEM / 2).toDouble())
                        val rText = radius * 0.65f
                        val tx = center.x + cos(mid).toFloat() * rText
                        val ty = center.y + sin(mid).toFloat() * rText

                        textPaint.color = (if (isSelected) selectedColor else backgroundColor).toArgb()
                        textPaint.textSize = if (isSelected) minDim / 5f else minDim / 6f
                        // centred on its point (the baseline was a third of the size below it)
                        val baseline = ty - (textPaint.ascent() + textPaint.descent()) / 2f
                        drawIntoCanvas {
                            it.nativeCanvas.drawText(ITEM_LABELS[i], tx, baseline, textPaint)
                        }
                    }
                }
            } else {
                Canvas(Modifier.fillMaxSize()) {
                    val strokeWidthPx = 2.dp.toPx()
                    val radius = size.minDimension * BUTTON_SIZE / 2f - strokeWidthPx
                    drawCircle(backgroundColor, radius, center = center, style = Stroke(width = strokeWidthPx))
                }
            }
        }
    }

    private fun DrawScope.drawItem(index: Int, radius: Float, color: Color, strokeWidth: Float) {
        drawArc(
            color = color,
            startAngle = -90f + index * ANGLE_PER_ITEM,
            sweepAngle = ANGLE_PER_ITEM,
            useCenter = true,
            topLeft = Offset(center.x - radius, center.y - radius),
            size = Size(radius * 2, radius * 2),
            style = Stroke(width = strokeWidth, join = StrokeJoin.Miter)
        )
    }

    // The wheel in the view (px): the closed one's button in the middle, the open one's items around its centre
    private class WheelGeometry(width: Float, height: Float) {
        private val center = Offset(width / 2f, height / 2f)
        private val halfButtonWidth = width * BUTTON_SIZE / 2f
        private val halfButtonHeight = height * BUTTON_SIZE / 2f
        // as far as the button reaches: the finger that opened the wheel starts in it
        private val deadZoneRadius = min(width, height) * BUTTON_SIZE / 2f

        fun inButton(position: Offset) =
            abs(position.x - center.x) <= halfButtonWidth && abs(position.y - center.y) <= halfButtonHeight

        // The item at the finger: by its angle from the top, clockwise; none in the centre
        fun itemAt(position: Offset): Int {
            val dx = position.x - center.x
            val dy = position.y - center.y
            if (dx * dx + dy * dy < deadZoneRadius * deadZoneRadius) {
                return NO_ITEM
            }
            var angle = Math.toDegrees(atan2(dy.toDouble(), dx.toDouble())).toFloat() + 90f
            if (angle < 0f) {
                angle += 360f
            }
            return (angle / ANGLE_PER_ITEM).toInt().coerceIn(0, ITEMS_COUNT - 1)
        }
    }

    private companion object{
        private const val ITEMS_COUNT = 10
        private const val ANGLE_PER_ITEM = 360f / ITEMS_COUNT
        private const val NO_ITEM = -1
        // the closed wheel's button, of the view's side
        private const val BUTTON_SIZE = 0.315f
        private val ITEM_LABELS = List(ITEMS_COUNT) { it.toString() }
    }
}