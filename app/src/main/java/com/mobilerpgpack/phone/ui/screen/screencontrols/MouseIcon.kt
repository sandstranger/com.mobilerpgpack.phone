package com.mobilerpgpack.phone.ui.screen.screencontrols

import android.annotation.SuppressLint
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.mobilerpgpack.phone.R
import com.mobilerpgpack.phone.main.ONE_FRAME_DELAY
import com.mobilerpgpack.phone.utils.PreferencesStorage
import com.mobilerpgpack.phone.utils.getComposableValue
import kotlinx.coroutines.delay
import org.koin.compose.koinInject
import kotlin.math.roundToInt

abstract class MouseIcon {

    protected abstract val fixedWidth: Int

    protected abstract val fixedHeight: Int

    @SuppressLint("NotConstructor")
    @Composable
    fun DrawMouseIcon() {
        val preferencesStorage = koinInject<PreferencesStorage>()
        var iconOffset by remember { mutableStateOf(IntOffset.Zero) }
        val offsetXMouse = preferencesStorage.offsetXMouse.getComposableValue()
        val offsetYMouse = preferencesStorage.offsetYMouse.getComposableValue()
        // this overlay's size: the game's surface is fitted in the same area (its aspect, from the corner)
        var overlaySize by remember { mutableStateOf(IntSize.Zero) }

        // restarted with the offsets (the loop kept the first ones); the surface's size is read every frame: it is 0
        // until the game sized it, and kept as it was first read the icon was never scaled. Float scales: Int / Int
        // truncated them (2460 / 1280 = 1, the icon at half the distance).
        LaunchedEffect(offsetXMouse, offsetYMouse) {
            while (true) {
                val sdlWidth = fixedWidth
                val sdlHeight = fixedHeight
                val area = overlaySize
                if (sdlWidth > 0 && sdlHeight > 0) {
                    if (area.width > 0 && area.height > 0) {
                        // Scaled to the surface as SDLSurface fits the game's aspect in the area. It was scaled to
                        // the whole window: with another aspect (a custom resolution or aspect ratio) the icon ran
                        // ahead of the cursor (on a 4:3 game on a 20:9 screen, the game's right edge was the
                        // screen's), and in the safe area mode it was off by the insets.
                        var surfaceWidth = area.width.toFloat()
                        var surfaceHeight = surfaceWidth * sdlHeight / sdlWidth
                        if (surfaceHeight > area.height) {
                            surfaceHeight = area.height.toFloat()
                            surfaceWidth = surfaceHeight * sdlWidth / sdlHeight
                        }
                        val x = (getMouseX() + offsetXMouse) * (surfaceWidth / sdlWidth)
                        val y = (getMouseY() + offsetYMouse) * (surfaceHeight / sdlHeight)
                        if (!x.isNaN() && !y.isNaN()) {
                            iconOffset = IntOffset(x.roundToInt(), y.roundToInt())
                        }
                    }
                } else {
                    val x = (getMouseX() + offsetXMouse)
                    val y = (getMouseY() + offsetYMouse)
                    if (!x.isNaN() && !y.isNaN()) {
                        iconOffset = IntOffset(x.roundToInt(), y.roundToInt())
                    }
                }

                delay(ONE_FRAME_DELAY)
            }
        }

        Box(modifier = Modifier
            .fillMaxSize()
            .onSizeChanged { overlaySize = it }) {
            Image(
                painter = painterResource(id = R.drawable.pointer_arrow),
                contentDescription = "Pointer Icon",
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .offset { iconOffset }
                    .size(32.dp)
            )
        }
    }

    protected abstract fun getMouseX(): Float

    protected abstract fun getMouseY(): Float
}