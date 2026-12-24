package com.juananzzz.resonus.wear.data

import android.net.Uri
import com.juananzzz.resonus.wear.sync.ServerAuth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

@Serializable
data class Album(
    val id: String,
    val name: String,
    val artist: String? = null,
    val coverArt: String? = null,
    val year: Int? = null,
    val songCount: Int? = null,
    val song: List<Song> = emptyList(),
)

@Serializable
data class Song(
    val id: String,
    val title: String,
    val artist: String? = null,
    val album: String? = null,
    val albumId: String? = null,
    val artistId: String? = null,
    val coverArt: String? = null,
    val duration: Int? = null,
    val track: Int? = null,
    val genre: String? = null,
    /** When it was made a favourite; absent if it is not one. */
    val starred: String? = null,
    /** From the phone: it is offline and does not have this one. */
    val unavailable: Boolean = false,
)

@Serializable
data class Artist(
    val id: String,
    val name: String,
    val coverArt: String? = null,
    val albumCount: Int? = null,
    val album: List<Album> = emptyList(),
)

@Serializable
data class Playlist(
    val id: String,
    val name: String,
    val coverArt: String? = null,
    val songCount: Int? = null,
    val entry: List<Song> = emptyList(),
)

@Serializable
data class SearchResult(
    val artist: List<Artist> = emptyList(),
    val album: List<Album> = emptyList(),
    val song: List<Song> = emptyList(),
) {
    val isEmpty get() = artist.isEmpty() && album.isEmpty() && song.isEmpty()
}

/**
 * Songs that play together, and where they come from: the watch plays [songs],
 * the phone is only told the [kind] and the [id] and gets them itself.
 */
data class SongList(val kind: Kind, val id: String, val name: String, val songs: List<Song>) {
    enum class Kind { Album, Playlist, Starred, Single }
}

@Serializable
private data class Envelope(@SerialName("subsonic-response") val response: Body)

@Serializable
private data class Body(
    val status: String,
    val error: ApiError? = null,
    val albumList2: AlbumList? = null,
    val album: Album? = null,
    val artists: ArtistIndexes? = null,
    val artist: Artist? = null,
    val playlists: Playlists? = null,
    val playlist: Playlist? = null,
    val starred2: Songs? = null,
    val searchResult3: SearchResult? = null,
    val song: Song? = null,
    val similarSongs2: Songs? = null,
    val randomSongs: Songs? = null,
)

@Serializable
private data class ArtistIndexes(val index: List<ArtistIndex> = emptyList())

@Serializable
private data class ArtistIndex(val artist: List<Artist> = emptyList())

@Serializable
private data class Playlists(val playlist: List<Playlist> = emptyList())

@Serializable
private data class Songs(val song: List<Song> = emptyList())

@Serializable
private data class AlbumList(val album: List<Album> = emptyList())

@Serializable
private data class ApiError(val code: Int = 0, val message: String = "")

class SubsonicException(message: String) : Exception(message)

/**
 * The few Subsonic calls the watch needs, authenticated exactly as Resonus
 * does it (`authParams` in `src/api/subsonic.ts`): API key, else cleartext
 * `p=enc:` for the profiles that need it, else token + salt.
 */
class SubsonicClient(
    private val auth: ServerAuth,
    private val http: OkHttpClient = defaultHttp,
) {
    private val json = Json { ignoreUnknownKeys = true; coerceInputValues = true }

    private val seen = ConcurrentHashMap<String, Any>()

    /** What [fetch] last kept under [key], to draw while it is asked again. */
    @Suppress("UNCHECKED_CAST")
    fun <T : Any> seen(key: String): T? = seen[key] as T?

    /** Runs [load] and keeps the answer, so going back to a screen does not start it over. */
    suspend fun <T : Any> fetch(key: String, load: suspend SubsonicClient.() -> T): T =
        load().also { seen[key] = it }

    /** `newest`, `recent`, `frequent`, `random`, `starred`, `alphabeticalByName`… */
    suspend fun albumList(type: String = "newest", size: Int = 30, offset: Int = 0): List<Album> =
        call("getAlbumList2", mapOf("type" to type, "size" to size.toString(), "offset" to offset.toString()))
            .albumList2?.album.orEmpty()

    /** By name. The server gives 500 at once at most, so it is asked until it runs out. */
    suspend fun allAlbums(): List<Album> = buildList {
        do {
            val page = albumList("alphabeticalByName", PAGE, offset = size)
            addAll(page)
        } while (page.size == PAGE)
    }

    suspend fun album(id: String): Album =
        call("getAlbum", mapOf("id" to id)).album ?: throw SubsonicException("Album non trovato")

    suspend fun artists(): List<Artist> =
        call("getArtists", emptyMap()).artists?.index.orEmpty().flatMap { it.artist }

    /** The artist with their albums. */
    suspend fun artist(id: String): Artist =
        call("getArtist", mapOf("id" to id)).artist ?: throw SubsonicException("Artista non trovato")

    /** Without the ones a Jam's phones write to each other, which Resonus hides too. */
    suspend fun playlists(): List<Playlist> =
        call("getPlaylists", emptyMap()).playlists?.playlist.orEmpty().filterNot { it.name.startsWith(JAM) }

    /** The playlist with its songs. */
    suspend fun playlist(id: String): Playlist =
        call("getPlaylist", mapOf("id" to id)).playlist ?: throw SubsonicException("Playlist non trovata")

    suspend fun starredSongs(): List<Song> =
        call("getStarred2", emptyMap()).starred2?.song.orEmpty()

    suspend fun search(query: String): SearchResult =
        call(
            "search3",
            mapOf("query" to query, "artistCount" to "5", "albumCount" to "10", "songCount" to "20"),
        ).searchResult3 ?: SearchResult()

    suspend fun song(id: String): Song =
        call("getSong", mapOf("id" to id)).song ?: throw SubsonicException("Brano non trovato")

    suspend fun setStarred(songId: String, starred: Boolean) {
        call(if (starred) "star" else "unstar", mapOf("id" to songId))
    }

    /**
     * Songs that go with this one, without it. The server needs an outside
     * agent (Last.fm) to know the similar ones: with none, its genre has to do.
     */
    suspend fun similarSongs(songId: String, count: Int = 50): List<Song> {
        val similar = try {
            call("getSimilarSongs2", mapOf("id" to songId, "count" to count.toString())).similarSongs2?.song.orEmpty()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            emptyList()
        }.filter { it.id != songId }
        if (similar.isNotEmpty()) return similar
        val genre = song(songId).genre?.takeIf { it.isNotBlank() } ?: return emptyList()
        return call("getRandomSongs", mapOf("genre" to genre, "size" to count.toString()))
            .randomSongs?.song.orEmpty().filter { it.id != songId }
    }

    /**
     * The stream URL, transcoded for a watch: a small bitrate saves battery
     * and data, and what plays through earbuds can afford it.
     */
    fun streamUrl(songId: String, maxBitRate: Int = 128): String =
        url("stream", mapOf("id" to songId, "maxBitRate" to maxBitRate.toString()))

    fun coverArtUrl(coverId: String, size: Int = 160): String =
        url("getCoverArt", mapOf("id" to coverId, "size" to size.toString()))

    private suspend fun call(endpoint: String, extra: Map<String, String>): Body = withContext(Dispatchers.IO) {
        val request = Request.Builder().url(url(endpoint, extra)).build()
        http.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw SubsonicException("HTTP ${response.code}")
            val body = json.decodeFromString(Envelope.serializer(), response.body!!.string()).response
            if (body.status != "ok") throw SubsonicException(body.error?.message ?: "Errore del server")
            body
        }
    }

    private fun url(endpoint: String, extra: Map<String, String>): String {
        val builder = Uri.parse("${auth.serverUrl}/rest/$endpoint.view").buildUpon()
        val apiKey = auth.apiKey
        if (apiKey != null) {
            builder.appendQueryParameter("apiKey", apiKey)
        } else {
            builder.appendQueryParameter("u", auth.username)
            val password = auth.password
            if (password != null) {
                builder.appendQueryParameter("p", "enc:" + password.toByteArray().joinToString("") { "%02x".format(it) })
            } else {
                builder.appendQueryParameter("t", auth.token)
                builder.appendQueryParameter("s", auth.salt)
            }
        }
        builder.appendQueryParameter("v", API_VERSION)
        builder.appendQueryParameter("c", CLIENT_NAME)
        builder.appendQueryParameter("f", "json")
        extra.forEach { (k, v) -> builder.appendQueryParameter(k, v) }
        return builder.build().toString()
    }

    companion object {
        private const val PAGE = 500
        private const val JAM = "__resonus_jam_"

        const val API_VERSION = "1.16.1"
        const val CLIENT_NAME = "Resonus Wear"

        val defaultHttp: OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .build()
    }
}
