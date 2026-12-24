package com.juananzzz.resonus.wear

import android.app.Application
import android.net.ConnectivityManager
import android.net.Network
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import com.juananzzz.resonus.wear.data.JellyfinClient
import com.juananzzz.resonus.wear.data.MusicServer
import com.juananzzz.resonus.wear.data.ServerAddress
import com.juananzzz.resonus.wear.data.SubsonicClient
import com.juananzzz.resonus.wear.sync.PhoneLibrary
import com.juananzzz.resonus.wear.sync.PhoneLink
import com.juananzzz.resonus.wear.sync.PhoneSync
import com.juananzzz.resonus.wear.sync.SettingsStore
import com.juananzzz.resonus.wear.sync.WearablePhoneLink
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient

class ResonusWearApp : Application() {
    /** Theme and server from the phone. One for the process. */
    lateinit var settings: SettingsStore
        private set

    /** The server itself, null until the phone hands one over. */
    lateinit var direct: StateFlow<MusicServer?>
        private set

    /**
     * Who the screens ask. In "Telefono" it is not [direct] but one that asks
     * through the phone, always in Subsonic's words: what it knows can differ.
     */
    lateinit var client: StateFlow<MusicServer?>
        private set

    /** The way to the server, whichever of its addresses answers. */
    lateinit var http: OkHttpClient
        private set

    /** The way to the phone's player. Only the `e2e` build changes it. */
    lateinit var phoneLink: PhoneLink

    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    override fun onCreate() {
        super.onCreate()
        settings = SettingsStore(this)
        phoneLink = WearablePhoneLink(this)
        val address = ServerAddress(SubsonicClient.defaultHttp) { settings.server.value }
        http = address.http.newBuilder().apply {
            // First of all: what the phone answers needs no address.
            interceptors().add(
                0,
                PhoneLibrary(this@ResonusWearApp, { settings.onPhone.value }) {
                    settings.server.value?.isJellyfin != true
                },
            )
        }.build()
        // The covers take the same way as the lists.
        SingletonImageLoader.setSafe { context ->
            ImageLoader.Builder(context)
                .components { add(OkHttpNetworkFetcherFactory(callFactory = { http })) }
                .build()
        }
        // The phone moving to another address of the same server changes nothing here.
        val server = settings.server.map { it?.copy(serverUrl = it.addresses.first()) }.distinctUntilChanged()
        direct = server
            .map { it?.let { if (it.isJellyfin) JellyfinClient(it, http) else SubsonicClient(it, http) } }
            .stateIn(appScope, SharingStarted.Eagerly, null)
        client = server
            .map { it?.let { SubsonicClient(it, http) } }
            .let { combine(direct, it, settings.onPhone) { own, phone, onPhone -> if (onPhone) phone else own } }
            .stateIn(appScope, SharingStarted.Eagerly, null)
        // Another network, or another server: which address is it now?
        val networks = callbackFlow {
            val callback = object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) {
                    trySend(network)
                }
            }
            val connectivity = getSystemService(ConnectivityManager::class.java)
            connectivity.registerDefaultNetworkCallback(callback)
            awaitClose { connectivity.unregisterNetworkCallback(callback) }
        }
        appScope.launch {
            combine(networks, server) { network, now -> network to now }
                .collectLatest { withContext(Dispatchers.IO) { address.choose() } }
        }
        appScope.launch { PhoneSync.pull(this@ResonusWearApp, settings) }
    }
}
