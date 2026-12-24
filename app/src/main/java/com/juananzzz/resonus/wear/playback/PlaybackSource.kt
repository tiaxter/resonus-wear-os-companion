package com.juananzzz.resonus.wear.playback

import com.juananzzz.resonus.wear.data.Album
import com.juananzzz.resonus.wear.data.SubsonicClient
import kotlinx.coroutines.flow.StateFlow

/** Who plays: the watch itself ([PlayerConnection]) or the phone ([PhonePlayer]). */
interface PlaybackSource {
    val state: StateFlow<NowPlaying>

    fun playAlbum(client: SubsonicClient, album: Album, startIndex: Int = 0)
    fun toggle()
    fun next()
    fun previous()

    /** Long press on play, as in Resonus: stop and clear the queue. */
    fun stopAndClear()
}
