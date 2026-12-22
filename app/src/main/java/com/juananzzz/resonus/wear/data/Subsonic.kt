package com.juananzzz.resonus.wear.data

import android.net.Uri
import com.juananzzz.resonus.wear.sync.ServerAuth
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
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
    val coverArt: String? = null,
    val duration: Int? = null,
    val track: Int? = null,
)

@Serializable
private data class Envelope(@SerialName("subsonic-response") val response: Body)

@Serializable
private data class Body(
    val status: String,
    val error: ApiError? = null,
    val albumList2: AlbumList? = null,
    val album: Album? = null,
)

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

    /** `newest`, `recent`, `frequent`, `random`, `starred`, `alphabeticalByName`… */
    suspend fun albumList(type: String = "newest", size: Int = 30): List<Album> =
        call("getAlbumList2", mapOf("type" to type, "size" to size.toString())).albumList2?.album.orEmpty()

    suspend fun album(id: String): Album =
        call("getAlbum", mapOf("id" to id)).album ?: throw SubsonicException("Album non trovato")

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
        const val API_VERSION = "1.16.1"
        const val CLIENT_NAME = "Resonus Wear"

        val defaultHttp: OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .build()
    }
}
