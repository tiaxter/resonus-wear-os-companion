package com.juananzzz.resonus.wear.data

import androidx.annotation.StringRes
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap

/** No answer to show: why is [told], the server's own words, or else [text]. */
class ServerException(@param:StringRes val text: Int, val told: String? = null) : IOException(told)

/**
 * The music server as the watch sees it, whatever it speaks: Subsonic
 * ([SubsonicClient]) or Jellyfin's own API ([JellyfinClient]). What it gives
 * has Subsonic's shape either way.
 */
abstract class MusicServer {
    private val seen = ConcurrentHashMap<String, Any>()

    /** What [fetch] last kept under [key], to draw while it is asked again. */
    @Suppress("UNCHECKED_CAST")
    fun <T : Any> seen(key: String): T? = seen[key] as T?

    /** Runs [load] and keeps the answer, so going back to a screen does not start it over. */
    suspend fun <T : Any> fetch(key: String, load: suspend MusicServer.() -> T): T =
        load().also { seen[key] = it }

    /** `newest`, `recent`, `frequent`, `random` or `alphabeticalByName`. */
    abstract suspend fun albumList(type: String, size: Int, offset: Int = 0): List<Album>

    /** By name. A server gives 500 at once at most, so it is asked until it runs out. */
    suspend fun allAlbums(): List<Album> = buildList {
        do {
            val page = albumList("alphabeticalByName", PAGE, offset = size)
            addAll(page)
        } while (page.size == PAGE)
    }

    abstract suspend fun album(id: String): Album
    abstract suspend fun artists(): List<Artist>

    /** The artist with their albums. */
    abstract suspend fun artist(id: String): Artist
    abstract suspend fun playlists(): List<Playlist>

    /** The playlist with its songs. */
    abstract suspend fun playlist(id: String): Playlist
    abstract suspend fun starredSongs(): List<Song>
    abstract suspend fun search(query: String): SearchResult
    abstract suspend fun song(id: String): Song
    abstract suspend fun setStarred(songId: String, starred: Boolean)

    /** Songs that go with this one, without it. */
    abstract suspend fun similarSongs(songId: String, count: Int = 50): List<Song>

    /**
     * The stream URL, transcoded for a watch: a small bitrate saves battery
     * and data, and what plays through earbuds can afford it.
     */
    abstract fun streamUrl(songId: String, maxBitRate: Int = 128): String
    abstract fun coverArtUrl(coverId: String, size: Int = 160): String

    protected companion object {
        const val PAGE = 500
        const val SEARCH_ARTISTS = 5
        const val SEARCH_ALBUMS = 10
        const val SEARCH_SONGS = 20
    }
}
