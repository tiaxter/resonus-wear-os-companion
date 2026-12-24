package com.juananzzz.resonus.wear.data

import android.net.Uri
import androidx.annotation.StringRes
import com.juananzzz.resonus.wear.R
import com.juananzzz.resonus.wear.sync.ServerAuth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonTransformingSerializer
import okhttp3.OkHttpClient
import okhttp3.Request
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
    val owner: String? = null,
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
    @Serializable(with = MaybeInArray::class) val playlist: Playlist? = null,
    val starred2: Songs? = null,
    val searchResult3: SearchResult? = null,
    val song: Song? = null,
    val similarSongs2: Songs? = null,
    val randomSongs: Songs? = null,
)

/** Ampache 6 gives the one playlist as an array of one, out of spec. */
private object MaybeInArray : JsonTransformingSerializer<Playlist>(Playlist.serializer()) {
    override fun transformDeserialize(element: JsonElement): JsonElement =
        (element as? JsonArray)?.firstOrNull() ?: element
}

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

/**
 * The few Subsonic calls the watch needs, authenticated exactly as Resonus
 * does it (`authParams` in `src/api/subsonic.ts`): API key, else cleartext
 * `p=enc:` for the profiles that need it, else token + salt.
 */
class SubsonicClient(
    private val auth: ServerAuth,
    private val http: OkHttpClient = defaultHttp,
) : MusicServer() {
    private val json = Json { ignoreUnknownKeys = true; coerceInputValues = true }

    override suspend fun albumList(type: String, size: Int, offset: Int): List<Album> =
        call("getAlbumList2", mapOf("type" to type, "size" to size.toString(), "offset" to offset.toString()))
            .albumList2?.album.orEmpty()

    override suspend fun album(id: String): Album =
        call("getAlbum", mapOf("id" to id), R.string.album_not_found).album ?: throw ServerException(R.string.album_not_found)

    override suspend fun artists(): List<Artist> =
        call("getArtists", emptyMap()).artists?.index.orEmpty().flatMap { it.artist }

    override suspend fun artist(id: String): Artist =
        call("getArtist", mapOf("id" to id), R.string.artist_not_found).artist ?: throw ServerException(R.string.artist_not_found)

    /**
     * Without the ones Resonus hides too: what a Jam's phones write to each
     * other, and the lists Ampache makes on its own.
     */
    override suspend fun playlists(): List<Playlist> =
        call("getPlaylists", emptyMap()).playlists?.playlist.orEmpty()
            .filterNot { it.name.startsWith(JAM) || (auth.serverType == "ampache" && it.owner == "System") }

    override suspend fun playlist(id: String): Playlist =
        call("getPlaylist", mapOf("id" to id), R.string.playlist_not_found).playlist ?: throw ServerException(R.string.playlist_not_found)

    override suspend fun starredSongs(): List<Song> =
        call("getStarred2", emptyMap()).starred2?.song.orEmpty()

    override suspend fun search(query: String): SearchResult =
        call(
            "search3",
            mapOf("query" to query, "artistCount" to "$SEARCH_ARTISTS", "albumCount" to "$SEARCH_ALBUMS", "songCount" to "$SEARCH_SONGS"),
        ).searchResult3 ?: SearchResult()

    override suspend fun song(id: String): Song =
        call("getSong", mapOf("id" to id), R.string.song_not_found).song ?: throw ServerException(R.string.song_not_found)

    override suspend fun setStarred(songId: String, starred: Boolean) {
        call(if (starred) "star" else "unstar", mapOf("id" to songId))
    }

    /**
     * Songs that go with this one, without it. The server needs an outside
     * agent (Last.fm) to know the similar ones: with none, its genre has to do.
     */
    override suspend fun similarSongs(songId: String, count: Int): List<Song> {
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

    override fun streamUrl(songId: String, maxBitRate: Int): String =
        url("stream", mapOf("id" to songId, "maxBitRate" to maxBitRate.toString()))

    override fun coverArtUrl(coverId: String, size: Int): String =
        url("getCoverArt", mapOf("id" to coverId, "size" to size.toString()))

    /** [missing] is what to say when the server does not have it, in place of its own words. */
    private suspend fun call(
        endpoint: String,
        extra: Map<String, String>,
        @StringRes missing: Int? = null,
    ): Body = withContext(Dispatchers.IO) {
        val request = Request.Builder().url(url(endpoint, extra)).build()
        http.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw ServerException(R.string.server_error, "HTTP ${response.code}")
            val body = json.decodeFromString(Envelope.serializer(), response.body!!.string()).response
            if (body.error?.code == NOT_FOUND && missing != null) throw ServerException(missing)
            if (body.status != "ok") throw ServerException(R.string.server_error, body.error?.message)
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
        private const val JAM = "__resonus_jam_"

        /** Subsonic's code for "the requested data was not found". */
        private const val NOT_FOUND = 70

        const val API_VERSION = "1.16.1"
        const val CLIENT_NAME = "Resonus Wear"

        val defaultHttp: OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .build()
    }
}
