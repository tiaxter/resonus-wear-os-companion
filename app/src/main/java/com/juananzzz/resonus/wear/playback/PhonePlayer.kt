package com.juananzzz.resonus.wear.playback

import android.content.Context
import android.net.Uri
import android.os.SystemClock
import com.google.android.gms.wearable.MessageClient
import com.google.android.gms.wearable.Wearable
import com.juananzzz.resonus.wear.data.SongList
import com.juananzzz.resonus.wear.data.SubsonicClient
import com.juananzzz.resonus.wear.sync.PhoneCommand
import com.juananzzz.resonus.wear.sync.PhoneNow
import com.juananzzz.resonus.wear.sync.QueueItem
import com.juananzzz.resonus.wear.sync.SyncProtocol
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import java.io.File

/**
 * Remote mode: Resonus on the phone plays, the watch presses the buttons and
 * draws what the phone says is on. Nothing is sent while [listen] is not running.
 */
class PhonePlayer(context: Context, private val scope: CoroutineScope) : PlaybackSource {
    private val messages = Wearable.getMessageClient(context.applicationContext)
    private val nodes = Wearable.getNodeClient(context.applicationContext)
    private val json = Json { ignoreUnknownKeys = true }

    private val _state = MutableStateFlow(NowPlaying(notice = CONNECTING))
    override val state: StateFlow<NowPlaying> = _state.asStateFlow()

    private val _queue = MutableStateFlow<List<QueueItem>?>(null)
    override val queue: StateFlow<List<QueueItem>?> = _queue.asStateFlow()

    private val _problems = MutableSharedFlow<String>(extraBufferCapacity = 1)
    override val problems: SharedFlow<String> = _problems.asSharedFlow()

    /** The phone's last word, and when it came: the position walks on from there. */
    private var heard: PhoneNow? = null
    private var heardAt = 0L

    /** The covers the phone sent, one file each: they outlive the screen that asked. */
    private val covers = File(context.cacheDir, "phone-covers")

    private val listener = MessageClient.OnMessageReceivedListener { event ->
        if (event.path == SyncProtocol.PATH_COVER) {
            scope.launch { keepCover(event.data) }
            return@OnMessageReceivedListener
        }
        if (event.path != SyncProtocol.PATH_NOW) return@OnMessageReceivedListener
        val now = runCatching { json.decodeFromString(PhoneNow.serializer(), String(event.data)) }.getOrNull()
            ?: return@OnMessageReceivedListener
        heard = now
        heardAt = SystemClock.elapsedRealtime()
        now.queue?.let { _queue.value = it }
        when {
            now.failed == null -> {}
            now.failed == "radio" -> _problems.tryEmit(PlaybackSource.NO_RADIO)
            now.failed.startsWith("play") -> _problems.tryEmit(PlaybackSource.CANNOT_PLAY)
        }
        publish()
    }

    /** Follows the phone until cancelled: while the app is on screen in remote mode. */
    suspend fun listen() {
        _state.value = NowPlaying(notice = CONNECTING)
        heard = null
        _queue.value = null
        messages.addListener(listener)
        try {
            coroutineScope {
                launch {
                    while (true) {
                        delay(500)
                        if (heard?.playing == true) publish()
                    }
                }
                // Tells the phone someone is looking, and finds out if it is there.
                while (true) {
                    val askedAt = SystemClock.elapsedRealtime()
                    deliver(PhoneCommand("hello", cover = cover?.first))
                    delay(ANSWER_MS)
                    if (heardAt < askedAt) lost()
                    delay(HELLO_EVERY_MS - ANSWER_MS)
                }
            }
        } finally {
            messages.removeListener(listener)
            scope.launch { deliver(PhoneCommand("bye")) }
        }
    }

    override fun play(client: SubsonicClient, list: SongList, startIndex: Int, shuffled: Boolean) {
        val song = list.songs.getOrNull(startIndex)
        val start = PhoneCommand("", songId = song?.id, index = startIndex, shuffled = shuffled)
        press(
            when (list.kind) {
                SongList.Kind.Album -> start.copy(action = "playAlbum", albumId = list.id)
                SongList.Kind.Playlist -> start.copy(action = "playPlaylist", playlistId = list.id)
                SongList.Kind.Starred -> start.copy(action = "playStarred")
                // The phone finds the song in its album.
                SongList.Kind.Single -> start.copy(action = "playSong", albumId = song?.albumId)
            },
        )
    }

    override fun toggle() = press(PhoneCommand("toggle"))
    override fun next() = press(PhoneCommand("next"))
    override fun previous() = press(PhoneCommand("previous"))
    override fun stopAndClear() = press(PhoneCommand("stop"))
    override fun toggleFavorite() = press(PhoneCommand("favorite"))
    override fun toggleShuffle() = press(PhoneCommand("shuffle"))
    override fun cycleRepeat() = press(PhoneCommand("repeat"))
    override fun startRadio() = press(PhoneCommand("radio"))
    override fun setVolume(level: Float) = press(PhoneCommand("volume", level = level))
    override fun sleepIn(minutes: Int) = press(PhoneCommand("sleep", minutes = minutes))
    override fun sleepAtSongEnd() = press(PhoneCommand("sleepAtSongEnd"))
    override fun refreshQueue() = press(PhoneCommand("queue"))
    override fun jumpTo(item: QueueItem) = press(PhoneCommand("jump", index = item.index, songId = item.id))

    private fun press(command: PhoneCommand) {
        scope.launch { if (!deliver(command)) lost() }
    }

    /** False when no phone is connected. */
    private suspend fun deliver(command: PhoneCommand): Boolean = try {
        val data = json.encodeToString(PhoneCommand.serializer(), command).toByteArray()
        val phones = nodes.connectedNodes.await()
        phones.forEach { messages.sendMessage(it.id, SyncProtocol.PATH_COMMAND, data).await() }
        phones.isNotEmpty()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        false
    }

    private fun lost() {
        heard = null
        _state.value = NowPlaying(notice = UNREACHABLE)
    }

    private suspend fun keepCover(message: ByteArray) {
        val split = message.indexOf('\n'.code.toByte())
        if (split <= 0) return
        val key = String(message, 0, split)
        val uri = withContext(Dispatchers.IO) {
            runCatching {
                covers.mkdirs()
                covers.listFiles()?.sortedByDescending { it.lastModified() }?.drop(COVERS_KEPT)?.forEach { it.delete() }
                // A new name each time: under the same one the old picture could
                // still be drawn from memory.
                val file = File(covers, "${System.currentTimeMillis()}.jpg")
                file.outputStream().use { it.write(message, split + 1, message.size - split - 1) }
                Uri.fromFile(file)
            }.getOrNull()
        } ?: return
        cover = key to uri
        if (heard != null) publish()
    }

    private fun publish() {
        val now = heard ?: return
        if (now.closed || !now.active) {
            _state.value = NowPlaying(notice = if (now.closed) CLOSED else null)
            return
        }
        val walked = if (now.playing && !now.buffering) SystemClock.elapsedRealtime() - heardAt else 0
        _state.value = NowPlaying(
            title = now.title,
            artist = now.artist,
            artworkUri = if (now.coverKey != null) {
                cover?.takeIf { it.first == now.coverKey }?.second
            } else {
                now.artworkUrl?.let(Uri::parse)
            },
            isPlaying = now.playing,
            isBuffering = now.buffering,
            hasItem = true,
            positionMs = now.positionMs + walked,
            durationMs = now.durationMs,
            songId = now.songId,
            albumId = now.albumId,
            artistId = now.artistId,
            favorite = now.favorite,
            shuffle = now.shuffle,
            repeat = when (now.repeat) {
                "one" -> Repeat.One
                "all" -> Repeat.All
                else -> Repeat.Off
            },
            volume = now.volume,
            sleepEndsAt = now.sleepEndsAt,
            sleepAtSongEnd = now.sleepAtSongEnd,
        )
    }

    private companion object {
        const val COVERS_KEPT = 10

        /** The last cover that came, by its key. It outlives the activity. */
        var cover: Pair<String, Uri>? = null

        /** Well under the minute after which the phone stops talking to us. */
        const val HELLO_EVERY_MS = 15_000L
        const val ANSWER_MS = 5_000L

        const val CONNECTING = "Mi collego al telefono…"
        const val CLOSED = "Apri Resonus sul telefono"
        const val UNREACHABLE = "Resonus sul telefono non risponde"
    }
}
