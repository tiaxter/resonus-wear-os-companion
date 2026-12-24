package com.juananzzz.resonus.wear.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.wear.compose.material3.AppScaffold
import androidx.wear.compose.navigation.SwipeDismissableNavHost
import androidx.wear.compose.navigation.composable
import androidx.wear.compose.navigation.rememberSwipeDismissableNavController
import com.juananzzz.resonus.wear.data.SubsonicClient
import com.juananzzz.resonus.wear.playback.PlaybackSource
import com.juananzzz.resonus.wear.sync.ServerAuth

@Composable
fun ResonusWearNav(server: ServerAuth?, player: PlaybackSource, onPhone: Boolean, onSource: (phone: Boolean) -> Unit) {
    AppScaffold {
        if (server == null) {
            SetupScreen()
            return@AppScaffold
        }
        val client = remember(server) { SubsonicClient(server) }
        val nav = rememberSwipeDismissableNavController()
        SwipeDismissableNavHost(navController = nav, startDestination = "library") {
            composable("library") {
                LibraryScreen(
                    client = client,
                    player = player,
                    onPhone = onPhone,
                    onSource = onSource,
                    onAlbum = { nav.navigate("album/${it.id}") },
                    onNowPlaying = { nav.navigate("player") },
                )
            }
            composable("album/{id}") { entry ->
                AlbumScreen(
                    client = client,
                    albumId = entry.arguments?.getString("id").orEmpty(),
                    player = player,
                    onPlay = { nav.navigate("player") },
                )
            }
            composable("player") {
                PlayerScreen(player, onPhone)
            }
        }
    }
}
