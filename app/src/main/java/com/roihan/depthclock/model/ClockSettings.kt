package com.roihan.depthclock.model

import androidx.annotation.ColorInt

enum class ClockStyle(
    val id: String,
    val label: String,
    val fontAsset: String,
    val baseLetterSpacing: Float,
    val baseTextScaleX: Float
) {
    MODERN("inline", "Modern", "fonts/inter_display_semibold.ttf", -0.03f, 1.0f),
    GEOMETRIC("stacked", "Geometric", "fonts/space_grotesk_bold.ttf", -0.04f, 1.0f),
    MINIMAL("minimal", "Minimal", "fonts/inter_display_light.ttf", 0.04f, 1.0f),
    CONDENSED("tall_magazine", "Tall", "fonts/barlow_condensed_bold.ttf", -0.015f, 0.92f),
    POSTER("poster", "Poster", "fonts/bebas_neue_regular.ttf", 0.01f, 0.96f),
    EDITORIAL("editorial", "Editorial", "fonts/dm_serif_display.ttf", -0.02f, 1.0f),
    MONO("mono", "Mono", "fonts/space_mono_bold.ttf", -0.04f, 0.96f),
    SOFT("soft", "Soft", "fonts/poppins_bold.ttf", -0.02f, 1.0f);

    companion object {
        fun fromId(id: String?): ClockStyle =
            entries.firstOrNull { it.id == id } ?: MODERN
    }
}

enum class ClockLayout(
    val id: String,
    val label: String
) {
    INLINE("inline", "Inline"),
    STACKED("stacked", "Stacked");

    companion object {
        fun fromId(id: String?, fallbackStyle: ClockStyle): ClockLayout =
            entries.firstOrNull { it.id == id }
                ?: if (fallbackStyle == ClockStyle.GEOMETRIC) STACKED else INLINE
    }
}

enum class ClockEffect(
    val id: String,
    val label: String
) {
    LIQUID_GLASS("liquid_glass", "Liquid"),
    CRYSTAL_GLASS("crystal_glass", "Crystal"),
    SOLID("solid", "Solid"),
    OUTLINE("outline", "Outline"),
    GRADIENT_LIQUID("gradient_liquid", "Gradient"),
    DUOTONE("duotone", "Duotone"),
    NEON_GLOW("neon_glow", "Glow");

    val isGlassEffect: Boolean
        get() = this == LIQUID_GLASS || this == CRYSTAL_GLASS || this == GRADIENT_LIQUID

    val usesSecondaryColor: Boolean
        get() = this == DUOTONE

    val strokeSliderLabel: String
        get() = when (this) {
            OUTLINE -> "Stroke"
            NEON_GLOW -> "Glow"
            SOLID -> "Edge"
            else -> "Rim"
        }

    companion object {
        fun fromId(id: String?): ClockEffect =
            entries.firstOrNull { it.id == id } ?: LIQUID_GLASS
    }
}

enum class DisplayMode(
    val id: String,
    val label: String
) {
    BOTH("both", "Both"),
    LOCK_ONLY("lock_only", "Lock"),
    HOME_ONLY("home_only", "Home");

    fun shouldShowClock(isKeyguardLocked: Boolean): Boolean = when (this) {
        BOTH -> true
        LOCK_ONLY -> isKeyguardLocked
        HOME_ONLY -> !isKeyguardLocked
    }

    companion object {
        fun fromId(id: String?): DisplayMode =
            entries.firstOrNull { it.id == id } ?: BOTH
    }
}

object ClockColorPresets {
    const val DEFAULT_COLOR: Int = 0xFFFFFFFF.toInt()
    const val DEFAULT_SECONDARY_COLOR: Int = 0xFF60A5FA.toInt()

    val swatches: List<ColorSwatch> = listOf(
        ColorSwatch("Frost White", 0xFFFFFFFF.toInt()),
        ColorSwatch("Glacier Ice", 0xFFDBEAFE.toInt()),
        ColorSwatch("Cobalt", 0xFF60A5FA.toInt()),
        ColorSwatch("Warm Ivory", 0xFFFEF3C7.toInt()),
        ColorSwatch("Rose Quartz", 0xFFFDA4AF.toInt()),
        ColorSwatch("Graphite Ink", 0xFF18181B.toInt())
    )
}

data class ColorSwatch(
    val name: String,
    @ColorInt val argb: Int
)

data class ClockSettings(
    val style: ClockStyle = ClockStyle.MODERN,
    val layout: ClockLayout = ClockLayout.INLINE,
    val effect: ClockEffect = ClockEffect.LIQUID_GLASS,
    val displayMode: DisplayMode = DisplayMode.BOTH,
    val sizeFactor: Float = 0.56f,
    val scaleY: Float = 1.0f,
    val scaleX: Float = 1.0f,
    val letterSpacing: Float = 0.0f,
    val yPosition: Float = 0.24f,
    val xOffset: Float = 0.0f,
    val tiltDegrees: Float = 0.0f,
    val intensity: Float = 0.75f,
    val strokeStrength: Float = 0.50f,
    val shadowDepth: Float = 0.55f,
    @ColorInt val colorArgb: Int = ClockColorPresets.DEFAULT_COLOR,
    @ColorInt val secondaryColorArgb: Int = ClockColorPresets.DEFAULT_SECONDARY_COLOR,
    val hasBackground: Boolean = false,
    val hasCutout: Boolean = false,
    val backgroundVersion: Long = 0L,
    val cutoutVersion: Long = 0L
) {
    val hasCustomShape: Boolean
        get() = scaleY != 1.0f ||
            scaleX != 1.0f ||
            letterSpacing != 0.0f ||
            xOffset != 0.0f ||
            tiltDegrees != 0.0f

    fun normalized(): ClockSettings = copy(
        sizeFactor = sizeFactor.coerceIn(MIN_SIZE, MAX_SIZE),
        scaleY = scaleY.coerceIn(MIN_SCALE_Y, MAX_SCALE_Y),
        scaleX = scaleX.coerceIn(MIN_SCALE_X, MAX_SCALE_X),
        letterSpacing = letterSpacing.coerceIn(MIN_LETTER_SPACING, MAX_LETTER_SPACING),
        yPosition = yPosition.coerceIn(MIN_Y_POSITION, MAX_Y_POSITION),
        xOffset = xOffset.coerceIn(MIN_X_OFFSET, MAX_X_OFFSET),
        tiltDegrees = tiltDegrees.coerceIn(MIN_TILT, MAX_TILT),
        intensity = intensity.coerceIn(MIN_INTENSITY, MAX_INTENSITY),
        strokeStrength = strokeStrength.coerceIn(MIN_STROKE, MAX_STROKE),
        shadowDepth = shadowDepth.coerceIn(MIN_SHADOW, MAX_SHADOW)
    )

    companion object {
        const val MIN_SIZE = 0.0f
        const val MAX_SIZE = 1.0f
        const val MIN_SCALE_Y = 0.60f
        const val MAX_SCALE_Y = 2.20f
        const val MIN_SCALE_X = 0.60f
        const val MAX_SCALE_X = 1.40f
        const val MIN_LETTER_SPACING = -0.12f
        const val MAX_LETTER_SPACING = 0.22f
        const val MIN_Y_POSITION = 0.06f
        const val MAX_Y_POSITION = 0.84f
        const val MIN_X_OFFSET = -0.25f
        const val MAX_X_OFFSET = 0.25f
        const val MIN_TILT = -15.0f
        const val MAX_TILT = 15.0f
        const val MIN_INTENSITY = 0.15f
        const val MAX_INTENSITY = 1.0f
        const val MIN_STROKE = 0.0f
        const val MAX_STROKE = 1.0f
        const val MIN_SHADOW = 0.0f
        const val MAX_SHADOW = 1.0f
    }
}
