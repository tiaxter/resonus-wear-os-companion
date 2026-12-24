package com.juananzzz.resonus.wear.e2e

import android.os.SystemClock
import com.google.android.gms.wearable.MessageClient
import com.google.android.gms.wearable.MessageEvent
import com.juananzzz.resonus.wear.data.Song
import com.juananzzz.resonus.wear.sync.PhoneCommand
import com.juananzzz.resonus.wear.sync.PhoneLink
import com.juananzzz.resonus.wear.sync.PhoneNow
import com.juananzzz.resonus.wear.sync.QueueItem
import com.juananzzz.resonus.wear.sync.SyncProtocol
import kotlinx.serialization.json.Json
import java.util.concurrent.CopyOnWriteArraySet

/**
 * Resonus on a phone, in the middle of [songs]. It knows only what moves the
 * queue; to any other command it answers with what is on.
 */
class FakePhone(private val songs: List<Song>, private val cover: (albumId: String) -> ByteArray) : PhoneLink {
    private val listeners = CopyOnWriteArraySet<MessageClient.OnMessageReceivedListener>()
    private var current = 0
    private var playing = true
    private var position = 60_000L
    private var since = SystemClock.elapsedRealtime()

    override fun addListener(listener: MessageClient.OnMessageReceivedListener) {
        listeners += listener
    }

    override fun removeListener(listener: MessageClient.OnMessageReceivedListener) {
        listeners -= listener
    }

    override suspend fun send(command: ByteArray): Boolean {
        val asked = Json.decodeFromString(PhoneCommand.serializer(), String(command))
        when (asked.action) {
            "toggle" -> {
                position = now()
                since = SystemClock.elapsedRealtime()
                playing = !playing
            }
            "next" -> goTo(current + 1)
            "previous" -> goTo(current - 1)
            "jump" -> goTo(asked.index ?: current)
        }
        val song = songs[current]
        val key = song.albumId.orEmpty()
        val answer = PhoneNow(
            active = true,
            title = song.title,
            artist = song.artist.orEmpty(),
            coverKey = key,
            playing = playing,
            positionMs = now(),
            durationMs = (song.duration ?: 0) * 1000L,
            songId = song.id,
            albumId = song.albumId,
            artistId = song.artistId,
            favorite = false,
            queue = if (asked.action == "queue") {
                songs.drop(current).mapIndexed { i, it -> QueueItem(current + i, it.id, it.title, it.artist.orEmpty()) }
            } else {
                null
            },
        )
        say(SyncProtocol.PATH_NOW, Json.encodeToString(PhoneNow.serializer(), answer).toByteArray())
        if (asked.action != "queue" && asked.cover != key) {
            say(SyncProtocol.PATH_COVER, "$key\n".toByteArray() + cover(key))
        }
        return true
    }

    private fun now() = if (playing) position + SystemClock.elapsedRealtime() - since else position

    private fun goTo(index: Int) {
        current = index.coerceIn(songs.indices)
        position = 0
        since = SystemClock.elapsedRealtime()
    }

    private fun say(where: String, what: ByteArray) {
        val message = object : MessageEvent {
            override fun getRequestId(): Int = 0
            override fun getPath(): String = where
            override fun getData(): ByteArray = what
            override fun getSourceNodeId(): String = "e2e"
        }
        listeners.forEach { it.onMessageReceived(message) }
    }
}
