package com.mobilerpgpack.phone.ui.screen.screencontrols

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.livedata.observeAsState
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import com.mobilerpgpack.phone.R
import com.mobilerpgpack.phone.engine.EngineTypes
import com.mobilerpgpack.phone.engine.engineinfo.IEngineInfo
import com.mobilerpgpack.phone.ui.getButtonsColors
import com.mobilerpgpack.phone.ui.getOnPrimaryColor
import com.mobilerpgpack.phone.ui.getOnSurfaceColor
import com.mobilerpgpack.phone.ui.getOnSurfaceVariantColor
import com.mobilerpgpack.phone.ui.getPrimaryColor
import com.mobilerpgpack.phone.ui.getSurfaceContainerHighColor
import com.mobilerpgpack.phone.ui.getTextButtonsColors
import com.mobilerpgpack.phone.ui.items.CheckBox
import com.mobilerpgpack.phone.ui.items.EnumDropdown
import com.mobilerpgpack.phone.ui.items.safeAlpha
import com.mobilerpgpack.phone.ui.screen.screencontrols.sdl.KeyboardType
import com.mobilerpgpack.phone.ui.screen.screencontrols.sdl.SDLKeyboard
import com.mobilerpgpack.phone.ui.screen.screencontrols.utils.onTouchDown
import com.mobilerpgpack.phone.utils.PreferencesStorage
import com.mobilerpgpack.phone.utils.getComposableValue
import com.mobilerpgpack.phone.utils.getNotNullValue
import com.mobilerpgpack.phone.utils.keyCodeMap
import com.mobilerpgpack.phone.utils.sharesprefs.booleanPreferencesKey
import com.quantuminventions.customkeyboard.components.keyboard.CustomKeyboardView
import org.koin.compose.koinInject
import org.koin.core.qualifier.named
import java.util.Locale
import kotlin.math.roundToInt

abstract class ScreenController : IScreenController {

    private val _activeViewsToDraw: MutableList<IScreenControlsView> = mutableListOf()

    private val _showScreenControls = MutableLiveData(true)

    private val _showQuickPanelItems = MutableLiveData(false)

    private val _isEditMode = MutableLiveData (false)

    final override val activeViewsToDraw: Collection<IScreenControlsView> get() = _activeViewsToDraw

    final override var showScreenControls : Boolean
        get() = _showScreenControls.value!!
        set(value) {
            _showScreenControls.value = value
        }

    final override var showQuickPanelItems : Boolean
        get() = _showQuickPanelItems.value!!
        set(value) {
            _showQuickPanelItems.value = value
        }

    final override var isEditMode
        get() = _isEditMode.value!!
        set(value) {
            _isEditMode.value = value
        }

    @Composable
    override fun DrawScreenControls(
        activeEngine: EngineTypes,
        inGame: Boolean,
        blockTouchCameraEvents: Boolean,
        drawInSafeArea: Boolean,
        hideOnScreenControls: LiveData<Boolean>?,
        keyboardInputType: CustomKeyboardView.KeyboardType,
        onBack: () -> Unit
    ) {
        LaunchedEffect(Unit) {
            isEditMode = !inGame
        }

        DisposableEffect(Unit){
            onDispose {
                isEditMode = false
            }
        }

        val hideOnScreenControls = hideOnScreenControls?.getComposableValue() ?: false
        val preferencesStorage : PreferencesStorage = koinInject()
        val onBackSaved = remember { onBack }
        val activeEngineSaved = remember(activeEngine) {activeEngine}
        val drawInSafeAreaSaved = remember(drawInSafeArea) { drawInSafeArea }
        val inGame = remember(inGame) { inGame }
        val engineInfo : IEngineInfo = koinInject(named(activeEngineSaved.name))
        val controlsProvider : ControlsProvider = koinInject(named(activeEngineSaved.name))
        val customViews = remember { buildCustomViews(activeEngineSaved) }
        val commonsViewsToDraw = remember { controlsProvider.controlsToDraw }
        val activeViewsToDraw = remember {
            _activeViewsToDraw.apply {
                clear()
                addAll(commonsViewsToDraw)
                addAll(customViews)
            }
        }

        val controlsType = remember { controlsProvider.activeControlsType.value!! }
        val density = LocalDensity.current.density
        val clampButtonsPrefsKey = remember { booleanPreferencesKey("${activeEngineSaved.name.lowercase()}_${controlsType.name.lowercase()}") }
        val viewsToDraw = remember { mutableMapOf<String, IScreenControlsView>() }
        var selectedButtonId by remember { mutableStateOf<String?>(null) }
        var selectedButtonAlpha by remember { mutableStateOf<String?>(null) }
        // the editor is always in the edit mode: the LiveData (false) until the effect above set it, the first frame
        // drew the controls live and without the edit panel
        val isEditMode = _isEditMode.getComposableValue(!inGame) || !inGame
        val backgroundColor by remember (inGame, isEditMode) {
            mutableStateOf(if (!inGame) {
                Color.DarkGray
            } else {
                if (isEditMode) transparentDarkColor else Color.Transparent
            }) }
        var readyToDrawControls by remember { mutableStateOf(false) }
        var clampButtons by remember {
            mutableStateOf(preferencesStorage.getClampButtonsValue(clampButtonsPrefsKey).getNotNullValue())
        }
        // The controls' area (px), measured: the views are placed and sized as parts of it. It was the configuration's
        // screen size, the first one only (kept after the screen changed), and before Android 15 without the
        // navigation bar and the cutout: the controls never reached the right edge of the screen they are drawn on.
        // In the safe area mode it was the display metrics less the insets, read at every layout of the whole window.
        var screenWidthPx by remember { mutableFloatStateOf(0f) }
        var screenHeightPx by remember { mutableFloatStateOf(0f) }
        val showQuickPanelItems = _showQuickPanelItems.getComposableValue()
        val showScreenControls = _showScreenControls.getComposableValue()

        fun clampView(state: ViewState, clampForced : Boolean = false) {
            if (clampButtons || clampForced) {
                state.apply {
                    // a view as wide as the screen, or (square, sized by the width) taller than a wide screen, has no
                    // room left: its range is empty, and coerceIn throws on an empty range
                    offsetXPercent.value = offsetXPercent.value!!.coerceIn(0f, (1f - sizePercent.value!!).coerceAtLeast(0f))
                    val buttonHeightPx = sizePercent.value!! * screenWidthPx
                    val buttonHeightPercent = if (screenHeightPx > 0f) buttonHeightPx / screenHeightPx else 0f
                    offsetYPercent.value = offsetYPercent.value!!.coerceIn(0f, (1f - buttonHeightPercent).coerceAtLeast(0f))
                }
            }
        }

        fun preloadButtons() {
            val loadedMap = activeViewsToDraw.associateBy { it.viewState.id }
            loadedMap.values.forEach { view ->
                view.viewState.apply {
                    load()
                    if (!this.isDeleted.value!!){
                        clampView(this)
                        save()
                    }
                }
            }
            viewsToDraw.apply {
                clear()
                this.putAll(loadedMap)
            }
        }

        fun loadAllViews(){
            if (!readyToDrawControls) {
                activeViewsToDraw.forEach { it.screenController = this@ScreenController }
                preloadButtons()
                readyToDrawControls = true
            }
        }

        @Composable
        fun getViewSize (sizePercent : Float) : Dp{
            val sizePx: Float by remember (screenWidthPx, sizePercent) {
                mutableFloatStateOf(screenWidthPx * sizePercent)
            }
            val sizeDp : Dp by remember(sizePx, density) {
                mutableStateOf((sizePx / density).dp)
            }
            return sizeDp
        }

        DrawTouchScreen(activeEngineSaved,blockTouchCameraEvents,
            drawInSafeAreaSaved,isEditMode, inGame) {
            // always there (the hidden controls' keyboard and pause buttons are sized by it too): the area is the
            // overlay, the safe area in that mode (the decor view is padded to it), the same in the game and the editor
            Box(modifier = Modifier
                .fillMaxSize()
                .onSizeChanged { size ->
                    if (size.width > 0 && size.height > 0) {
                        screenWidthPx = size.width.toFloat()
                        screenHeightPx = size.height.toFloat()
                        loadAllViews()
                    }
                }) {
                if (!hideOnScreenControls) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(backgroundColor)
                    ) {
                        if (isEditMode) {
                            val editControlsViewSize = getViewSize(0.3f)
                            EditControls(
                                selectedButtonId,
                                selectedButtonAlpha,
                                onAlphaChange = { delta ->
                                    selectedButtonId?.let { id ->
                                        viewsToDraw[id]?.viewState?.apply {
                                            alpha.value = (alpha.value!! + delta).coerceIn(MIN_VIEW_ALPHA, MAX_VIEW_ALPHA)
                                            selectedButtonAlpha = alpha.value!!.roundToString()
                                            save()
                                        }
                                    }
                                },
                                onSizeChange = { deltaPercent ->
                                    selectedButtonId?.let { id ->
                                        viewsToDraw[id]?.viewState?.apply {
                                            sizePercent.value = (sizePercent.value!! + deltaPercent).coerceIn(
                                                MIN_VIEW_SIZE,
                                                MAX_VIEW_SIZE
                                            )
                                            // grown at the right or bottom edge, it went on past it
                                            clampView(this, clampForced = true)
                                            save()
                                        }
                                    }
                                },
                                onCustomViewSelected = { customView ->
                                    customView.viewState.apply {
                                        isDeleted.value = false
                                        clampView(this, clampForced = true)
                                        save()
                                    }
                                },
                                onViewDeleted = { viewIdToDelete ->
                                    viewsToDraw[viewIdToDelete]?.viewState?.apply {
                                        resetToDefaults()
                                        isDeleted.value = true
                                        save()
                                    }
                                    selectedButtonId = null
                                    selectedButtonAlpha = null
                                },
                                onReset = {
                                    selectedButtonId = null
                                    selectedButtonAlpha = null
                                    preferencesStorage.setBooleanValue(clampButtonsPrefsKey, true)
                                    clampButtons = true
                                    viewsToDraw.values.forEach { view ->
                                        view.viewState.apply {
                                            val wasDeletedBeforeReset = isDeleted.getNotNullValue()
                                            resetToDefaults()
                                            val isDeletedNow = isDeleted.getNotNullValue()
                                            if (!isDeletedNow) {
                                                clampView(this, true)
                                            }
                                            if (!wasDeletedBeforeReset || !isDeletedNow) {
                                                save()
                                            }
                                        }
                                    }
                                },
                                onBack = {
                                    selectedButtonId = null
                                    selectedButtonAlpha = null
                                    if (!inGame) {
                                        onBackSaved()
                                    }
                                    else{
                                        this@ScreenController.isEditMode = false
                                    }
                                },
                                modifier = Modifier
                                    .align(Alignment.Center)
                                    .sizeIn(
                                        minWidth = editControlsViewSize,
                                        minHeight = editControlsViewSize
                                    )
                            )
                        }

                        if (readyToDrawControls) {

                            viewsToDraw.forEach { (id, view) ->
                                val id = remember (id) { id }
                                val view = remember(view) { view }
                                remember(view.viewState) { view.viewState }.apply {
                                    val sizePercent = sizePercent.getComposableValue()
                                    val offsetXPercent = offsetXPercent.getComposableValue()
                                    val offsetYPercent = offsetYPercent.getComposableValue()
                                    val isDeleted = isDeleted.getComposableValue()
                                    val viewRenderRule = viewRenderRule.observeAsState().value
                                    val showInQuickPanel = showInQuickPanel.getComposableValue()

                                    // Always drawn inside the screen, whatever was saved: a layout made on a screen
                                    // of another size or aspect (or before the safe area padding) stays on this one.
                                    // The view's drawn size is at least the touch target minimumInteractiveComponentSize
                                    // gives it.
                                    val viewSizePx = maxOf(sizePercent * screenWidthPx, MIN_TOUCH_TARGET_DP * density)
                                    val maxOffset = Offset((screenWidthPx - viewSizePx).coerceAtLeast(0f),
                                        (screenHeightPx - viewSizePx).coerceAtLeast(0f))
                                    val renderOffsetX = (offsetXPercent * screenWidthPx).coerceIn(0f, maxOffset.x)
                                    val renderOffsetY = (offsetYPercent * screenHeightPx).coerceIn(0f, maxOffset.y)

                                    val renderView by remember(
                                        isDeleted,
                                        viewRenderRule,
                                        showInQuickPanel,
                                        showScreenControls,
                                        showQuickPanelItems,
                                        isEditMode,
                                        inGame
                                    ) {
                                        mutableStateOf(!isDeleted && (isEditMode || view.renderView))
                                    }

                                    if (renderView) {
                                        DrawView(
                                            viewToDraw = view,
                                            offset = Offset(renderOffsetX, renderOffsetY),
                                            maxOffset = maxOffset,
                                            sizeDp = getViewSize(sizePercent),
                                            isEditMode = isEditMode,
                                            isSelected = (selectedButtonId == id),
                                            onClick = {
                                                if (isEditMode) {
                                                    selectedButtonId = id
                                                    selectedButtonAlpha = alpha.value!!.roundToString()
                                                    preferencesStorage.setBooleanValue(
                                                        clampButtonsPrefsKey,
                                                        false
                                                    )
                                                    clampButtons = false
                                                }
                                            },
                                            onDragEnd = { newX, newY ->
                                                this.offsetXPercent.value = (newX / screenWidthPx)
                                                this.offsetYPercent.value = (newY / screenHeightPx)
                                                // kept on the screen: dropped off it, a view could not be touched
                                                // to be selected again, only a reset of all the controls got it back
                                                clampView(this, clampForced = true)
                                                save()
                                            },
                                            inGame = inGame,
                                        )
                                    }
                                }

                            }
                        }
                    }
                }
            }
        }

        if (inGame && hideOnScreenControls){
            // not in the composition itself: setting the LiveData there recomposed while composing
            LaunchedEffect(Unit) {
                this@ScreenController.isEditMode = false
            }
            val showOnlyVirtualKeyboardButton = remember {
                preferencesStorage.hideScreenControls.getNotNullValue() && preferencesStorage.alwaysShowKeyboardButton.getNotNullValue() }
            val sdlKeyboard = koinInject<SDLKeyboard>(named(KeyboardType.SDL3Keyboard.name))
            val keyboardInputType = remember { keyboardInputType }

            Box(modifier = Modifier.fillMaxSize()) {
                Image(
                    painter = painterResource(R.drawable.keyboard),
                    contentDescription = "keyboard_button",
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .size(getViewSize(0.075f))
                        .safeAlpha(0.5f)
                        .minimumInteractiveComponentSize()
                        .padding(start = 8.dp, top = 8.dp)
                        .onTouchDown(isEditMode) {
                            sdlKeyboard.showKeyboard(
                                useReturnButton = true,
                                keyboardInputType
                            )
                        })

                if (!showOnlyVirtualKeyboardButton) {
                    Image(
                        painter = painterResource(R.drawable.pause),
                        contentDescription = "escape_button",
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .size(getViewSize(0.065f))
                            .safeAlpha(0.5f)
                            .minimumInteractiveComponentSize()
                            .padding(end = 8.dp, top = 8.dp)
                            .onTouchDown(isEditMode) {
                                engineInfo.onBackPressed()
                            }
                    )
                }
            }
        }
    }

    @Composable
    protected abstract fun DrawTouchScreen(activeEngine : EngineTypes,
                                           blockTouchCameraEvents: Boolean,
                                           inSafeArea : Boolean,
                                           isEditMode: Boolean, inGame: Boolean,
                                           content: @Composable () -> Unit)

    protected abstract fun buildCustomViews (engineTypes: EngineTypes) : Collection<IScreenControlsView>

    @Composable
    private fun DrawView(
        viewToDraw: IScreenControlsView,
        offset: Offset,
        maxOffset: Offset,
        sizeDp: Dp,
        isEditMode: Boolean,
        inGame: Boolean,
        isSelected: Boolean,
        onClick: () -> Unit,
        onDragEnd: (x: Float, y: Float) -> Unit) {
        val viewState = viewToDraw.viewState
        // Where the view is dragged to (the editor); null when it is not: then its saved place is drawn. The dragged
        // place was a state synced from the saved one a frame late (LaunchedEffect), and only when that one changed:
        // dropped where the saved place stayed the same (kept on the screen by the clamp), it was drawn where the
        // finger let go of it.
        var dragPosition by remember(viewState.id) { mutableStateOf<Offset?>(null) }
        // read by the touch handlers, which live on while these change (a handler keyed on the selection too ended a
        // drag that selected the view: it moved only from a second touch)
        val currentOffset by rememberUpdatedState(offset)
        val currentMaxOffset by rememberUpdatedState(maxOffset)
        val currentIsSelected by rememberUpdatedState(isSelected)
        val currentOnClick by rememberUpdatedState(onClick)
        val currentOnDragEnd by rememberUpdatedState(onDragEnd)
        val alpha = viewState.alpha.getComposableValue()
        val color = if (isSelected && isEditMode) selectedViewBackgroundColor else Color.Transparent
        val shape = remember { RoundedCornerShape(8.dp) }

        // saved also when cancelled (a system gesture took the touch): it was left where it was dragged, unsaved
        fun endDrag() {
            dragPosition?.let { currentOnDragEnd(it.x, it.y) }
            dragPosition = null
        }

        // the edit mode closed during a drag: its handler is gone with no end
        LaunchedEffect(isEditMode) {
            if (!isEditMode) {
                endDrag()
            }
        }

        Box(
            modifier = Modifier
                .offset {
                    val position = dragPosition ?: currentOffset
                    IntOffset(position.x.roundToInt(), position.y.roundToInt())
                }
                .size(sizeDp)
                .minimumInteractiveComponentSize()
                .safeAlpha(alpha)
                .background(color, shape)
                .pointerInput(isEditMode) {
                    if (!isEditMode) {
                        return@pointerInput
                    }
                    detectDragGestures(
                        onDragStart = {
                            if (!currentIsSelected) {
                                currentOnClick()
                            }
                        },
                        onDrag = { _, dragAmount ->
                            // not dragged past the screen's edges
                            val moved = (dragPosition ?: currentOffset) + dragAmount
                            dragPosition = Offset(moved.x.coerceIn(0f, currentMaxOffset.x),
                                moved.y.coerceIn(0f, currentMaxOffset.y))
                        },
                        onDragEnd = { endDrag() },
                        onDragCancel = { endDrag() }
                    )
                }
                .pointerInput(isEditMode) {
                    if (!isEditMode) {
                        return@pointerInput
                    }
                    awaitPointerEventScope {
                        while (true) {
                            val event = awaitPointerEvent()
                            if (event.type == PointerEventType.Press && !currentIsSelected &&
                                event.changes.any { it.pressed }) {
                                currentOnClick()
                            }
                        }
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            viewToDraw.DrawView(isEditMode,inGame,sizeDp)
        }
    }

    @Composable
    private fun EditControls(
        selectedButtonId: String?,
        currentAlpha : String?,
        onAlphaChange: (Float) -> Unit,
        onSizeChange: (Float) -> Unit,
        onCustomViewSelected : (selectedView : IScreenControlsView) -> Unit,
        onViewDeleted: (selectedButtonId : String) -> Unit,
        onReset: () -> Unit,
        onBack: () -> Unit,
        modifier: Modifier = Modifier
    ) {
        val onPrimaryColor = getOnPrimaryColor()
        val buttonColors = getButtonsColors()
        val shape = remember { RoundedCornerShape(5.dp) }
        CompositionLocalProvider(LocalContentColor provides onPrimaryColor){
            var showCustomViewsEditor by remember { mutableStateOf(false) }
            var showViewEditor by remember { mutableStateOf(false) }

            Column(
                modifier = modifier
                    .background(Color.Gray.copy(alpha = 0.6f), shape)
                    .padding(2.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically)
            ) {
                if (!selectedButtonId.isNullOrBlank()) {
                    Text(
                        text = selectedButtonId,
                        color = Color.White,
                        style = MaterialTheme.typography.labelMedium,
                        fontSize = 18.sp
                    )
                }

                if (!currentAlpha.isNullOrBlank()){
                    Text(
                        text = "${stringResource(R.string.alpha_value)} $currentAlpha",
                        color = Color.White,
                        fontSize = 16.sp
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { onAlphaChange(SCREEN_ITEMS_CHANGE_ALPHA_OFFSET) },
                        contentPadding = ButtonDefaults.TextButtonContentPadding, colors = buttonColors) {
                        Text(stringResource(R.string.increase_controls_alpha), color = onPrimaryColor,fontSize = 13.sp)
                    }
                    Button(onClick = { onAlphaChange(-SCREEN_ITEMS_CHANGE_ALPHA_OFFSET) },
                        contentPadding = ButtonDefaults.TextButtonContentPadding,colors = buttonColors) {
                        Text(stringResource(R.string.decrease_controls_alpha),color = onPrimaryColor,fontSize = 13.sp)
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { onSizeChange(SCREEN_ITEMS_CHANGE_SIZE_OFFSET) },
                        contentPadding = ButtonDefaults.TextButtonContentPadding,colors = buttonColors) {
                        Text(stringResource(R.string.increase_controls_size),color = onPrimaryColor,fontSize = 13.sp)
                    }
                    Button(onClick = { onSizeChange(-SCREEN_ITEMS_CHANGE_SIZE_OFFSET) },
                        contentPadding = ButtonDefaults.TextButtonContentPadding,colors = buttonColors) {
                        Text(stringResource(R.string.decrease_controls_size),color = onPrimaryColor,fontSize = 13.sp)
                    }
                }

                if (selectedButtonId!=null) {
                    Button(onClick = { showViewEditor = true },
                        contentPadding = ButtonDefaults.TextButtonContentPadding,
                        colors = buttonColors) {
                        Text(stringResource(R.string.view_editor, selectedButtonId),
                            color = onPrimaryColor,fontSize = 13.sp
                        )
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { showCustomViewsEditor = true },
                        contentPadding = ButtonDefaults.TextButtonContentPadding, colors = buttonColors) {
                        Text(stringResource(R.string.add_controls_items), color = onPrimaryColor,fontSize = 13.sp)
                    }

                    if (selectedButtonId != null) {
                        Button(onClick = { onViewDeleted(selectedButtonId) },
                            contentPadding = ButtonDefaults.TextButtonContentPadding,colors = buttonColors) {
                            Text(stringResource(R.string.delete),  color = onPrimaryColor,fontSize = 13.sp)
                        }
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = onReset,contentPadding = ButtonDefaults.TextButtonContentPadding, colors = buttonColors) {
                        Text(stringResource(R.string.reset_controls_to_default), color = onPrimaryColor, fontSize = 13.sp)
                    }
                    Button(onClick = onBack,contentPadding = ButtonDefaults.TextButtonContentPadding,colors = buttonColors) {
                        Text(stringResource(R.string.close_controls_configuration), color = onPrimaryColor,fontSize = 13.sp)
                    }
                }
            }

            if (showCustomViewsEditor) {
                DrawCustomViewsEditor { customView ->
                    showCustomViewsEditor = false
                    if (customView != null) {
                        onCustomViewSelected.invoke(customView)
                    }
                }
            }

            if (showViewEditor){
                // the selection can be gone (deleted, reset) while the editor was asked for: first {} threw then
                val viewToDraw = remember (selectedButtonId)
                { _activeViewsToDraw.firstOrNull { it.viewState.id == selectedButtonId } }
                if (viewToDraw == null) {
                    LaunchedEffect(Unit) {
                        showViewEditor = false
                    }
                } else {
                    DrawViewEditor(viewToDraw) {
                        showViewEditor = false
                    }
                }
            }
        }
    }

    @Composable
    private fun DrawViewEditor (viewToEdit : IScreenControlsView, onViewEditorClosed : () -> Unit ){
        val onSurfaceVariantColor = getOnSurfaceVariantColor()
        val onSurfaceColor = getOnSurfaceColor()
        val primaryColor = getPrimaryColor()
        val surfaceContainerHighColor = getSurfaceContainerHighColor()
        val buttonColors = getButtonsColors()
        val onPrimaryColor = getOnPrimaryColor()
        var showKeyCodeDialog by remember { mutableStateOf(false) }
        val keyCodeMap = remember { keyCodeMap }
        val keyCodesToDraw = remember (keyCodeMap) { keyCodeMap.toList() }
        val scrollState = rememberScrollState()
        val viewState = remember (viewToEdit.viewState) { viewToEdit.viewState }
        val color = remember { Color.Transparent }

        AlertDialog(containerColor = surfaceContainerHighColor,
            textContentColor = onSurfaceVariantColor,
            iconContentColor = onSurfaceVariantColor,
            titleContentColor = onSurfaceColor,
            onDismissRequest = { onViewEditorClosed() },
            confirmButton = {
                TextButton(onClick = { onViewEditorClosed() }, colors = getTextButtonsColors()) {
                    Text(stringResource(R.string.close_text), color = primaryColor)
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally){

                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(modifier = Modifier
                            .size(50.dp)
                            .background(color)
                            .graphicsLayer {
                                colorFilter = ColorFilter.tint(onSurfaceVariantColor)
                            }, contentAlignment = Alignment.Center){
                            viewToEdit.DrawView(isEditMode = true, false, 50.dp)
                        }
                        Text(modifier = Modifier.wrapContentHeight(),
                            text = viewState.id,
                            color = onSurfaceVariantColor,
                            fontSize = 18.sp,
                            textAlign = TextAlign.Right
                        )
                    }

                    Button(onClick = {
                        viewState.apply {
                            resetToDefaultsFromViewEditor()
                            save()
                        } },contentPadding = ButtonDefaults.TextButtonContentPadding, colors = buttonColors) {
                        Text(stringResource(R.string.reset_controls_to_default), color = onPrimaryColor)
                    }

                    Column( modifier = Modifier.verticalScroll(scrollState),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                        horizontalAlignment = Alignment.CenterHorizontally){
                        val sdlKeyCode = viewState.sdlKeyCode.getComposableValue()
                        // observed: read as it was, the reset above left the old rule shown (nothing else here
                        // recomposed unless the key changed too)
                        val viewRenderRuleValue = viewState.viewRenderRule.observeAsState().value
                        viewState.apply {
                            EnumDropdown(
                                stringResource(R.string.screen_controls_view_render_rule),
                                viewRenderRuleValue
                            ) {
                                viewRenderRule.value = it
                                save()
                            }

                            if (allowToUseViewAsToggle) {
                                CheckBox(stringResource(R.string.use_as_toggle), useViewAsToggle) {
                                    useViewAsToggle.value = it
                                    save()
                                }
                            }

                            if (!alwaysConsumeTouchEvents){
                                CheckBox(stringResource(R.string.consume_touch_events), consumeTouchEvents) {
                                    consumeTouchEvents.value = it
                                    save()
                                }
                            }

                            if (touchEventsCanIgnoreOutOfBounds){
                                CheckBox(stringResource(R.string.ignore_out_of_bounds_touch_events),
                                    ignoreOutOfBoundsTouchEvents.getComposableValue()) {
                                    ignoreOutOfBoundsTouchEvents.value = it
                                    save()
                                }
                            }

                            if (!viewToEdit.isUpdateQuickPanelStateButton){
                                CheckBox(stringResource(R.string.show_in_quick_panel),
                                    showInQuickPanel.getComposableValue()) {
                                    showInQuickPanel.value = it
                                    save()
                                }
                            }

                            if (this is MouseViewState){
                                CheckBox(stringResource(R.string.invoke_wheel_events),
                                    invokeWheelEventsWhilePressing.getComposableValue()) {
                                    invokeWheelEventsWhilePressing.value = it
                                    save()
                                }
                            }

                            if (sdlKeyCode!= Int.MIN_VALUE && !viewToEdit.isMouseButton){
                                Row(horizontalArrangement = Arrangement.spacedBy(3.dp),
                                    verticalAlignment = Alignment.CenterVertically){
                                    Text( modifier = Modifier.wrapContentHeight(), text = stringResource(R.string.selected_key_code),
                                        color = onSurfaceVariantColor)

                                    Text(modifier = Modifier
                                        .widthIn(min = 100.dp)
                                        .wrapContentHeight()
                                        .clickable { showKeyCodeDialog = true }, color = onSurfaceVariantColor,
                                        text = keyCodeMap[sdlKeyCode]?.keyCodeName ?: stringResource(R.string.uknown), textAlign = TextAlign.Left)
                                }
                            }
                        }
                    }
                }

            })

        if (showKeyCodeDialog) {
            AlertDialog( modifier = Modifier.fillMaxSize(),
                onDismissRequest = { showKeyCodeDialog = false },
                confirmButton = {
                    TextButton(onClick = { showKeyCodeDialog = false }, colors = getTextButtonsColors()) {
                        Text(stringResource(R.string.close_text), color = primaryColor)
                    }
                },
                containerColor = surfaceContainerHighColor,
                textContentColor = onSurfaceVariantColor,
                iconContentColor = onSurfaceVariantColor,
                titleContentColor = onSurfaceColor,
                title = { Text(stringResource(R.string.select_key_code), color = onSurfaceColor) },
                text = {
                    LazyColumn(modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(8.dp))
                    {
                        itemsIndexed(keyCodesToDraw, key = { _, pair -> pair.second.keyCode }) { _, pair ->
                            val pair = remember (pair) { pair }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        viewState.apply {
                                            sdlKeyCode.value = pair.first
                                            save()
                                        }
                                        showKeyCodeDialog = false
                                    }) {
                                Text(pair.second.keyCodeName, color = onSurfaceVariantColor)
                            }
                        }
                    }
                }
            )
        }
    }

    @Composable
    private fun DrawCustomViewsEditor(onViewSelected: (selectedView: IScreenControlsView?) -> Unit) {
        // ids are the list's keys: a duplicate one would make LazyColumn throw
        val itemsToDraw = remember { _activeViewsToDraw.filter { it.viewState.isDeleted.value!! }
            .distinctBy { it.viewState.id }.toList() }
        if (itemsToDraw.isEmpty()) {
            // nothing to add: closed after the composition, not from inside it
            LaunchedEffect(Unit) {
                onViewSelected(null)
            }
            return
        }
        val onSurfaceVariantColor = getOnSurfaceVariantColor()
        val onSurfaceColor = getOnSurfaceColor()
        val primaryColor = getPrimaryColor()
        val surfaceContainerHighColor = getSurfaceContainerHighColor()
        val color = remember { Color.Transparent }

        AlertDialog(
            modifier = Modifier.fillMaxSize(),
            containerColor = surfaceContainerHighColor,
            textContentColor = onSurfaceVariantColor,
            iconContentColor = onSurfaceVariantColor,
            titleContentColor = onSurfaceColor,
            onDismissRequest = { onViewSelected(null) },
            confirmButton = {
                TextButton(onClick = { onViewSelected(null) }, colors = getTextButtonsColors()) {
                    Text(stringResource(R.string.close_text), color = primaryColor)
                }
            },
            title = { Text(stringResource(R.string.select_view), color = onSurfaceColor) },
            text = {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    itemsIndexed(itemsToDraw, key = { _, view ->
                        view.viewState.id
                    }) { _, view ->
                        val view = remember (view) { view }
                        val viewState = remember (view.viewState)  { view.viewState }
                        Row(
                            modifier = Modifier.clickable { onViewSelected(view) },
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(modifier = Modifier
                                .size(40.dp)
                                .background(color)
                                .graphicsLayer {
                                    colorFilter = ColorFilter.tint(onSurfaceVariantColor)
                                }, contentAlignment = Alignment.Center){
                                        view.DrawView(isEditMode = true, false, 40.dp)
                            }
                            Text(
                                modifier = Modifier.wrapContentHeight(),
                                text = viewState.id,
                                color = onSurfaceVariantColor,
                                fontSize = 18.sp,
                                textAlign = TextAlign.Right
                            )
                        }
                    }
                }
            }
        )
    }

    private companion object {
        private const val SCREEN_ITEMS_CHANGE_SIZE_OFFSET : Float = 0.005f

        private const val SCREEN_ITEMS_CHANGE_ALPHA_OFFSET : Float = 0.05f

        private const val MIN_VIEW_SIZE : Float = 0.025f

        private const val MAX_VIEW_SIZE : Float = 1.0f

        private const val MIN_VIEW_ALPHA : Float = 0f

        private const val MAX_VIEW_ALPHA : Float = 1.0f

        // minimumInteractiveComponentSize's default touch target (dp)
        private const val MIN_TOUCH_TARGET_DP : Float = 48f

        private val selectedViewBackgroundColor = Color.Red.copy(0.5f)

        private val transparentDarkColor = Color.DarkGray.copy(alpha = 0.5f)

        private fun Float.roundToString () = "%.2f".format(Locale.ROOT,this).trimEnd('0').trimEnd('.')
    }
}

