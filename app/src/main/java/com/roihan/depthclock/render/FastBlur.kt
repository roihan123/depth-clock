package com.roihan.depthclock.render

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Rect
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Pure Kotlin 3-pass separable box blur (Gaussian approximation) operating on a
 * compact downscaled copy of the wallpaper backdrop.
 *
 * Works identically on API 26..36 across both hardware and software Canvas targets
 * without deprecated RenderScript or platform-specific RenderEffect restrictions.
 */
object FastBlur {

    private const val MAX_BLUR_DIM = 220

    fun createBlurredBackdrop(source: Bitmap, radius: Int): Bitmap {
        val safeRadius = radius.coerceIn(1, 24)
        val scale = MAX_BLUR_DIM.toFloat() / max(source.width, source.height).coerceAtLeast(1)
        val dstW = (source.width * scale.coerceAtMost(1f)).roundToInt().coerceAtLeast(24)
        val dstH = (source.height * scale.coerceAtMost(1f)).roundToInt().coerceAtLeast(24)

        val small = Bitmap.createBitmap(dstW, dstH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(small)
        canvas.drawBitmap(source, null, Rect(0, 0, dstW, dstH), null)

        val pixels = IntArray(dstW * dstH)
        val scratch = IntArray(dstW * dstH)
        small.getPixels(pixels, 0, dstW, 0, 0, dstW, dstH)

        // Three separable box passes closely approximate a true Gaussian blur.
        repeat(3) {
            boxBlurHorizontal(pixels, scratch, dstW, dstH, safeRadius)
            boxBlurVertical(scratch, pixels, dstW, dstH, safeRadius)
        }

        small.setPixels(pixels, 0, dstW, 0, 0, dstW, dstH)
        return small
    }

    private fun boxBlurHorizontal(
        src: IntArray,
        dst: IntArray,
        width: Int,
        height: Int,
        radius: Int
    ) {
        val window = radius * 2 + 1
        val maxX = width - 1

        for (y in 0 until height) {
            val rowOffset = y * width
            var sumR = 0
            var sumG = 0
            var sumB = 0

            for (i in -radius..radius) {
                val px = src[rowOffset + i.coerceIn(0, maxX)]
                sumR += (px ushr 16) and 0xFF
                sumG += (px ushr 8) and 0xFF
                sumB += px and 0xFF
            }

            for (x in 0 until width) {
                dst[rowOffset + x] =
                    (0xFF shl 24) or ((sumR / window) shl 16) or ((sumG / window) shl 8) or (sumB / window)

                val removePx = src[rowOffset + (x - radius).coerceIn(0, maxX)]
                val addPx = src[rowOffset + (x + radius + 1).coerceIn(0, maxX)]
                sumR += ((addPx ushr 16) and 0xFF) - ((removePx ushr 16) and 0xFF)
                sumG += ((addPx ushr 8) and 0xFF) - ((removePx ushr 8) and 0xFF)
                sumB += (addPx and 0xFF) - (removePx and 0xFF)
            }
        }
    }

    private fun boxBlurVertical(
        src: IntArray,
        dst: IntArray,
        width: Int,
        height: Int,
        radius: Int
    ) {
        val window = radius * 2 + 1
        val maxY = height - 1

        for (x in 0 until width) {
            var sumR = 0
            var sumG = 0
            var sumB = 0

            for (i in -radius..radius) {
                val px = src[i.coerceIn(0, maxY) * width + x]
                sumR += (px ushr 16) and 0xFF
                sumG += (px ushr 8) and 0xFF
                sumB += px and 0xFF
            }

            for (y in 0 until height) {
                dst[y * width + x] =
                    (0xFF shl 24) or ((sumR / window) shl 16) or ((sumG / window) shl 8) or (sumB / window)

                val removePx = src[(y - radius).coerceIn(0, maxY) * width + x]
                val addPx = src[(y + radius + 1).coerceIn(0, maxY) * width + x]
                sumR += ((addPx ushr 16) and 0xFF) - ((removePx ushr 16) and 0xFF)
                sumG += ((addPx ushr 8) and 0xFF) - ((removePx ushr 8) and 0xFF)
                sumB += (addPx and 0xFF) - (removePx and 0xFF)
            }
        }
    }
}
