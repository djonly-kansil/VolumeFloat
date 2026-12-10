package com.volumefloat

import android.content.Context
import android.content.SharedPreferences

/**
 * Persists the last snapped edge and normalized offset so the panel can be
 * restored correctly across different screen sizes / orientations.
 */
class PositionManager(context: Context) {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun save(edge: SnapCalculator.Edge, normalizedOffset: Float) {
        prefs.edit()
            .putString(KEY_EDGE, edge.name)
            .putFloat(KEY_OFFSET, normalizedOffset)
            .apply()
    }

    fun load(): Pair<SnapCalculator.Edge, Float>? {
        val edgeName = prefs.getString(KEY_EDGE, null) ?: return null
        val edge = try {
            SnapCalculator.Edge.valueOf(edgeName)
        } catch (_: IllegalArgumentException) {
            return null
        }
        val offset = prefs.getFloat(KEY_OFFSET, 0.5f)
        return Pair(edge, offset)
    }

    fun clear() {
        prefs.edit().clear().apply()
    }

    companion object {
        private const val PREFS_NAME = "volume_float_position"
        private const val KEY_EDGE = "edge"
        private const val KEY_OFFSET = "offset"
    }
}
