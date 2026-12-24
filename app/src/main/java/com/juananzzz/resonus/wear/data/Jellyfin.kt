package com.juananzzz.resonus.wear.data

import android.net.Uri
import androidx.annotation.StringRes
import com.juananzzz.resonus.wear.R
import com.juananzzz.resonus.wear.sync.ServerAuth
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

/** What the watch reads of Jellyfin's BaseItemDto. */
@Serializable
private data class JfItem(
    @SerialName("Id") val id: String,
    @SerialName("Name") val name: String? = null,
    @SerialName("Album") val album: String? = null,
    @SerialName("AlbumId") val albumId: String? = null,
    @SerialName("AlbumArtist") val albumArtist: String? = null,
    @SerialName("AlbumArtists") val albumArtists: List<JfName> = emptyList(),
    @SerialName("Artists") val artists: List<String> = emptyList(),
    @SerialName("ArtistItems") val artistItems: List<JfName> = emptyList(),
    @SerialName("RunTimeTicks") val runTimeTicks: Long? = null,
    @SerialName("IndexNumber") val indexNumber: Int? = null,
    @SerialName("ProductionYear") val productionYear: Int? = null,
    @SerialName("ChildCount") val childCount: Int? = null,
    @SerialName("AlbumCount") val albumCount: Int? = null,
    @SerialName("ImageTags") val imageTags: Map<String, String> = emptyMap(),
    @SerialName("AlbumPrimaryImageTag") val albumImageTag: String? = null,
    @SerialName("UserData") val userData: JfUserData? = null,
)

@Serializable
private data class JfName(@SerialName("Id") val id: String)

@Serializable
private data class JfUserData(
    @SerialName("IsFavorite") val isFavorite: Boolean = false,
    @SerialName("PlayCount") val playCount: Int = 0,
)

@Serializable
private data class JfItems(@SerialName("Items") val items: List<JfItem> = emptyList())

/**
 * Jellyfin's own API, asked as Resonus asks it (`src/api/jellyfin.ts`), with
 * the session the phone signed in with.
 */
class JellyfinClient(private val auth: ServerAuth, private val http: OkHttpClient) : MusicServer() {
    private val json = Json { ignoreUnknownKeys = true; coerceInputValues = true }
    private val user = "/Users/${auth.jfUserId}"

    override suspend fun albumList(type: String, size: Int, offset: Int): List<Album> {
        if (type == "recent" || type == "frequent") return albumsByPlays(type == "frequent", size)
        val sort = when (type) {
            "newest" -> mapOf("SortBy" to "DateCreated", "SortOrder" to "Descending")
            "random" -> mapOf("SortBy" to "Random")
            else -> mapOf("SortBy" to "SortName")
        }
        return find("MusicAlbum", sort + mapOf("Limit" to "$size", "StartIndex" to "$offset")).map(::toAlbum)
    }

    /**
     * Jellyfin counts plays by song and not by album, so an album ranks by its
     * songs. Only as many of them are read as it takes for a shelf: the
     * most played ones stand for the rest.
     */
    private suspend fun albumsByPlays(frequent: Boolean, size: Int): List<Album> {
        val songs = find(
            "Audio",
            mapOf(
                "Filters" to "IsPlayed",
                "SortBy" to if (frequent) "PlayCount" else "DatePlayed",
                "SortOrder" to "Descending",
                "Limit" to "$PAGE",
                "EnableImages" to "false",
            ),
        ).filter { it.albumId != null }.groupBy { it.albumId!! }
        val ranked =
            if (frequent) songs.entries.sortedByDescending { (_, of) -> of.sumOf { it.userData?.playCount ?: 0 } }
            else songs.entries
        val ids = ranked.map { it.key }.take(size)
        if (ids.isEmpty()) return emptyList()
        val albums = items("$user/Items", mapOf("Ids" to ids.joinToString(","), "Fields" to "ChildCount"))
            .associateBy { it.id }
        return ids.mapNotNull { albums[it]?.let(::toAlbum) }
    }

    override suspend fun album(id: String): Album = coroutineScope {
        val album = async { item(id, R.string.album_not_found) }
        val songs = items(
            "$user/Items",
            mapOf(
                "ParentId" to id,
                "IncludeItemTypes" to "Audio",
                "SortBy" to "ParentIndexNumber,IndexNumber,SortName",
            ),
        )
        toAlbum(album.await()).copy(song = songs.map(::toSong))
    }

    override suspend fun artists(): List<Artist> =
        items("/Artists/AlbumArtists", mapOf("UserId" to auth.jfUserId, "SortBy" to "SortName", "Fields" to "ItemCounts"))
            .map(::toArtist)

    override suspend fun artist(id: String): Artist = coroutineScope {
        val artist = async { item(id, R.string.artist_not_found) }
        val albums = find(
            "MusicAlbum",
            mapOf("AlbumArtistIds" to id, "SortBy" to "ProductionYear,SortName", "SortOrder" to "Descending"),
        ).map(::toAlbum)
        toArtist(artist.await()).copy(albumCount = albums.size, album = albums)
    }

    override suspend fun playlists(): List<Playlist> =
        find("Playlist", mapOf("SortBy" to "SortName")).map(::toPlaylist)

    override suspend fun playlist(id: String): Playlist = coroutineScope {
        val playlist = async { item(id, R.string.playlist_not_found) }
        val songs = items("/Playlists/$id/Items", mapOf("UserId" to auth.jfUserId))
        toPlaylist(playlist.await()).copy(entry = songs.map(::toSong))
    }

    override suspend fun starredSongs(): List<Song> =
        find("Audio", mapOf("Filters" to "IsFavorite")).map(::toSong)

    override suspend fun search(query: String): SearchResult = coroutineScope {
        val artists = async {
            items(
                "/Artists",
                mapOf(
                    "UserId" to auth.jfUserId,
                    "SearchTerm" to query,
                    "Limit" to "$SEARCH_ARTISTS",
                    "Fields" to "ItemCounts",
                ),
            )
        }
        val albums = async { find("MusicAlbum", mapOf("SearchTerm" to query, "Limit" to "$SEARCH_ALBUMS")) }
        val songs = find("Audio", mapOf("SearchTerm" to query, "Limit" to "$SEARCH_SONGS"))
        SearchResult(artists.await().map(::toArtist), albums.await().map(::toAlbum), songs.map(::toSong))
    }

    override suspend fun song(id: String): Song = toSong(item(id, R.string.song_not_found))

    override suspend fun setStarred(songId: String, starred: Boolean) {
        ask("$user/FavoriteItems/$songId", method = if (starred) "POST" else "DELETE")
    }

    /** Its Instant Mix, that starts with the song itself. */
    override suspend fun similarSongs(songId: String, count: Int): List<Song> =
        items("/Songs/$songId/InstantMix", mapOf("UserId" to auth.jfUserId, "Limit" to "${count + 1}"))
            .filter { it.id != songId }.take(count).map(::toSong)

    /** As it is when it fits [maxBitRate], else made an mp3. */
    override fun streamUrl(songId: String, maxBitRate: Int): String = url(
        "/Audio/$songId/universal",
        mapOf(
            "UserId" to auth.jfUserId,
            // Its own: the server ends one device's transcoding when it asks for another.
            "DeviceId" to "${auth.jfDeviceId.orEmpty()}-wear",
            "ApiKey" to auth.jfToken,
            "Container" to "opus,webm|opus,mp3,aac,m4a|aac,m4b|aac,flac,webma,webm|webma,wav,ogg",
            "TranscodingContainer" to "mp3",
            "TranscodingProtocol" to "http",
            "AudioCodec" to "mp3",
            "MaxStreamingBitrate" to "${maxBitRate * 1000}",
        ),
    )

    override fun coverArtUrl(coverId: String, size: Int): String = url(
        "/Items/$coverId/Images/Primary",
        mapOf("fillWidth" to "$size", "fillHeight" to "$size", "quality" to "90", "ApiKey" to auth.jfToken),
    )

    private suspend fun item(id: String, @StringRes missing: Int): JfItem = try {
        json.decodeFromString(JfItem.serializer(), ask("$user/Items/$id"))
    } catch (e: ServerException) {
        // 400 is for an id that is not even one of Jellyfin's.
        throw if (e.told == "HTTP 404" || e.told == "HTTP 400") ServerException(missing) else e
    }

    /** Everything of a [type] in the library, as [params] narrow and sort it. */
    private suspend fun find(type: String, params: Map<String, String?>): List<JfItem> =
        items("$user/Items", mapOf("IncludeItemTypes" to type, "Recursive" to "true", "Fields" to "ChildCount") + params)

    private suspend fun items(path: String, params: Map<String, String?>): List<JfItem> =
        json.decodeFromString(JfItems.serializer(), ask(path, params)).items

    private suspend fun ask(path: String, params: Map<String, String?> = emptyMap(), method: String = "GET"): String =
        withContext(Dispatchers.IO) {
            val request = Request.Builder()
                .url(url(path, params))
                // Only the token: a device or a client named here would rename the phone's session.
                .header("Authorization", "MediaBrowser Token=\"${auth.jfToken}\"")
                .method(method, if (method == "POST") ByteArray(0).toRequestBody() else null)
                .build()
            http.newCall(request).execute().use { response ->
                if (response.code == 401) throw ServerException(R.string.session_expired)
                if (!response.isSuccessful) throw ServerException(R.string.server_error, "HTTP ${response.code}")
                response.body!!.string()
            }
        }

    private fun url(path: String, params: Map<String, String?>): String {
        val builder = Uri.parse(auth.serverUrl + path).buildUpon()
        params.forEach { (k, v) -> if (v != null) builder.appendQueryParameter(k, v) }
        return builder.build().toString()
    }

    private fun toSong(it: JfItem) = Song(
        id = it.id,
        title = it.name.orEmpty(),
        artist = it.artists.joinToString(", ").ifEmpty { it.albumArtist },
        album = it.album,
        albumId = it.albumId,
        artistId = (it.artistItems.firstOrNull() ?: it.albumArtists.firstOrNull())?.id,
        // Its album's; its own only when the file carries one.
        coverArt = if (it.albumImageTag != null && it.albumId != null) it.albumId else ownCover(it),
        duration = it.runTimeTicks?.let { ticks -> (ticks / TICKS_PER_SECOND).toInt() },
        track = it.indexNumber,
        // When, Jellyfin does not say: any text is a yes.
        starred = if (it.userData?.isFavorite == true) "yes" else null,
    )

    private fun toAlbum(it: JfItem) = Album(
        id = it.id,
        name = it.name.orEmpty(),
        artist = it.albumArtist ?: it.artists.joinToString(", ").ifEmpty { null },
        coverArt = ownCover(it),
        year = it.productionYear,
        songCount = it.childCount,
    )

    private fun toArtist(it: JfItem) =
        Artist(id = it.id, name = it.name.orEmpty(), coverArt = ownCover(it), albumCount = it.albumCount)

    private fun toPlaylist(it: JfItem) =
        Playlist(id = it.id, name = it.name.orEmpty(), coverArt = ownCover(it), songCount = it.childCount)

    private fun ownCover(it: JfItem) = if ("Primary" in it.imageTags) it.id else null

    private companion object {
        /** A tick is 100 ns. */
        const val TICKS_PER_SECOND = 10_000_000L
    }
}
