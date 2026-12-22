package com.juananzzz.resonus.wear.theme

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.wear.compose.material3.ColorScheme
import androidx.wear.compose.material3.MaterialTheme
import com.juananzzz.resonus.wear.sync.BorderStyle
import com.juananzzz.resonus.wear.sync.ThemeSettings

/** What the design system adds on top of Material: accent, corners, type. */
@Immutable
data class ResonusTheme(
    val accent: Color,
    val accentPressed: Color,
    val radius: RadiusScale,
    val type: ResonusType,
)

/** The watch type scale ("Orologio" in the design system), times the phone's text size. */
@Immutable
data class ResonusType(
    val screenTitle: TextStyle,
    val trackTitle: TextStyle,
    val artist: TextStyle,
    val rowTitle: TextStyle,
    val rowSubtitle: TextStyle,
    val overline: TextStyle,
    val chip: TextStyle,
) {
    companion object {
        fun scaled(scale: Float): ResonusType {
            fun s(size: Int) = (size * scale).sp
            fun lh(size: Int): TextUnit = (size * scale).sp
            return ResonusType(
                screenTitle = TextStyle(fontSize = s(20), lineHeight = lh(24), fontWeight = FontWeight.Medium, letterSpacing = (-0.1).sp),
                trackTitle = TextStyle(fontSize = s(16), lineHeight = lh(20), fontWeight = FontWeight.Medium, letterSpacing = (-0.3).sp),
                artist = TextStyle(fontSize = s(14), lineHeight = lh(18), fontWeight = FontWeight.Normal),
                rowTitle = TextStyle(fontSize = s(14), lineHeight = lh(18), fontWeight = FontWeight.Medium),
                rowSubtitle = TextStyle(fontSize = s(12), lineHeight = lh(16), fontWeight = FontWeight.Normal),
                overline = TextStyle(fontSize = s(10), lineHeight = lh(12), fontWeight = FontWeight.Medium, letterSpacing = 0.12.em),
                chip = TextStyle(fontSize = s(12), lineHeight = lh(16), fontWeight = FontWeight.Medium),
            )
        }
    }
}

val LocalResonus = staticCompositionLocalOf {
    ResonusTheme(
        accent = Color(0xFF1DB954),
        accentPressed = ResonusColors.pressed(Color(0xFF1DB954)),
        radius = RadiusScale.Round,
        type = ResonusType.scaled(1f),
    )
}

object Resonus {
    val theme: ResonusTheme
        @Composable get() = LocalResonus.current
}

/**
 * The app's theme, rebuilt whenever the phone hands over a new one. The accent
 * eases in over Resonus' `tint` duration (600 ms) instead of snapping.
 */
@Composable
fun ResonusWearTheme(settings: ThemeSettings, content: @Composable () -> Unit) {
    val accent by animateColorAsState(Color(settings.accent.toInt()), tween(600), label = "accent")
    val theme = ResonusTheme(
        accent = accent,
        accentPressed = ResonusColors.pressed(accent),
        radius = if (settings.borderStyle == BorderStyle.Pointier) RadiusScale.Pointier else RadiusScale.Round,
        type = ResonusType.scaled(settings.textScale),
    )
    val scheme = ColorScheme(
        primary = accent,
        onPrimary = ResonusColors.OnAccent,
        background = ResonusColors.Background,
        onBackground = ResonusColors.Text,
        surfaceContainer = ResonusColors.SurfaceRaised,
        onSurface = ResonusColors.Text,
        onSurfaceVariant = ResonusColors.TextSecondary,
        error = ResonusColors.Danger,
    )
    MaterialTheme(colorScheme = scheme) {
        CompositionLocalProvider(LocalResonus provides theme, content = content)
    }
}
