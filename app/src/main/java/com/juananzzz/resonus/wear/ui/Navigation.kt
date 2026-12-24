package com.juananzzz.resonus.wear.ui

import android.net.Uri
import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavBackStackEntry
import androidx.wear.compose.material3.AppScaffold
import androidx.wear.compose.navigation.SwipeDismissableNavHost
import androidx.wear.compose.navigation.composable
import androidx.wear.compose.navigation.rememberSwipeDismissableNavController
import com.juananzzz.resonus.wear.data.MusicServer
import com.juananzzz.resonus.wear.data.SongList
import com.juananzzz.resonus.wear.playback.PlaybackSource
import com.juananzzz.resonus.wear.sync.ServerAuth
import kotlinx.coroutines.flow.StateFlow

private const val HOME = "home"
private const val PLAYER = "player"

/** The `{id}` of the route. Not called `id`: the entry has one of its own, which would win. */
private val NavBackStackEntry.argId get() = arguments?.getString("id").orEmpty()

@Composable
fun ResonusWearNav(
    client: MusicServer?,
    account: StateFlow<ServerAuth?>,
    watch: PlaybackSource,
    phone: PlaybackSource,
    onPhone: StateFlow<Boolean>,
    onSource: (phone: Boolean) -> Unit,
) {
    AppScaffold {
        if (client == null) {
            SetupScreen()
            return@AppScaffold
        }
        // The screens below must read what changes as state, inside their own
        // content: a plain value captured here can stay the one the graph was
        // built with, and the switch then looks dead.
        val server by rememberUpdatedState(client)
        val remote by onPhone.collectAsStateWithLifecycle()
        val player by rememberUpdatedState(if (remote) phone else watch)

        val context = LocalContext.current
        LaunchedEffect(player) {
            player.problems.collect { Toast.makeText(context, it, Toast.LENGTH_SHORT).show() }
        }

        val nav = rememberSwipeDismissableNavController()
        // Another account: the pages open are about things it does not have.
        LaunchedEffect(nav) {
            var before = account.value
            account.collect { now ->
                if (before?.isSameAccount(now) == false) nav.popBackStack(HOME, inclusive = false)
                before = now
            }
        }
        fun go(route: String) = nav.navigate(route) { launchSingleTop = true }
        fun go(route: String, id: String) = go("$route/${Uri.encode(id)}")
        fun play(list: SongList, index: Int, shuffled: Boolean) {
            player.play(server, list, index, shuffled)
            go(PLAYER)
        }

        SwipeDismissableNavHost(navController = nav, startDestination = HOME) {
            composable(HOME) {
                HomeScreen(
                    client = server,
                    player = player,
                    onPhone = remote,
                    onSource = onSource,
                    onNowPlaying = { go(PLAYER) },
                    onSearch = { go("search") },
                    onLibrary = { go("library") },
                    onAlbum = { go("album", it) },
                    onShelf = { go("albums", it.type) },
                )
            }
            composable("library") {
                LibraryScreen(
                    onPlaylists = { go("playlists") },
                    onArtists = { go("artists") },
                    onAlbums = { go("albums", Shelf.All.type) },
                    onStarred = { go("starred") },
                )
            }
            composable("search") {
                SearchScreen(
                    client = server,
                    onArtist = { go("artist", it) },
                    onAlbum = { go("album", it) },
                    onPlay = ::play,
                )
            }
            composable("albums/{id}") { entry ->
                AlbumsScreen(server, Shelf.of(entry.argId), onAlbum = { go("album", it) })
            }
            composable("playlists") {
                PlaylistsScreen(server, onPlaylist = { go("playlist", it) })
            }
            composable("artists") {
                ArtistsScreen(server, onArtist = { go("artist", it) })
            }
            composable("artist/{id}") { entry ->
                ArtistScreen(server, entry.argId, onAlbum = { go("album", it) })
            }
            composable("album/{id}") { entry ->
                AlbumScreen(server, entry.argId, player, ::play)
            }
            composable("playlist/{id}") { entry ->
                PlaylistScreen(server, entry.argId, player, ::play)
            }
            composable("starred") {
                StarredScreen(server, player, ::play)
            }
            composable(PLAYER) {
                PlayerScreen(
                    player = player,
                    onPhone = remote,
                    onMenu = { go("menu") },
                    onCover = { go("cover") },
                    onHome = { nav.popBackStack(HOME, inclusive = false) },
                )
            }
            composable("cover") {
                CoverScreen(player, onClose = { nav.popBackStack(PLAYER, inclusive = false) })
            }
            composable("menu") {
                MenuScreen(
                    player = player,
                    onQueue = { go("queue") },
                    onSleep = { go("sleep") },
                    onAlbum = { go("album", it) },
                    onArtist = { go("artist", it) },
                    onDone = { nav.popBackStack(PLAYER, inclusive = false) },
                )
            }
            composable("queue") {
                QueueScreen(player)
            }
            composable("sleep") {
                SleepScreen(player, onDone = { nav.popBackStack("menu", inclusive = false) })
            }
        }
    }
}
