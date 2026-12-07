package com.mobilerpgpack.phone.ui.items

import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas

// The layer's paint made once per size (it was made at every draw of every control); opaque, drawn as it is
fun Modifier.safeAlpha(alpha: Float): Modifier = this.drawWithCache {
    val bounds = Rect(0f, 0f, size.width, size.height)
    val paint = Paint().apply { this.alpha = alpha }
    onDrawWithContent {
        if (alpha >= 1f) {
            drawContent()
        } else {
            drawIntoCanvas { canvas ->
                canvas.saveLayer(bounds, paint)
                drawContent()
                canvas.restore()
            }
        }
    }
}