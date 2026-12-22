package com.roihan.depthclock.data

import android.content.Context
import android.content.SharedPreferences
import androidx.annotation.ColorInt
import com.roihan.depthclock.model.ClockColorPresets
import com.roihan.depthclock.model.ClockEffect
import com.roihan.depthclock.model.ClockLayout
import com.roihan.depthclock.model.ClockSettings
import com.roihan.depthclock.model.ClockStyle
import com.roihan.depthclock.model.DisplayMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class SettingsRepository(context: Context) {

    private val appContext = context.applicationContext
    private val prefs: SharedPreferences =
        appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _settings = MutableStateFlow(readSettings())
    val settings: StateFlow<ClockSettings> = _settings.asStateFlow()

    // Strong reference prevents Android's WeakHashMap in SharedPreferencesImpl from collecting it.
    private val preferenceListener =
        SharedPreferences.OnSharedPreferenceChangeListener { _, _ ->
            _settings.value = readSettings()
        }

    init {
        prefs.registerOnSharedPreferenceChangeListener(preferenceListener)
    }

    fun currentSettings(): ClockSettings = readSettings()

    fun registerExternalListener(
        listener: SharedPreferences.OnSharedPreferenceChangeListener
    ) {
        prefs.registerOnSharedPreferenceChangeListener(listener)
    }

    fun unregisterExternalListener(
        listener: SharedPreferences.OnSharedPreferenceChangeListener
    ) {
        prefs.unregisterOnSharedPreferenceChangeListener(listener)
    }

    fun updateStyle(style: ClockStyle) {
        prefs.edit().putString(KEY_STYLE, style.id).apply()
    }

    fun updateLayout(layout: ClockLayout) {
        prefs.edit().putString(KEY_LAYOUT, layout.id).apply()
    }

    fun updateEffect(effect: ClockEffect) {
        prefs.edit().putString(KEY_EFFECT, effect.id).apply()
    }

    fun updateDisplayMode(mode: DisplayMode) {
        prefs.edit().putString(KEY_DISPLAY_MODE, mode.id).apply()
    }

    fun updateSizeFactor(value: Float) {
        prefs.edit().putFloat(
            KEY_SIZE,
            value.coerceIn(ClockSettings.MIN_SIZE, ClockSettings.MAX_SIZE)
        ).apply()
    }

    fun updateScaleY(value: Float) {
        prefs.edit().putFloat(
            KEY_SCALE_Y,
            value.coerceIn(ClockSettings.MIN_SCALE_Y, ClockSettings.MAX_SCALE_Y)
        ).apply()
    }

    fun updateScaleX(value: Float) {
        prefs.edit().putFloat(
            KEY_SCALE_X,
            value.coerceIn(ClockSettings.MIN_SCALE_X, ClockSettings.MAX_SCALE_X)
        ).apply()
    }

    fun updateLetterSpacing(value: Float) {
        prefs.edit().putFloat(
            KEY_LETTER_SPACING,
            value.coerceIn(ClockSettings.MIN_LETTER_SPACING, ClockSettings.MAX_LETTER_SPACING)
        ).apply()
    }

    fun updateYPosition(value: Float) {
        prefs.edit().putFloat(
            KEY_Y_POSITION,
            value.coerceIn(ClockSettings.MIN_Y_POSITION, ClockSettings.MAX_Y_POSITION)
        ).apply()
    }

    fun updateXOffset(value: Float) {
        prefs.edit().putFloat(
            KEY_X_OFFSET,
            value.coerceIn(ClockSettings.MIN_X_OFFSET, ClockSettings.MAX_X_OFFSET)
        ).apply()
    }

    fun updateTiltDegrees(value: Float) {
        prefs.edit().putFloat(
            KEY_TILT,
            value.coerceIn(ClockSettings.MIN_TILT, ClockSettings.MAX_TILT)
        ).apply()
    }

    fun resetShape() {
        prefs.edit()
            .putFloat(KEY_SCALE_Y, 1.0f)
            .putFloat(KEY_SCALE_X, 1.0f)
            .putFloat(KEY_LETTER_SPACING, 0.0f)
            .putFloat(KEY_X_OFFSET, 0.0f)
            .putFloat(KEY_TILT, 0.0f)
            .apply()
    }

    fun updateIntensity(value: Float) {
        prefs.edit().putFloat(
            KEY_INTENSITY,
            value.coerceIn(ClockSettings.MIN_INTENSITY, ClockSettings.MAX_INTENSITY)
        ).apply()
    }

    fun updateStrokeStrength(value: Float) {
        prefs.edit().putFloat(
            KEY_STROKE_STRENGTH,
            value.coerceIn(ClockSettings.MIN_STROKE, ClockSettings.MAX_STROKE)
        ).apply()
    }

    fun updateShadowDepth(value: Float) {
        prefs.edit().putFloat(
            KEY_SHADOW_DEPTH,
            value.coerceIn(ClockSettings.MIN_SHADOW, ClockSettings.MAX_SHADOW)
        ).apply()
    }

    fun updateColor(@ColorInt colorArgb: Int) {
        prefs.edit().putInt(KEY_COLOR, colorArgb).apply()
    }

    fun updateSecondaryColor(@ColorInt colorArgb: Int) {
        prefs.edit().putInt(KEY_SECONDARY_COLOR, colorArgb).apply()
    }

    fun markBackgroundUpdated(hasBackground: Boolean) {
        val nextVersion = prefs.getLong(KEY_BG_VERSION, 0L) + 1L
        prefs.edit()
            .putBoolean(KEY_HAS_BG, hasBackground)
            .putLong(KEY_BG_VERSION, nextVersion)
            .apply()
    }

    fun markCutoutUpdated(hasCutout: Boolean) {
        val nextVersion = prefs.getLong(KEY_CUTOUT_VERSION, 0L) + 1L
        prefs.edit()
            .putBoolean(KEY_HAS_CUTOUT, hasCutout)
            .putLong(KEY_CUTOUT_VERSION, nextVersion)
            .apply()
    }

    fun release() {
        prefs.unregisterOnSharedPreferenceChangeListener(preferenceListener)
    }

    private fun readSettings(): ClockSettings {
        val defaults = ClockSettings()
        val style = ClockStyle.fromId(prefs.getString(KEY_STYLE, defaults.style.id))
        val layout = ClockLayout.fromId(prefs.getString(KEY_LAYOUT, null), fallbackStyle = style)
        return ClockSettings(
            style = style,
            layout = layout,
            effect = ClockEffect.fromId(prefs.getString(KEY_EFFECT, defaults.effect.id)),
            displayMode = DisplayMode.fromId(prefs.getString(KEY_DISPLAY_MODE, defaults.displayMode.id)),
            sizeFactor = prefs.getFloat(KEY_SIZE, defaults.sizeFactor),
            scaleY = prefs.getFloat(KEY_SCALE_Y, defaults.scaleY),
            scaleX = prefs.getFloat(KEY_SCALE_X, defaults.scaleX),
            letterSpacing = prefs.getFloat(KEY_LETTER_SPACING, defaults.letterSpacing),
            yPosition = prefs.getFloat(KEY_Y_POSITION, defaults.yPosition),
            xOffset = prefs.getFloat(KEY_X_OFFSET, defaults.xOffset),
            tiltDegrees = prefs.getFloat(KEY_TILT, defaults.tiltDegrees),
            intensity = prefs.getFloat(KEY_INTENSITY, defaults.intensity),
            strokeStrength = prefs.getFloat(KEY_STROKE_STRENGTH, defaults.strokeStrength),
            shadowDepth = prefs.getFloat(KEY_SHADOW_DEPTH, defaults.shadowDepth),
            colorArgb = prefs.getInt(KEY_COLOR, ClockColorPresets.DEFAULT_COLOR),
            secondaryColorArgb = prefs.getInt(
                KEY_SECONDARY_COLOR,
                ClockColorPresets.DEFAULT_SECONDARY_COLOR
            ),
            hasBackground = prefs.getBoolean(KEY_HAS_BG, false),
            hasCutout = prefs.getBoolean(KEY_HAS_CUTOUT, false),
            backgroundVersion = prefs.getLong(KEY_BG_VERSION, 0L),
            cutoutVersion = prefs.getLong(KEY_CUTOUT_VERSION, 0L)
        ).normalized()
    }

    companion object {
        const val PREFS_NAME = "depth_clock_prefs"
        private const val KEY_STYLE = "clock_style"
        private const val KEY_LAYOUT = "clock_layout"
        private const val KEY_EFFECT = "clock_effect"
        private const val KEY_DISPLAY_MODE = "display_mode"
        private const val KEY_SIZE = "clock_size"
        private const val KEY_SCALE_Y = "clock_scale_y"
        private const val KEY_SCALE_X = "clock_scale_x"
        private const val KEY_LETTER_SPACING = "clock_letter_spacing"
        private const val KEY_Y_POSITION = "clock_y_position"
        private const val KEY_X_OFFSET = "clock_x_offset"
        private const val KEY_TILT = "clock_tilt"
        private const val KEY_INTENSITY = "clock_intensity"
        private const val KEY_STROKE_STRENGTH = "clock_stroke_strength"
        private const val KEY_SHADOW_DEPTH = "clock_shadow_depth"
        private const val KEY_COLOR = "clock_color"
        private const val KEY_SECONDARY_COLOR = "clock_secondary_color"
        private const val KEY_HAS_BG = "has_background"
        private const val KEY_HAS_CUTOUT = "has_cutout"
        private const val KEY_BG_VERSION = "background_version"
        private const val KEY_CUTOUT_VERSION = "cutout_version"
    }
}
