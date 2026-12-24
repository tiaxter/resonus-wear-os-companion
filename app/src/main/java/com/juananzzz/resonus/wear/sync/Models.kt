package com.juananzzz.resonus.wear.sync

import kotlinx.serialization.Serializable

/** What the phone's theme says, reduced to what a true-black watch can use. */
@Serializable
data class ThemeSettings(
    /** ARGB. Resonus' default green until the phone says otherwise. */
    val accent: Long = 0xFF1DB954,
    val borderStyle: BorderStyle = BorderStyle.Round,
    val textScale: Float = 1f,
    /** The one Resonus is in on the phone, as a tag. Null for the watch's own. */
    val language: String? = null,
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
    /** jellyfin | navidrome | opensubsonic | ampache. Null from an older phone app. */
    val serverType: String? = null,
    val jfToken: String? = null,
    val jfUserId: String? = null,
    val jfDeviceId: String? = null,
) {
    val isJellyfin get() = serverType == "jellyfin"

    /** The addresses of this server, [serverUrl] among them, none twice. */
    val addresses: List<String> get() = (urls + serverUrl).map { it.trimEnd('/') }.filter { it.isNotEmpty() }.distinct()

    /** The same library with the same ids, if maybe with a new login or one more address. */
    fun isSameAccount(other: ServerAuth?): Boolean =
        other != null && isJellyfin == other.isJellyfin && username == other.username &&
            jfUserId == other.jfUserId && addresses.any { it in other.addresses }
}

/**
 * What the watch asks of the phone, as JSON. `hello` every few seconds while
 * looking and `bye` after; the rest are the buttons.
 */
@Serializable
data class PhoneCommand(
    /**
     * hello | bye | toggle | next | previous | stop | favorite | shuffle |
     * repeat | radio | queue | jump | volume | sleep | sleepAtSongEnd |
     * playAlbum | playPlaylist | playStarred | playSong | ask
     */
    val action: String,
    val albumId: String? = null,
    val playlistId: String? = null,
    /** The song to start from, or to jump to in the queue, and its position. */
    val songId: String? = null,
    val index: Int? = null,
    /** Deal the list before playing it. */
    val shuffled: Boolean? = null,
    /** Volume, 0 to 1. */
    val level: Float? = null,
    /** Sleep timer: from now, 0 to call it off. */
    val minutes: Int? = null,
    /** `hello`: the key of the cover the watch already has. */
    val cover: String? = null,
    /** `ask`: a Subsonic endpoint for the phone to answer, under this number. */
    val ask: Int? = null,
    val endpoint: String? = null,
    val params: Map<String, String>? = null,
)

/** One song of the queue, with its position in it. */
@Serializable
data class QueueItem(val index: Int, val id: String, val title: String = "", val artist: String = "")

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
    /** The cover the phone sends on its own, in place of [artworkUrl]. */
    val coverKey: String? = null,
    val playing: Boolean = false,
    val buffering: Boolean = false,
    val positionMs: Long = 0,
    val durationMs: Long = 0,
    /** The ids are missing for what is not in the library, such as a radio station. */
    val songId: String? = null,
    val albumId: String? = null,
    val artistId: String? = null,
    /** Null where a heart makes no sense. */
    val favorite: Boolean? = null,
    val shuffle: Boolean = false,
    /** off | one | all */
    val repeat: String = "off",
    /** 0 to 1. */
    val volume: Float? = null,
    /** Epoch ms. */
    val sleepEndsAt: Long? = null,
    val sleepAtSongEnd: Boolean = false,
    /** From the current song on. Only in the answer to `queue`. */
    val queue: List<QueueItem>? = null,
    /** The command that could not be done. Only right after it. */
    val failed: String? = null,
)
