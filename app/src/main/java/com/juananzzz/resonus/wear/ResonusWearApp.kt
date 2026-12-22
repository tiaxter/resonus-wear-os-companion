package com.juananzzz.resonus.wear

import android.app.Application
import com.juananzzz.resonus.wear.sync.PhoneSync
import com.juananzzz.resonus.wear.sync.SettingsStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class ResonusWearApp : Application() {
    /** Theme and server from the phone. One for the process. */
    lateinit var settings: SettingsStore
        private set

    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    override fun onCreate() {
        super.onCreate()
        settings = SettingsStore(this)
        appScope.launch { PhoneSync.pull(this@ResonusWearApp, settings) }
    }
}
