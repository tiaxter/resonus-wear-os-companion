package com.juananzzz.resonus.wear.ui

import androidx.compose.animation.core.animateFloat
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.clickable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.wear.compose.material3.Text
import coil3.compose.AsyncImage
import com.juananzzz.resonus.wear.theme.Glyph
import com.juananzzz.resonus.wear.theme.Opacity
import com.juananzzz.resonus.wear.theme.PhosphorIcon
import com.juananzzz.resonus.wear.theme.Resonus
import com.juananzzz.resonus.wear.theme.ResonusColors
import com.juananzzz.resonus.wear.theme.Sizes
import com.juananzzz.resonus.wear.theme.Spacing

/** PlayButton: a neutral light disc, never the accent. Long press stops and clears. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun PlayButton(
    playing: Boolean,
    buffering: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(Sizes.playButton)
            .clip(CircleShape)
            .background(ResonusColors.PlayFill)
            .combinedClickable(
                role = Role.Button,
                onClickLabel = if (playing) "Pausa" else "Riproduci",
                onClick = onClick,
                onLongClick = onLongClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        when {
            buffering -> BufferingSpinner()
            playing -> PhosphorIcon(Glyph.Pause, 26.dp, ResonusColors.PlayInk, label = "Pausa")
            // Phosphor's triangle sits right of centre: Resonus nudges it left.
            else -> PhosphorIcon(Glyph.Play, 26.dp, ResonusColors.PlayInk, Modifier.padding(end = 3.dp), label = "Riproduci")
        }
    }
}

/** A round icon target of at least 48 dp around a smaller glyph. */
@Composable
fun IconTarget(
    glyph: Glyph,
    size: androidx.compose.ui.unit.Dp,
    label: String,
    onClick: () -> Unit,
    tint: androidx.compose.ui.graphics.Color = ResonusColors.Text,
    enabled: Boolean = true,
) {
    Box(
        modifier = Modifier
            .size(Sizes.tapMin)
            .clip(CircleShape)
            .alpha(if (enabled) 1f else Opacity.OFF)
            .clickable(enabled = enabled, role = Role.Button, onClickLabel = label, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        PhosphorIcon(glyph, size, tint, label = label)
    }
}

/** The progress ring along the round edge: track in media-track, fill in play-fill. */
@Composable
fun ProgressRing(progress: Float, modifier: Modifier = Modifier) {
    Canvas(modifier.fillMaxSize()) {
        val stroke = Sizes.progressRing.toPx()
        val inset = stroke / 2
        val arcSize = androidx.compose.ui.geometry.Size(size.width - stroke, size.height - stroke)
        val topLeft = androidx.compose.ui.geometry.Offset(inset, inset)
        drawArc(ResonusColors.MediaTrack, 0f, 360f, false, topLeft, arcSize, style = Stroke(stroke))
        if (progress > 0f) {
            drawArc(
                ResonusColors.PlayFill, -90f, 360f * progress, false, topLeft, arcSize,
                style = Stroke(stroke, cap = StrokeCap.Round),
            )
        }
    }
}

/** Overline: the uppercase label with tracking, Resonus' "PLAYING FROM". */
@Composable
fun Overline(text: String, glyph: Glyph?, modifier: Modifier = Modifier, on: Boolean = false) {
    val color = if (on) Resonus.theme.accent else ResonusColors.TextSecondary
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
    ) {
        if (glyph != null) PhosphorIcon(glyph, 12.dp, color)
        Text(
            text.uppercase(),
            style = Resonus.theme.type.overline,
            color = color,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** LibraryRow: cover, two lines, optional badge, on surface-raised with the xl corner. */
@Composable
fun LibraryRow(
    title: String,
    subtitle: String?,
    coverUrl: String?,
    onClick: () -> Unit,
    playing: Boolean = false,
    dim: Boolean = false,
    badge: Glyph? = null,
) {
    val theme = Resonus.theme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .alpha(if (dim) Opacity.DIM else 1f)
            .clip(RoundedCornerShape(theme.radius.xl))
            .background(ResonusColors.SurfaceRaised)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(start = Spacing.sm, end = Spacing.md, top = Spacing.sm, bottom = Spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
    ) {
        if (coverUrl != null) {
            AsyncImage(
                model = coverUrl,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(Sizes.coverRow)
                    .clip(RoundedCornerShape(theme.radius.md))
                    .background(ResonusColors.Control),
            )
        }
        Column(Modifier.weight(1f)) {
            Text(
                title,
                style = theme.type.rowTitle,
                color = if (playing) theme.accent else ResonusColors.Text,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (!subtitle.isNullOrEmpty()) {
                Text(
                    subtitle,
                    style = theme.type.rowSubtitle,
                    color = ResonusColors.TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (badge != null) PhosphorIcon(badge, 16.dp, theme.accent)
    }
}

/**
 * ActionRow: something to do or a place to go, with what it is set to underneath.
 * With [minutes] the icon is a clock set to them, in place of [glyph].
 */
@Composable
fun ActionRow(
    glyph: Glyph,
    title: String,
    onClick: () -> Unit,
    subtitle: String? = null,
    on: Boolean = false,
    minutes: Int? = null,
) {
    val theme = Resonus.theme
    val ink = if (on) theme.accent else ResonusColors.Text
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .clip(RoundedCornerShape(theme.radius.xl))
            .background(ResonusColors.SurfaceRaised)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = Spacing.lg, vertical = Spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        if (minutes != null) MinuteClock(minutes, ink) else PhosphorIcon(glyph, Sizes.iconControl, ink)
        Column(Modifier.weight(1f)) {
            Text(title, style = theme.type.rowTitle, color = ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (subtitle != null) {
                Text(
                    subtitle,
                    style = theme.type.rowSubtitle,
                    color = ResonusColors.TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/**
 * SourceToggle: who plays, the phone (remote) or the watch (standalone).
 * The two halves share the width equally, so neither label pushes the other out.
 */
@Composable
fun SourceToggle(onPhone: Boolean, onSelect: (phone: Boolean) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(Resonus.theme.radius.xl))
            .background(ResonusColors.SurfaceRaised)
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Segment("Telefono", Glyph.Phone, on = onPhone, modifier = Modifier.weight(1f)) { onSelect(true) }
        Segment("Orologio", Glyph.Cloud, on = !onPhone, modifier = Modifier.weight(1f)) { onSelect(false) }
    }
}

/** Icon over label: side by side they don't fit half of a 192 dp screen. */
@Composable
private fun Segment(
    label: String,
    glyph: Glyph,
    on: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val theme = Resonus.theme
    val ink = if (on) ResonusColors.OnAccent else ResonusColors.TextSecondary
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(theme.radius.lg))
            .background(if (on) theme.accent else androidx.compose.ui.graphics.Color.Transparent)
            .clickable(role = Role.Tab, onClick = onClick)
            .padding(horizontal = 2.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        PhosphorIcon(glyph, 14.dp, ink)
        Text(label, style = theme.type.chip, color = ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** Buffering: a play-ink arc turning inside the disc. */
@Composable
private fun BufferingSpinner() {
    val turn = androidx.compose.animation.core.rememberInfiniteTransition(label = "buffering")
    val angle by turn.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = androidx.compose.animation.core.infiniteRepeatable(
            androidx.compose.animation.core.tween(900, easing = androidx.compose.animation.core.LinearEasing),
        ),
        label = "angle",
    )
    Canvas(Modifier.size(22.dp)) {
        val stroke = 3.dp.toPx()
        drawArc(
            ResonusColors.PlayInk, angle, 270f, false,
            topLeft = androidx.compose.ui.geometry.Offset(stroke / 2, stroke / 2),
            size = androidx.compose.ui.geometry.Size(size.width - stroke, size.height - stroke),
            style = Stroke(stroke, cap = StrokeCap.Round),
        )
    }
}

/**
 * A clock whose minute hand points at [minutes], with the rim lit from twelve up
 * to the hand: an hour is the whole rim, not an empty one. Drawn on the grid of
 * Phosphor's own clock, so it sits next to the other icons. Decorative.
 */
@Composable
private fun MinuteClock(minutes: Int, color: Color) {
    Canvas(Modifier.size(Sizes.iconControl)) {
        val line = size.minDimension / 16
        val radius = size.minDimension * 3 / 8
        val hand = size.minDimension * 0.23f
        val sweep = minutes.coerceIn(0, 60) * 6f
        val rim = Stroke(line, cap = StrokeCap.Round)
        val topLeft = Offset(center.x - radius, center.y - radius)
        val rimSize = Size(radius * 2, radius * 2)
        drawArc(color.copy(alpha = 0.35f), 0f, 360f, false, topLeft, rimSize, style = rim)
        drawArc(color, -90f, sweep, false, topLeft, rimSize, style = rim)
        val twelve = Offset(center.x, center.y - hand)
        drawLine(color, center, twelve, line, StrokeCap.Round)
        rotate(sweep) { drawLine(color, center, twelve, line, StrokeCap.Round) }
    }
}
