package com.playvo.player.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance

object MediaXColors {
    val Background = Color(0xFF0B0C0E)
    val Surface = Color(0xFF14161A)
    val SurfaceVariant = Color(0xFF1C1F26)
    val ElevatedSurface = Color(0xFF252A34)
    val PrimaryAccent = Color(0xFFB8FF4A)
    val SecondaryAccent = Color(0xFF38BDF8)
    val PrimaryPurple = Color(0xFF9B6DFF)
    val SecondaryPurple = Color(0xFF22D3EE)
    val Lavender = Color(0xFFC5A9FF)
    val PrimaryText = Color(0xFFFFFFFF)
    val SecondaryText = Color(0xFF9BA4B5)

    // Light theme tokens (sunlight-readable crisp neutral studio palette)
    val LightBackground = Color(0xFFF6F7F9)
    val LightSurface = Color(0xFFFFFFFF)
    val LightSurfaceVariant = Color(0xFFECEFF4)
    val LightElevatedSurface = Color(0xFFE3E7EE)
    val LightPrimaryText = Color(0xFF101318)
    val LightSecondaryText = Color(0xFF4F5969)
    val LightOutline = Color(0xFFB8C0CE)
    val LightOutlineSubtle = Color(0xFFDCE1EA)
    val LightPrimaryLime = Color(0xFF427A00)
    val LightSecondaryCyan = Color(0xFF0369A1)
    val LightScrim = Color(0x7A0B0C0E)

    // Semantic accents derived from the obsidian + acid lime palette
    val OnPrimary = Color(0xFF090C05)
    val OnDarkSurface = Color(0xFFFFFFFF)
    val Outline = Color(0xFF323946)
    val OutlineSubtle = Color(0xFF222732)
    val Error = Color(0xFFFF6B6B)
    val LightError = Color(0xFFC62828)
    val OnError = Color(0xFF290608)
    val Success = Color(0xFF34E89E)
    val Warning = Color(0xFFFFBE3B)
    val Scrim = Color(0xB8060709)

    /**
     * Picks a high-contrast foreground color (near-black or white) based on
     * the WCAG relative luminance of [background].
     */
    fun contrastForegroundFor(background: Color): Color {
        return if (background.luminance() > 0.36f) OnPrimary else OnDarkSurface
    }
}
