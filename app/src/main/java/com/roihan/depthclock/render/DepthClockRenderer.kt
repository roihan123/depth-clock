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
import com.roihan.depthclock.model.ClockSettings
import com.roihan.depthclock.model.ClockStyle
import java.util.Calendar
import java.util.Locale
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
        style: ClockStyle
    ): List<String> {
        val safeMinute = minute.coerceIn(0, 59)
        val safeHour24 = hourOfDay.coerceIn(0, 23)
        val hour12 = when (val mod = safeHour24 % 12) {
            0 -> 12
            else -> mod
        }

        return when (style) {
            ClockStyle.STACKED -> {
                val hourText = if (is24Hour) {
                    String.format(Locale.US, "%02d", safeHour24)
                } else {
                    String.format(Locale.US, "%02d", hour12)
                }
                val minuteText = String.format(Locale.US, "%02d", safeMinute)
                listOf(hourText, minuteText)
            }
            ClockStyle.INLINE,
            ClockStyle.MINIMAL,
            ClockStyle.TALL_MAGAZINE -> {
                val formatted = if (is24Hour) {
                    String.format(Locale.US, "%02d:%02d", safeHour24, safeMinute)
                } else {
                    String.format(Locale.US, "%d:%02d", hour12, safeMinute)
                }
                listOf(formatted)
            }
        }
    }
}

/**
 * Shared 3-layer Canvas renderer used identically by [com.roihan.depthclock.wallpaper.DepthClockWallpaperService]
 * and the in-app Compose 9:20 phone preview.
 *
 * Layer 1 (Back): Center-cropped background image or clean default twilight gradient.
 * Layer 2 (Middle): Live clock with exact ClockStyle typography and ClockEffect rendering.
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
        calendar: Calendar = Calendar.getInstance()
    ) {
        if (width <= 0 || height <= 0) return

        val w = width.toFloat()
        val h = height.toFloat()

        // Layer 1 (Back): Background or default twilight gradient
        drawLayer1Background(canvas, w, h, assets.background)

        // Layer 2 (Middle): Live clock with chosen style and effect
        val lines = DepthClockGeometry.formatTimeLines(
            hourOfDay = calendar.get(Calendar.HOUR_OF_DAY),
            minute = calendar.get(Calendar.MINUTE),
            is24Hour = is24Hour,
            style = settings.style
        )
        drawLayer2Clock(
            canvas = canvas,
            width = w,
            height = h,
            lines = lines,
            settings = settings,
            blurredBackdrop = assets.blurredBackdrop
        )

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
            // Map the full-frame cutout onto the exact destination rect occupied by Layer 1.
            // When cutout & background share dimensions this produces the identical matrix,
            // and if a cutout tool exported a half-res PNG with the same framing it still locks pixel-perfectly.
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
            style = settings.style,
            sizeFactor = settings.sizeFactor,
            typeface = typeface
        )

        configureMeasurePaint(textMeasurePaint, typeface, settings.style, textSize)
        buildCombinedGlyphPath(
            lines = lines,
            style = settings.style,
            centerX = width * 0.5f,
            anchorY = height * settings.yPosition
        )

        glyphPath.computePathBounds(glyphBounds)
        if (glyphBounds.isEmpty) return

        when (settings.effect) {
            ClockEffect.LIQUID_GLASS -> drawLiquidGlassEffect(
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
        }
    }

    private fun computeFittedTextSize(
        width: Float,
        height: Float,
        lines: List<String>,
        style: ClockStyle,
        sizeFactor: Float,
        typeface: Typeface
    ): Float {
        val t = sizeFactor.coerceIn(0f, 1f)
        val baseFraction = when (style) {
            ClockStyle.INLINE -> lerp(0.16f, 0.31f, t)
            ClockStyle.STACKED -> lerp(0.24f, 0.44f, t)
            ClockStyle.MINIMAL -> lerp(0.15f, 0.28f, t)
            ClockStyle.TALL_MAGAZINE -> lerp(0.24f, 0.46f, t)
        }

        var textSize = width * baseFraction
        configureMeasurePaint(textMeasurePaint, typeface, style, textSize)

        val maxAllowedWidth = width * 0.88f
        val widestLine = lines.maxOfOrNull { textMeasurePaint.measureText(it) } ?: 0f
        if (widestLine > maxAllowedWidth && widestLine > 0f) {
            textSize *= (maxAllowedWidth / widestLine)
        }

        val maxAllowedHeight = if (style == ClockStyle.STACKED) height * 0.52f else height * 0.34f
        val estimatedTotalHeight = if (style == ClockStyle.STACKED) textSize * 1.72f else textSize
        if (estimatedTotalHeight > maxAllowedHeight && estimatedTotalHeight > 0f) {
            textSize *= (maxAllowedHeight / estimatedTotalHeight)
        }

        return textSize.coerceAtLeast(12f)
    }

    private fun configureMeasurePaint(
        paint: Paint,
        typeface: Typeface,
        style: ClockStyle,
        textSize: Float
    ) {
        paint.reset()
        paint.isAntiAlias = true
        paint.isSubpixelText = true
        paint.typeface = typeface
        paint.textSize = textSize
        paint.textAlign = Paint.Align.LEFT
        paint.letterSpacing = when (style) {
            ClockStyle.INLINE -> -0.03f
            ClockStyle.STACKED -> -0.04f
            ClockStyle.MINIMAL -> 0.045f
            ClockStyle.TALL_MAGAZINE -> -0.015f
        }
        paint.textScaleX = when (style) {
            ClockStyle.TALL_MAGAZINE -> 0.90f
            else -> 1.0f
        }
    }

    /**
     * Converts all clock lines into a single optically centered [glyphPath].
     * Uses reference digit cap-height ("0") for stable vertical alignment so the clock
     * never shifts vertically when digits tick from minute to minute.
     */
    private fun buildCombinedGlyphPath(
        lines: List<String>,
        style: ClockStyle,
        centerX: Float,
        anchorY: Float
    ) {
        glyphPath.reset()

        // Measure reference digit cap-height for vertical stability across digit transitions.
        linePath.reset()
        textMeasurePaint.getTextPath("0", 0, 1, 0f, 0f, linePath)
        linePath.computePathBounds(capBounds)
        val capHeight = if (capBounds.height() > 0f) capBounds.height() else textMeasurePaint.textSize * 0.72f
        val capTop = capBounds.top // negative offset from baseline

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
            val lineGap = capHeight * if (style == ClockStyle.STACKED) 0.14f else 0.18f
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

    private fun drawLiquidGlassEffect(
        canvas: Canvas,
        settings: ClockSettings,
        blurredBackdrop: Bitmap?,
        textSize: Float
    ) {
        val intensity = settings.intensity.coerceIn(0.15f, 1.0f)
        val baseColor = settings.colorArgb
        val isDarkSwatch = isDarkColor(baseColor)

        // 1. Soft ambient depth shadow behind glyphs for separation over bright skies
        shadowPaint.reset()
        shadowPaint.isAntiAlias = true
        shadowPaint.style = Paint.Style.FILL
        shadowPaint.color = Color.argb(1, 0, 0, 0)
        val shadowRadius = (textSize * 0.085f).coerceIn(4f, 34f)
        val shadowDy = (textSize * 0.032f).coerceIn(2f, 14f)
        shadowPaint.setShadowLayer(
            shadowRadius,
            0f,
            shadowDy,
            Color.argb((lerp(42f, 96f, intensity)).roundToInt(), 5, 10, 24)
        )
        canvas.drawPath(glyphPath, shadowPaint)

        // 2. Clipped refracted frosted backdrop + internal frost & specular sheen
        val saveCount = canvas.save()
        canvas.clipPath(glyphPath)

        if (blurredBackdrop != null && !blurredBackdrop.isRecycled) {
            srcRect.set(0f, 0f, blurredBackdrop.width.toFloat(), blurredBackdrop.height.toFloat())
            blurMatrix.setRectToRect(srcRect, bgDestRect, Matrix.ScaleToFit.FILL)
            // Subtle curved-glass magnification centered on the clock body
            val refractionScale = lerp(1.015f, 1.055f, intensity)
            blurMatrix.postScale(
                refractionScale,
                refractionScale,
                glyphBounds.centerX(),
                glyphBounds.centerY()
            )
            bitmapPaint.alpha = (lerp(175f, 248f, intensity)).roundToInt()
            canvas.drawBitmap(blurredBackdrop, blurMatrix, bitmapPaint)
            bitmapPaint.alpha = 255
        }

        // Translucent tinted frosted glass body fill
        fillPaint.reset()
        fillPaint.isAntiAlias = true
        fillPaint.style = Paint.Style.FILL
        val bodyAlpha = if (isDarkSwatch) {
            lerp(55f, 140f, intensity)
        } else {
            lerp(34f, 94f, intensity)
        }.roundToInt()
        fillPaint.color = withAlpha(baseColor, bodyAlpha)
        canvas.drawPath(glyphPath, fillPaint)

        // Curved specular sheen gradient (bright top-left catchlight -> translucent core -> subtle bottom bounce)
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

        // Subtle soft inner frost edge glow (clipped inside glyph)
        strokePaint.reset()
        strokePaint.isAntiAlias = true
        strokePaint.style = Paint.Style.STROKE
        strokePaint.strokeJoin = Paint.Join.ROUND
        strokePaint.strokeCap = Paint.Cap.ROUND
        strokePaint.strokeWidth = (textSize * 0.036f).coerceIn(2.0f, 11f)
        strokePaint.color = Color.argb(lerp(24f, 64f, intensity).roundToInt(), 255, 255, 255)
        canvas.drawPath(glyphPath, strokePaint)

        canvas.restoreToCount(saveCount)

        // 3. Crisp outer specular glass rim highlight
        strokePaint.reset()
        strokePaint.isAntiAlias = true
        strokePaint.style = Paint.Style.STROKE
        strokePaint.strokeJoin = Paint.Join.ROUND
        strokePaint.strokeCap = Paint.Cap.ROUND
        strokePaint.strokeWidth = (textSize * 0.014f).coerceIn(1.25f, 4.4f)
        val rimHighlight = if (isDarkSwatch) {
            Color.argb(lerp(95f, 185f, intensity).roundToInt(), 240, 245, 255)
        } else {
            Color.argb(lerp(130f, 238f, intensity).roundToInt(), 255, 255, 255)
        }
        val rimMid = withAlpha(baseColor, lerp(42f, 108f, intensity).roundToInt())
        val rimBottom = Color.argb(lerp(72f, 165f, intensity).roundToInt(), 255, 255, 255)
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
        val shadowRadius = (textSize * 0.055f).coerceIn(3f, 22f)
        val shadowDy = (textSize * 0.022f).coerceIn(1.5f, 10f)
        fillPaint.setShadowLayer(
            shadowRadius,
            0f,
            shadowDy,
            Color.argb((alpha * 0.30f).roundToInt(), 0, 0, 0)
        )
        canvas.drawPath(glyphPath, fillPaint)
    }

    private fun drawOutlineEffect(
        canvas: Canvas,
        settings: ClockSettings,
        textSize: Float
    ) {
        val intensity = settings.intensity.coerceIn(0.15f, 1.0f)
        val alpha = (intensity * 255f).roundToInt()

        // Delicate inner breath of color keeps large hollow numerals cohesive
        fillPaint.reset()
        fillPaint.isAntiAlias = true
        fillPaint.style = Paint.Style.FILL
        fillPaint.color = withAlpha(settings.colorArgb, (intensity * 22f).roundToInt())
        canvas.drawPath(glyphPath, fillPaint)

        strokePaint.reset()
        strokePaint.isAntiAlias = true
        strokePaint.style = Paint.Style.STROKE
        strokePaint.strokeJoin = Paint.Join.ROUND
        strokePaint.strokeCap = Paint.Cap.ROUND
        val strokeScale = when (settings.style) {
            ClockStyle.MINIMAL -> 0.020f
            ClockStyle.TALL_MAGAZINE -> 0.024f
            else -> 0.028f
        }
        strokePaint.strokeWidth = (textSize * strokeScale).coerceIn(1.8f, 9.5f)
        strokePaint.color = withAlpha(settings.colorArgb, alpha)
        val glowRadius = (textSize * 0.045f).coerceIn(2f, 16f)
        strokePaint.setShadowLayer(
            glowRadius,
            0f,
            (textSize * 0.015f).coerceIn(1f, 6f),
            Color.argb((alpha * 0.35f).roundToInt(), 0, 0, 0)
        )
        canvas.drawPath(glyphPath, strokePaint)
    }

    private fun drawGradientLiquidEffect(
        canvas: Canvas,
        settings: ClockSettings,
        blurredBackdrop: Bitmap?,
        textSize: Float
    ) {
        val intensity = settings.intensity.coerceIn(0.15f, 1.0f)
        val baseColor = settings.colorArgb

        // 1. Soft depth shadow
        shadowPaint.reset()
        shadowPaint.isAntiAlias = true
        shadowPaint.style = Paint.Style.FILL
        shadowPaint.color = Color.argb(1, 0, 0, 0)
        shadowPaint.setShadowLayer(
            (textSize * 0.08f).coerceIn(4f, 30f),
            0f,
            (textSize * 0.03f).coerceIn(2f, 12f),
            Color.argb(lerp(45f, 92f, intensity).roundToInt(), 5, 12, 28)
        )
        canvas.drawPath(glyphPath, shadowPaint)

        // 2. Clipped soft backdrop bleed-through + smooth vertical liquid gradient + sheen
        val saveCount = canvas.save()
        canvas.clipPath(glyphPath)

        if (blurredBackdrop != null && !blurredBackdrop.isRecycled) {
            srcRect.set(0f, 0f, blurredBackdrop.width.toFloat(), blurredBackdrop.height.toFloat())
            blurMatrix.setRectToRect(srcRect, bgDestRect, Matrix.ScaleToFit.FILL)
            val refractionScale = lerp(1.01f, 1.04f, intensity)
            blurMatrix.postScale(
                refractionScale,
                refractionScale,
                glyphBounds.centerX(),
                glyphBounds.centerY()
            )
            bitmapPaint.alpha = lerp(130f, 200f, intensity).roundToInt()
            canvas.drawBitmap(blurredBackdrop, blurMatrix, bitmapPaint)
            bitmapPaint.alpha = 255
        }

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

        // Glass sheen overlay on upper half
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

        // 3. Delicate top-lit specular rim
        strokePaint.reset()
        strokePaint.isAntiAlias = true
        strokePaint.style = Paint.Style.STROKE
        strokePaint.strokeJoin = Paint.Join.ROUND
        strokePaint.strokeWidth = (textSize * 0.012f).coerceIn(1.1f, 3.8f)
        strokePaint.shader = LinearGradient(
            glyphBounds.centerX(),
            glyphBounds.top,
            glyphBounds.centerX(),
            glyphBounds.bottom,
            intArrayOf(
                Color.argb(lerp(110f, 220f, intensity).roundToInt(), 255, 255, 255),
                withAlpha(baseColor, lerp(30f, 80f, intensity).roundToInt())
            ),
            null,
            Shader.TileMode.CLAMP
        )
        canvas.drawPath(glyphPath, strokePaint)
    }

    companion object {
        /**
         * Clean twilight slate-cobalt default background so first launch looks refined
         * and immediately showcases the Liquid Glass clock.
         */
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

            // Soft atmospheric glacier glow behind upper-middle region so glass refraction is visible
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

            // Subtle lower cool-horizon depth glow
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

        fun blurRadiusForIntensity(intensity: Float): Int =
            lerp(4f, 16f, intensity.coerceIn(0.15f, 1.0f)).roundToInt()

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
