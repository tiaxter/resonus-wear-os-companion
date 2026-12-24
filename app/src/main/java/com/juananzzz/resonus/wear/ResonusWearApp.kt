package com.juananzzz.resonus.wear

import android.app.Application
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import com.juananzzz.resonus.wear.data.SubsonicClient
import com.juananzzz.resonus.wear.sync.PhoneLibrary
import com.juananzzz.resonus.wear.sync.PhoneSync
import com.juananzzz.resonus.wear.sync.SettingsStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class ResonusWearApp : Application() {
    /** Theme and server from the phone. One for the process. */
    lateinit var settings: SettingsStore
        private set

    /**
     * The server to ask, null until the phone hands one over. In "Telefono" it
     * is another one, that asks through the phone: what it knows can differ.
     */
    lateinit var client: StateFlow<SubsonicClient?>
        private set

    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    override fun onCreate() {
        super.onCreate()
        settings = SettingsStore(this)
        val http = SubsonicClient.defaultHttp.newBuilder()
            .addInterceptor(PhoneLibrary(this) { settings.onPhone.value })
            .build()
        // The covers take the same way as the lists.
        SingletonImageLoader.setSafe { context ->
            ImageLoader.Builder(context)
                .components { add(OkHttpNetworkFetcherFactory(callFactory = { http })) }
                .build()
        }
        client = settings.server
            .map { server -> server?.let { SubsonicClient(it, http) to SubsonicClient(it, http) } }
            .combine(settings.onPhone) { clients, onPhone -> if (onPhone) clients?.second else clients?.first }
            .stateIn(appScope, SharingStarted.Eagerly, null)
        appScope.launch { PhoneSync.pull(this@ResonusWearApp, settings) }
    }
}
