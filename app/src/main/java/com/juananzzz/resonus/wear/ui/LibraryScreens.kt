package com.juananzzz.resonus.wear.ui

import android.app.Activity
import android.app.RemoteInput
import android.content.ActivityNotFoundException
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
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
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.wear.compose.foundation.lazy.TransformingLazyColumnScope
import androidx.wear.compose.foundation.lazy.items
import androidx.wear.compose.material3.Text
import androidx.wear.input.RemoteInputIntentHelper
import com.juananzzz.resonus.wear.R
import com.juananzzz.resonus.wear.data.Album
import com.juananzzz.resonus.wear.data.Artist
import com.juananzzz.resonus.wear.data.MusicServer
import com.juananzzz.resonus.wear.data.SongList
import com.juananzzz.resonus.wear.playback.PlaybackSource
import com.juananzzz.resonus.wear.theme.Glyph
import com.juananzzz.resonus.wear.theme.Resonus
import com.juananzzz.resonus.wear.theme.ResonusColors
import com.juananzzz.resonus.wear.theme.Sizes
import com.juananzzz.resonus.wear.theme.Spacing

typealias OnPlay = (list: SongList, index: Int, shuffled: Boolean) -> Unit

/** A list of albums, by the name `getAlbumList2` has for it. */
enum class Shelf(val type: String, @StringRes val title: Int) {
    Recent("recent", R.string.recently_played),
    Frequent("frequent", R.string.most_played),
    Newest("newest", R.string.recently_added),
    Random("random", R.string.random),
    All("alphabeticalByName", R.string.albums);

    companion object {
        /** The ones on Home, in order. */
        val home = listOf(Recent, Frequent, Newest, Random)

        fun of(type: String) = entries.firstOrNull { it.type == type } ?: All
    }
}

private const val ON_HOME = 3
private const val SHELF_SIZE = 30

@Composable
private fun shelf(client: MusicServer, shelf: Shelf) =
    // Random ones asked again would change under the finger.
    load(client, "albums/${shelf.type}", refresh = shelf != Shelf.Random) {
        if (shelf == Shelf.All) allAlbums() else albumList(shelf.type, SHELF_SIZE)
    }

@Composable
fun HomeScreen(
    client: MusicServer,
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
        now.notice?.let { item { Message(stringResource(it)) } }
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
        item { ActionRow(Glyph.Search, stringResource(R.string.search), onSearch) }
        item { ActionRow(Glyph.Books, stringResource(R.string.library), onLibrary) }

        val failed = shelves.map { it.second }.filterIsInstance<Loaded.Failed>()
        if (failed.size == shelves.size) {
            // The same server, down once and not four times.
            item { Message(failed.first()) }
        } else if (shelves.all { it.second is Loaded.Loading }) {
            item { Message(stringResource(R.string.loading)) }
        }
        shelves.forEach { (shelf, state) ->
            val albums = (state as? Loaded.Ok)?.value.orEmpty()
            if (albums.isEmpty()) return@forEach
            item { SectionTitle(stringResource(shelf.title)) }
            albumRows(client, albums.take(ON_HOME), shelf.type, onAlbum)
            if (albums.size > ON_HOME) {
                item { LibraryRow(stringResource(R.string.show_all), null, null, onClick = { onShelf(shelf) }) }
            }
        }
    }
}

/** [group] keeps the keys apart when an album is on the screen more than once. */
private fun TransformingLazyColumnScope.albumRows(
    client: MusicServer,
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
    client: MusicServer,
    artists: List<Artist>,
    onArtist: (id: String) -> Unit,
) {
    items(artists.distinctBy { it.id }, key = { "artist/${it.id}" }) { artist ->
        LibraryRow(
            title = artist.name,
            subtitle = artist.albumCount?.let { pluralStringResource(R.plurals.album_count, it, it) },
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
    ListScreen(stringResource(R.string.library)) {
        item { ActionRow(Glyph.Queue, stringResource(R.string.playlists), onPlaylists) }
        item { ActionRow(Glyph.Heart, stringResource(R.string.favorites), onStarred) }
        item { ActionRow(Glyph.Person, stringResource(R.string.artists), onArtists) }
        item { ActionRow(Glyph.Vinyl, stringResource(R.string.albums), onAlbums) }
    }
}

@Composable
fun AlbumsScreen(client: MusicServer, shelf: Shelf, onAlbum: (id: String) -> Unit) {
    val albums by shelf(client, shelf)
    ListScreen(stringResource(shelf.title)) {
        whenLoaded(albums) {
            if (it.isEmpty()) item { Message(stringResource(R.string.no_albums)) }
            albumRows(client, it, "all", onAlbum)
        }
    }
}

@Composable
fun PlaylistsScreen(client: MusicServer, onPlaylist: (id: String) -> Unit) {
    val state by load(client, "playlists") { playlists() }
    ListScreen(stringResource(R.string.playlists)) {
        whenLoaded(state) { list ->
            if (list.isEmpty()) item { Message(stringResource(R.string.no_playlists)) }
            items(list, key = { it.id }) { playlist ->
                LibraryRow(
                    title = playlist.name,
                    subtitle = playlist.songCount?.let { pluralStringResource(R.plurals.song_count, it, it) },
                    coverUrl = playlist.coverArt?.let { client.coverArtUrl(it) },
                    onClick = { onPlaylist(playlist.id) },
                )
            }
        }
    }
}

@Composable
fun ArtistsScreen(client: MusicServer, onArtist: (id: String) -> Unit) {
    val state by load(client, "artists") { artists() }
    ListScreen(stringResource(R.string.artists)) {
        whenLoaded(state) {
            if (it.isEmpty()) item { Message(stringResource(R.string.no_artists)) }
            artistRows(client, it, onArtist)
        }
    }
}

@Composable
fun ArtistScreen(client: MusicServer, artistId: String, onAlbum: (id: String) -> Unit) {
    val state by load(client, "artist/$artistId") { artist(artistId) }
    ListScreen((state as? Loaded.Ok)?.value?.name) {
        whenLoaded(state) {
            if (it.album.isEmpty()) item { Message(stringResource(R.string.no_albums)) }
            albumRows(client, it.album, "artist", onAlbum)
        }
    }
}

@Composable
fun AlbumScreen(client: MusicServer, albumId: String, player: PlaybackSource, onPlay: OnPlay) {
    val state by load(client, "album/$albumId") {
        album(albumId).let { it.artist to SongList(SongList.Kind.Album, it.id, it.name, it.song) }
    }
    SongListScreen(state, player, onPlay)
}

@Composable
fun PlaylistScreen(client: MusicServer, playlistId: String, player: PlaybackSource, onPlay: OnPlay) {
    val state by load(client, "playlist/$playlistId") {
        playlist(playlistId).let { null to SongList(SongList.Kind.Playlist, it.id, it.name, it.entry) }
    }
    SongListScreen(state, player, onPlay, overline = stringResource(R.string.playlist))
}

@Composable
fun StarredScreen(client: MusicServer, player: PlaybackSource, onPlay: OnPlay) {
    val state by load(client, "starred") {
        // Named below: what is loaded is kept, and would outlive a change of language.
        null to SongList(SongList.Kind.Starred, "starred", "", starredSongs())
    }
    SongListScreen(
        state,
        player,
        onPlay,
        overline = stringResource(R.string.library),
        name = stringResource(R.string.favorites),
    )
}

/**
 * Songs to play from any of them, in order or dealt. They may come with the
 * line above their name, in place of [overline]; [name] goes before their own.
 */
@Composable
private fun SongListScreen(
    state: Loaded<Pair<String?, SongList>>,
    player: PlaybackSource,
    onPlay: OnPlay,
    overline: String = stringResource(R.string.album),
    name: String? = null,
) {
    val now by player.state.collectAsStateWithLifecycle()
    ListScreen(title = null) {
        whenLoaded(state) { (above, list) ->
            item {
                // Top of the circle: keep a long artist name off the curved edge.
                Column(Modifier.fillMaxWidth().padding(horizontal = Spacing.sm), horizontalAlignment = Alignment.CenterHorizontally) {
                    Overline(above ?: overline, null)
                    Text(
                        name ?: list.name,
                        style = Resonus.theme.type.trackTitle,
                        color = ResonusColors.Text,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (list.songs.isEmpty()) {
                item { Message(stringResource(R.string.no_songs)) }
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
                    IconTarget(Glyph.Shuffle, Sizes.iconControl, stringResource(R.string.play_shuffled), { onPlay(list, 0, true) })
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
    client: MusicServer,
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
    val label = stringResource(R.string.search_label)
    val ask: () -> Unit = {
        val intent = RemoteInputIntentHelper.createActionRemoteInputIntent()
        RemoteInputIntentHelper.putRemoteInputsExtra(
            intent,
            listOf(RemoteInput.Builder(QUERY).setLabel(label).build()),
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
    ListScreen(stringResource(R.string.search)) {
        item {
            ActionRow(
                Glyph.Search,
                query.ifEmpty { stringResource(R.string.search_prompt) },
                onClick = ask,
                subtitle = if (query.isEmpty()) null else stringResource(R.string.search_change),
            )
        }
        if (noInput) item { Message(stringResource(R.string.no_keyboard)) }
        if (found != null) {
            whenLoaded(found) { result ->
                if (result.isEmpty) item { Message(stringResource(R.string.no_results)) }
                if (result.artist.isNotEmpty()) {
                    item { SectionTitle(stringResource(R.string.artists)) }
                    artistRows(client, result.artist, onArtist)
                }
                if (result.album.isNotEmpty()) {
                    item { SectionTitle(stringResource(R.string.albums)) }
                    albumRows(client, result.album, "found", onAlbum)
                }
                if (result.song.isNotEmpty()) {
                    item { SectionTitle(stringResource(R.string.songs)) }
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
