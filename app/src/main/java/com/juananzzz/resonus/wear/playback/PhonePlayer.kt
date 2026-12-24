package com.juananzzz.resonus.wear.playback

import android.content.Context
import android.net.Uri
import android.os.SystemClock
import com.google.android.gms.wearable.MessageClient
import com.google.android.gms.wearable.Wearable
import com.juananzzz.resonus.wear.data.Album
import com.juananzzz.resonus.wear.data.SubsonicClient
import com.juananzzz.resonus.wear.sync.PhoneCommand
import com.juananzzz.resonus.wear.sync.PhoneNow
import com.juananzzz.resonus.wear.sync.SyncProtocol
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.serialization.json.Json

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

    /** The phone's last word, and when it came: the position walks on from there. */
    private var heard: PhoneNow? = null
    private var heardAt = 0L

    private val listener = MessageClient.OnMessageReceivedListener { event ->
        if (event.path != SyncProtocol.PATH_NOW) return@OnMessageReceivedListener
        val now = runCatching { json.decodeFromString(PhoneNow.serializer(), String(event.data)) }.getOrNull()
            ?: return@OnMessageReceivedListener
        heard = now
        heardAt = SystemClock.elapsedRealtime()
        publish()
    }

    /** Follows the phone until cancelled: while the app is on screen in remote mode. */
    suspend fun listen() {
        _state.value = NowPlaying(notice = CONNECTING)
        heard = null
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
                    deliver(PhoneCommand("hello"))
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

    override fun playAlbum(client: SubsonicClient, album: Album, startIndex: Int) =
        press(PhoneCommand("playAlbum", albumId = album.id, songId = album.song.getOrNull(startIndex)?.id))

    override fun toggle() = press(PhoneCommand("toggle"))
    override fun next() = press(PhoneCommand("next"))
    override fun previous() = press(PhoneCommand("previous"))
    override fun stopAndClear() = press(PhoneCommand("stop"))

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
            artworkUri = now.artworkUrl?.let(Uri::parse),
            isPlaying = now.playing,
            isBuffering = now.buffering,
            hasItem = true,
            positionMs = now.positionMs + walked,
            durationMs = now.durationMs,
        )
    }

    private companion object {
        /** Well under the minute after which the phone stops talking to us. */
        const val HELLO_EVERY_MS = 15_000L
        const val ANSWER_MS = 5_000L

        const val CONNECTING = "Mi collego al telefono…"
        const val CLOSED = "Apri Resonus sul telefono"
        const val UNREACHABLE = "Resonus sul telefono non risponde"
    }
}
