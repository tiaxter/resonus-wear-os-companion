package com.juananzzz.resonus.wear.playback

import kotlinx.coroutines.flow.MutableStateFlow

/** When the watch pauses by itself: at a time, at the end of the song, or neither. */
data class Sleep(val endsAt: Long? = null, val atSongEnd: Boolean = false)

/**
 * The watch's own sleep timer. It is set from the screens and carried out by
 * [PlaybackService], which outlives them and shares their process.
 */
object SleepTimer {
    val state = MutableStateFlow(Sleep())

    fun clear() {
        state.value = Sleep()
    }
}
