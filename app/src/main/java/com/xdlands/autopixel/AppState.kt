package com.xdlands.autopixel

import android.graphics.Bitmap
import android.graphics.RectF

object AppState {
    var quantizedResult: DurangoEngine.QuantizeResult? = null
    var previewBitmap: Bitmap? = null
    var speedDelayMs: Long = 80L
    var colorLevel: Int = 4

    var canvasRect: RectF = RectF(150f, 300f, 650f, 800f)
    var paletteRect: RectF = RectF(720f, 250f, 980f, 750f)
    var hasCalibratedCanvas: Boolean = false
    var hasCalibratedPalette: Boolean = false
}
