package com.juananzzz.resonus.wear.ui

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.wear.compose.foundation.lazy.TransformingLazyColumn
import androidx.wear.compose.foundation.lazy.items
import androidx.wear.compose.foundation.lazy.rememberTransformingLazyColumnState
import androidx.wear.compose.material3.Text
import coil3.compose.AsyncImage
import com.juananzzz.resonus.wear.data.Album
import com.juananzzz.resonus.wear.data.SubsonicClient
import com.juananzzz.resonus.wear.playback.PlaybackSource
import com.juananzzz.resonus.wear.theme.Glyph
import com.juananzzz.resonus.wear.theme.Resonus
import com.juananzzz.resonus.wear.theme.ResonusColors
import com.juananzzz.resonus.wear.theme.Sizes
import com.juananzzz.resonus.wear.theme.Spacing

/** Something that loads: what it gives, or why it did not. */
sealed interface Loaded<out T> {
    data object Loading : Loaded<Nothing>
    data class Ok<T>(val value: T) : Loaded<T>
    data class Failed(val message: String) : Loaded<Nothing>
}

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
            "Apri Resonus sul telefono e accedi al tuo server: l'orologio lo riceve da solo.",
            style = Resonus.theme.type.artist,
            color = ResonusColors.Text,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = Spacing.sm),
        )
    }
}

@Composable
fun LibraryScreen(
    client: SubsonicClient,
    onAlbum: (Album) -> Unit,
    onNowPlaying: () -> Unit,
    player: PlaybackSource,
    onPhone: Boolean,
    onSource: (phone: Boolean) -> Unit,
) {
    val albums by produceState<Loaded<List<Album>>>(Loaded.Loading, client) {
        value = runCatching { Loaded.Ok(client.albumList("newest")) }
            .getOrElse { Loaded.Failed(it.message ?: "Server non raggiungibile") }
    }
    val now by player.state.collectAsStateWithLifecycle()
    val listState = rememberTransformingLazyColumnState()
    TransformingLazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize().background(ResonusColors.Background),
        contentPadding = PaddingValues(horizontal = Spacing.lg, vertical = Spacing.xxl),
        verticalArrangement = Arrangement.spacedBy(Spacing.sm),
    ) {
        item {
            Text(
                "Album",
                style = Resonus.theme.type.screenTitle,
                color = ResonusColors.Text,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        item {
            SourceToggle(onPhone = onPhone, onSelect = onSource)
        }
        now.notice?.let { item { Message(it) } }
        if (now.hasItem) {
            item {
                LibraryRow(
                    title = now.title,
                    subtitle = now.artist,
                    coverUrl = now.artworkUri?.toString(),
                    onClick = onNowPlaying,
                    playing = true,
                    badge = Glyph.Vinyl,
                )
            }
        }
        when (val state = albums) {
            Loaded.Loading -> item { Message("Carico…") }
            is Loaded.Failed -> item { Message(state.message) }
            is Loaded.Ok -> items(state.value, key = { it.id }) { album ->
                LibraryRow(
                    title = album.name,
                    subtitle = album.artist,
                    coverUrl = album.coverArt?.let { client.coverArtUrl(it) },
                    onClick = { onAlbum(album) },
                )
            }
        }
    }
}

@Composable
fun AlbumScreen(client: SubsonicClient, albumId: String, player: PlaybackSource, onPlay: () -> Unit) {
    val album by produceState<Loaded<Album>>(Loaded.Loading, client, albumId) {
        value = runCatching { Loaded.Ok(client.album(albumId)) }
            .getOrElse { Loaded.Failed(it.message ?: "Server non raggiungibile") }
    }
    val listState = rememberTransformingLazyColumnState()
    TransformingLazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize().background(ResonusColors.Background),
        contentPadding = PaddingValues(horizontal = Spacing.lg, vertical = Spacing.xxl),
        verticalArrangement = Arrangement.spacedBy(Spacing.sm),
    ) {
        when (val state = album) {
            Loaded.Loading -> item { Message("Carico…") }
            is Loaded.Failed -> item { Message(state.message) }
            is Loaded.Ok -> {
                val a = state.value
                item {
                    // Top of the circle: keep a long artist name off the curved edge.
                    Column(Modifier.fillMaxWidth().padding(horizontal = Spacing.sm), horizontalAlignment = Alignment.CenterHorizontally) {
                        Overline(a.artist ?: "Album", null)
                        Text(
                            a.name,
                            style = Resonus.theme.type.trackTitle,
                            color = ResonusColors.Text,
                            textAlign = TextAlign.Center,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                item {
                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                        PlayButton(
                            playing = false,
                            buffering = false,
                            onClick = { player.playAlbum(client, a); onPlay() },
                            onLongClick = {},
                        )
                    }
                }
                items(a.song.size) { index ->
                    val song = a.song[index]
                    LibraryRow(
                        title = song.title,
                        subtitle = song.artist,
                        coverUrl = null,
                        onClick = { player.playAlbum(client, a, index); onPlay() },
                    )
                }
            }
        }
    }
}

@Composable
fun PlayerScreen(player: PlaybackSource, onPhone: Boolean) {
    val now by player.state.collectAsStateWithLifecycle()
    val theme = Resonus.theme
    Box(Modifier.fillMaxSize().background(ResonusColors.Background), contentAlignment = Alignment.Center) {
        // The cover, blurred, under cover-wash. Blur needs Android 12;
        // below it the cover would be sharp, so there it stays plain black.
        if (now.artworkUri != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            AsyncImage(
                model = now.artworkUri,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize().blur(24.dp),
            )
            Box(Modifier.fillMaxSize().background(ResonusColors.CoverWash))
        }
        ProgressRing(now.progress)
        // No side padding here: the controls need 160 dp of a 192 dp screen. The
        // text above, higher up the circle, keeps its own narrower limits.
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Overline(
                if (onPhone) "Sul telefono" else "Sull'orologio",
                if (onPhone) Glyph.Phone else Glyph.Cloud,
                Modifier.padding(horizontal = Spacing.xxl),
            )
            Text(
                now.title.ifEmpty { now.notice ?: "Niente in riproduzione" },
                style = theme.type.trackTitle,
                color = ResonusColors.Text,
                textAlign = TextAlign.Center,
                maxLines = if (now.hasItem) 1 else 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = Spacing.xs).widthIn(max = 140.dp),
            )
            Text(
                now.artist,
                style = theme.type.artist,
                color = ResonusColors.Text,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.widthIn(max = 130.dp),
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                modifier = Modifier.padding(top = Spacing.sm),
            ) {
                IconTarget(Glyph.SkipBack, Sizes.iconSkip, "Precedente", player::previous, enabled = now.hasItem)
                PlayButton(
                    playing = now.isPlaying,
                    buffering = now.isBuffering,
                    onClick = player::toggle,
                    onLongClick = player::stopAndClear,
                )
                IconTarget(Glyph.SkipForward, Sizes.iconSkip, "Successivo", player::next, enabled = now.hasItem)
            }
        }
    }
}

@Composable
private fun Message(text: String) {
    Text(
        text,
        style = Resonus.theme.type.rowSubtitle,
        color = ResonusColors.TextSecondary,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth().padding(Spacing.sm),
    )
}
