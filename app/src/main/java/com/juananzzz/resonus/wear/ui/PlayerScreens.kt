package com.juananzzz.resonus.wear.ui

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.rotary.onRotaryScrollEvent
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.wear.compose.foundation.requestFocusOnHierarchyActive
import androidx.wear.compose.material3.ScreenScaffold
import androidx.wear.compose.material3.Text
import coil3.compose.AsyncImage
import com.juananzzz.resonus.wear.playback.NowPlaying
import com.juananzzz.resonus.wear.playback.PlaybackSource
import com.juananzzz.resonus.wear.playback.Repeat
import com.juananzzz.resonus.wear.theme.Glyph
import com.juananzzz.resonus.wear.theme.PhosphorIcon
import com.juananzzz.resonus.wear.theme.Resonus
import com.juananzzz.resonus.wear.theme.ResonusColors
import com.juananzzz.resonus.wear.theme.Sizes
import com.juananzzz.resonus.wear.theme.Spacing
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.roundToInt

/** How far the crown scrolls from silence to full volume. */
private val VOLUME_TRAVEL = 600.dp

/** The least the volume moves by: finer than this is only traffic to the phone. */
private const val VOLUME_STEP = 0.04f

/** How long the volume stays on screen after the crown stops. */
private const val VOLUME_SHOWN_MS = 1500L

/** A drag shorter than this was a finger that moved while pressing. */
private val SWIPE = 40.dp

/** Swipes up and down over the whole screen. Sideways is the system's, to go back. */
@Composable
private fun Modifier.verticalSwipes(onUp: () -> Unit, onDown: () -> Unit): Modifier {
    val threshold = with(LocalDensity.current) { SWIPE.toPx() }
    var dragged by remember { mutableFloatStateOf(0f) }
    return draggable(
        state = rememberDraggableState { dragged += it },
        orientation = Orientation.Vertical,
        onDragStarted = { dragged = 0f },
        onDragStopped = {
            when {
                dragged <= -threshold -> onUp()
                dragged >= threshold -> onDown()
            }
        },
    )
}

/** Swipe down for the cover alone, up for Home; the crown turns the volume. */
@Composable
fun PlayerScreen(
    player: PlaybackSource,
    onPhone: Boolean,
    onMenu: () -> Unit,
    onCover: () -> Unit,
    onHome: () -> Unit,
) {
    val now by player.state.collectAsStateWithLifecycle()
    val theme = Resonus.theme

    // Where the crown has taken the volume, ahead of what the player says back.
    var turned by remember(player) { mutableStateOf<Float?>(null) }
    var turns by remember(player) { mutableIntStateOf(0) }
    var sent by remember(player) { mutableFloatStateOf(0f) }
    val travel = with(LocalDensity.current) { VOLUME_TRAVEL.toPx() }
    LaunchedEffect(turns) {
        delay(VOLUME_SHOWN_MS)
        turned = null
    }

    // No clock here: it would sit over the line that says who plays.
    ScreenScaffold(timeText = {}) {
        Box(
            Modifier
                .fillMaxSize()
                .background(ResonusColors.Background)
                .onRotaryScrollEvent { event ->
                    val from = turned ?: now.volume?.also { sent = it } ?: return@onRotaryScrollEvent false
                    val to = (from + event.verticalScrollPixels / travel).coerceIn(0f, 1f)
                    turned = to
                    turns++
                    // The ends count even when they are less than a step away.
                    if (abs(to - sent) >= VOLUME_STEP || (to != sent && (to == 0f || to == 1f))) {
                        sent = to
                        player.setVolume(to)
                    }
                    true
                }
                // Wear's own, not a request made once: the crown must come back
                // every time this screen does, from the cover or from a menu.
                .requestFocusOnHierarchyActive()
                .focusable()
                .verticalSwipes(onUp = onHome, onDown = { if (now.hasItem) onCover() }),
            contentAlignment = Alignment.Center,
        ) {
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
                val level = turned
                if (level != null) {
                    Overline("${(level * 100).roundToInt()}%", Glyph.Speaker, on = true)
                } else {
                    Overline(if (onPhone) "Telefono" else "Orologio", if (onPhone) Glyph.Phone else Glyph.Cloud)
                }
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
                    modifier = Modifier.widthIn(max = 150.dp),
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                    modifier = Modifier.padding(top = Spacing.xs),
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
                // Two and no more: this low the circle is about 100 dp wide.
                Row {
                    val favorite = now.favorite == true
                    IconTarget(
                        if (favorite) Glyph.HeartFill else Glyph.Heart,
                        Sizes.iconControl,
                        if (favorite) "Togli dai preferiti" else "Aggiungi ai preferiti",
                        player::toggleFavorite,
                        tint = if (favorite) theme.accent else ResonusColors.Text,
                        enabled = now.favorite != null,
                    )
                    IconTarget(Glyph.More, Sizes.iconControl, "Altro", onMenu, enabled = now.hasItem)
                }
            }
        }
    }
}

/** The cover alone, sharp and edge to edge: tap to play or pause, twice for the next song. */
@Composable
fun CoverScreen(player: PlaybackSource, onClose: () -> Unit) {
    val now by player.state.collectAsStateWithLifecycle()
    val current by rememberUpdatedState(player)
    Box(
        Modifier
            .fillMaxSize()
            .background(ResonusColors.Background)
            .verticalSwipes(onUp = onClose, onDown = {})
            .pointerInput(Unit) {
                detectTapGestures(onDoubleTap = { current.next() }, onTap = { current.toggle() })
            }
            .semantics {
                contentDescription = "${now.title}, ${now.artist}"
                onClick(label = if (now.isPlaying) "Pausa" else "Riproduci") {
                    current.toggle()
                    true
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        if (now.artworkUri != null) {
            AsyncImage(
                model = now.artworkUri,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            PhosphorIcon(Glyph.Vinyl, 72.dp, ResonusColors.TextMuted)
        }
        Box(
            Modifier
                .fillMaxSize()
                .background(Brush.verticalGradient(0.55f to Color.Transparent, 1f to Color.Black)),
        )
        ProgressRing(now.progress)
        if (now.hasItem && !now.isPlaying && !now.isBuffering) {
            Box(
                Modifier.size(Sizes.playButton).background(ResonusColors.Scrim, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                PhosphorIcon(Glyph.Play, Sizes.iconSkip, ResonusColors.Text)
            }
        }
        Text(
            now.title,
            style = Resonus.theme.type.rowTitle,
            color = ResonusColors.Text,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 28.dp).widthIn(max = 110.dp),
        )
    }
}

private fun sleepLabel(now: NowPlaying): String? {
    val endsAt = now.sleepEndsAt
    return when {
        endsAt != null -> {
            val minutes = ceil((endsAt - System.currentTimeMillis()) / 60_000.0).toInt().coerceAtLeast(1)
            "Tra $minutes min"
        }
        now.sleepAtSongEnd -> "A fine brano"
        else -> null
    }
}

/** What does not fit in the player: the queue and how it plays, the timer, where the song is from. */
@Composable
fun MenuScreen(
    player: PlaybackSource,
    onQueue: () -> Unit,
    onSleep: () -> Unit,
    onAlbum: (id: String) -> Unit,
    onArtist: (id: String) -> Unit,
    onDone: () -> Unit,
) {
    val now by player.state.collectAsStateWithLifecycle()
    ListScreen("Altro") {
        item { ActionRow(Glyph.Queue, "Coda", onQueue) }
        item {
            ActionRow(
                Glyph.Shuffle,
                "Casuale",
                player::toggleShuffle,
                subtitle = if (now.shuffle) "Attivo" else "Non attivo",
                on = now.shuffle,
            )
        }
        item {
            ActionRow(
                if (now.repeat == Repeat.One) Glyph.RepeatOnce else Glyph.Repeat,
                "Ripeti",
                player::cycleRepeat,
                subtitle = when (now.repeat) {
                    Repeat.Off -> "Non attivo"
                    Repeat.One -> "Questo brano"
                    Repeat.All -> "Tutta la coda"
                },
                on = now.repeat != Repeat.Off,
            )
        }
        item {
            val sleep = sleepLabel(now)
            ActionRow(Glyph.Moon, "Timer", onSleep, subtitle = sleep ?: "Non attivo", on = sleep != null)
        }
        if (now.songId != null) {
            item {
                ActionRow(
                    Glyph.Sparkle,
                    "Avvia radio",
                    onClick = {
                        player.startRadio()
                        onDone()
                    },
                    subtitle = "Brani simili",
                )
            }
        }
        now.albumId?.let { id ->
            item { ActionRow(Glyph.Vinyl, "Vai all'album", { onAlbum(id) }) }
        }
        now.artistId?.let { id ->
            item { ActionRow(Glyph.Person, "Vai all'artista", { onArtist(id) }) }
        }
    }
}

/** What is on and what comes after it. Tap one to skip to it. */
@Composable
fun QueueScreen(player: PlaybackSource) {
    val now by player.state.collectAsStateWithLifecycle()
    val queue by player.queue.collectAsStateWithLifecycle()
    // The phone sends it only when asked, so again whenever it moves on.
    LaunchedEffect(player, now.songId, now.title, now.shuffle) { player.refreshQueue() }
    ListScreen("Coda") {
        val songs = queue
        when {
            songs == null -> item { Message(now.notice ?: "Carico…") }
            songs.isEmpty() -> item { Message("Niente in coda") }
            else -> items(songs.size) { position ->
                val song = songs[position]
                LibraryRow(
                    title = song.title,
                    subtitle = song.artist,
                    coverUrl = null,
                    onClick = { if (position > 0) player.jumpTo(song) },
                    playing = position == 0,
                    badge = if (position == 0) Glyph.Vinyl else null,
                )
            }
        }
    }
}

private val SLEEP_MINUTES = listOf(15, 30, 45, 60)

@Composable
fun SleepScreen(player: PlaybackSource, onDone: () -> Unit) {
    val now by player.state.collectAsStateWithLifecycle()
    ListScreen("Timer") {
        val sleep = sleepLabel(now)
        if (sleep != null) {
            item {
                ActionRow(
                    Glyph.XCircle,
                    "Disattiva",
                    onClick = {
                        player.sleepIn(0)
                        onDone()
                    },
                    subtitle = sleep,
                    on = true,
                )
            }
        }
        items(SLEEP_MINUTES.size) { index ->
            val minutes = SLEEP_MINUTES[index]
            ActionRow(
                Glyph.Clock,
                "$minutes minuti",
                onClick = {
                    player.sleepIn(minutes)
                    onDone()
                },
                minutes = minutes,
            )
        }
        item {
            ActionRow(
                Glyph.MusicNote,
                "A fine brano",
                onClick = {
                    player.sleepAtSongEnd()
                    onDone()
                },
            )
        }
    }
}
