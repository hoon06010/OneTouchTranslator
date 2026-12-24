package com.onetouch.translator.vision

import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Resolution-independent crop rectangle expressed in normalized `[0, 1]` coordinates.
 */
data class NormalizedRect(
    val left: Float = 0.08f,
    val top: Float = 0.14f,
    val right: Float = 0.92f,
    val bottom: Float = 0.86f
) {
    val width: Float
        get() = (right - left).coerceAtLeast(0f)

    val height: Float
        get() = (bottom - top).coerceAtLeast(0f)

    fun clamp(minFraction: Float = MIN_CROP_FRACTION): NormalizedRect {
        val safeMin = minFraction.coerceIn(0.05f, 0.9f)
        var l = left.coerceIn(0f, 1f - safeMin)
        var t = top.coerceIn(0f, 1f - safeMin)
        var r = right.coerceIn(l + safeMin, 1f)
        var b = bottom.coerceIn(t + safeMin, 1f)

        if (r - l < safeMin) {
            l = (r - safeMin).coerceAtLeast(0f)
            r = (l + safeMin).coerceAtMost(1f)
        }
        if (b - t < safeMin) {
            t = (b - safeMin).coerceAtLeast(0f)
            b = (t + safeMin).coerceAtMost(1f)
        }
        return NormalizedRect(l, t, r, b)
    }

    companion object {
        const val MIN_CROP_FRACTION = 0.10f
        val FULL = NormalizedRect(0f, 0f, 1f, 1f)
        val DEFAULT_PRODUCT = NormalizedRect(0.08f, 0.14f, 0.92f, 0.86f)
        val DEFAULT_MENU_SECTION = NormalizedRect(0.06f, 0.16f, 0.94f, 0.72f)
    }
}

/**
 * Integer pixel crop region guaranteed to stay within `[0, imageWidth)` and `[0, imageHeight)`.
 */
data class PixelBounds(
    val left: Int,
    val top: Int,
    val width: Int,
    val height: Int
)

/**
 * Pure-Kotlin crop coordinate and aspect-preserving resize math.
 */
object ImageCropMath {

    const val ON_DEVICE_MAX_LONG_EDGE = 1024
    const val ONLINE_MENU_MAX_LONG_EDGE = 1536
    const val ONLINE_MENU_JPEG_QUALITY = 80

    fun mapNormalizedToPixels(
        rect: NormalizedRect,
        imageWidth: Int,
        imageHeight: Int
    ): PixelBounds {
        val safeW = imageWidth.coerceAtLeast(1)
        val safeH = imageHeight.coerceAtLeast(1)
        val clamped = rect.clamp(minFraction = 0.05f)

        val left = (clamped.left * safeW).roundToInt().coerceIn(0, safeW - 1)
        val top = (clamped.top * safeH).roundToInt().coerceIn(0, safeH - 1)
        val right = (clamped.right * safeW).roundToInt().coerceIn(left + 1, safeW)
        val bottom = (clamped.bottom * safeH).roundToInt().coerceIn(top + 1, safeH)

        return PixelBounds(
            left = left,
            top = top,
            width = (right - left).coerceAtLeast(1),
            height = (bottom - top).coerceAtLeast(1)
        )
    }

    /**
     * Scales `(width, height)` down so its longer edge is at most [maxLongEdge] while keeping
     * aspect ratio intact. Images already within [maxLongEdge] are never upscaled.
     */
    fun calculateScaledDimensions(
        width: Int,
        height: Int,
        maxLongEdge: Int
    ): Pair<Int, Int> {
        val safeW = width.coerceAtLeast(1)
        val safeH = height.coerceAtLeast(1)
        val safeMax = maxLongEdge.coerceAtLeast(1)

        val currentLongEdge = max(safeW, safeH)
        if (currentLongEdge <= safeMax) {
            return safeW to safeH
        }

        val scale = safeMax.toFloat() / currentLongEdge.toFloat()
        val scaledW = (safeW * scale).roundToInt().coerceIn(1, safeMax)
        val scaledH = (safeH * scale).roundToInt().coerceIn(1, safeMax)
        return scaledW to scaledH
    }

    /**
     * Computes a power-of-two `BitmapFactory.Options.inSampleSize` so very large camera images
     * decode without exhausting RAM while retaining sharp Vietnamese diacritics for cropping.
     */
    fun calculateInSampleSize(
        rawWidth: Int,
        rawHeight: Int,
        targetMaxLongEdge: Int
    ): Int {
        val safeMax = targetMaxLongEdge.coerceAtLeast(1)
        var sampleSize = 1
        val longEdge = max(rawWidth.coerceAtLeast(1), rawHeight.coerceAtLeast(1))
        while (longEdge / (sampleSize * 2) >= safeMax) {
            sampleSize *= 2
        }
        return sampleSize
    }
}
