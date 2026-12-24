package com.juananzzz.resonus.wear.data

import com.juananzzz.resonus.wear.sync.ServerAuth
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.IOException
import java.util.concurrent.CompletableFuture
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException

/**
 * Which of the server's addresses to use: the one at home, the one from
 * outside… Requests name any of them, and [http] sends them to the one that
 * answers, so a queue made at home goes on playing down the street.
 *
 * It is also what keeps plain http to the user's own server. Android can only
 * allow it to addresses known when the app is built, or to all of them.
 */
class ServerAddress(base: OkHttpClient, private val server: () -> ServerAuth?) {
    /** Redirects included, which only a network interceptor sees. */
    private val guarded: OkHttpClient = base.newBuilder()
        .addNetworkInterceptor { chain ->
            val url = chain.request().url
            if (!url.isHttps && addresses(server()).none { it.isPlainHttpTo(url.host) }) {
                throw IOException("Plain http is only for the user's server")
            }
            chain.proceed(chain.request())
        }
        .build()

    private val prober = guarded.newBuilder().callTimeout(PROBE_MS, TimeUnit.MILLISECONDS).build()

    val http: OkHttpClient = guarded.newBuilder().addInterceptor(::send).build()

    /** The one that answered last. The phone's, until then. */
    @Volatile private var active: String? = null

    /** When nothing answered: asking again right away would only make every request slower. */
    private var gaveUpAt = 0L
    private var gaveUpOn: List<String> = emptyList()

    private fun addresses(server: ServerAuth?): List<String> = server?.addresses.orEmpty().mapNotNull(::normal).distinct()

    /** As OkHttp writes it, to compare. */
    private fun normal(address: String) = address.toHttpUrlOrNull()?.toString()?.trimEnd('/')

    private fun String.isPlainHttpTo(host: String) = toHttpUrl().let { !it.isHttps && it.host == host }

    private fun current(server: ServerAuth, all: List<String>): String =
        active?.takeIf { it in all } ?: normal(server.serverUrl) ?: all.first()

    private fun send(chain: Interceptor.Chain): Response {
        val request = chain.request()
        val server = server() ?: return chain.proceed(request)
        val all = addresses(server)
        val url = request.url.toString()
        val named = all.filter { url.startsWith("$it/") }.maxByOrNull { it.length } ?: return chain.proceed(request)
        fun at(address: String): Request =
            request.newBuilder().url(address + url.substring(named.length)).build()

        val first = current(server, all)
        try {
            // With another to try, an address from another network is not waited for long.
            val brief = if (all.size > 1) chain.withConnectTimeout(PROBE_MS.toInt(), TimeUnit.MILLISECONDS) else chain
            return brief.proceed(at(first))
        } catch (e: IOException) {
            if (all.size < 2 || chain.call().isCanceled()) throw e
            val other = choose(insteadOf = first)
            if (other == null || other == first) throw e
            return chain.proceed(at(other))
        }
    }

    /**
     * Asks all the addresses who is there and keeps the best that answers, the
     * local ones first as Resonus does. Null when none does. With [insteadOf],
     * one that just failed, nothing is asked if another was chosen meanwhile.
     * It blocks: not for the main thread.
     */
    @Synchronized
    fun choose(insteadOf: String? = null): String? {
        val server = server() ?: return null
        val all = addresses(server).sortedByDescending { isLocal(it.toHttpUrl()) }
        if (all.size < 2) return all.firstOrNull()
        if (insteadOf != null) {
            current(server, all).let { if (it != insteadOf) return it }
            if (gaveUpOn == all && System.nanoTime() - gaveUpAt < GIVE_UP_NS) return null
        }
        val answers = all.map { address ->
            val answer = CompletableFuture<Boolean>()
            Thread { answer.complete(isThere(server, address)) }.start()
            address to answer
        }
        val chosen = best(answers)
        if (chosen != null) {
            active = chosen
            gaveUpOn = emptyList()
        } else {
            gaveUpAt = System.nanoTime()
            gaveUpOn = all
        }
        return chosen
    }

    /** The first in order that says yes; one further down waits a little for those before it. */
    private fun best(answers: List<Pair<String, CompletableFuture<Boolean>>>): String? {
        val anyYes = CompletableFuture<Unit>()
        answers.forEach { (_, answer) -> answer.thenAccept { if (it) anyYes.complete(Unit) } }
        CompletableFuture.allOf(*answers.map { it.second }.toTypedArray()).thenRun { anyYes.complete(Unit) }
        anyYes.join()
        val until = System.nanoTime() + HEAD_START_NS
        return answers.firstOrNull { (_, answer) ->
            try {
                answer.get(maxOf(0, until - System.nanoTime()), TimeUnit.NANOSECONDS)
            } catch (e: TimeoutException) {
                false
            }
        }?.first
    }

    /**
     * Asked without signing in: on another network, the address from home can
     * be somebody else's, who should not be handed the login.
     */
    private fun isThere(server: ServerAuth, address: String): Boolean = try {
        val (path, sign) =
            if (server.isJellyfin) "/System/Info/Public" to "Jellyfin"
            else "/rest/ping.view?v=${SubsonicClient.API_VERSION}&c=Resonus&f=json" to "subsonic-response"
        prober.newCall(Request.Builder().url(address + path).build()).execute().use {
            it.peekBody(PROBE_BYTES).string().contains(sign)
        }
    } catch (e: IOException) {
        false
    }

    companion object {
        private const val PROBE_MS = 4_000L
        private const val PROBE_BYTES = 64L * 1024
        private const val HEAD_START_NS = 1_000_000_000L
        private const val GIVE_UP_NS = 10_000_000_000L

        /** As `isLanUrl` in Resonus. Tailscale's are not: they work from anywhere. */
        private val LOCAL = Regex("""(127|10|192\.168|172\.(1[6-9]|2\d|3[01]))\.[\d.]+""")

        fun isLocal(url: HttpUrl): Boolean =
            url.host == "localhost" || url.host.endsWith(".local") || LOCAL.matches(url.host)
    }
}
