package com.volumefloat

import android.content.Context
import android.content.SharedPreferences

/**
 * Lightweight SharedPreferences store for essential user customizations and volume restore state.
 */
class PrefsManager(context: Context) {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun loadConfig(): PanelConfig {
        return PanelConfig(
            size = PanelSize.fromName(prefs.getString(KEY_SIZE, PanelSize.BALANCED.name)),
            theme = PanelTheme.fromName(prefs.getString(KEY_THEME, PanelTheme.OBSIDIAN.name)),
            idleOpacity = prefs.getFloat(KEY_IDLE_OPACITY, 0.30f).coerceIn(0.15f, 0.70f),
            fadeDelayMs = prefs.getLong(KEY_FADE_DELAY_MS, 3000L).coerceIn(1500L, 6000L),
            hapticEnabled = prefs.getBoolean(KEY_HAPTIC, true),
            doubleTapMuteEnabled = prefs.getBoolean(KEY_DOUBLE_TAP_MUTE, true),
            autoStartOnBoot = prefs.getBoolean(KEY_AUTO_START_BOOT, false)
        )
    }

    fun saveSize(size: PanelSize) {
        prefs.edit().putString(KEY_SIZE, size.name).apply()
    }

    fun saveTheme(theme: PanelTheme) {
        prefs.edit().putString(KEY_THEME, theme.name).apply()
    }

    fun saveIdleOpacity(opacity: Float) {
        prefs.edit().putFloat(KEY_IDLE_OPACITY, opacity.coerceIn(0.15f, 0.70f)).apply()
    }

    fun saveFadeDelayMs(delayMs: Long) {
        prefs.edit().putLong(KEY_FADE_DELAY_MS, delayMs).apply()
    }

    fun saveHapticEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_HAPTIC, enabled).apply()
    }

    fun saveDoubleTapMuteEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_DOUBLE_TAP_MUTE, enabled).apply()
    }

    fun saveAutoStartOnBoot(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_AUTO_START_BOOT, enabled).apply()
    }

    fun isAutoStartEnabled(): Boolean = prefs.getBoolean(KEY_AUTO_START_BOOT, false)

    fun saveLastNonZeroVolume(level: Int) {
        if (level > 0) {
            prefs.edit().putInt(KEY_LAST_NON_ZERO_VOL, level).apply()
        }
    }

    fun getLastNonZeroVolume(): Int = prefs.getInt(KEY_LAST_NON_ZERO_VOL, -1)

    companion object {
        private const val PREFS_NAME = "volume_float_prefs"
        private const val KEY_SIZE = "panel_size"
        private const val KEY_THEME = "panel_theme"
        private const val KEY_IDLE_OPACITY = "idle_opacity"
        private const val KEY_FADE_DELAY_MS = "fade_delay_ms"
        private const val KEY_HAPTIC = "haptic_enabled"
        private const val KEY_DOUBLE_TAP_MUTE = "double_tap_mute_enabled"
        private const val KEY_AUTO_START_BOOT = "auto_start_boot"
        private const val KEY_LAST_NON_ZERO_VOL = "last_non_zero_vol"
    }
}
