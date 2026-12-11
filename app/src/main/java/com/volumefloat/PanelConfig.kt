package com.volumefloat

/**
 * Lightweight immutable configuration and style tokens for the floating panel.
 */
enum class PanelSize(val shortDp: Int, val longDp: Int) {
    COMPACT(32, 76),
    BALANCED(40, 96),
    COMFORTABLE(48, 116);

    companion object {
        fun fromName(name: String?): PanelSize =
            entries.firstOrNull { it.name == name } ?: BALANCED
    }
}

enum class PanelTheme(
    val bgColor: Int,
    val borderColor: Int,
    val fgColor: Int,
    val accentColor: Int,
    val trackColor: Int
) {
    OBSIDIAN(
        bgColor = 0xE016181D.toInt(),
        borderColor = 0x33FFFFFF,
        fgColor = 0xFFFFFFFF.toInt(),
        accentColor = 0xFF38BDF8.toInt(),
        trackColor = 0x29FFFFFF
    ),
    FROSTED(
        bgColor = 0xE6F8FAFC.toInt(),
        borderColor = 0x260F172A,
        fgColor = 0xFF0F172A.toInt(),
        accentColor = 0xFF2563EB.toInt(),
        trackColor = 0x1F0F172A
    ),
    MIDNIGHT_CYAN(
        bgColor = 0xE00B1320.toInt(),
        borderColor = 0x4022D3EE,
        fgColor = 0xFFE0F2FE.toInt(),
        accentColor = 0xFF22D3EE.toInt(),
        trackColor = 0x2922D3EE
    ),
    WARM_AMBER(
        bgColor = 0xE01C1917.toInt(),
        borderColor = 0x40F59E0B,
        fgColor = 0xFFFEF3C7.toInt(),
        accentColor = 0xFFF59E0B.toInt(),
        trackColor = 0x29F59E0B
    );

    companion object {
        fun fromName(name: String?): PanelTheme =
            entries.firstOrNull { it.name == name } ?: OBSIDIAN
    }
}

data class PanelConfig(
    val size: PanelSize = PanelSize.BALANCED,
    val theme: PanelTheme = PanelTheme.OBSIDIAN,
    val idleOpacity: Float = 0.30f,
    val fadeDelayMs: Long = 3000L,
    val hapticEnabled: Boolean = true,
    val doubleTapMuteEnabled: Boolean = true,
    val autoStartOnBoot: Boolean = false
) {
    fun dimensionsDp(isHorizontal: Boolean): Pair<Int, Int> {
        return if (isHorizontal) {
            size.longDp to size.shortDp
        } else {
            size.shortDp to size.longDp
        }
    }
}
