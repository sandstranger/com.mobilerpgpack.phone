package com.mobilerpgpack.phone.ui.screen.screencontrols.sdl

import android.view.InputDevice
import android.view.MotionEvent
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.changedToDown
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.constrainWidth
import androidx.lifecycle.MutableLiveData
import com.mobilerpgpack.phone.engine.EngineTypes
import com.mobilerpgpack.phone.engine.engineinfo.IEngineInfo
import com.mobilerpgpack.phone.ui.screen.screencontrols.ControlsProvider
import com.mobilerpgpack.phone.ui.screen.screencontrols.ControlsType
import com.mobilerpgpack.phone.ui.screen.screencontrols.IScreenControlsView
import com.mobilerpgpack.phone.ui.screen.screencontrols.ScreenController
import com.mobilerpgpack.phone.utils.PreferencesStorage
import com.mobilerpgpack.phone.utils.getComposableValue
import com.mobilerpgpack.phone.utils.keyCodeMap
import org.koin.compose.koinInject
import org.koin.core.component.KoinComponent
import org.koin.core.component.get
import org.koin.core.qualifier.named
import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.roundToInt

abstract class SDLScreenController : ScreenController(), KoinComponent {
    private val _isZoomMode = MutableLiveData(false)

    private val customViews : MutableMap<EngineTypes,
            MutableMap<ControlsType,Collection<IScreenControlsView>>> = mutableMapOf()

    protected abstract val viewWidth : Int

    protected abstract val viewHeight : Int

    protected abstract fun getMouseX(): Float

    protected abstract fun getMouseY(): Float

    final override var isZoomMode
        get() = _isZoomMode.value!!
        set(value){
            _isZoomMode.value = value
        }

    @Composable
    final override fun DrawTouchScreen(activeEngine : EngineTypes, blockTouchCameraEvents : Boolean, inSafeArea : Boolean,
                                       isEditMode: Boolean, inGame: Boolean, content: @Composable () -> Unit) {

        // The overlay's size, given to the touch box by its parent: the controls are laid in all of it (the touch box
        // covers only the game's picture). In the safe area mode it is that area already: the decor view is padded to
        // it (displayInSafeArea), the game's surface and this overlay with it - inSafeArea needs nothing more here.
        var areaWidth by remember { mutableIntStateOf(0) }
        var areaHeight by remember { mutableIntStateOf(0) }

        // The controls from the overlay's corner, as big as it. They were forced to the decor's size inside the touch
        // box, narrower with a game of another aspect (a 4:3 game on a 20:9 screen): Compose centres a child bigger
        // than its constraints, so they were shifted left by half the difference from where the editor shows them,
        // the left ones off the screen. And padded to the safe area once more (safeDrawingPadding: the decor view
        // already is), with the decor's full size: shifted by the insets of the other side.
        val contentModifier = Modifier.layout { measurable, constraints ->
            val width = areaWidth.takeIf { it > 0 } ?: constraints.maxWidth
            val height = areaHeight.takeIf { it > 0 } ?: constraints.maxHeight
            val placeable = measurable.measure(Constraints.fixed(width, height))
            // within the constraints, the rest out to the right and bottom: never centred
            layout(constraints.constrainWidth(width), constraints.constrainHeight(height)) { placeable.place(0, 0) }
        }

        if (!inGame){
            Box(modifier = contentModifier){ content() }
            return
        }

        val preferencesStorage : PreferencesStorage = koinInject()
        val engineInfo : IEngineInfo = koinInject(named(activeEngine.name))
        // The touch box' size (px): the game's aspect fitted in the screen, as SDLSurface sizes itself
        var mWidth by remember { mutableFloatStateOf(0.0f) }
        var mHeight by remember { mutableFloatStateOf(0.0f) }
        val mouseButtonsEventsCanBeInvoked by engineInfo.mouseButtonsEventsCanBeInvokedAsFlow.collectAsState(initial = false)
        val alwaysUseFullScreenTouchMode = preferencesStorage.alwaysUseFullScreenTouchMode.getComposableValue()
        val useTouchFullScreenMode by remember(alwaysUseFullScreenTouchMode,
            engineInfo.touchFullScreenModeCanBeUsed, mouseButtonsEventsCanBeInvoked) {
            mutableStateOf(alwaysUseFullScreenTouchMode && engineInfo.touchFullScreenModeCanBeUsed &&
                    !mouseButtonsEventsCanBeInvoked) }
        val enableTouchScreenPressingEvents = preferencesStorage.enableTouchScreenPressingEvents.getComposableValue()
        val enableAbsoluteTouchMouseMode = preferencesStorage.enableAbsoluteTouchMouseMode.getComposableValue()
        val zoomSensitivity by rememberUpdatedState(
            preferencesStorage.zoomSensitivity.getComposableValue(DEFAULT_ZOOM_SENSITIVITY))
        val isZoomMode = _isZoomMode.getComposableValue()
        val touch = remember { TrackedTouch() }

        fun send(action: Int, x: Float, y: Float, pressure: Float) {
            touch.lastSentX = x
            touch.lastSentY = y
            handlePointer(DEFAULT_POINTER_ID, pressure, x, y, mWidth, mHeight, action, touch.deviceId,
                touch.useTouchPressEvents)
        }

        // The finger let go where the game last had it: it was sent up at (0, 0), the corner of the screen
        fun clearResources(){
            if (touch.pointerId != null) {
                send(MotionEvent.ACTION_UP, touch.lastSentX, touch.lastSentY, 0f)
                touch.pointerId = null
                touch.useTouchPressEvents = false
            }
        }

        // The handler restarts with these (cancelled, the finger it held is not let go by it). Let go here, unless a
        // new handler already started: it did that itself, and may hold a new finger, which was let go then.
        val handlerKeys = arrayOf<Any>(isZoomMode, isEditMode, mouseButtonsEventsCanBeInvoked, blockTouchCameraEvents,
            enableTouchScreenPressingEvents, enableAbsoluteTouchMouseMode)
        val handlerStartsAtKeys = remember(*handlerKeys) { touch.handlerStarts }

        LaunchedEffect(*handlerKeys) {
            if (touch.handlerStarts == handlerStartsAtKeys) {
                clearResources()
            }
        }

        DisposableEffect(Unit) {
            onDispose {
                clearResources()
            }
        }

        Box(modifier = Modifier
            .layout { measurable, constraints ->
                val widthSize = constraints.maxWidth
                val heightSize = constraints.maxHeight
                areaWidth = widthSize
                areaHeight = heightSize
                // read here, not kept from the first composition: 0 then if the game set its size after
                val gameWidth = viewWidth
                val gameHeight = viewHeight

                var resultWidth = widthSize.toFloat()
                var resultHeight = heightSize.toFloat()
                // (a zero height made the aspect infinite and the sizes NaN: roundToInt threw)
                if (gameWidth > 0 && gameHeight > 0 && !useTouchFullScreenMode) {
                    val myAspect = 1.0f * gameWidth / gameHeight
                    resultHeight = resultWidth / myAspect
                    if (resultHeight > heightSize) {
                        resultHeight = heightSize.toFloat()
                        resultWidth = resultHeight * myAspect
                    }
                }
                // only written here (the touch handler reads them): read back, the layout observed its own write
                mWidth = resultWidth
                mHeight = resultHeight

                val placeable = measurable.measure(
                    Constraints.fixed(resultWidth.roundToInt(), resultHeight.roundToInt())
                )

                layout(resultWidth.roundToInt(), resultHeight.roundToInt()) {
                    placeable.place(0, 0)
                }
            }
            .pointerInput(*handlerKeys) {
                // what the handler before this one held is let go first, before this one sends a finger down
                touch.handlerStarts++
                clearResources()
                if (isEditMode || blockTouchCameraEvents) {
                    return@pointerInput
                }

                val useAbsoluteTouchMode = enableAbsoluteTouchMouseMode || !mouseButtonsEventsCanBeInvoked
                val useTouchPressEvents = mouseButtonsEventsCanBeInvoked && enableTouchScreenPressingEvents && !isZoomMode

                awaitPointerEventScope {
                    // The fingers put on the screen itself: one taken by a control (the stick, a button) is not part
                    // of a pinch. All pressed ones were counted: holding a stick and touching the map zoomed.
                    val screenPointers = mutableSetOf<PointerId>()
                    // How far the fingers spread or closed (log of the ratio) since the last wheel step sent
                    var pinchSpread = 0f

                    while (true) {
                        val event = awaitPointerEvent()
                        for (change in event.changes) {
                            if (change.changedToDown()) {
                                screenPointers += change.id
                            } else if (!change.pressed) {
                                screenPointers -= change.id
                            }
                        }

                        val pinchFingers = event.changes.filter { it.pressed && it.id in screenPointers }
                        if (isZoomMode && pinchFingers.size > 1) {
                            clearResources()
                            // A wheel step per PINCH_STEP of the fingers' spread, as the wheel buttons send it. One was
                            // sent for every event, by the sign of the zoom alone: a zoom of 1 (fingers still, a
                            // pressure change) zoomed in, the jitter zoomed in and out, the speed went with the event rate.
                            pinchSpread += ln(pinchZoom(pinchFingers))
                            val steps = (pinchSpread / PINCH_STEP).toInt()
                            if (steps != 0) {
                                pinchSpread -= steps * PINCH_STEP
                                val wheel = if (steps > 0) zoomSensitivity else -zoomSensitivity
                                repeat(abs(steps)) {
                                    onPinchZoom(wheel, MotionEvent.ACTION_SCROLL)
                                }
                            }
                            continue
                        }
                        pinchSpread = 0f

                        for (change in event.changes) {
                            val tracked = touch.pointerId
                            val x = change.position.x
                            val y = change.position.y
                            val pressure = change.pressure.coerceAtMost(MAX_PRESSURE)

                            when {
                                tracked == null && change.changedToDown() -> {
                                    touch.pointerId = change.id
                                    touch.useTouchPressEvents = useTouchPressEvents
                                    // the whole touch on the device it came from: an up from another one (a cancel
                                    // has no MotionEvent) left SDL's finger, and the mouse button with it, held
                                    touch.deviceId = event.motionEvent?.deviceId ?: defaultTouchDeviceId
                                    touch.lastTouchX = x
                                    touch.lastTouchY = y
                                    if (useAbsoluteTouchMode) {
                                        send(MotionEvent.ACTION_DOWN, x, y, pressure)
                                    } else {
                                        // SDL's cursor is in the window's px (the game's resolution), the touch in
                                        // this box': taken as it was, it jumped on every touch (to 1280/1920 of where
                                        // it was, a 1280 wide game on a 1920 wide screen)
                                        touch.lastMouseX = mouseToBox(getMouseX(), viewWidth, mWidth)
                                        touch.lastMouseY = mouseToBox(getMouseY(), viewHeight, mHeight)
                                        send(MotionEvent.ACTION_DOWN, touch.lastMouseX, touch.lastMouseY, pressure)
                                    }
                                }

                                change.id != tracked -> {}

                                // lifted, or taken by the system (a cancel: not pressed, the up consumed)
                                !change.pressed -> {
                                    if (useAbsoluteTouchMode) {
                                        send(MotionEvent.ACTION_UP, x, y, pressure)
                                    } else {
                                        send(MotionEvent.ACTION_UP, relativeX(touch, x, mWidth),
                                            relativeY(touch, y, mHeight), pressure)
                                    }
                                    touch.pointerId = null
                                    touch.useTouchPressEvents = false
                                }

                                change.positionChanged() -> {
                                    if (useAbsoluteTouchMode) {
                                        send(MotionEvent.ACTION_MOVE, x, y, pressure)
                                    } else {
                                        val mouseX = relativeX(touch, x, mWidth)
                                        val mouseY = relativeY(touch, y, mHeight)
                                        send(MotionEvent.ACTION_MOVE, mouseX, mouseY, pressure)
                                        touch.lastTouchX = x
                                        touch.lastTouchY = y
                                        touch.lastMouseX = mouseX
                                        touch.lastMouseY = mouseY
                                    }
                                }
                            }
                        }

                        event.motionEvent?.let {
                            onMotionEventFinished(it)
                        }
                    }
                }
            }
        ){
            Box(modifier = contentModifier){ content() }
        }
    }

    // The one finger the game is sent (SDL's finger DEFAULT_POINTER_ID). Only the UI thread touches it.
    private class TrackedTouch {
        var pointerId: PointerId? = null
        var useTouchPressEvents = false
        var deviceId = 0
        // where the game was last told the finger is (the touch box' px)
        var lastSentX = 0f
        var lastSentY = 0f
        // relative mode: the finger and the cursor last time (the cursor moves by the finger's moves)
        var lastTouchX = 0f
        var lastTouchY = 0f
        var lastMouseX = 0f
        var lastMouseY = 0f
        // bumped by each start of the touch handler
        var handlerStarts = 0
    }

    // SDL's cursor (the window's px: the surface's fixed size; the view's own px when it has none) in the box' px
    private fun mouseToBox(mouse: Float, gameSize: Int, boxSize: Float) =
        (if (gameSize > 0) mouse * boxSize / gameSize else mouse).coerceIn(0f, boxSize.coerceAtLeast(0f))

    private fun relativeX(touch: TrackedTouch, x: Float, boxWidth: Float) =
        (touch.lastMouseX + x - touch.lastTouchX).coerceIn(0f, boxWidth.coerceAtLeast(0f))

    private fun relativeY(touch: TrackedTouch, y: Float, boxHeight: Float) =
        (touch.lastMouseY + y - touch.lastTouchY).coerceIn(0f, boxHeight.coerceAtLeast(0f))

    // How the fingers spread since the last event: their mean distance to their centre, now / then (the fingers
    // pressed in both: one just put down or lifted has no other position)
    private fun pinchZoom(fingers: List<PointerInputChange>): Float {
        val held = fingers.filter { it.previousPressed }
        if (held.size < 2) {
            return 1f
        }
        val now = spread(held) { it.position }
        val before = spread(held) { it.previousPosition }
        return if (now > 0f && before > 0f) now / before else 1f
    }

    private inline fun spread(fingers: List<PointerInputChange>, position: (PointerInputChange) -> Offset): Float {
        var centre = Offset.Zero
        fingers.forEach { centre += position(it) }
        centre /= fingers.size.toFloat()
        var distance = 0f
        fingers.forEach { distance += (position(it) - centre).getDistance() }
        return distance / fingers.size
    }

    protected abstract fun handlePointer(pointerId: Int, pressure: Float, x: Float, y: Float,
                                         viewWidth : Float, viewHeight : Float,eventAction : Int,
                                         touchDeviceId : Int,
                                         invokeMousePressingEvents : Boolean)

    protected open fun onMotionEventFinished (event: MotionEvent){}

    protected abstract fun onPinchZoom (zoom : Float, event: Int)

    protected abstract fun buildCustomView (id : String, engineTypes: EngineTypes,
                                            keyCode : Int, controlsProvider: ControlsProvider) : IScreenControlsView

    final override fun buildCustomViews(engineTypes: EngineTypes): Collection<IScreenControlsView> {
        val preferencesStorage : PreferencesStorage = get ()
        val controlsProvider= get<ControlsProvider>(named(preferencesStorage.activeEngineString.value!!))
        return customViews.getOrPut(engineTypes) { mutableMapOf() }.run {
            getOrPut(controlsProvider.activeControlsType.value!!) { buildCustomViewsCollection(engineTypes, controlsProvider)}
        }
    }

    private fun buildCustomViewsCollection (engineTypes: EngineTypes, controlsProvider: ControlsProvider) : Collection<IScreenControlsView>{
        return mutableListOf<IScreenControlsView>().apply {
            keyCodeMap.values.forEach {
                this.add(buildCustomView(it.keyCodeName, engineTypes, it.keyCode, controlsProvider))
            }
        }
    }

    companion object{
        private const val DEFAULT_POINTER_ID = 0
        private const val MAX_PRESSURE : Float = 1.0f

        const val LEFT_MOUSE_BUTTON_ID : Int = 1
        const val SDL_BUTTON_RIGHT = 3
        const val DEFAULT_ZOOM_SENSITIVITY = 1.0f
        // The fingers' spread (log of the ratio) a pinch wheel step takes: 2%, what Widelands zooms a step
        private val PINCH_STEP = -ln(0.98f)

        private val defaultTouchDeviceId : Int by lazy {
            InputDevice.getDeviceIds()
                .map { InputDevice.getDevice(it) }
                .firstOrNull { it != null && it.sources and InputDevice.SOURCE_TOUCHSCREEN ==
                        InputDevice.SOURCE_TOUCHSCREEN }?.id ?: -1
        }
    }
}