package com.volumefloat

import android.Manifest
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.SwitchCompat
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import kotlin.math.roundToInt

class MainActivity : AppCompatActivity() {

    private lateinit var prefsManager: PrefsManager
    private lateinit var audioController: AudioController
    private lateinit var positionManager: PositionManager

    private lateinit var rootScroll: ScrollView
    private lateinit var mainContainer: LinearLayout
    private lateinit var tvStatusBadge: TextView
    private lateinit var cardPermissionWarning: LinearLayout
    private lateinit var btnOpenOverlaySettings: Button
    private lateinit var previewStage: LinearLayout
    private lateinit var previewPanel: FloatingView
    private lateinit var btnActivate: Button
    private lateinit var btnStop: Button

    private lateinit var tvVolumeValue: TextView
    private lateinit var seekVolumeTest: SeekBar
    private lateinit var btnQuickMute: Button

    private lateinit var btnSizeCompact: Button
    private lateinit var btnSizeBalanced: Button
    private lateinit var btnSizeComfortable: Button

    private lateinit var btnThemeObsidian: Button
    private lateinit var btnThemeFrosted: Button
    private lateinit var btnThemeCyan: Button
    private lateinit var btnThemeAmber: Button

    private lateinit var tvOpacityValue: TextView
    private lateinit var seekIdleOpacity: SeekBar

    private lateinit var btnDelay2s: Button
    private lateinit var btnDelay3s: Button
    private lateinit var btnDelay5s: Button

    private lateinit var switchHaptic: SwitchCompat
    private lateinit var switchDoubleTapMute: SwitchCompat
    private lateinit var switchAutoStart: SwitchCompat
    private lateinit var btnResetPosition: Button

    private var previewShowingIdle = false
    private var isBindingControls = false

    private val notificationPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) {
            if (canDrawOverlays()) {
                startFloatingService()
            }
            updateServiceUi()
        }

    private val overlaySettingsLauncher =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
            updateServiceUi()
        }

    private val serviceStateReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                FloatingService.ACTION_SERVICE_STATE_CHANGED -> updateServiceUi()
                FloatingService.ACTION_VOLUME_SYNC -> refreshVolumeUi(showOverlayOnPreview = true)
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        setContentView(R.layout.activity_main)

        prefsManager = PrefsManager(this)
        audioController = AudioController(this, prefsManager)
        positionManager = PositionManager(this)

        bindViews()
        applyEdgeToEdgeInsets()
        setupListeners()
        loadAndRenderSettings()
        refreshVolumeUi(showOverlayOnPreview = false)
        updateServiceUi()
    }

    override fun onStart() {
        super.onStart()
        val filter = IntentFilter().apply {
            addAction(FloatingService.ACTION_SERVICE_STATE_CHANGED)
            addAction(FloatingService.ACTION_VOLUME_SYNC)
        }
        ContextCompat.registerReceiver(
            this,
            serviceStateReceiver,
            filter,
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
    }

    override fun onStop() {
        try {
            unregisterReceiver(serviceStateReceiver)
        } catch (_: Exception) { }
        super.onStop()
    }

    override fun onResume() {
        super.onResume()
        refreshVolumeUi(showOverlayOnPreview = false)
        updateServiceUi()
    }

    private fun bindViews() {
        rootScroll = findViewById(R.id.rootScroll)
        mainContainer = findViewById(R.id.mainContainer)
        tvStatusBadge = findViewById(R.id.tvStatusBadge)
        cardPermissionWarning = findViewById(R.id.cardPermissionWarning)
        btnOpenOverlaySettings = findViewById(R.id.btnOpenOverlaySettings)
        previewStage = findViewById(R.id.previewStage)
        previewPanel = findViewById(R.id.previewPanel)
        btnActivate = findViewById(R.id.btnActivate)
        btnStop = findViewById(R.id.btnStop)

        tvVolumeValue = findViewById(R.id.tvVolumeValue)
        seekVolumeTest = findViewById(R.id.seekVolumeTest)
        btnQuickMute = findViewById(R.id.btnQuickMute)

        btnSizeCompact = findViewById(R.id.btnSizeCompact)
        btnSizeBalanced = findViewById(R.id.btnSizeBalanced)
        btnSizeComfortable = findViewById(R.id.btnSizeComfortable)

        btnThemeObsidian = findViewById(R.id.btnThemeObsidian)
        btnThemeFrosted = findViewById(R.id.btnThemeFrosted)
        btnThemeCyan = findViewById(R.id.btnThemeCyan)
        btnThemeAmber = findViewById(R.id.btnThemeAmber)

        tvOpacityValue = findViewById(R.id.tvOpacityValue)
        seekIdleOpacity = findViewById(R.id.seekIdleOpacity)

        btnDelay2s = findViewById(R.id.btnDelay2s)
        btnDelay3s = findViewById(R.id.btnDelay3s)
        btnDelay5s = findViewById(R.id.btnDelay5s)

        switchHaptic = findViewById(R.id.switchHaptic)
        switchDoubleTapMute = findViewById(R.id.switchDoubleTapMute)
        switchAutoStart = findViewById(R.id.switchAutoStart)
        btnResetPosition = findViewById(R.id.btnResetPosition)

        previewPanel.interactive = false
        previewPanel.setSnappedEdge(SnapCalculator.Edge.RIGHT)
    }

    private fun applyEdgeToEdgeInsets() {
        val basePaddingPx = (16 * resources.displayMetrics.density).toInt()
        ViewCompat.setOnApplyWindowInsetsListener(rootScroll) { _, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            mainContainer.setPadding(
                basePaddingPx + bars.left,
                basePaddingPx + bars.top,
                basePaddingPx + bars.right,
                basePaddingPx + bars.bottom
            )
            insets
        }
    }

    private fun setupListeners() {
        btnActivate.setOnClickListener { onActivateClicked() }
        btnStop.setOnClickListener { stopFloatingService() }
        btnOpenOverlaySettings.setOnClickListener { openOverlaySettings() }

        previewStage.setOnClickListener {
            previewShowingIdle = !previewShowingIdle
            val config = prefsManager.loadConfig()
            previewPanel.alpha = if (previewShowingIdle) config.idleOpacity else 1.0f
        }

        seekVolumeTest.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                if (fromUser) {
                    audioController.setVolume(progress)
                    refreshVolumeUi(showOverlayOnPreview = true)
                }
            }
            override fun onStartTrackingTouch(seekBar: SeekBar?) = Unit
            override fun onStopTrackingTouch(seekBar: SeekBar?) = Unit
        })

        btnQuickMute.setOnClickListener {
            audioController.toggleMute()
            refreshVolumeUi(showOverlayOnPreview = true)
        }

        btnSizeCompact.setOnClickListener {
            prefsManager.saveSize(PanelSize.COMPACT)
            onConfigChanged()
        }
        btnSizeBalanced.setOnClickListener {
            prefsManager.saveSize(PanelSize.BALANCED)
            onConfigChanged()
        }
        btnSizeComfortable.setOnClickListener {
            prefsManager.saveSize(PanelSize.COMFORTABLE)
            onConfigChanged()
        }

        btnThemeObsidian.setOnClickListener {
            prefsManager.saveTheme(PanelTheme.OBSIDIAN)
            onConfigChanged()
        }
        btnThemeFrosted.setOnClickListener {
            prefsManager.saveTheme(PanelTheme.FROSTED)
            onConfigChanged()
        }
        btnThemeCyan.setOnClickListener {
            prefsManager.saveTheme(PanelTheme.MIDNIGHT_CYAN)
            onConfigChanged()
        }
        btnThemeAmber.setOnClickListener {
            prefsManager.saveTheme(PanelTheme.WARM_AMBER)
            onConfigChanged()
        }

        seekIdleOpacity.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                val opacity = (15 + progress) / 100f
                tvOpacityValue.text = getString(R.string.opacity_percent_format, (opacity * 100).roundToInt())
                if (fromUser) {
                    prefsManager.saveIdleOpacity(opacity)
                    previewShowingIdle = true
                    previewPanel.alpha = opacity
                    notifyServiceConfigUpdated()
                }
            }
            override fun onStartTrackingTouch(seekBar: SeekBar?) = Unit
            override fun onStopTrackingTouch(seekBar: SeekBar?) = Unit
        })

        btnDelay2s.setOnClickListener {
            prefsManager.saveFadeDelayMs(2000L)
            onConfigChanged()
        }
        btnDelay3s.setOnClickListener {
            prefsManager.saveFadeDelayMs(3000L)
            onConfigChanged()
        }
        btnDelay5s.setOnClickListener {
            prefsManager.saveFadeDelayMs(5000L)
            onConfigChanged()
        }

        switchHaptic.setOnCheckedChangeListener { _, checked ->
            if (!isBindingControls) {
                prefsManager.saveHapticEnabled(checked)
                onConfigChanged()
            }
        }
        switchDoubleTapMute.setOnCheckedChangeListener { _, checked ->
            if (!isBindingControls) {
                prefsManager.saveDoubleTapMuteEnabled(checked)
                onConfigChanged()
            }
        }
        switchAutoStart.setOnCheckedChangeListener { _, checked ->
            if (!isBindingControls) {
                prefsManager.saveAutoStartOnBoot(checked)
                if (checked && !canDrawOverlays()) {
                    Toast.makeText(this, R.string.overlay_permission_explain, Toast.LENGTH_LONG).show()
                }
            }
        }

        btnResetPosition.setOnClickListener {
            positionManager.clear()
            if (FloatingService.isRunning) {
                startService(
                    Intent(this, FloatingService::class.java).apply {
                        action = FloatingService.ACTION_RESET_POSITION
                    }
                )
            }
            Toast.makeText(this, R.string.msg_position_reset, Toast.LENGTH_SHORT).show()
        }
    }

    private fun onConfigChanged() {
        previewShowingIdle = false
        loadAndRenderSettings()
        notifyServiceConfigUpdated()
    }

    private fun loadAndRenderSettings() {
        val config = prefsManager.loadConfig()
        isBindingControls = true

        // Update preview panel dimensions and theme
        val density = resources.displayMetrics.density
        val (wDp, hDp) = config.dimensionsDp(isHorizontal = false)
        previewPanel.layoutParams = previewPanel.layoutParams.apply {
            width = (wDp * density).toInt()
            height = (hDp * density).toInt()
        }
        previewPanel.applyConfig(config)
        previewPanel.alpha = if (previewShowingIdle) config.idleOpacity else 1.0f

        // Update Size chips
        styleChip(btnSizeCompact, config.size == PanelSize.COMPACT)
        styleChip(btnSizeBalanced, config.size == PanelSize.BALANCED)
        styleChip(btnSizeComfortable, config.size == PanelSize.COMFORTABLE)

        // Update Theme chips
        styleChip(btnThemeObsidian, config.theme == PanelTheme.OBSIDIAN)
        styleChip(btnThemeFrosted, config.theme == PanelTheme.FROSTED)
        styleChip(btnThemeCyan, config.theme == PanelTheme.MIDNIGHT_CYAN)
        styleChip(btnThemeAmber, config.theme == PanelTheme.WARM_AMBER)

        // Update Opacity slider (0..55 maps to 15%..70%)
        val pct = (config.idleOpacity * 100f).roundToInt().coerceIn(15, 70)
        seekIdleOpacity.progress = pct - 15
        tvOpacityValue.text = getString(R.string.opacity_percent_format, pct)

        // Update Delay chips
        styleChip(btnDelay2s, config.fadeDelayMs == 2000L)
        styleChip(btnDelay3s, config.fadeDelayMs == 3000L)
        styleChip(btnDelay5s, config.fadeDelayMs == 5000L)

        // Update Behavior switches
        switchHaptic.isChecked = config.hapticEnabled
        switchDoubleTapMute.isChecked = config.doubleTapMuteEnabled
        switchAutoStart.isChecked = config.autoStartOnBoot

        isBindingControls = false
    }

    private fun styleChip(button: Button, selected: Boolean) {
        button.setBackgroundResource(
            if (selected) R.drawable.bg_chip_selected else R.drawable.bg_chip_unselected
        )
        button.setTextColor(
            ContextCompat.getColor(
                this,
                if (selected) R.color.primary else R.color.text_primary
            )
        )
    }

    private fun refreshVolumeUi(showOverlayOnPreview: Boolean) {
        val current = audioController.getCurrentVolume()
        val max = audioController.getMaxVolume()
        seekVolumeTest.max = max
        if (seekVolumeTest.progress != current) {
            seekVolumeTest.progress = current
        }
        tvVolumeValue.text = if (current == 0) {
            getString(R.string.volume_muted)
        } else {
            getString(R.string.volume_level_format, current, max)
        }
        btnQuickMute.setText(if (current == 0) R.string.btn_unmute else R.string.btn_mute)
        previewPanel.updateVolumeState(current, max, showOverlay = showOverlayOnPreview)
    }

    private fun notifyServiceConfigUpdated() {
        if (FloatingService.isRunning) {
            startService(
                Intent(this, FloatingService::class.java).apply {
                    action = FloatingService.ACTION_UPDATE_CONFIG
                }
            )
        }
    }

    private fun onActivateClicked() {
        if (!canDrawOverlays()) {
            cardPermissionWarning.visibility = View.VISIBLE
            Toast.makeText(this, R.string.overlay_permission_explain, Toast.LENGTH_LONG).show()
            return
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            when {
                ContextCompat.checkSelfPermission(
                    this, Manifest.permission.POST_NOTIFICATIONS
                ) == PackageManager.PERMISSION_GRANTED -> startFloatingService()
                shouldShowRequestPermissionRationale(Manifest.permission.POST_NOTIFICATIONS) -> {
                    Toast.makeText(
                        this,
                        R.string.permission_notification_rationale,
                        Toast.LENGTH_LONG
                    ).show()
                    notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
                else -> notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        } else {
            startFloatingService()
        }
    }

    private fun startFloatingService() {
        if (!canDrawOverlays()) {
            updateServiceUi()
            return
        }
        val intent = Intent(this, FloatingService::class.java)
        ContextCompat.startForegroundService(this, intent)
        tvStatusBadge.postDelayed({ updateServiceUi() }, 300)
    }

    private fun stopFloatingService() {
        val intent = Intent(this, FloatingService::class.java).apply {
            action = FloatingService.ACTION_STOP
        }
        startService(intent)
        stopService(Intent(this, FloatingService::class.java))
        tvStatusBadge.postDelayed({ updateServiceUi() }, 250)
    }

    private fun canDrawOverlays(): Boolean = Settings.canDrawOverlays(this)

    private fun openOverlaySettings() {
        val intent = Intent(
            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
            Uri.parse("package:$packageName")
        )
        overlaySettingsLauncher.launch(intent)
    }

    private fun updateServiceUi() {
        val running = FloatingService.isRunning
        tvStatusBadge.setText(if (running) R.string.status_active else R.string.status_inactive)
        tvStatusBadge.setTextColor(
            ContextCompat.getColor(
                this,
                if (running) R.color.status_active_fg else R.color.status_inactive_fg
            )
        )
        tvStatusBadge.background.setTint(
            ContextCompat.getColor(
                this,
                if (running) R.color.status_active_bg else R.color.status_inactive_bg
            )
        )

        btnActivate.isEnabled = !running
        btnActivate.alpha = if (!running) 1.0f else 0.5f
        btnStop.isEnabled = running
        btnStop.alpha = if (running) 1.0f else 0.5f

        val overlayOk = canDrawOverlays()
        cardPermissionWarning.visibility = if (overlayOk) View.GONE else View.VISIBLE
    }
}
