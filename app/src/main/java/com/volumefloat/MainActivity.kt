package com.volumefloat

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Button
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat

class MainActivity : AppCompatActivity() {

    private lateinit var tvStatus: TextView
    private lateinit var tvOverlayStatus: TextView
    private lateinit var tvOverlayExplain: TextView
    private lateinit var btnOpenOverlaySettings: Button
    private lateinit var btnActivate: Button
    private lateinit var btnStop: Button

    private val notificationPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            // Even if denied we can still try to start the service;
            // the system may show a limited notification or block it,
            // but we must not crash.
            if (canDrawOverlays()) {
                startFloatingService()
            }
            updateUi()
        }

    private val overlaySettingsLauncher =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
            updateUi()
            if (canDrawOverlays()) {
                // User returned from settings with permission possibly granted
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        tvStatus = findViewById(R.id.tvStatus)
        tvOverlayStatus = findViewById(R.id.tvOverlayStatus)
        tvOverlayExplain = findViewById(R.id.tvOverlayExplain)
        btnOpenOverlaySettings = findViewById(R.id.btnOpenOverlaySettings)
        btnActivate = findViewById(R.id.btnActivate)
        btnStop = findViewById(R.id.btnStop)

        btnActivate.setOnClickListener { onActivateClicked() }
        btnStop.setOnClickListener { stopFloatingService() }
        btnOpenOverlaySettings.setOnClickListener { openOverlaySettings() }

        updateUi()
    }

    override fun onResume() {
        super.onResume()
        updateUi()
    }

    private fun onActivateClicked() {
        if (!canDrawOverlays()) {
            showOverlayExplanation()
            return
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            when {
                ContextCompat.checkSelfPermission(
                    this, Manifest.permission.POST_NOTIFICATIONS
                ) == PackageManager.PERMISSION_GRANTED -> {
                    startFloatingService()
                }
                shouldShowRequestPermissionRationale(Manifest.permission.POST_NOTIFICATIONS) -> {
                    Toast.makeText(
                        this,
                        R.string.permission_notification_rationale,
                        Toast.LENGTH_LONG
                    ).show()
                    notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
                else -> {
                    notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
            }
        } else {
            startFloatingService()
        }
    }

    private fun startFloatingService() {
        if (!canDrawOverlays()) {
            showOverlayExplanation()
            return
        }
        val intent = Intent(this, FloatingService::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            startForegroundService(intent)
        } else {
            startService(intent)
        }
        // Give the service a moment then refresh UI
        tvStatus.postDelayed({ updateUi() }, 400)
    }

    private fun stopFloatingService() {
        val intent = Intent(this, FloatingService::class.java).apply {
            action = FloatingService.ACTION_STOP
        }
        startService(intent)
        // Also explicitly stop
        stopService(Intent(this, FloatingService::class.java))
        tvStatus.postDelayed({ updateUi() }, 300)
    }

    private fun canDrawOverlays(): Boolean {
        return Settings.canDrawOverlays(this)
    }

    private fun showOverlayExplanation() {
        tvOverlayExplain.visibility = android.view.View.VISIBLE
        btnOpenOverlaySettings.visibility = android.view.View.VISIBLE
        Toast.makeText(this, R.string.overlay_permission_explain, Toast.LENGTH_LONG).show()
    }

    private fun openOverlaySettings() {
        val intent = Intent(
            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
            Uri.parse("package:$packageName")
        )
        overlaySettingsLauncher.launch(intent)
    }

    private fun updateUi() {
        val running = FloatingService.isRunning
        tvStatus.setText(
            if (running) R.string.status_active else R.string.status_inactive
        )
        btnActivate.isEnabled = !running
        btnStop.isEnabled = running

        val overlayOk = canDrawOverlays()
        tvOverlayStatus.setText(
            if (overlayOk) R.string.overlay_permission_granted
            else R.string.overlay_permission_denied
        )
        if (overlayOk) {
            tvOverlayExplain.visibility = android.view.View.GONE
            btnOpenOverlaySettings.visibility = android.view.View.GONE
        } else {
            tvOverlayExplain.visibility = android.view.View.VISIBLE
            btnOpenOverlaySettings.visibility = android.view.View.VISIBLE
        }
    }
}
