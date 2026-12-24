package com.juananzzz.resonus.wear.e2e

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import com.juananzzz.resonus.wear.data.Album
import com.juananzzz.resonus.wear.data.Artist
import com.juananzzz.resonus.wear.data.Playlist
import com.juananzzz.resonus.wear.data.SearchResult
import com.juananzzz.resonus.wear.data.Song
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.encodeToJsonElement
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import okio.Buffer
import java.io.ByteArrayOutputStream
import java.net.InetAddress
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.ConcurrentHashMap

/**
 * A Subsonic server with a tiny made-up library: always the same answers, so
 * the flows in `.maestro` can name what they expect to see. It lasts as long
 * as the process, favourites included.
 */
class FakeSubsonic {
    enum class Scenario {
        /** The library below. */
        full,

        /** A server with nothing on it. */
        empty,

        /** It answers, but refuses the login. */
        denied,

        /** Broken: HTTP 503 to everything. */
        down,
    }

    @Volatile
    var scenario = Scenario.full

    private val web = MockWebServer()
    lateinit var url: String
        private set

    fun start() {
        web.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest) = answer(request)
        }
        web.start(InetAddress.getByName("127.0.0.1"), 0)
        url = "http://127.0.0.1:${web.port}"
    }

    fun stop() = web.shutdown()

    /** A phone playing other songs of this library than the flows do on the watch. */
    fun phone() = FakePhone(listOf(vetro.song[1], eclissi.song[0], deserto.song[0], marea.song[0]), ::cover)

    private fun song(id: String, title: String, album: String, albumId: String, artist: String, artistId: String) =
        Song(id, title, artist, album, albumId, artistId, coverArt = albumId, duration = SECONDS)

    private fun album(id: String, name: String, artist: String, artistId: String, vararg titles: String): Album {
        val songs = titles.mapIndexed { i, title -> song("$id-${i + 1}", title, name, id, artist, artistId) }
        return Album(id, name, artist, coverArt = id, songCount = songs.size, song = songs)
    }

    private val aurora = album("al-1", "Aurora", "Nina Costa", "ar-1", "Alba", "Vento", "Sale", "Ritorno")
    private val marea = album("al-2", "Bassa marea", "Nina Costa", "ar-1", "Scogli", "Reti")
    private val vetro = album("al-3", "Città di vetro", "I Fari", "ar-2", "Tram", "Neon")
    private val deserto = album("al-4", "Deserto blu", "I Fari", "ar-2", "Duna")
    private val eclissi = album("al-5", "Eclissi", "Luna Park", "ar-3", "Ombra", "Corona")
    private val albums = listOf(aurora, marea, vetro, deserto, eclissi)
    private val songs = albums.flatMap { it.song }

    private val artists = listOf(
        Artist("ar-1", "Nina Costa", coverArt = "al-1", albumCount = 2, album = listOf(aurora, marea)),
        Artist("ar-2", "I Fari", coverArt = "al-3", albumCount = 2, album = listOf(vetro, deserto)),
        Artist("ar-3", "Luna Park", coverArt = "al-5", albumCount = 1, album = listOf(eclissi)),
    )

    private val playlists = listOf(
        listOf(songs[0], songs[6], songs[9]).let { Playlist("pl-1", "Corsa", songCount = it.size, entry = it) },
        Playlist("pl-2", "Da riempire", songCount = 0),
        // Of a Jam: the app leaves it out.
        Playlist("pl-3", "__resonus_jam_prova", songCount = 0),
    )

    /** What goes with any song: titles found nowhere else. */
    private val similar = listOf("Simile uno", "Simile due").mapIndexed { i, title ->
        song("sim-${i + 1}", title, "Eclissi", "al-5", "Luna Park", "ar-3")
    }

    private val starred: MutableSet<String> = ConcurrentHashMap.newKeySet<String>().apply { add("al-3-2") }

    private fun answer(request: RecordedRequest): MockResponse {
        val url = request.requestUrl!!
        val id = url.queryParameter("id").orEmpty()
        if (scenario == Scenario.down) return MockResponse().setResponseCode(503)
        if (scenario == Scenario.denied) return failed("Accesso negato")
        val full = scenario == Scenario.full
        return when (url.pathSegments.last().removeSuffix(".view")) {
            "getAlbumList2" -> ok {
                val list = if (full) shelf(url.queryParameter("type"), url.queryParameter("offset")) else emptyList()
                putJsonObject("albumList2") { put("album", json(list)) }
            }
            "getAlbum" -> found(albums.find { it.id == id }) { put("album", json(it)) }
            "getArtists" -> ok {
                putJsonObject("artists") {
                    putJsonArray("index") {
                        if (full) add(buildJsonObject { put("artist", json(artists)) })
                    }
                }
            }
            "getArtist" -> found(artists.find { it.id == id }) { put("artist", json(it)) }
            "getPlaylists" -> ok {
                putJsonObject("playlists") { put("playlist", json(if (full) playlists else emptyList())) }
            }
            "getPlaylist" -> found(playlists.find { it.id == id }) { put("playlist", json(it)) }
            "getStarred2" -> ok {
                putSongs("starred2", if (full) songs.filter { it.id in starred } else emptyList())
            }
            "search3" -> ok {
                put("searchResult3", json(if (full) search(url.queryParameter("query").orEmpty()) else SearchResult()))
            }
            "getSong" -> found((songs + similar).find { it.id == id }) {
                put("song", json(if (it.id in starred) it.copy(starred = "2026-01-01T00:00:00Z") else it))
            }
            "star" -> ok { starred += id }
            "unstar" -> ok { starred -= id }
            "getSimilarSongs2" -> ok { putSongs("similarSongs2", similar) }
            "stream" -> MockResponse().setHeader("Content-Type", "audio/wav").setBody(Buffer().write(silence))
            "getCoverArt" -> MockResponse().setHeader("Content-Type", "image/png").setBody(Buffer().write(cover(id)))
            else -> MockResponse().setResponseCode(404)
        }
    }

    /**
     * Each of Home's shelves its own albums: one with a "Mostra tutti" (more
     * than three), the others without.
     */
    private fun shelf(type: String?, offset: String?): List<Album> = when {
        offset != null && offset != "0" -> emptyList()
        type == "recent" -> listOf(aurora, marea)
        type == "frequent" -> listOf(vetro)
        type == "random" -> listOf(deserto)
        type == "newest" -> albums.reversed()
        else -> albums
    }.map { it.copy(song = emptyList()) }

    private fun search(query: String) = SearchResult(
        artist = artists.filter { it.name.contains(query, ignoreCase = true) },
        album = albums.filter { it.name.contains(query, ignoreCase = true) },
        song = songs.filter { it.title.contains(query, ignoreCase = true) },
    )

    private val covers = ConcurrentHashMap<String, ByteArray>()

    /** A made-up cover for each album: a sun, or a moon, over its own two colours. */
    private fun cover(id: String): ByteArray = covers.getOrPut(id) {
        val (top, bottom, disc) = when (id) {
            "al-1" -> Triple(0xFF3B1C5A, 0xFFF0805A, 0xFFFFD9A0)
            "al-2" -> Triple(0xFF0B3C5D, 0xFF3FB8AF, 0xFFE8F6EF)
            "al-3" -> Triple(0xFF141E46, 0xFFC2428C, 0xFF6FE3F2)
            "al-4" -> Triple(0xFF1B3A8C, 0xFFE0B070, 0xFFF6E7C8)
            else -> Triple(0xFF101014, 0xFF5A3A1E, 0xFFF2A33A)
        }
        val size = COVER_SIZE.toFloat()
        val bitmap = Bitmap.createBitmap(COVER_SIZE, COVER_SIZE, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        paint.shader = LinearGradient(0f, 0f, 0f, size, top.toInt(), bottom.toInt(), Shader.TileMode.CLAMP)
        canvas.drawRect(0f, 0f, size, size, paint)
        paint.shader = null
        paint.color = disc.toInt()
        canvas.drawCircle(size / 2, size * 0.45f, size * 0.22f, paint)
        paint.color = top.toInt()
        canvas.drawRect(0f, size * 0.72f, size, size, paint)
        ByteArrayOutputStream().also { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
    }

    private inline fun <reified T> json(value: T): JsonElement = Json.encodeToJsonElement(value)

    private fun JsonObjectBuilder.putSongs(name: String, songs: List<Song>) {
        putJsonObject(name) { put("song", json(songs)) }
    }

    private fun ok(content: JsonObjectBuilder.() -> Unit) = respond("ok", content)

    private fun failed(message: String) = respond("failed") {
        putJsonObject("error") {
            put("code", 40)
            put("message", message)
        }
    }

    private fun <T : Any> found(value: T?, content: JsonObjectBuilder.(T) -> Unit) =
        if (value == null) failed("Non trovato") else ok { content(value) }

    private fun respond(status: String, content: JsonObjectBuilder.() -> Unit): MockResponse {
        val body = buildJsonObject {
            putJsonObject("subsonic-response") {
                put("status", status)
                content()
            }
        }
        return MockResponse().setHeader("Content-Type", "application/json").setBody(body.toString())
    }

    private companion object {
        /** Longer than any flow, so no song ends in the middle of one. */
        const val SECONDS = 300
        const val RATE = 8000
        const val COVER_SIZE = 480

        /** A WAV of nothing, 8 bit mono: 128 is silence. */
        val silence: ByteArray by lazy {
            val size = SECONDS * RATE
            ByteBuffer.allocate(44 + size).order(ByteOrder.LITTLE_ENDIAN).apply {
                put("RIFF".toByteArray()).putInt(36 + size).put("WAVE".toByteArray())
                put("fmt ".toByteArray()).putInt(16).putShort(1).putShort(1)
                putInt(RATE).putInt(RATE).putShort(1).putShort(8)
                put("data".toByteArray()).putInt(size)
                while (hasRemaining()) put(128.toByte())
            }.array()
        }
    }
}
