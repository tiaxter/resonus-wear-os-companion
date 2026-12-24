package com.juananzzz.resonus.wear.playback

import android.content.ComponentName
import android.content.Context
import android.media.AudioManager
import android.net.Uri
import android.os.Bundle
import androidx.annotation.StringRes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.juananzzz.resonus.wear.R
import com.juananzzz.resonus.wear.data.MusicServer
import com.juananzzz.resonus.wear.data.Song
import com.juananzzz.resonus.wear.data.SongList
import com.juananzzz.resonus.wear.sync.QueueItem
import kotlin.math.roundToInt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.guava.await
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

enum class Repeat { Off, One, All }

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
    @param:StringRes val notice: Int? = null,
    /** The ids are null for what is not in the library, such as a radio station. */
    val songId: String? = null,
    val albumId: String? = null,
    val artistId: String? = null,
    /** Null while it is not known, or where a heart makes no sense. */
    val favorite: Boolean? = null,
    val shuffle: Boolean = false,
    val repeat: Repeat = Repeat.Off,
    /** 0 to 1. Null if whoever plays does not say. */
    val volume: Float? = null,
    /** When the sleep timer pauses it, epoch ms. */
    val sleepEndsAt: Long? = null,
    val sleepAtSongEnd: Boolean = false,
) {
    val progress: Float
        get() = if (durationMs > 0) (positionMs.toFloat() / durationMs).coerceIn(0f, 1f) else 0f
}

/**
 * Standalone mode: the UI's handle on [PlaybackService], through a
 * MediaController. [PhonePlayer] is the same for the phone, and the screens
 * do not know the difference. [client] is the server as it is now, for what
 * is asked about the current song.
 */
class PlayerConnection(
    private val context: Context,
    private val scope: CoroutineScope,
    private val client: () -> MusicServer?,
) : PlaybackSource {
    private val audio = context.getSystemService(AudioManager::class.java)
    private var controller: MediaController? = null
    private var connecting: kotlinx.coroutines.Job? = null
    private val _state = MutableStateFlow(NowPlaying())
    override val state: StateFlow<NowPlaying> = _state.asStateFlow()

    private val _queue = MutableStateFlow<List<QueueItem>?>(null)
    override val queue: StateFlow<List<QueueItem>?> = _queue.asStateFlow()

    private val _problems = MutableSharedFlow<Int>(extraBufferCapacity = 1)
    override val problems: SharedFlow<Int> = _problems.asSharedFlow()

    /** The song [favorite] is about, asked of the server as it comes on. */
    private var favoriteOf: String? = null
    private var favorite: Boolean? = null

    private val listener = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) {
            publish(player)
            if (events.containsAny(
                    Player.EVENT_TIMELINE_CHANGED,
                    Player.EVENT_MEDIA_ITEM_TRANSITION,
                    Player.EVENT_SHUFFLE_MODE_ENABLED_CHANGED,
                )
            ) {
                refreshQueue()
            }
        }
    }

    fun connect() {
        if (controller != null || connecting?.isActive == true) return
        connecting = scope.launch {
            val token = SessionToken(context, ComponentName(context, PlaybackService::class.java))
            val c = MediaController.Builder(context, token).buildAsync().await()
            controller = c
            c.addListener(listener)
            // The heart may have been pressed elsewhere since.
            favoriteOf = null
            publish(c)
            refreshQueue()
            launch { SleepTimer.state.collect { if (controller === c) publish(c) } }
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

    override fun play(client: MusicServer, list: SongList, startIndex: Int, shuffled: Boolean) {
        val c = controller ?: return
        if (list.songs.isEmpty()) return
        val songs = if (shuffled) list.songs.shuffled() else list.songs
        val start = if (shuffled) 0 else startIndex
        // A list of thousands is more than the watch should carry: from the
        // chosen song on, that is.
        val from = if (songs.size > MAX_QUEUE) start else 0
        c.setMediaItems(songs.drop(from).take(MAX_QUEUE).map { mediaItem(client, it) }, start - from, 0L)
        c.prepare()
        c.play()
        // A song on its own goes on with others like it.
        if (list.kind == SongList.Kind.Single) addSimilar(client, songs[start].id, orSay = null)
    }

    private fun mediaItem(client: MusicServer, song: Song): MediaItem =
        MediaItem.Builder()
            .setMediaId(song.id)
            .setUri(client.streamUrl(song.id))
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(song.title)
                    .setArtist(song.artist)
                    .setAlbumTitle(song.album)
                    .setArtworkUri(song.coverArt?.let { Uri.parse(client.coverArtUrl(it, 300)) })
                    .setExtras(
                        Bundle().apply {
                            putString(ALBUM_ID, song.albumId)
                            putString(ARTIST_ID, song.artistId)
                            song.duration?.let { putLong(DURATION, it * 1000L) }
                        },
                    )
                    .build(),
            )
            .build()

    /** Puts songs like the current one, [songId], in place of the rest of the queue. */
    private fun addSimilar(client: MusicServer, songId: String, @StringRes orSay: Int?) {
        scope.launch {
            val similar = quietly { client.similarSongs(songId) }.orEmpty()
            val c = controller ?: return@launch
            // Something else was put on in the meantime: that wins.
            if (c.currentMediaItem?.mediaId != songId) return@launch
            if (similar.isEmpty()) {
                orSay?.let { _problems.tryEmit(it) }
                return@launch
            }
            // Around the current item, never touching it, so it does not restart.
            val current = c.currentMediaItemIndex
            c.removeMediaItems(current + 1, c.mediaItemCount)
            c.removeMediaItems(0, current)
            c.addMediaItems(similar.map { mediaItem(client, it) })
            c.repeatMode = Player.REPEAT_MODE_OFF
        }
    }

    /** Null when it fails, which is not worth stopping for. */
    private suspend fun <T> quietly(block: suspend () -> T): T? = try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        null
    }

    override fun toggle() {
        val c = controller ?: return
        if (c.isPlaying) c.pause() else c.play()
    }

    override fun next() { controller?.seekToNextMediaItem() }
    override fun previous() { controller?.seekToPrevious() }

    override fun stopAndClear() {
        controller?.run { stop(); clearMediaItems() }
        SleepTimer.clear()
    }

    override fun toggleFavorite() {
        val id = favoriteOf ?: return
        val wanted = !(favorite ?: return)
        val server = client() ?: return
        favorite = wanted
        controller?.let(::publish)
        scope.launch {
            if (quietly { server.setStarred(id, wanted) } != null) return@launch
            if (favoriteOf == id) favorite = !wanted
            controller?.let(::publish)
            _problems.tryEmit(R.string.cannot_favorite)
        }
    }

    override fun toggleShuffle() {
        controller?.run { shuffleModeEnabled = !shuffleModeEnabled }
    }

    override fun cycleRepeat() {
        controller?.run {
            repeatMode = when (repeatMode) {
                Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ONE
                Player.REPEAT_MODE_ONE -> Player.REPEAT_MODE_ALL
                else -> Player.REPEAT_MODE_OFF
            }
        }
    }

    override fun startRadio() {
        val id = controller?.currentMediaItem?.mediaId ?: return
        addSimilar(client() ?: return, id, orSay = R.string.no_radio)
    }

    override fun setVolume(level: Float) {
        val max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        audio.setStreamVolume(AudioManager.STREAM_MUSIC, (level * max).roundToInt().coerceIn(0, max), 0)
        controller?.let(::publish)
    }

    override fun sleepIn(minutes: Int) {
        SleepTimer.state.value =
            if (minutes > 0) Sleep(endsAt = System.currentTimeMillis() + minutes * 60_000L) else Sleep()
    }

    override fun sleepAtSongEnd() {
        SleepTimer.state.value = Sleep(atSongEnd = true)
    }

    /** In the order it will play, which with shuffle on is not the order it is in. */
    override fun refreshQueue() {
        val c = controller ?: return
        val timeline = c.currentTimeline
        val items = mutableListOf<QueueItem>()
        var index = if (timeline.isEmpty) C.INDEX_UNSET else c.currentMediaItemIndex
        while (index != C.INDEX_UNSET && items.size < PlaybackSource.QUEUE_ITEMS) {
            val item = c.getMediaItemAt(index)
            val meta = item.mediaMetadata
            items += QueueItem(index, item.mediaId, meta.title?.toString().orEmpty(), meta.artist?.toString().orEmpty())
            index = timeline.getNextWindowIndex(index, Player.REPEAT_MODE_OFF, c.shuffleModeEnabled)
        }
        _queue.value = items
    }

    override fun jumpTo(item: QueueItem) {
        val c = controller ?: return
        if (item.index >= c.mediaItemCount || c.getMediaItemAt(item.index).mediaId != item.id) return
        c.seekToDefaultPosition(item.index)
        c.play()
    }

    /** Asks the server about the heart once per song. */
    private fun askFavorite(songId: String?) {
        if (songId == favoriteOf) return
        favoriteOf = songId
        favorite = null
        if (songId == null) return
        val server = client() ?: return
        scope.launch {
            val song = quietly { server.song(songId) } ?: return@launch
            // Pressed while it was being asked: the press is the newer one.
            if (favoriteOf != songId || favorite != null) return@launch
            favorite = song.starred != null
            controller?.let(::publish)
        }
    }

    private fun publish(player: Player) {
        val meta = player.mediaMetadata
        val songId = player.currentMediaItem?.mediaId
        val ids = player.currentMediaItem?.mediaMetadata?.extras
        askFavorite(songId)
        val sleep = SleepTimer.state.value
        _state.value = NowPlaying(
            title = meta.title?.toString().orEmpty(),
            artist = meta.artist?.toString().orEmpty(),
            artworkUri = meta.artworkUri,
            isPlaying = player.isPlaying,
            isBuffering = player.playbackState == Player.STATE_BUFFERING,
            hasItem = player.currentMediaItem != null,
            positionMs = player.currentPosition,
            // A song transcoded as it is sent does not say how long it is; the server did.
            durationMs = player.duration.takeIf { it != C.TIME_UNSET } ?: ids?.getLong(DURATION) ?: 0L,
            songId = songId,
            albumId = ids?.getString(ALBUM_ID),
            artistId = ids?.getString(ARTIST_ID),
            favorite = favorite,
            shuffle = player.shuffleModeEnabled,
            repeat = when (player.repeatMode) {
                Player.REPEAT_MODE_ONE -> Repeat.One
                Player.REPEAT_MODE_ALL -> Repeat.All
                else -> Repeat.Off
            },
            volume = audio.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() /
                audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC),
            sleepEndsAt = sleep.endsAt,
            sleepAtSongEnd = sleep.atSongEnd,
        )
    }

    companion object {
        private const val MAX_QUEUE = 300
        private const val ALBUM_ID = "albumId"
        private const val ARTIST_ID = "artistId"

        /** Of a song, in the extras of its metadata: ms, from the library. */
        const val DURATION = "durationMs"
    }
}
