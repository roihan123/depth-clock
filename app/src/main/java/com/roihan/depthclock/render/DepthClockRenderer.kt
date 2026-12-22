package com.roihan.depthclock.render

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import androidx.annotation.ColorInt
import com.roihan.depthclock.model.ClockEffect
import com.roihan.depthclock.model.ClockLayout
import com.roihan.depthclock.model.ClockSettings
import com.roihan.depthclock.model.ClockStyle
import java.util.Calendar
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Holds decoded wallpaper bitmaps ready for rendering.
 * Bitmaps are immutable during a draw pass and managed by the caller's lifecycle.
 */
data class RenderAssets(
    val background: Bitmap? = null,
    val blurredBackdrop: Bitmap? = null,
    val cutout: Bitmap? = null
)

/**
 * Pure geometry and formatting helpers separated for deterministic unit testing
 * and exact parity between the live wallpaper service and the in-app preview.
 */
object DepthClockGeometry {

    data class RectMetrics(
        val left: Float,
        val top: Float,
        val right: Float,
        val bottom: Float
    ) {
        val width: Float get() = right - left
        val height: Float get() = bottom - top
    }

    /**
     * Computes center-crop destination bounds so [srcWidth] x [srcHeight] fills
     * [dstWidth] x [dstHeight] with uniform aspect ratio and zero stretching.
     */
    fun computeCenterCropBounds(
        srcWidth: Float,
        srcHeight: Float,
        dstWidth: Float,
        dstHeight: Float
    ): RectMetrics {
        if (srcWidth <= 0f || srcHeight <= 0f || dstWidth <= 0f || dstHeight <= 0f) {
            return RectMetrics(0f, 0f, dstWidth, dstHeight)
        }
        val scale = max(dstWidth / srcWidth, dstHeight / srcHeight)
        val scaledW = srcWidth * scale
        val scaledH = srcHeight * scale
        val left = (dstWidth - scaledW) * 0.5f
        val top = (dstHeight - scaledH) * 0.5f
        return RectMetrics(
            left = left,
            top = top,
            right = left + scaledW,
            bottom = top + scaledH
        )
    }

    fun formatTimeLines(
        hourOfDay: Int,
        minute: Int,
        is24Hour: Boolean,
        layout: ClockLayout
    ): List<String> {
        val safeMinute = minute.coerceIn(0, 59)
        val safeHour24 = hourOfDay.coerceIn(0, 23)
        val hour12 = when (val mod = safeHour24 % 12) {
            0 -> 12
            else -> mod
        }

        return when (layout) {
            ClockLayout.STACKED -> {
                val hourText = if (is24Hour) {
                    String.format(Locale.US, "%02d", safeHour24)
                } else {
                    String.format(Locale.US, "%02d", hour12)
                }
                val minuteText = String.format(Locale.US, "%02d", safeMinute)
                listOf(hourText, minuteText)
            }
            ClockLayout.INLINE -> {
                val formatted = if (is24Hour) {
                    String.format(Locale.US, "%02d:%02d", safeHour24, safeMinute)
                } else {
                    String.format(Locale.US, "%d:%02d", hour12, safeMinute)
                }
                listOf(formatted)
            }
        }
    }

    fun parseHexColorOrNull(input: String): Int? {
        val cleaned = input.trim().removePrefix("#")
        if (cleaned.length != 6) return null
        val rgb = cleaned.toIntOrNull(16) ?: return null
        return (0xFF shl 24) or rgb
    }

    fun formatHexColor(@ColorInt argb: Int): String =
        String.format(Locale.US, "#%06X", argb and 0xFFFFFF)
}

/**
 * Shared 3-layer Canvas renderer used identically by [com.roihan.depthclock.wallpaper.DepthClockWallpaperService]
 * and the in-app Compose 9:20 phone preview.
 *
 * Layer 1 (Back): Center-cropped background image or clean default twilight gradient.
 * Layer 2 (Middle): Vector-stretched live clock with chosen ClockStyle, ClockLayout, and ClockEffect.
 * Layer 3 (Front): Transparent foreground cutout PNG mapped to the exact Layer 1 destination rect.
 */
class DepthClockRenderer(
    private val typefaces: ClockTypefaces
) {
    private val bitmapPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val textMeasurePaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG)
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val sheenPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG)

    private val bgMatrix = Matrix()
    private val cutoutMatrix = Matrix()
    private val blurMatrix = Matrix()
    private val tmpMatrix = Matrix()

    private val srcRect = RectF()
    private val bgDestRect = RectF()
    private val glyphPath = Path()
    private val linePath = Path()
    private val glyphBounds = RectF()
    private val capBounds = RectF()

    fun draw(
        canvas: Canvas,
        width: Int,
        height: Int,
        settings: ClockSettings,
        assets: RenderAssets,
        is24Hour: Boolean,
        calendar: Calendar = Calendar.getInstance(),
        showClock: Boolean = true
    ) {
        if (width <= 0 || height <= 0) return

        val w = width.toFloat()
        val h = height.toFloat()

        // Layer 1 (Back): Background or default twilight gradient
        drawLayer1Background(canvas, w, h, assets.background)

        // Layer 2 (Middle): Live clock (skipped when DisplayMode hides clock for current state)
        if (showClock) {
            val lines = DepthClockGeometry.formatTimeLines(
                hourOfDay = calendar.get(Calendar.HOUR_OF_DAY),
                minute = calendar.get(Calendar.MINUTE),
                is24Hour = is24Hour,
                layout = settings.layout
            )
            drawLayer2Clock(
                canvas = canvas,
                width = w,
                height = h,
                lines = lines,
                settings = settings,
                blurredBackdrop = assets.blurredBackdrop
            )
        }

        // Layer 3 (Front): Transparent foreground cutout aligned pixel-perfectly to Layer 1
        val cutout = assets.cutout
        if (cutout != null && !cutout.isRecycled) {
            drawLayer3Cutout(canvas, w, h, cutout, assets.background != null)
        }
    }

    private fun drawLayer1Background(
        canvas: Canvas,
        width: Float,
        height: Float,
        background: Bitmap?
    ) {
        if (background != null && !background.isRecycled) {
            val metrics = DepthClockGeometry.computeCenterCropBounds(
                srcWidth = background.width.toFloat(),
                srcHeight = background.height.toFloat(),
                dstWidth = width,
                dstHeight = height
            )
            bgDestRect.set(metrics.left, metrics.top, metrics.right, metrics.bottom)
            srcRect.set(0f, 0f, background.width.toFloat(), background.height.toFloat())
            bgMatrix.setRectToRect(srcRect, bgDestRect, Matrix.ScaleToFit.FILL)
            canvas.drawBitmap(background, bgMatrix, bitmapPaint)
        } else {
            bgDestRect.set(0f, 0f, width, height)
            drawDefaultGradient(canvas, width, height)
        }
    }

    private fun drawLayer3Cutout(
        canvas: Canvas,
        width: Float,
        height: Float,
        cutout: Bitmap,
        hasCustomBackground: Boolean
    ) {
        srcRect.set(0f, 0f, cutout.width.toFloat(), cutout.height.toFloat())
        if (hasCustomBackground) {
            cutoutMatrix.setRectToRect(srcRect, bgDestRect, Matrix.ScaleToFit.FILL)
        } else {
            val metrics = DepthClockGeometry.computeCenterCropBounds(
                srcWidth = cutout.width.toFloat(),
                srcHeight = cutout.height.toFloat(),
                dstWidth = width,
                dstHeight = height
            )
            val dest = RectF(metrics.left, metrics.top, metrics.right, metrics.bottom)
            cutoutMatrix.setRectToRect(srcRect, dest, Matrix.ScaleToFit.FILL)
        }
        canvas.drawBitmap(cutout, cutoutMatrix, bitmapPaint)
    }

    private fun drawLayer2Clock(
        canvas: Canvas,
        width: Float,
        height: Float,
        lines: List<String>,
        settings: ClockSettings,
        blurredBackdrop: Bitmap?
    ) {
        val typeface = typefaces.forStyle(settings.style)
        val textSize = computeFittedTextSize(
            width = width,
            height = height,
            lines = lines,
            settings = settings,
            typeface = typeface
        )

        configureMeasurePaint(textMeasurePaint, typeface, settings, textSize)
        val centerX = width * (0.5f + settings.xOffset)
        val anchorY = height * settings.yPosition

        buildCombinedGlyphPath(
            lines = lines,
            settings = settings,
            centerX = centerX,
            anchorY = anchorY
        )

        // Apply vector vertical/horizontal stretch and tilt directly on the Bezier glyph path
        // so rim/outline stroke widths stay perfectly uniform without squashing!
        if (abs(settings.scaleX - 1f) > 0.001f ||
            abs(settings.scaleY - 1f) > 0.001f ||
            abs(settings.tiltDegrees) > 0.01f
        ) {
            tmpMatrix.reset()
            tmpMatrix.postScale(settings.scaleX, settings.scaleY, centerX, anchorY)
            if (abs(settings.tiltDegrees) > 0.01f) {
                tmpMatrix.postRotate(settings.tiltDegrees, centerX, anchorY)
            }
            glyphPath.transform(tmpMatrix)
        }

        glyphPath.computePathBounds(glyphBounds)
        if (glyphBounds.isEmpty) return

        when (settings.effect) {
            ClockEffect.LIQUID_GLASS -> drawLiquidGlassEffect(
                canvas = canvas,
                settings = settings,
                blurredBackdrop = blurredBackdrop,
                textSize = textSize
            )
            ClockEffect.CRYSTAL_GLASS -> drawCrystalGlassEffect(
                canvas = canvas,
                settings = settings,
                blurredBackdrop = blurredBackdrop,
                textSize = textSize
            )
            ClockEffect.SOLID -> drawSolidEffect(
                canvas = canvas,
                settings = settings,
                textSize = textSize
            )
            ClockEffect.OUTLINE -> drawOutlineEffect(
                canvas = canvas,
                settings = settings,
                textSize = textSize
            )
            ClockEffect.GRADIENT_LIQUID -> drawGradientLiquidEffect(
                canvas = canvas,
                settings = settings,
                blurredBackdrop = blurredBackdrop,
                textSize = textSize
            )
            ClockEffect.DUOTONE -> drawDuotoneEffect(
                canvas = canvas,
                settings = settings,
                textSize = textSize
            )
            ClockEffect.NEON_GLOW -> drawNeonGlowEffect(
                canvas = canvas,
                settings = settings,
                textSize = textSize
            )
        }
    }

    private fun computeFittedTextSize(
        width: Float,
        height: Float,
        lines: List<String>,
        settings: ClockSettings,
        typeface: Typeface
    ): Float {
        val t = settings.sizeFactor.coerceIn(0f, 1f)
        val isStacked = settings.layout == ClockLayout.STACKED
        val baseFraction = if (isStacked) {
            when (settings.style) {
                ClockStyle.CONDENSED, ClockStyle.POSTER -> lerp(0.26f, 0.50f, t)
                ClockStyle.MINIMAL -> lerp(0.22f, 0.40f, t)
                else -> lerp(0.24f, 0.46f, t)
            }
        } else {
            when (settings.style) {
                ClockStyle.CONDENSED, ClockStyle.POSTER -> lerp(0.22f, 0.46f, t)
                ClockStyle.MINIMAL -> lerp(0.15f, 0.29f, t)
                ClockStyle.MONO -> lerp(0.15f, 0.28f, t)
                ClockStyle.EDITORIAL -> lerp(0.18f, 0.34f, t)
                else -> lerp(0.16f, 0.32f, t)
            }
        }

        var textSize = width * baseFraction
        configureMeasurePaint(textMeasurePaint, typeface, settings, textSize)

        val maxAllowedWidth = width * 0.92f
        val widestLine = (lines.maxOfOrNull { textMeasurePaint.measureText(it) } ?: 0f) * settings.scaleX
        if (widestLine > maxAllowedWidth && widestLine > 0f) {
            textSize *= (maxAllowedWidth / widestLine)
        }

        // Only clamp unstretched base height so the user's vertical stretch slider (scaleY up to 2.2x)
        // stretches freely into dramatic tall editorial lock-screen typography.
        val maxBaseHeight = if (isStacked) height * 0.54f else height * 0.38f
        val estimatedBaseHeight = if (isStacked) textSize * 1.72f else textSize
        if (estimatedBaseHeight > maxBaseHeight && estimatedBaseHeight > 0f) {
            textSize *= (maxBaseHeight / estimatedBaseHeight)
        }

        return textSize.coerceAtLeast(12f)
    }

    private fun configureMeasurePaint(
        paint: Paint,
        typeface: Typeface,
        settings: ClockSettings,
        textSize: Float
    ) {
        paint.reset()
        paint.isAntiAlias = true
        paint.isSubpixelText = true
        paint.typeface = typeface
        paint.textSize = textSize
        paint.textAlign = Paint.Align.LEFT
        paint.letterSpacing = settings.style.baseLetterSpacing + settings.letterSpacing
        paint.textScaleX = settings.style.baseTextScaleX
    }

    private fun buildCombinedGlyphPath(
        lines: List<String>,
        settings: ClockSettings,
        centerX: Float,
        anchorY: Float
    ) {
        glyphPath.reset()

        linePath.reset()
        textMeasurePaint.getTextPath("0", 0, 1, 0f, 0f, linePath)
        linePath.computePathBounds(capBounds)
        val capHeight = if (capBounds.height() > 0f) capBounds.height() else textMeasurePaint.textSize * 0.72f
        val capTop = capBounds.top

        if (lines.size == 1) {
            val text = lines[0]
            linePath.reset()
            textMeasurePaint.getTextPath(text, 0, text.length, 0f, 0f, linePath)
            linePath.computePathBounds(glyphBounds)

            val dx = centerX - glyphBounds.centerX()
            val dy = anchorY - (capTop + capHeight * 0.5f)
            tmpMatrix.setTranslate(dx, dy)
            linePath.transform(tmpMatrix)
            glyphPath.addPath(linePath)
        } else {
            val lineGap = capHeight * if (settings.style == ClockStyle.POSTER || settings.style == ClockStyle.CONDENSED) 0.11f else 0.14f
            val totalHeight = capHeight * lines.size + lineGap * (lines.size - 1)
            val blockTop = anchorY - totalHeight * 0.5f

            lines.forEachIndexed { index, text ->
                linePath.reset()
                textMeasurePaint.getTextPath(text, 0, text.length, 0f, 0f, linePath)
                linePath.computePathBounds(glyphBounds)

                val targetTop = blockTop + index * (capHeight + lineGap)
                val dx = centerX - glyphBounds.centerX()
                val dy = targetTop - capTop
                tmpMatrix.setTranslate(dx, dy)
                linePath.transform(tmpMatrix)
                glyphPath.addPath(linePath)
            }
        }
        glyphPath.fillType = Path.FillType.WINDING
    }

    private fun drawAmbientShadow(
        canvas: Canvas,
        textSize: Float,
        shadowDepth: Float,
        alphaScale: Float = 1f
    ) {
        if (shadowDepth <= 0.01f) return
        shadowPaint.reset()
        shadowPaint.isAntiAlias = true
        shadowPaint.style = Paint.Style.FILL
        shadowPaint.color = Color.argb(1, 0, 0, 0)
        val shadowRadius = (textSize * lerp(0.03f, 0.12f, shadowDepth)).coerceIn(3f, 44f)
        val shadowDy = (textSize * lerp(0.01f, 0.045f, shadowDepth)).coerceIn(1.5f, 18f)
        shadowPaint.setShadowLayer(
            shadowRadius,
            0f,
            shadowDy,
            Color.argb((lerp(24f, 128f, shadowDepth) * alphaScale).roundToInt().coerceIn(0, 255), 5, 10, 24)
        )
        canvas.drawPath(glyphPath, shadowPaint)
    }

    private fun drawClippedBackdropRefraction(
        canvas: Canvas,
        blurredBackdrop: Bitmap?,
        refractionScale: Float,
        alpha: Int
    ) {
        if (blurredBackdrop == null || blurredBackdrop.isRecycled) return
        srcRect.set(0f, 0f, blurredBackdrop.width.toFloat(), blurredBackdrop.height.toFloat())
        blurMatrix.setRectToRect(srcRect, bgDestRect, Matrix.ScaleToFit.FILL)
        blurMatrix.postScale(
            refractionScale,
            refractionScale,
            glyphBounds.centerX(),
            glyphBounds.centerY()
        )
        bitmapPaint.alpha = alpha.coerceIn(0, 255)
        canvas.drawBitmap(blurredBackdrop, blurMatrix, bitmapPaint)
        bitmapPaint.alpha = 255
    }

    private fun drawLiquidGlassEffect(
        canvas: Canvas,
        settings: ClockSettings,
        blurredBackdrop: Bitmap?,
        textSize: Float
    ) {
        val intensity = settings.intensity.coerceIn(0.15f, 1.0f)
        val rim = settings.strokeStrength.coerceIn(0.0f, 1.0f)
        val baseColor = settings.colorArgb
        val isDarkSwatch = isDarkColor(baseColor)

        drawAmbientShadow(canvas, textSize, settings.shadowDepth, alphaScale = lerp(0.55f, 1f, intensity))

        val saveCount = canvas.save()
        canvas.clipPath(glyphPath)

        drawClippedBackdropRefraction(
            canvas = canvas,
            blurredBackdrop = blurredBackdrop,
            refractionScale = lerp(1.015f, 1.055f, intensity),
            alpha = lerp(175f, 248f, intensity).roundToInt()
        )

        fillPaint.reset()
        fillPaint.isAntiAlias = true
        fillPaint.style = Paint.Style.FILL
        val bodyAlpha = if (isDarkSwatch) {
            lerp(55f, 140f, intensity)
        } else {
            lerp(32f, 94f, intensity)
        }.roundToInt()
        fillPaint.color = withAlpha(baseColor, bodyAlpha)
        canvas.drawPath(glyphPath, fillPaint)

        sheenPaint.reset()
        sheenPaint.isAntiAlias = true
        sheenPaint.style = Paint.Style.FILL
        val topSheenColor = if (isDarkSwatch) {
            Color.argb(lerp(40f, 95f, intensity).roundToInt(), 255, 255, 255)
        } else {
            withAlpha(blendTowardWhite(baseColor, 0.72f), lerp(64f, 142f, intensity).roundToInt())
        }
        val midSheenColor = withAlpha(baseColor, lerp(8f, 26f, intensity).roundToInt())
        val bottomBounceColor = if (isDarkSwatch) {
            Color.argb(lerp(28f, 70f, intensity).roundToInt(), 180, 200, 255)
        } else {
            withAlpha(blendTowardWhite(baseColor, 0.45f), lerp(32f, 88f, intensity).roundToInt())
        }
        sheenPaint.shader = LinearGradient(
            glyphBounds.left,
            glyphBounds.top,
            glyphBounds.left + glyphBounds.width() * 0.25f,
            glyphBounds.bottom,
            intArrayOf(topSheenColor, midSheenColor, bottomBounceColor),
            floatArrayOf(0f, 0.54f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawPath(glyphPath, sheenPaint)

        if (rim > 0.02f) {
            strokePaint.reset()
            strokePaint.isAntiAlias = true
            strokePaint.style = Paint.Style.STROKE
            strokePaint.strokeJoin = Paint.Join.ROUND
            strokePaint.strokeCap = Paint.Cap.ROUND
            strokePaint.strokeWidth = (textSize * lerp(0.018f, 0.052f, rim)).coerceIn(1.5f, 14f)
            strokePaint.color = Color.argb(lerp(18f, 72f, intensity * rim).roundToInt(), 255, 255, 255)
            canvas.drawPath(glyphPath, strokePaint)
        }

        canvas.restoreToCount(saveCount)

        if (rim > 0.02f) {
            strokePaint.reset()
            strokePaint.isAntiAlias = true
            strokePaint.style = Paint.Style.STROKE
            strokePaint.strokeJoin = Paint.Join.ROUND
            strokePaint.strokeCap = Paint.Cap.ROUND
            strokePaint.strokeWidth = (textSize * lerp(0.008f, 0.024f, rim)).coerceIn(1.0f, 6.2f)
            val rimHighlight = if (isDarkSwatch) {
                Color.argb(lerp(70f, 205f, intensity * lerp(0.45f, 1f, rim)).roundToInt(), 240, 245, 255)
            } else {
                Color.argb(lerp(100f, 248f, intensity * lerp(0.45f, 1f, rim)).roundToInt(), 255, 255, 255)
            }
            val rimMid = withAlpha(baseColor, lerp(30f, 118f, intensity * rim).roundToInt())
            val rimBottom = Color.argb(lerp(56f, 180f, intensity * rim).roundToInt(), 255, 255, 255)
            strokePaint.shader = LinearGradient(
                glyphBounds.left,
                glyphBounds.top,
                glyphBounds.right * 0.35f + glyphBounds.left * 0.65f,
                glyphBounds.bottom,
                intArrayOf(rimHighlight, rimMid, rimBottom),
                floatArrayOf(0f, 0.55f, 1f),
                Shader.TileMode.CLAMP
            )
            canvas.drawPath(glyphPath, strokePaint)
        }
    }

    private fun drawCrystalGlassEffect(
        canvas: Canvas,
        settings: ClockSettings,
        blurredBackdrop: Bitmap?,
        textSize: Float
    ) {
        val intensity = settings.intensity.coerceIn(0.15f, 1.0f)
        val rim = settings.strokeStrength.coerceIn(0.0f, 1.0f)
        val baseColor = settings.colorArgb

        drawAmbientShadow(canvas, textSize, settings.shadowDepth, alphaScale = 0.65f)

        val saveCount = canvas.save()
        canvas.clipPath(glyphPath)

        // Stronger curved lens magnification with crisper transparency
        drawClippedBackdropRefraction(
            canvas = canvas,
            blurredBackdrop = blurredBackdrop,
            refractionScale = lerp(1.04f, 1.10f, intensity),
            alpha = lerp(110f, 185f, intensity).roundToInt()
        )

        // Ultra-light translucent crystal tint
        fillPaint.reset()
        fillPaint.isAntiAlias = true
        fillPaint.style = Paint.Style.FILL
        fillPaint.color = withAlpha(baseColor, lerp(14f, 44f, intensity).roundToInt())
        canvas.drawPath(glyphPath, fillPaint)

        // Sharp diagonal specular catchlight band across upper third
        sheenPaint.reset()
        sheenPaint.isAntiAlias = true
        sheenPaint.style = Paint.Style.FILL
        sheenPaint.shader = LinearGradient(
            glyphBounds.left,
            glyphBounds.top,
            glyphBounds.right * 0.55f + glyphBounds.left * 0.45f,
            glyphBounds.top + glyphBounds.height() * 0.55f,
            intArrayOf(
                Color.argb(lerp(85f, 175f, intensity).roundToInt(), 255, 255, 255),
                Color.argb(lerp(18f, 45f, intensity).roundToInt(), 255, 255, 255),
                Color.argb(0, 255, 255, 255)
            ),
            floatArrayOf(0f, 0.35f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawPath(glyphPath, sheenPaint)

        canvas.restoreToCount(saveCount)

        // Razor-crisp bright specular edge highlight
        strokePaint.reset()
        strokePaint.isAntiAlias = true
        strokePaint.style = Paint.Style.STROKE
        strokePaint.strokeJoin = Paint.Join.ROUND
        strokePaint.strokeCap = Paint.Cap.ROUND
        strokePaint.strokeWidth = (textSize * lerp(0.010f, 0.028f, max(rim, 0.2f))).coerceIn(1.3f, 7.2f)
        strokePaint.shader = LinearGradient(
            glyphBounds.left,
            glyphBounds.top,
            glyphBounds.right,
            glyphBounds.bottom,
            intArrayOf(
                Color.argb(lerp(165f, 255f, intensity).roundToInt(), 255, 255, 255),
                withAlpha(blendTowardWhite(baseColor, 0.4f), lerp(65f, 145f, intensity).roundToInt()),
                Color.argb(lerp(130f, 235f, intensity).roundToInt(), 255, 255, 255)
            ),
            floatArrayOf(0f, 0.5f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawPath(glyphPath, strokePaint)
    }

    private fun drawSolidEffect(
        canvas: Canvas,
        settings: ClockSettings,
        textSize: Float
    ) {
        val alpha = (settings.intensity.coerceIn(0.15f, 1.0f) * 255f).roundToInt()
        fillPaint.reset()
        fillPaint.isAntiAlias = true
        fillPaint.style = Paint.Style.FILL
        fillPaint.color = withAlpha(settings.colorArgb, alpha)
        if (settings.shadowDepth > 0.01f) {
            val shadowRadius = (textSize * lerp(0.02f, 0.09f, settings.shadowDepth)).coerceIn(2f, 34f)
            val shadowDy = (textSize * lerp(0.008f, 0.036f, settings.shadowDepth)).coerceIn(1f, 14f)
            fillPaint.setShadowLayer(
                shadowRadius,
                0f,
                shadowDy,
                Color.argb((alpha * lerp(0.12f, 0.48f, settings.shadowDepth)).roundToInt(), 0, 0, 0)
            )
        }
        canvas.drawPath(glyphPath, fillPaint)

        // Optional subtle crisp bevel edge when Edge slider > 0
        if (settings.strokeStrength > 0.05f) {
            strokePaint.reset()
            strokePaint.isAntiAlias = true
            strokePaint.style = Paint.Style.STROKE
            strokePaint.strokeJoin = Paint.Join.ROUND
            strokePaint.strokeWidth = (textSize * lerp(0.006f, 0.018f, settings.strokeStrength)).coerceIn(1f, 5f)
            strokePaint.color = Color.argb(
                (alpha * lerp(0.08f, 0.36f, settings.strokeStrength)).roundToInt(),
                255,
                255,
                255
            )
            canvas.drawPath(glyphPath, strokePaint)
        }
    }

    private fun drawOutlineEffect(
        canvas: Canvas,
        settings: ClockSettings,
        textSize: Float
    ) {
        val intensity = settings.intensity.coerceIn(0.15f, 1.0f)
        val strokeFactor = settings.strokeStrength.coerceIn(0.0f, 1.0f)
        val alpha = (intensity * 255f).roundToInt()

        fillPaint.reset()
        fillPaint.isAntiAlias = true
        fillPaint.style = Paint.Style.FILL
        fillPaint.color = withAlpha(settings.colorArgb, (intensity * 20f).roundToInt())
        canvas.drawPath(glyphPath, fillPaint)

        strokePaint.reset()
        strokePaint.isAntiAlias = true
        strokePaint.style = Paint.Style.STROKE
        strokePaint.strokeJoin = Paint.Join.ROUND
        strokePaint.strokeCap = Paint.Cap.ROUND
        strokePaint.strokeWidth = (textSize * lerp(0.011f, 0.054f, strokeFactor)).coerceIn(1.5f, 16f)
        strokePaint.color = withAlpha(settings.colorArgb, alpha)
        if (settings.shadowDepth > 0.01f) {
            strokePaint.setShadowLayer(
                (textSize * lerp(0.02f, 0.075f, settings.shadowDepth)).coerceIn(2f, 24f),
                0f,
                (textSize * lerp(0.008f, 0.025f, settings.shadowDepth)).coerceIn(1f, 9f),
                Color.argb((alpha * lerp(0.15f, 0.50f, settings.shadowDepth)).roundToInt(), 0, 0, 0)
            )
        }
        canvas.drawPath(glyphPath, strokePaint)
    }

    private fun drawGradientLiquidEffect(
        canvas: Canvas,
        settings: ClockSettings,
        blurredBackdrop: Bitmap?,
        textSize: Float
    ) {
        val intensity = settings.intensity.coerceIn(0.15f, 1.0f)
        val rim = settings.strokeStrength.coerceIn(0.0f, 1.0f)
        val baseColor = settings.colorArgb

        drawAmbientShadow(canvas, textSize, settings.shadowDepth, alphaScale = lerp(0.55f, 1f, intensity))

        val saveCount = canvas.save()
        canvas.clipPath(glyphPath)

        drawClippedBackdropRefraction(
            canvas = canvas,
            blurredBackdrop = blurredBackdrop,
            refractionScale = lerp(1.01f, 1.045f, intensity),
            alpha = lerp(130f, 200f, intensity).roundToInt()
        )

        val topColor = withAlpha(
            blendTowardWhite(baseColor, 0.55f),
            lerp(135f, 232f, intensity).roundToInt()
        )
        val midColor = withAlpha(
            baseColor,
            lerp(95f, 185f, intensity).roundToInt()
        )
        val bottomColor = withAlpha(
            shiftTowardCoolTint(baseColor),
            lerp(48f, 125f, intensity).roundToInt()
        )

        fillPaint.reset()
        fillPaint.isAntiAlias = true
        fillPaint.style = Paint.Style.FILL
        fillPaint.shader = LinearGradient(
            glyphBounds.centerX(),
            glyphBounds.top,
            glyphBounds.centerX(),
            glyphBounds.bottom,
            intArrayOf(topColor, midColor, bottomColor),
            floatArrayOf(0f, 0.50f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawPath(glyphPath, fillPaint)

        sheenPaint.reset()
        sheenPaint.isAntiAlias = true
        sheenPaint.style = Paint.Style.FILL
        sheenPaint.shader = LinearGradient(
            glyphBounds.left,
            glyphBounds.top,
            glyphBounds.left,
            glyphBounds.top + glyphBounds.height() * 0.52f,
            intArrayOf(
                Color.argb(lerp(50f, 118f, intensity).roundToInt(), 255, 255, 255),
                Color.argb(0, 255, 255, 255)
            ),
            null,
            Shader.TileMode.CLAMP
        )
        canvas.drawPath(glyphPath, sheenPaint)

        canvas.restoreToCount(saveCount)

        if (rim > 0.02f) {
            strokePaint.reset()
            strokePaint.isAntiAlias = true
            strokePaint.style = Paint.Style.STROKE
            strokePaint.strokeJoin = Paint.Join.ROUND
            strokePaint.strokeWidth = (textSize * lerp(0.008f, 0.022f, rim)).coerceIn(1.0f, 5.5f)
            strokePaint.shader = LinearGradient(
                glyphBounds.centerX(),
                glyphBounds.top,
                glyphBounds.centerX(),
                glyphBounds.bottom,
                intArrayOf(
                    Color.argb(lerp(90f, 228f, intensity * lerp(0.45f, 1f, rim)).roundToInt(), 255, 255, 255),
                    withAlpha(baseColor, lerp(25f, 88f, intensity * rim).roundToInt())
                ),
                null,
                Shader.TileMode.CLAMP
            )
            canvas.drawPath(glyphPath, strokePaint)
        }
    }

    private fun drawDuotoneEffect(
        canvas: Canvas,
        settings: ClockSettings,
        textSize: Float
    ) {
        val intensity = settings.intensity.coerceIn(0.15f, 1.0f)
        val rim = settings.strokeStrength.coerceIn(0.0f, 1.0f)
        val alpha = (intensity * 255f).roundToInt()

        drawAmbientShadow(canvas, textSize, settings.shadowDepth, alphaScale = intensity)

        val saveCount = canvas.save()
        canvas.clipPath(glyphPath)

        fillPaint.reset()
        fillPaint.isAntiAlias = true
        fillPaint.style = Paint.Style.FILL
        fillPaint.shader = LinearGradient(
            glyphBounds.centerX(),
            glyphBounds.top,
            glyphBounds.centerX(),
            glyphBounds.bottom,
            intArrayOf(
                withAlpha(settings.colorArgb, alpha),
                withAlpha(settings.secondaryColorArgb, alpha)
            ),
            null,
            Shader.TileMode.CLAMP
        )
        canvas.drawPath(glyphPath, fillPaint)

        // Subtle satin sheen across top edge
        sheenPaint.reset()
        sheenPaint.isAntiAlias = true
        sheenPaint.style = Paint.Style.FILL
        sheenPaint.shader = LinearGradient(
            glyphBounds.left,
            glyphBounds.top,
            glyphBounds.left,
            glyphBounds.top + glyphBounds.height() * 0.45f,
            intArrayOf(
                Color.argb((alpha * 0.22f).roundToInt(), 255, 255, 255),
                Color.argb(0, 255, 255, 255)
            ),
            null,
            Shader.TileMode.CLAMP
        )
        canvas.drawPath(glyphPath, sheenPaint)
        canvas.restoreToCount(saveCount)

        if (rim > 0.02f) {
            strokePaint.reset()
            strokePaint.isAntiAlias = true
            strokePaint.style = Paint.Style.STROKE
            strokePaint.strokeJoin = Paint.Join.ROUND
            strokePaint.strokeWidth = (textSize * lerp(0.008f, 0.022f, rim)).coerceIn(1.0f, 5.5f)
            strokePaint.color = Color.argb((alpha * lerp(0.15f, 0.65f, rim)).roundToInt(), 255, 255, 255)
            canvas.drawPath(glyphPath, strokePaint)
        }
    }

    private fun drawNeonGlowEffect(
        canvas: Canvas,
        settings: ClockSettings,
        textSize: Float
    ) {
        val intensity = settings.intensity.coerceIn(0.15f, 1.0f)
        val glowSpread = settings.strokeStrength.coerceIn(0.0f, 1.0f)
        val baseColor = settings.colorArgb

        // Optional subtle dark separation backing if Shadow > 0
        if (settings.shadowDepth > 0.01f) {
            drawAmbientShadow(canvas, textSize, settings.shadowDepth * 0.7f, alphaScale = 0.8f)
        }

        // Outer wide colored halo
        shadowPaint.reset()
        shadowPaint.isAntiAlias = true
        shadowPaint.style = Paint.Style.STROKE
        shadowPaint.strokeJoin = Paint.Join.ROUND
        shadowPaint.strokeWidth = (textSize * lerp(0.016f, 0.036f, glowSpread)).coerceIn(2f, 12f)
        shadowPaint.color = withAlpha(baseColor, (intensity * 190f).roundToInt())
        shadowPaint.setShadowLayer(
            (textSize * lerp(0.06f, 0.22f, glowSpread)).coerceIn(6f, 68f),
            0f,
            0f,
            withAlpha(baseColor, (intensity * 230f).roundToInt())
        )
        canvas.drawPath(glyphPath, shadowPaint)

        // Bright luminous inner fill core
        fillPaint.reset()
        fillPaint.isAntiAlias = true
        fillPaint.style = Paint.Style.FILL
        fillPaint.color = withAlpha(blendTowardWhite(baseColor, 0.68f), (intensity * 245f).roundToInt())
        fillPaint.setShadowLayer(
            (textSize * lerp(0.025f, 0.09f, glowSpread)).coerceIn(3f, 30f),
            0f,
            0f,
            withAlpha(baseColor, (intensity * 255f).roundToInt())
        )
        canvas.drawPath(glyphPath, fillPaint)
    }

    companion object {
        fun drawDefaultGradient(canvas: Canvas, width: Float, height: Float) {
            val basePaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG)
            basePaint.shader = LinearGradient(
                width * 0.15f,
                0f,
                width * 0.85f,
                height,
                intArrayOf(
                    0xFF0A101F.toInt(),
                    0xFF15294F.toInt(),
                    0xFF1D3B6E.toInt(),
                    0xFF122240.toInt(),
                    0xFF090D16.toInt()
                ),
                floatArrayOf(0f, 0.28f, 0.54f, 0.78f, 1f),
                Shader.TileMode.CLAMP
            )
            canvas.drawRect(0f, 0f, width, height, basePaint)

            val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG)
            val radius = max(width, height) * 0.58f
            glowPaint.shader = RadialGradient(
                width * 0.52f,
                height * 0.30f,
                radius,
                intArrayOf(
                    0x553B82F6,
                    0x2660A5FA,
                    0x00000000
                ),
                floatArrayOf(0f, 0.45f, 1f),
                Shader.TileMode.CLAMP
            )
            canvas.drawRect(0f, 0f, width, height, glowPaint)

            val lowerGlow = Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG)
            lowerGlow.shader = RadialGradient(
                width * 0.22f,
                height * 0.76f,
                min(width, height) * 0.85f,
                intArrayOf(
                    0x381E40AF,
                    0x00000000
                ),
                null,
                Shader.TileMode.CLAMP
            )
            canvas.drawRect(0f, 0f, width, height, lowerGlow)
        }

        fun createDefaultBlurredBackdrop(blurRadius: Int): Bitmap {
            val raw = Bitmap.createBitmap(180, 400, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(raw)
            drawDefaultGradient(canvas, raw.width.toFloat(), raw.height.toFloat())
            val blurred = FastBlur.createBlurredBackdrop(raw, blurRadius)
            raw.recycle()
            return blurred
        }

        fun blurRadiusForIntensity(intensity: Float, effect: ClockEffect = ClockEffect.LIQUID_GLASS): Int {
            val base = lerp(4f, 16f, intensity.coerceIn(0.15f, 1.0f))
            return when (effect) {
                ClockEffect.CRYSTAL_GLASS -> (base * 0.55f).roundToInt().coerceAtLeast(2)
                else -> base.roundToInt()
            }
        }

        private fun lerp(start: Float, end: Float, fraction: Float): Float =
            start + (end - start) * fraction

        @ColorInt
        private fun withAlpha(@ColorInt color: Int, alpha: Int): Int =
            Color.argb(
                alpha.coerceIn(0, 255),
                Color.red(color),
                Color.green(color),
                Color.blue(color)
            )

        @ColorInt
        private fun blendTowardWhite(@ColorInt color: Int, amount: Float): Int {
            val f = amount.coerceIn(0f, 1f)
            val r = (Color.red(color) + (255 - Color.red(color)) * f).roundToInt()
            val g = (Color.green(color) + (255 - Color.green(color)) * f).roundToInt()
            val b = (Color.blue(color) + (255 - Color.blue(color)) * f).roundToInt()
            return Color.rgb(r, g, b)
        }

        @ColorInt
        private fun shiftTowardCoolTint(@ColorInt color: Int): Int {
            val targetR = 96
            val targetG = 165
            val targetB = 250
            val f = 0.36f
            val r = (Color.red(color) * (1f - f) + targetR * f).roundToInt()
            val g = (Color.green(color) * (1f - f) + targetG * f).roundToInt()
            val b = (Color.blue(color) * (1f - f) + targetB * f).roundToInt()
            return Color.rgb(r.coerceIn(0, 255), g.coerceIn(0, 255), b.coerceIn(0, 255))
        }

        private fun isDarkColor(@ColorInt color: Int): Boolean {
            val luminance =
                (0.299 * Color.red(color) + 0.587 * Color.green(color) + 0.114 * Color.blue(color)) / 255.0
            return luminance < 0.35
        }

        // Two-arg computeBounds(RectF, Boolean) is required for API 26..34 compatibility.
        @Suppress("DEPRECATION")
        private fun Path.computePathBounds(outBounds: RectF) {
            computeBounds(outBounds, true)
        }
    }
}
