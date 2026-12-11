package com.volumefloat

import android.content.Context
import android.media.AudioManager

/**
 * Pure helper for quick-mute state transitions so behavior is unit-testable.
 */
object MuteToggleLogic {
    fun computeRestoreLevel(savedNonZero: Int, maxVolume: Int): Int {
        if (maxVolume <= 0) return 0
        if (savedNonZero > 0) return savedNonZero.coerceAtMost(maxVolume)
        return (maxVolume / 3).coerceAtLeast(1)
    }
}

/**
 * Thin wrapper around AudioManager for media (STREAM_MUSIC) volume and quick mute/unmute.
 */
class AudioController(
    context: Context,
    private val prefsManager: PrefsManager = PrefsManager(context)
) {

    private val audioManager: AudioManager =
        context.applicationContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager

    fun raiseVolume(): Int {
        audioManager.adjustStreamVolume(
            AudioManager.STREAM_MUSIC,
            AudioManager.ADJUST_RAISE,
            0
        )
        val current = getCurrentVolume()
        if (current > 0) {
            prefsManager.saveLastNonZeroVolume(current)
        }
        return current
    }

    fun lowerVolume(): Int {
        val before = getCurrentVolume()
        if (before > 0) {
            prefsManager.saveLastNonZeroVolume(before)
        }
        audioManager.adjustStreamVolume(
            AudioManager.STREAM_MUSIC,
            AudioManager.ADJUST_LOWER,
            0
        )
        return getCurrentVolume()
    }

    fun setVolume(level: Int): Int {
        val clamped = level.coerceIn(0, getMaxVolume())
        if (clamped > 0) {
            prefsManager.saveLastNonZeroVolume(clamped)
        }
        audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, clamped, 0)
        return getCurrentVolume()
    }

    /**
     * Toggles mute on STREAM_MUSIC while preserving the previous non-zero volume level.
     * @return true if media is now muted (volume == 0), false if unmuted.
     */
    fun toggleMute(): Boolean {
        val current = getCurrentVolume()
        val max = getMaxVolume()
        return if (current > 0) {
            prefsManager.saveLastNonZeroVolume(current)
            audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, 0, 0)
            true
        } else {
            val restore = MuteToggleLogic.computeRestoreLevel(
                prefsManager.getLastNonZeroVolume(),
                max
            )
            audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, restore, 0)
            false
        }
    }

    fun getCurrentVolume(): Int = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)

    fun getMaxVolume(): Int = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)

    fun isMuted(): Boolean = getCurrentVolume() == 0

    fun getVolumeFraction(): Float {
        val max = getMaxVolume()
        return (getCurrentVolume().toFloat() / max.toFloat()).coerceIn(0f, 1f)
    }
}
