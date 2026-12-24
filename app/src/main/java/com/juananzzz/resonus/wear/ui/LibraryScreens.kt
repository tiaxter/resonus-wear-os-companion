package com.juananzzz.resonus.wear.ui

import android.app.Activity
import android.app.RemoteInput
import android.content.ActivityNotFoundException
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.wear.compose.foundation.lazy.TransformingLazyColumnScope
import androidx.wear.compose.foundation.lazy.items
import androidx.wear.compose.material3.Text
import androidx.wear.input.RemoteInputIntentHelper
import com.juananzzz.resonus.wear.data.Album
import com.juananzzz.resonus.wear.data.Artist
import com.juananzzz.resonus.wear.data.SongList
import com.juananzzz.resonus.wear.data.SubsonicClient
import com.juananzzz.resonus.wear.playback.PlaybackSource
import com.juananzzz.resonus.wear.theme.Glyph
import com.juananzzz.resonus.wear.theme.Resonus
import com.juananzzz.resonus.wear.theme.ResonusColors
import com.juananzzz.resonus.wear.theme.Sizes
import com.juananzzz.resonus.wear.theme.Spacing

typealias OnPlay = (list: SongList, index: Int, shuffled: Boolean) -> Unit

/** A list of albums, by the name `getAlbumList2` has for it. */
enum class Shelf(val type: String, val title: String) {
    Recent("recent", "Ascoltati di recente"),
    Frequent("frequent", "Più ascoltati"),
    Newest("newest", "Aggiunti di recente"),
    Random("random", "Casuali"),
    All("alphabeticalByName", "Album");

    companion object {
        /** The ones on Home, in order. */
        val home = listOf(Recent, Frequent, Newest, Random)

        fun of(type: String) = entries.firstOrNull { it.type == type } ?: All
    }
}

private const val ON_HOME = 3
private const val SHELF_SIZE = 30

@Composable
private fun shelf(client: SubsonicClient, shelf: Shelf) =
    // Random ones asked again would change under the finger.
    load(client, "albums/${shelf.type}", refresh = shelf != Shelf.Random) {
        if (shelf == Shelf.All) allAlbums() else albumList(shelf.type, SHELF_SIZE)
    }

@Composable
fun HomeScreen(
    client: SubsonicClient,
    player: PlaybackSource,
    onPhone: Boolean,
    onSource: (phone: Boolean) -> Unit,
    onNowPlaying: () -> Unit,
    onSearch: () -> Unit,
    onLibrary: () -> Unit,
    onAlbum: (id: String) -> Unit,
    onShelf: (Shelf) -> Unit,
) {
    val now by player.state.collectAsStateWithLifecycle()
    val shelves = Shelf.home.map { it to shelf(client, it).value }
    ListScreen("Resonus") {
        item { SourceToggle(onPhone = onPhone, onSelect = onSource) }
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
        item { ActionRow(Glyph.Search, "Cerca", onSearch) }
        item { ActionRow(Glyph.Books, "Libreria", onLibrary) }

        val failed = shelves.map { it.second }.filterIsInstance<Loaded.Failed>()
        if (failed.size == shelves.size) {
            // The same server, down once and not four times.
            item { Message(failed.first().message) }
        } else if (shelves.all { it.second is Loaded.Loading }) {
            item { Message("Carico…") }
        }
        shelves.forEach { (shelf, state) ->
            val albums = (state as? Loaded.Ok)?.value.orEmpty()
            if (albums.isEmpty()) return@forEach
            item { SectionTitle(shelf.title) }
            albumRows(client, albums.take(ON_HOME), shelf.type, onAlbum)
            if (albums.size > ON_HOME) {
                item { LibraryRow("Mostra tutti", null, null, onClick = { onShelf(shelf) }) }
            }
        }
    }
}

/** [group] keeps the keys apart when an album is on the screen more than once. */
private fun TransformingLazyColumnScope.albumRows(
    client: SubsonicClient,
    albums: List<Album>,
    group: String,
    onAlbum: (id: String) -> Unit,
) {
    items(albums.distinctBy { it.id }, key = { "$group/${it.id}" }) { album ->
        LibraryRow(
            title = album.name,
            subtitle = album.artist,
            coverUrl = album.coverArt?.let { client.coverArtUrl(it) },
            onClick = { onAlbum(album.id) },
        )
    }
}

private fun TransformingLazyColumnScope.artistRows(
    client: SubsonicClient,
    artists: List<Artist>,
    onArtist: (id: String) -> Unit,
) {
    items(artists.distinctBy { it.id }, key = { "artist/${it.id}" }) { artist ->
        LibraryRow(
            title = artist.name,
            subtitle = artist.albumCount?.let { if (it == 1) "1 album" else "$it album" },
            coverUrl = artist.coverArt?.let { client.coverArtUrl(it) },
            onClick = { onArtist(artist.id) },
        )
    }
}

@Composable
fun LibraryScreen(
    onPlaylists: () -> Unit,
    onArtists: () -> Unit,
    onAlbums: () -> Unit,
    onStarred: () -> Unit,
) {
    ListScreen("Libreria") {
        item { ActionRow(Glyph.Queue, "Playlist", onPlaylists) }
        item { ActionRow(Glyph.Heart, "Preferiti", onStarred) }
        item { ActionRow(Glyph.Person, "Artisti", onArtists) }
        item { ActionRow(Glyph.Vinyl, "Album", onAlbums) }
    }
}

@Composable
fun AlbumsScreen(client: SubsonicClient, shelf: Shelf, onAlbum: (id: String) -> Unit) {
    val albums by shelf(client, shelf)
    ListScreen(shelf.title) {
        whenLoaded(albums) {
            if (it.isEmpty()) item { Message("Nessun album") }
            albumRows(client, it, "all", onAlbum)
        }
    }
}

@Composable
fun PlaylistsScreen(client: SubsonicClient, onPlaylist: (id: String) -> Unit) {
    val state by load(client, "playlists") { playlists() }
    ListScreen("Playlist") {
        whenLoaded(state) { list ->
            if (list.isEmpty()) item { Message("Nessuna playlist") }
            items(list, key = { it.id }) { playlist ->
                LibraryRow(
                    title = playlist.name,
                    subtitle = playlist.songCount?.let(::songs),
                    coverUrl = playlist.coverArt?.let { client.coverArtUrl(it) },
                    onClick = { onPlaylist(playlist.id) },
                )
            }
        }
    }
}

private fun songs(count: Int) = if (count == 1) "1 brano" else "$count brani"

@Composable
fun ArtistsScreen(client: SubsonicClient, onArtist: (id: String) -> Unit) {
    val state by load(client, "artists") { artists() }
    ListScreen("Artisti") {
        whenLoaded(state) {
            if (it.isEmpty()) item { Message("Nessun artista") }
            artistRows(client, it, onArtist)
        }
    }
}

@Composable
fun ArtistScreen(client: SubsonicClient, artistId: String, onAlbum: (id: String) -> Unit) {
    val state by load(client, "artist/$artistId") { artist(artistId) }
    ListScreen((state as? Loaded.Ok)?.value?.name) {
        whenLoaded(state) {
            if (it.album.isEmpty()) item { Message("Nessun album") }
            albumRows(client, it.album, "artist", onAlbum)
        }
    }
}

@Composable
fun AlbumScreen(client: SubsonicClient, albumId: String, player: PlaybackSource, onPlay: OnPlay) {
    val state by load(client, "album/$albumId") {
        album(albumId).let { it.artist to SongList(SongList.Kind.Album, it.id, it.name, it.song) }
    }
    SongListScreen(state, player, onPlay)
}

@Composable
fun PlaylistScreen(client: SubsonicClient, playlistId: String, player: PlaybackSource, onPlay: OnPlay) {
    val state by load(client, "playlist/$playlistId") {
        playlist(playlistId).let { "Playlist" to SongList(SongList.Kind.Playlist, it.id, it.name, it.entry) }
    }
    SongListScreen(state, player, onPlay)
}

@Composable
fun StarredScreen(client: SubsonicClient, player: PlaybackSource, onPlay: OnPlay) {
    val state by load(client, "starred") {
        "Libreria" to SongList(SongList.Kind.Starred, "starred", "Preferiti", starredSongs())
    }
    SongListScreen(state, player, onPlay)
}

/** Songs to play from any of them, in order or dealt. They come with the line above their name. */
@Composable
private fun SongListScreen(state: Loaded<Pair<String?, SongList>>, player: PlaybackSource, onPlay: OnPlay) {
    val now by player.state.collectAsStateWithLifecycle()
    ListScreen(title = null) {
        whenLoaded(state) { (overline, list) ->
            item {
                // Top of the circle: keep a long artist name off the curved edge.
                Column(Modifier.fillMaxWidth().padding(horizontal = Spacing.sm), horizontalAlignment = Alignment.CenterHorizontally) {
                    Overline(overline ?: "Album", null)
                    Text(
                        list.name,
                        style = Resonus.theme.type.trackTitle,
                        color = ResonusColors.Text,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (list.songs.isEmpty()) {
                item { Message("Nessun brano") }
                return@whenLoaded
            }
            item {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(Spacing.xs, Alignment.CenterHorizontally),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    PlayButton(
                        playing = false,
                        buffering = false,
                        onClick = { onPlay(list, 0, false) },
                        onLongClick = {},
                    )
                    IconTarget(Glyph.Shuffle, Sizes.iconControl, "Riproduci in ordine casuale", { onPlay(list, 0, true) })
                }
            }
            items(list.songs.size) { index ->
                val song = list.songs[index]
                LibraryRow(
                    title = song.title,
                    subtitle = song.artist,
                    coverUrl = null,
                    onClick = { onPlay(list, index, false) },
                    playing = song.id == now.songId,
                    dim = song.unavailable,
                )
            }
        }
    }
}

private const val QUERY = "query"

/** Opens on the system's own input, voice or keyboard, and lists what comes of it. */
@Composable
fun SearchScreen(
    client: SubsonicClient,
    onArtist: (id: String) -> Unit,
    onAlbum: (id: String) -> Unit,
    onPlay: OnPlay,
) {
    var query by rememberSaveable { mutableStateOf("") }
    var asked by rememberSaveable { mutableStateOf(false) }
    var noInput by rememberSaveable { mutableStateOf(false) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val typed = result.data
            ?.takeIf { result.resultCode == Activity.RESULT_OK }
            ?.let { RemoteInput.getResultsFromIntent(it) }
            ?.getCharSequence(QUERY)?.toString()?.trim()
        if (!typed.isNullOrEmpty()) query = typed
    }
    val ask: () -> Unit = {
        val intent = RemoteInputIntentHelper.createActionRemoteInputIntent()
        RemoteInputIntentHelper.putRemoteInputsExtra(
            intent,
            listOf(RemoteInput.Builder(QUERY).setLabel("Artisti, album, brani").build()),
        )
        try {
            launcher.launch(intent)
        } catch (e: ActivityNotFoundException) {
            noInput = true
        }
    }
    LaunchedEffect(Unit) {
        if (!asked) {
            asked = true
            ask()
        }
    }

    val found = if (query.isEmpty()) null else load(client, "search/$query") { search(query) }.value
    ListScreen("Cerca") {
        item {
            ActionRow(
                Glyph.Search,
                query.ifEmpty { "Cosa cerchi?" },
                onClick = ask,
                subtitle = if (query.isEmpty()) null else "Tocca per cambiare",
            )
        }
        if (noInput) item { Message("Tastiera non disponibile") }
        if (found != null) {
            whenLoaded(found) { result ->
                if (result.isEmpty) item { Message("Nessun risultato") }
                if (result.artist.isNotEmpty()) {
                    item { SectionTitle("Artisti") }
                    artistRows(client, result.artist, onArtist)
                }
                if (result.album.isNotEmpty()) {
                    item { SectionTitle("Album") }
                    albumRows(client, result.album, "found", onAlbum)
                }
                if (result.song.isNotEmpty()) {
                    item { SectionTitle("Brani") }
                    items(result.song.size) { index ->
                        val song = result.song[index]
                        LibraryRow(
                            title = song.title,
                            subtitle = song.artist,
                            coverUrl = song.coverArt?.let { client.coverArtUrl(it) },
                            onClick = {
                                onPlay(SongList(SongList.Kind.Single, song.id, song.title, listOf(song)), 0, false)
                            },
                        )
                    }
                }
            }
        }
    }
}
