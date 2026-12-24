package com.juananzzz.resonus.wear.sync

import kotlinx.serialization.Serializable

/** What the phone's theme says, reduced to what a true-black watch can use. */
@Serializable
data class ThemeSettings(
    /** ARGB. Resonus' default green until the phone says otherwise. */
    val accent: Long = 0xFF1DB954,
    val borderStyle: BorderStyle = BorderStyle.Round,
    val textScale: Float = 1f,
)

@Serializable
enum class BorderStyle { Round, Pointier }

/** The active server profile, as handed over by the phone. */
@Serializable
data class ServerAuth(
    val serverUrl: String,
    val urls: List<String> = listOf(serverUrl),
    val username: String,
    val token: String,
    val salt: String,
    val apiKey: String? = null,
    val password: String? = null,
    val name: String? = null,
)

/**
 * What the watch asks of the phone, as JSON. `hello` every few seconds while
 * looking and `bye` after; the rest are the buttons.
 */
@Serializable
data class PhoneCommand(
    /** hello | bye | toggle | next | previous | stop | playAlbum */
    val action: String,
    val albumId: String? = null,
    /** The song of the album to start from. */
    val songId: String? = null,
)

/** What the phone is playing, as JSON. */
@Serializable
data class PhoneNow(
    /** The phone is there but Resonus is not open on it: nothing else is set. */
    val closed: Boolean = false,
    /** False with an empty queue. */
    val active: Boolean = false,
    val title: String = "",
    val artist: String = "",
    val artworkUrl: String? = null,
    val playing: Boolean = false,
    val buffering: Boolean = false,
    val positionMs: Long = 0,
    val durationMs: Long = 0,
)
