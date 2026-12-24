package com.juananzzz.resonus.wear.playback

import com.juananzzz.resonus.wear.data.SongList
import com.juananzzz.resonus.wear.data.SubsonicClient
import com.juananzzz.resonus.wear.sync.QueueItem
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow

/** Who plays: the watch itself ([PlayerConnection]) or the phone ([PhonePlayer]). */
interface PlaybackSource {
    val state: StateFlow<NowPlaying>

    /** From the current song on. Null until it is known: see [refreshQueue]. */
    val queue: StateFlow<List<QueueItem>?>

    /** Things that went wrong and that nothing on screen would tell. */
    val problems: SharedFlow<String>

    /** [shuffled] deals the list once, and leaves the shuffle mode as it is. */
    fun play(client: SubsonicClient, list: SongList, startIndex: Int = 0, shuffled: Boolean = false)
    fun toggle()
    fun next()
    fun previous()

    /** Long press on play, as in Resonus: stop and clear the queue. */
    fun stopAndClear()

    fun toggleFavorite()
    fun toggleShuffle()

    /** Off, this song, the whole queue: Resonus' order. */
    fun cycleRepeat()

    /** Songs like the current one take the place of the rest of the queue. */
    fun startRadio()

    /** 0 to 1, of whoever plays. */
    fun setVolume(level: Float)

    /** Pauses in [minutes]; 0 calls the timer off. */
    fun sleepIn(minutes: Int)
    fun sleepAtSongEnd()

    fun refreshQueue()
    fun jumpTo(item: QueueItem)

    companion object {
        const val NO_RADIO = "Nessun brano simile trovato"
        const val CANNOT_PLAY = "Riproduzione non riuscita"
        const val CANNOT_FAVORITE = "Preferiti non aggiornati"

        /** As much of the queue as anyone scrolls through on a wrist. */
        const val QUEUE_ITEMS = 50
    }
}
