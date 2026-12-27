package com.universalgamepad.app.ui.controller

import kotlin.math.max
import kotlin.math.min

const val MAX_SCREEN_ZOOM = 4f

/**
 * Where the PC's picture sits inside the phone's view: fitted and centred, then scaled by [zoom]
 * around the centre and moved by [panX], [panY]. All sizes are in pixels.
 */
data class ScreenView(
    val viewWidth: Float,
    val viewHeight: Float,
    val imageWidth: Float,
    val imageHeight: Float,
    val zoom: Float = 1f,
    val panX: Float = 0f,
    val panY: Float = 0f,
) {
    private val fit = min(viewWidth / imageWidth, viewHeight / imageHeight)
    private val width = imageWidth * fit * zoom
    private val height = imageHeight * fit * zoom
    private val left = (viewWidth - width) / 2 + panX
    private val top = (viewHeight - height) / 2 + panY

    /** The place on the PC screen (0..1 each way) under a touch, pulled to the nearest edge. */
    fun toPcClamped(x: Float, y: Float): Pair<Float, Float> =
        ((x - left) / width).coerceIn(0f, 1f) to ((y - top) / height).coerceIn(0f, 1f)

    /** Like [toPcClamped], but null for a touch on the black bars beside the picture. */
    fun toPc(x: Float, y: Float): Pair<Float, Float>? =
        if (x < left || x > left + width || y < top || y > top + height) null else toPcClamped(x, y)

    /** Zooms by [factor] around the point (x, y), then moves by (dx, dy). The picture cannot be lost. */
    fun pinched(factor: Float, x: Float, y: Float, dx: Float, dy: Float): ScreenView {
        val newZoom = (zoom * factor).coerceIn(1f, MAX_SCREEN_ZOOM)
        val ratio = newZoom / zoom
        val fromX = x - viewWidth / 2
        val fromY = y - viewHeight / 2
        val limitX = max(0f, (imageWidth * fit * newZoom - viewWidth) / 2)
        val limitY = max(0f, (imageHeight * fit * newZoom - viewHeight) / 2)
        return copy(
            zoom = newZoom,
            panX = (fromX - (fromX - panX) * ratio + dx).coerceIn(-limitX, limitX),
            panY = (fromY - (fromY - panY) * ratio + dy).coerceIn(-limitY, limitY),
        )
    }
}
