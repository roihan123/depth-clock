package com.roihan.depthclock.model

import androidx.annotation.ColorInt

enum class ClockStyle(
    val id: String,
    val label: String,
    val fontAsset: String
) {
    INLINE("inline", "Inline", "fonts/inter_display_semibold.ttf"),
    STACKED("stacked", "Stacked", "fonts/space_grotesk_bold.ttf"),
    MINIMAL("minimal", "Minimal", "fonts/inter_display_light.ttf"),
    TALL_MAGAZINE("tall_magazine", "Tall", "fonts/barlow_condensed_bold.ttf");

    companion object {
        fun fromId(id: String?): ClockStyle =
            entries.firstOrNull { it.id == id } ?: INLINE
    }
}

enum class ClockEffect(
    val id: String,
    val label: String
) {
    LIQUID_GLASS("liquid_glass", "Liquid Glass"),
    SOLID("solid", "Solid"),
    OUTLINE("outline", "Outline"),
    GRADIENT_LIQUID("gradient_liquid", "Gradient");

    val isGlassEffect: Boolean
        get() = this == LIQUID_GLASS || this == GRADIENT_LIQUID

    companion object {
        fun fromId(id: String?): ClockEffect =
            entries.firstOrNull { it.id == id } ?: LIQUID_GLASS
    }
}

object ClockColorPresets {
    const val DEFAULT_COLOR: Int = 0xFFFFFFFF.toInt()

    val swatches: List<ColorSwatch> = listOf(
        ColorSwatch("Frost White", 0xFFFFFFFF.toInt()),
        ColorSwatch("Glacier Ice", 0xFFDBEAFE.toInt()),
        ColorSwatch("Cobalt Tint", 0xFF60A5FA.toInt()),
        ColorSwatch("Mist Violet", 0xFFE0E7FF.toInt()),
        ColorSwatch("Warm Ivory", 0xFFFEF3C7.toInt()),
        ColorSwatch("Rose Quartz", 0xFFFFE4E6.toInt()),
        ColorSwatch("Graphite Ink", 0xFF18181B.toInt())
    )
}

data class ColorSwatch(
    val name: String,
    @ColorInt val argb: Int
)

data class ClockSettings(
    val style: ClockStyle = ClockStyle.INLINE,
    val effect: ClockEffect = ClockEffect.LIQUID_GLASS,
    val sizeFactor: Float = 0.56f,
    val yPosition: Float = 0.24f,
    val intensity: Float = 0.75f,
    @ColorInt val colorArgb: Int = ClockColorPresets.DEFAULT_COLOR,
    val hasBackground: Boolean = false,
    val hasCutout: Boolean = false,
    val backgroundVersion: Long = 0L,
    val cutoutVersion: Long = 0L
) {
    fun normalized(): ClockSettings = copy(
        sizeFactor = sizeFactor.coerceIn(MIN_SIZE, MAX_SIZE),
        yPosition = yPosition.coerceIn(MIN_Y_POSITION, MAX_Y_POSITION),
        intensity = intensity.coerceIn(MIN_INTENSITY, MAX_INTENSITY)
    )

    companion object {
        const val MIN_SIZE = 0.0f
        const val MAX_SIZE = 1.0f
        const val MIN_Y_POSITION = 0.08f
        const val MAX_Y_POSITION = 0.78f
        const val MIN_INTENSITY = 0.15f
        const val MAX_INTENSITY = 1.0f
    }
}
