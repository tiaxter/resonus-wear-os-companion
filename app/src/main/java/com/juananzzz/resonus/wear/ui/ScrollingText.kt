package com.juananzzz.resonus.wear.ui

import android.animation.ValueAnimator
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.basicMarquee
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import androidx.wear.compose.foundation.LocalReduceMotion
import androidx.wear.compose.material3.Text
import com.juananzzz.resonus.wear.theme.Spacing

/** How many times a long line goes by before it rests: a raised wrist starts it again. */
private const val PASSES = 3

/** How long the start of the line stays still, to be read, before each pass. */
private const val REST_MS = 1500

/**
 * One line that scrolls sideways when it does not fit, so all of it can be read.
 * It ends in an ellipsis instead while [moving] is false, on a screen that is
 * dimmed or covered, and for whoever turned the system's animations off, which
 * the marquee does not look at by itself.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ScrollingText(
    text: String,
    style: TextStyle,
    color: Color,
    modifier: Modifier = Modifier,
    moving: Boolean = true,
) {
    val screen by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    val scrolls = moving &&
        screen == Lifecycle.State.RESUMED &&
        !LocalReduceMotion.current &&
        ValueAnimator.areAnimatorsEnabled()
    // Another text starts from its beginning, not from where the last one was.
    key(text) {
        Text(
            text,
            style = style,
            color = color,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = if (scrolls) {
                modifier.basicMarquee(iterations = PASSES, repeatDelayMillis = REST_MS, initialDelayMillis = REST_MS)
            } else {
                modifier
            },
        )
    }
}

/**
 * Tells whether a row of a list is the one across the middle of the screen: the
 * only one whose text moves. The gap between rows counts as half of each.
 */
@Composable
fun Modifier.onMiddleRow(onChange: (Boolean) -> Unit): Modifier {
    val halfGap = with(LocalDensity.current) { Spacing.sm.toPx() / 2 }
    return onGloballyPositioned { row: LayoutCoordinates ->
        val bounds = row.boundsInRoot()
        val middle = row.findRootCoordinates().size.height / 2f
        onChange(!bounds.isEmpty && middle >= bounds.top - halfGap && middle < bounds.bottom + halfGap)
    }
}
