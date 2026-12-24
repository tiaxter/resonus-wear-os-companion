package com.juananzzz.resonus.wear.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.wear.compose.material3.AppScaffold
import androidx.wear.compose.navigation.SwipeDismissableNavHost
import androidx.wear.compose.navigation.composable
import androidx.wear.compose.navigation.rememberSwipeDismissableNavController
import com.juananzzz.resonus.wear.data.SubsonicClient
import com.juananzzz.resonus.wear.playback.PlaybackSource
import com.juananzzz.resonus.wear.sync.ServerAuth
import kotlinx.coroutines.flow.StateFlow

@Composable
fun ResonusWearNav(
    server: ServerAuth?,
    watch: PlaybackSource,
    phone: PlaybackSource,
    onPhone: StateFlow<Boolean>,
    onSource: (phone: Boolean) -> Unit,
) {
    AppScaffold {
        if (server == null) {
            SetupScreen()
            return@AppScaffold
        }
        // The screens below must read what changes as state, inside their own
        // content: a plain value captured here can stay the one the graph was
        // built with, and the switch then looks dead.
        val client by rememberUpdatedState(remember(server) { SubsonicClient(server) })
        val remote by onPhone.collectAsStateWithLifecycle()
        val nav = rememberSwipeDismissableNavController()
        SwipeDismissableNavHost(navController = nav, startDestination = "library") {
            composable("library") {
                LibraryScreen(
                    client = client,
                    player = if (remote) phone else watch,
                    onPhone = remote,
                    onSource = onSource,
                    onAlbum = { nav.navigate("album/${it.id}") },
                    onNowPlaying = { nav.navigate("player") },
                )
            }
            composable("album/{id}") { entry ->
                AlbumScreen(
                    client = client,
                    albumId = entry.arguments?.getString("id").orEmpty(),
                    player = if (remote) phone else watch,
                    onPlay = { nav.navigate("player") },
                )
            }
            composable("player") {
                PlayerScreen(if (remote) phone else watch, remote)
            }
        }
    }
}
