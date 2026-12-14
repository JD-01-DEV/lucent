package com.lucent.assistant.ui.live

import androidx.compose.ui.graphics.Color

/**
 * Palette for the floating Live surface. The sheet is always dark, independent
 * of the app theme, matching a Live-style voice overlay.
 */
internal object LivePalette {
    val Background = Color(0xFF0B0A10)
    val Charcoal = Color(0xFF131314)
    val Panel = Color(0xFF17171A)
    val PanelElevated = Color(0xFF1F1F24)
    val PanelStrong = Color(0xFF28282F)
    val Text = Color(0xFFF4F3F8)
    val Muted = Color(0xFFA9A7B4)
    val Faint = Color(0xFF6F6D7A)
    val Border = Color.White.copy(alpha = 0.11f)
    val Blue = Color(0xFF7CC4FF)
    val Cyan = Color(0xFF67E8F9)
    val Violet = Color(0xFFB49CFF)
    val Magenta = Color(0xFFF58BD3)
    val Amber = Color(0xFFFFC46B)
    val Red = Color(0xFFFF6B6B)
    val Green = Color(0xFF69E3A5)
}

internal fun LiveVisual.accentColor(): Color = when (this) {
    LiveVisual.LISTENING -> LivePalette.Blue
    LiveVisual.THINKING -> LivePalette.Violet
    LiveVisual.SPEAKING -> LivePalette.Magenta
    LiveVisual.ATTENTION -> LivePalette.Amber
    LiveVisual.ERROR -> LivePalette.Red
    LiveVisual.MUTED -> LivePalette.Muted
    LiveVisual.PAUSED -> LivePalette.Muted
    LiveVisual.IDLE -> LivePalette.Violet
    LiveVisual.ENDED -> LivePalette.Faint
}

internal fun LiveVisual.secondaryColor(): Color = when (this) {
    LiveVisual.LISTENING -> LivePalette.Cyan
    LiveVisual.THINKING -> LivePalette.Blue
    LiveVisual.SPEAKING -> LivePalette.Violet
    LiveVisual.ATTENTION -> LivePalette.Magenta
    LiveVisual.ERROR -> LivePalette.Red
    LiveVisual.MUTED -> LivePalette.Faint
    LiveVisual.PAUSED -> LivePalette.Faint
    LiveVisual.IDLE -> LivePalette.Magenta
    LiveVisual.ENDED -> LivePalette.Faint
}
