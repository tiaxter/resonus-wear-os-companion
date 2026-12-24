package com.juananzzz.resonus.wear.playback

import android.content.ComponentName
import android.content.Context
import android.net.Uri
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.juananzzz.resonus.wear.data.Album
import com.juananzzz.resonus.wear.data.SubsonicClient
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.guava.await
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/** What the player screen draws. */
data class NowPlaying(
    val title: String = "",
    val artist: String = "",
    val artworkUri: Uri? = null,
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val hasItem: Boolean = false,
    val positionMs: Long = 0,
    val durationMs: Long = 0,
    /** Why there is nothing to show or press, when it is not just silence. */
    val notice: String? = null,
) {
    val progress: Float
        get() = if (durationMs > 0) (positionMs.toFloat() / durationMs).coerceIn(0f, 1f) else 0f
}

/**
 * Standalone mode: the UI's handle on [PlaybackService], through a
 * MediaController. [PhonePlayer] is the same for the phone, and the screens
 * do not know the difference.
 */
class PlayerConnection(private val context: Context, private val scope: CoroutineScope) : PlaybackSource {
    private var controller: MediaController? = null
    private var connecting: kotlinx.coroutines.Job? = null
    private val _state = MutableStateFlow(NowPlaying())
    override val state: StateFlow<NowPlaying> = _state.asStateFlow()

    private val listener = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) = publish(player)
    }

    fun connect() {
        if (controller != null || connecting?.isActive == true) return
        connecting = scope.launch {
            val token = SessionToken(context, ComponentName(context, PlaybackService::class.java))
            val c = MediaController.Builder(context, token).buildAsync().await()
            controller = c
            connecting = null
            c.addListener(listener)
            publish(c)
            // The position is not an event: read it while someone is looking.
            while (isActive && controller === c) {
                if (c.isPlaying) publish(c)
                delay(500)
            }
        }
    }

    fun release() {
        connecting?.cancel()
        connecting = null
        controller?.removeListener(listener)
        controller?.release()
        controller = null
    }

    override fun playAlbum(client: SubsonicClient, album: Album, startIndex: Int) {
        val c = controller ?: return
        val items = album.song.map { song ->
            MediaItem.Builder()
                .setMediaId(song.id)
                .setUri(client.streamUrl(song.id))
                .setMediaMetadata(
                    MediaMetadata.Builder()
                        .setTitle(song.title)
                        .setArtist(song.artist)
                        .setAlbumTitle(song.album)
                        .setArtworkUri(song.coverArt?.let { Uri.parse(client.coverArtUrl(it, 300)) })
                        .build(),
                )
                .build()
        }
        c.setMediaItems(items, startIndex, 0L)
        c.prepare()
        c.play()
    }

    override fun toggle() {
        val c = controller ?: return
        if (c.isPlaying) c.pause() else c.play()
    }

    override fun next() { controller?.seekToNextMediaItem() }
    override fun previous() { controller?.seekToPrevious() }

    override fun stopAndClear() {
        controller?.run { stop(); clearMediaItems() }
    }

    private fun publish(player: Player) {
        val meta = player.mediaMetadata
        _state.value = NowPlaying(
            title = meta.title?.toString().orEmpty(),
            artist = meta.artist?.toString().orEmpty(),
            artworkUri = meta.artworkUri,
            isPlaying = player.isPlaying,
            isBuffering = player.playbackState == Player.STATE_BUFFERING,
            hasItem = player.currentMediaItem != null,
            positionMs = player.currentPosition,
            durationMs = player.duration.coerceAtLeast(0),
        )
    }
}
