package com.example.live_translation.ocr

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** Axis-aligned rectangle in physical screen pixels. */
data class PixelRect(
    val left: Int,
    val top: Int,
    val right: Int,
    val bottom: Int
) {
    val width: Int get() = right - left
    val height: Int get() = bottom - top
    val isEmpty: Boolean get() = width <= 0 || height <= 0

    fun clampedTo(screenWidth: Int, screenHeight: Int): PixelRect {
        if (screenWidth <= 0 || screenHeight <= 0) return this
        return PixelRect(
            left = left.coerceIn(0, screenWidth),
            top = top.coerceIn(0, screenHeight),
            right = right.coerceIn(0, screenWidth),
            bottom = bottom.coerceIn(0, screenHeight)
        )
    }

    companion object {
        fun fromDrag(startX: Float, startY: Float, currentX: Float, currentY: Float): PixelRect {
            return PixelRect(
                left = min(startX, currentX).roundToInt(),
                top = min(startY, currentY).roundToInt(),
                right = max(startX, currentX).roundToInt(),
                bottom = max(startY, currentY).roundToInt()
            )
        }
    }
}

/**
 * Pure geometry helpers for mapping a selection made in overlay-window
 * coordinates onto the captured screen bitmap. Kept free of Android types
 * so it can be unit-tested on the JVM.
 */
object RegionMath {

    /**
     * Maps a rect expressed in [sourceWidth]x[sourceHeight] space into
     * [targetWidth]x[targetHeight] space (e.g. overlay window -> capture bitmap).
     * Returns null when the result is empty or the source size is invalid.
     */
    fun scaleRect(
        rect: PixelRect,
        sourceWidth: Int,
        sourceHeight: Int,
        targetWidth: Int,
        targetHeight: Int
    ): PixelRect? {
        if (sourceWidth <= 0 || sourceHeight <= 0 || targetWidth <= 0 || targetHeight <= 0) return null
        val scaleX = targetWidth.toFloat() / sourceWidth.toFloat()
        val scaleY = targetHeight.toFloat() / sourceHeight.toFloat()
        val mapped = PixelRect(
            left = (rect.left * scaleX).roundToInt(),
            top = (rect.top * scaleY).roundToInt(),
            right = (rect.right * scaleX).roundToInt(),
            bottom = (rect.bottom * scaleY).roundToInt()
        ).clampedTo(targetWidth, targetHeight)
        return if (mapped.isEmpty) null else mapped
    }

    /** True when a drag is large enough to be a deliberate selection, not a tap. */
    fun isMeaningfulSelection(rect: PixelRect, minSizePx: Int = 24): Boolean {
        return rect.width >= minSizePx && rect.height >= minSizePx
    }

    /** True when two rects are close enough that re-scanning is pointless. */
    fun isSameRegion(a: PixelRect, b: PixelRect, tolerancePx: Int = 4): Boolean {
        return abs(a.left - b.left) <= tolerancePx &&
            abs(a.top - b.top) <= tolerancePx &&
            abs(a.right - b.right) <= tolerancePx &&
            abs(a.bottom - b.bottom) <= tolerancePx
    }
}
