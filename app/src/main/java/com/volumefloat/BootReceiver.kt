package com.volumefloat

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.core.content.ContextCompat

/**
 * Restores the floating volume overlay after device reboot or app update
 * when the user enabled auto-start and overlay permission is granted.
 */
class BootReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        if (action != Intent.ACTION_BOOT_COMPLETED && action != Intent.ACTION_MY_PACKAGE_REPLACED) {
            return
        }

        val prefs = PrefsManager(context)
        if (!prefs.isAutoStartEnabled()) return
        if (!Settings.canDrawOverlays(context)) return

        try {
            val serviceIntent = Intent(context, FloatingService::class.java)
            ContextCompat.startForegroundService(context, serviceIntent)
        } catch (_: Exception) {
            // Gracefully ignore OEM background start restrictions
        }
    }
}
