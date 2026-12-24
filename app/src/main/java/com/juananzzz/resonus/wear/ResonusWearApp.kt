package com.juananzzz.resonus.wear

import android.app.Application
import com.juananzzz.resonus.wear.data.SubsonicClient
import com.juananzzz.resonus.wear.sync.PhoneSync
import com.juananzzz.resonus.wear.sync.SettingsStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class ResonusWearApp : Application() {
    /** Theme and server from the phone. One for the process. */
    lateinit var settings: SettingsStore
        private set

    /** The server to ask, null until the phone hands one over. */
    lateinit var client: StateFlow<SubsonicClient?>
        private set

    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    override fun onCreate() {
        super.onCreate()
        settings = SettingsStore(this)
        client = settings.server
            .map { server -> server?.let { SubsonicClient(it) } }
            .stateIn(appScope, SharingStarted.Eagerly, null)
        appScope.launch { PhoneSync.pull(this@ResonusWearApp, settings) }
    }
}
