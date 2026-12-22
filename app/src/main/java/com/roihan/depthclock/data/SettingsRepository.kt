package com.roihan.depthclock.data

import android.content.Context
import android.content.SharedPreferences
import androidx.annotation.ColorInt
import com.roihan.depthclock.model.ClockColorPresets
import com.roihan.depthclock.model.ClockEffect
import com.roihan.depthclock.model.ClockSettings
import com.roihan.depthclock.model.ClockStyle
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

    fun updateEffect(effect: ClockEffect) {
        prefs.edit().putString(KEY_EFFECT, effect.id).apply()
    }

    fun updateSizeFactor(value: Float) {
        prefs.edit().putFloat(
            KEY_SIZE,
            value.coerceIn(ClockSettings.MIN_SIZE, ClockSettings.MAX_SIZE)
        ).apply()
    }

    fun updateYPosition(value: Float) {
        prefs.edit().putFloat(
            KEY_Y_POSITION,
            value.coerceIn(ClockSettings.MIN_Y_POSITION, ClockSettings.MAX_Y_POSITION)
        ).apply()
    }

    fun updateIntensity(value: Float) {
        prefs.edit().putFloat(
            KEY_INTENSITY,
            value.coerceIn(ClockSettings.MIN_INTENSITY, ClockSettings.MAX_INTENSITY)
        ).apply()
    }

    fun updateColor(@ColorInt colorArgb: Int) {
        prefs.edit().putInt(KEY_COLOR, colorArgb).apply()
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
        return ClockSettings(
            style = ClockStyle.fromId(prefs.getString(KEY_STYLE, defaults.style.id)),
            effect = ClockEffect.fromId(prefs.getString(KEY_EFFECT, defaults.effect.id)),
            sizeFactor = prefs.getFloat(KEY_SIZE, defaults.sizeFactor),
            yPosition = prefs.getFloat(KEY_Y_POSITION, defaults.yPosition),
            intensity = prefs.getFloat(KEY_INTENSITY, defaults.intensity),
            colorArgb = prefs.getInt(KEY_COLOR, ClockColorPresets.DEFAULT_COLOR),
            hasBackground = prefs.getBoolean(KEY_HAS_BG, false),
            hasCutout = prefs.getBoolean(KEY_HAS_CUTOUT, false),
            backgroundVersion = prefs.getLong(KEY_BG_VERSION, 0L),
            cutoutVersion = prefs.getLong(KEY_CUTOUT_VERSION, 0L)
        ).normalized()
    }

    companion object {
        const val PREFS_NAME = "depth_clock_prefs"
        private const val KEY_STYLE = "clock_style"
        private const val KEY_EFFECT = "clock_effect"
        private const val KEY_SIZE = "clock_size"
        private const val KEY_Y_POSITION = "clock_y_position"
        private const val KEY_INTENSITY = "clock_intensity"
        private const val KEY_COLOR = "clock_color"
        private const val KEY_HAS_BG = "has_background"
        private const val KEY_HAS_CUTOUT = "has_cutout"
        private const val KEY_BG_VERSION = "background_version"
        private const val KEY_CUTOUT_VERSION = "cutout_version"
    }
}
