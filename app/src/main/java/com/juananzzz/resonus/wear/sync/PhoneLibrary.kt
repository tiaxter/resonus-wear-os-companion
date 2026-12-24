package com.juananzzz.resonus.wear.sync

import android.content.Context
import com.google.android.gms.wearable.MessageEvent
import com.google.android.gms.wearable.Wearable
import com.juananzzz.resonus.wear.R
import com.juananzzz.resonus.wear.data.ServerException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import java.io.ByteArrayInputStream
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import java.util.zip.GZIPInputStream

/**
 * The library through the phone, for a watch with no way of its own to the
 * server. While [isOn], what the screens ask of the server, covers included,
 * is asked of Resonus on the phone, which answers as the server would. If it
 * does not, the request goes on to the server as usual, unless it is one that
 * would not understand it ([hasSubsonic] false).
 */
class PhoneLibrary(
    context: Context,
    private val isOn: () -> Boolean,
    private val hasSubsonic: () -> Boolean,
) : Interceptor {
    private val messages = Wearable.getMessageClient(context.applicationContext)
    private val nodes = Wearable.getNodeClient(context.applicationContext)
    private val json = Json { ignoreUnknownKeys = true }

    /** A question on its way: its answer comes in parts, in any order. */
    private class Question {
        val answer = CompletableDeferred<ByteArray?>()
        val parts = ConcurrentHashMap<Int, ByteArray>()
    }

    private val lastAsk = AtomicInteger()
    private val questions = ConcurrentHashMap<Int, Question>()

    init {
        messages.addListener { event ->
            when (event.path) {
                SyncProtocol.PATH_ANSWER -> hear(event)
                // Resonus is not open there: nobody is going to answer.
                SyncProtocol.PATH_NOW -> if (questions.isNotEmpty() && isClosed(event)) {
                    questions.values.forEach { it.answer.complete(null) }
                }
            }
        }
    }

    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        val endpoint = request.url.pathSegments.last().removeSuffix(".view")
        if (endpoint !in BROWSING || !isOn()) return chain.proceed(request)
        // OkHttp calls this on a thread of its own, made to wait.
        val answer = runBlocking { ask(endpoint, request.url) }
            ?: if (hasSubsonic()) return chain.proceed(request) else throw ServerException(R.string.phone_unreachable)
        val type = if (endpoint == COVER) "image/jpeg" else "application/json"
        return Response.Builder()
            .request(request)
            .protocol(Protocol.HTTP_1_1)
            .code(200)
            .message("OK")
            .body(answer.toResponseBody(type.toMediaType()))
            .build()
    }

    /** Null when the phone is not there, or has nothing to give. */
    private suspend fun ask(endpoint: String, url: HttpUrl): ByteArray? {
        val number = lastAsk.incrementAndGet()
        val params = url.queryParameterNames
            .filter { it !in AUTH }
            .associateWith { url.queryParameter(it).orEmpty() }
        val command = PhoneCommand("ask", ask = number, endpoint = endpoint, params = params)
        val question = Question()
        questions[number] = question
        return try {
            withTimeoutOrNull(ANSWER_MS) {
                val data = json.encodeToString(PhoneCommand.serializer(), command).toByteArray()
                val phones = nodes.connectedNodes.await()
                if (phones.isEmpty()) return@withTimeoutOrNull null
                phones.forEach { messages.sendMessage(it.id, SyncProtocol.PATH_COMMAND, data).await() }
                question.answer.await()?.let { zipped ->
                    GZIPInputStream(ByteArrayInputStream(zipped)).use { it.readBytes() }
                }
            }
        } catch (e: Exception) {
            null
        } finally {
            questions.remove(number)
        }
    }

    private fun hear(event: MessageEvent) {
        val data = event.data
        val split = data.indexOf('\n'.code.toByte())
        if (split <= 0) return
        val head = String(data, 0, split).split(":").mapNotNull { it.toIntOrNull() }
        if (head.size != 3) return
        val (number, part, parts) = head
        val question = questions[number] ?: return
        if (parts == 0) {
            question.answer.complete(null)
            return
        }
        question.parts[part] = data.copyOfRange(split + 1, data.size)
        if (question.parts.size < parts) return
        question.answer.complete((0 until parts).fold(ByteArray(0)) { all, i -> all + (question.parts[i] ?: ByteArray(0)) })
    }

    private fun isClosed(event: MessageEvent) =
        runCatching { json.decodeFromString(PhoneNow.serializer(), String(event.data)).closed }.getOrDefault(false)

    private companion object {
        /** The phone may be asking a slow server in turn. */
        const val ANSWER_MS = 15_000L
        const val COVER = "getCoverArt"

        /** What the phone answers (`wearLibrary.ts` there). */
        val BROWSING = setOf(
            "getAlbumList2", "getAlbum", "getArtists", "getArtist", "getPlaylists",
            "getPlaylist", "getStarred2", "search3", COVER,
        )

        /** The phone signs in by itself. */
        val AUTH = setOf("u", "p", "t", "s", "apiKey", "v", "c", "f")
    }
}
