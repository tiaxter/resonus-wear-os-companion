package com.juananzzz.resonus.wear.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.coerceAtLeast
import androidx.compose.ui.unit.dp
import androidx.wear.compose.foundation.lazy.TransformingLazyColumn
import androidx.wear.compose.foundation.lazy.TransformingLazyColumnScope
import androidx.wear.compose.foundation.lazy.rememberTransformingLazyColumnState
import androidx.wear.compose.material3.Text
import com.juananzzz.resonus.wear.R
import com.juananzzz.resonus.wear.data.MusicServer
import com.juananzzz.resonus.wear.data.ServerException
import com.juananzzz.resonus.wear.theme.Resonus
import com.juananzzz.resonus.wear.theme.ResonusColors
import com.juananzzz.resonus.wear.theme.Sizes
import com.juananzzz.resonus.wear.theme.Spacing
import kotlinx.coroutines.CancellationException
import java.io.IOException

/** Something that loads: what it gives, or why it did not. */
sealed interface Loaded<out T> {
    data object Loading : Loaded<Nothing>
    data class Ok<T>(val value: T) : Loaded<T>
    /** [told] is the server's own words, when it had any: better than [text]. */
    data class Failed(@param:StringRes val text: Int, val told: String? = null) : Loaded<Nothing>
}

/**
 * Asks the server for what a screen shows. Coming back to it, the last answer
 * is there from the start, which keeps the list where it was scrolled to; with
 * [refresh] a newer one then takes its place.
 */
@Composable
fun <T : Any> load(
    client: MusicServer,
    key: String,
    refresh: Boolean = true,
    block: suspend MusicServer.() -> T,
): State<Loaded<T>> {
    val before = client.seen<T>(key)
    return produceState<Loaded<T>>(before?.let { Loaded.Ok(it) } ?: Loaded.Loading, client, key) {
        val known = client.seen<T>(key)
        value = known?.let { Loaded.Ok(it) } ?: Loaded.Loading
        if (known != null && !refresh) return@produceState
        try {
            value = Loaded.Ok(client.fetch(key, block))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (known == null) {
                value = when (e) {
                    is ServerException -> Loaded.Failed(e.text, e.told)
                    is IOException -> Loaded.Failed(R.string.server_unreachable)
                    else -> Loaded.Failed(R.string.server_error)
                }
            }
        }
    }
}

/** The scrolling column all the lists are, title first. The crown moves it. */
@Composable
fun ListScreen(title: String?, content: TransformingLazyColumnScope.() -> Unit) {
    // Room for the last row to reach the middle, where a long title scrolls.
    val end = ((LocalConfiguration.current.screenHeightDp.dp - Sizes.row) / 2).coerceAtLeast(Spacing.xxl)
    TransformingLazyColumn(
        state = rememberTransformingLazyColumnState(),
        modifier = Modifier.fillMaxSize().background(ResonusColors.Background),
        contentPadding = PaddingValues(start = Spacing.lg, end = Spacing.lg, top = Spacing.xxl, bottom = end),
        verticalArrangement = Arrangement.spacedBy(Spacing.sm),
    ) {
        if (title != null) item { ScreenTitle(title) }
        content()
    }
}

/** [content] once it is there; until then, or without it, a line that says so. */
fun <T : Any> TransformingLazyColumnScope.whenLoaded(
    state: Loaded<T>,
    content: TransformingLazyColumnScope.(T) -> Unit,
) {
    when (state) {
        Loaded.Loading -> item { Message(stringResource(R.string.loading)) }
        is Loaded.Failed -> item { Message(state) }
        is Loaded.Ok -> content(state.value)
    }
}

@Composable
private fun ScreenTitle(text: String) {
    // Top of the circle: long names keep off the curved edge. They take the
    // lines they need, as the list scrolls anyway.
    Text(
        text,
        style = Resonus.theme.type.screenTitle,
        color = ResonusColors.Text,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth().padding(horizontal = Spacing.lg),
    )
}

@Composable
fun SectionTitle(text: String) {
    Text(
        text,
        style = Resonus.theme.type.rowTitle,
        color = ResonusColors.TextSecondary,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.fillMaxWidth().padding(start = Spacing.sm, end = Spacing.sm, top = Spacing.sm),
    )
}

@Composable
fun Message(text: String) {
    Text(
        text,
        style = Resonus.theme.type.rowSubtitle,
        color = ResonusColors.TextSecondary,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth().padding(Spacing.sm),
    )
}

@Composable
fun Message(failed: Loaded.Failed) = Message(failed.told ?: stringResource(failed.text))

/** No server yet: the phone hands it over, nothing to type on the wrist. */
@Composable
fun SetupScreen() {
    Column(
        Modifier
            .fillMaxSize()
            .background(ResonusColors.Background)
            .padding(horizontal = Spacing.xl),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Overline("Resonus", null, on = true)
        Text(
            stringResource(R.string.setup),
            style = Resonus.theme.type.artist,
            color = ResonusColors.Text,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = Spacing.sm),
        )
    }
}
