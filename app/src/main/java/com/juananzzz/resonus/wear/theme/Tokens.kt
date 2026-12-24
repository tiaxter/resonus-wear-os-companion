package com.juananzzz.resonus.wear.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/**
 * The "Resonus for Wear OS" design system, theme `watch` (Resonus' Pure black).
 * Values from Resonus `src/theme/index.ts`; the accent is the only colour that
 * changes, and it comes from the phone.
 */
object ResonusColors {
    val Background = Color(0xFF000000)
    val Surface = Color(0xFF0C0C0C)
    /** The ground of list rows and chips: `surface` would vanish on black. */
    val SurfaceRaised = Color(0xFF1C1C1C)
    val Border = Color(0xFF1E1E1E)
    val Text = Color(0xFFFFFFFF)
    val TextSecondary = Color(0xFFB3B3B3)
    /** Below 4.5:1 on black (as in Resonus): placeholders and off states only. */
    val TextMuted = Color(0xFF727272)
    val TextTime = Color(0xFFE2E4E8)
    val OnAccent = Color(0xFF000000)
    val PlayFill = Color(0xFFE6E6E6)
    val PlayInk = Color(0xFF242424)
    val Control = Color(0xFF222222)
    val MediaTrack = Color(0x59FFFFFF)    // white 35%
    val Highlight = Color(0x24FFFFFF)     // white 14%
    val Scrim = Color(0x73000000)         // black 45%
    val CoverWash = Color(0x6B000000)     // black 42%
    val Snackbar = Color(0xFF222222)
    val Danger = Color(0xFFE03131)
    val Success = Color(0xFF2F9E44)

    /** Resonus' `darken(hex, 0.14)`: the accent while pressed. */
    fun pressed(accent: Color) = Color(
        red = accent.red * 0.86f,
        green = accent.green * 0.86f,
        blue = accent.blue * 0.86f,
        alpha = accent.alpha,
    )
}

object Spacing {
    val xs = 4.dp
    val sm = 8.dp
    val md = 12.dp
    val lg = 16.dp
    val xl = 24.dp
    val xxl = 32.dp
    val chipV = 7.dp
    val chipH = 14.dp
}

object Sizes {
    val tapMin = 48.dp
    val row = 52.dp
    val playButton = 56.dp
    val coverRow = 36.dp
    val iconSkip = 28.dp
    val iconControl = 22.dp
    val progressRing = 4.dp
}

/** Resonus' corner ladders: `round` (default) and `pointier`. */
data class RadiusScale(
    val sm: androidx.compose.ui.unit.Dp,
    val md: androidx.compose.ui.unit.Dp,
    val lg: androidx.compose.ui.unit.Dp,
    val xl: androidx.compose.ui.unit.Dp,
    val xxl: androidx.compose.ui.unit.Dp,
) {
    companion object {
        val Round = RadiusScale(6.dp, 10.dp, 16.dp, 24.dp, 32.dp)
        val Pointier = RadiusScale(4.dp, 8.dp, 12.dp, 12.dp, 12.dp)
    }
}

object Opacity {
    /** A row you can see but not play (offline, download gone). */
    const val DIM = 0.4f
    /** A button that can do nothing for this song: dimmed, never removed. */
    const val OFF = 0.35f
}
