package com.juananzzz.resonus.wear.sync

import android.content.Context
import android.net.Uri
import androidx.core.graphics.toColorInt
import com.google.android.gms.wearable.DataEvent
import com.google.android.gms.wearable.DataEventBuffer
import com.google.android.gms.wearable.DataItem
import com.google.android.gms.wearable.DataMap
import com.google.android.gms.wearable.DataMapItem
import com.google.android.gms.wearable.Wearable
import com.google.android.gms.wearable.WearableListenerService
import com.juananzzz.resonus.wear.ResonusWearApp
import kotlinx.coroutines.tasks.await

/** Turns the phone's DataItems into [SettingsStore] writes. */
object PhoneSync {

    fun apply(store: SettingsStore, item: DataItem) {
        val map = DataMapItem.fromDataItem(item).dataMap
        when (item.uri.path) {
            SyncProtocol.PATH_THEME -> store.setTheme(themeFrom(map))
            SyncProtocol.PATH_SERVER -> store.setServer(serverFrom(map))
        }
    }

    fun forget(store: SettingsStore, path: String?) {
        // The phone signed out: the theme stays, the server goes.
        if (path == SyncProtocol.PATH_SERVER) store.setServer(null)
    }

    /**
     * Reads what the Data Layer already holds. A DataItem written while this
     * app was not installed, or before a reinstall, is not announced again,
     * so the app asks for it once at start.
     */
    suspend fun pull(context: Context, store: SettingsStore) {
        val client = Wearable.getDataClient(context)
        for (path in listOf(SyncProtocol.PATH_THEME, SyncProtocol.PATH_SERVER)) {
            val uri = Uri.Builder().scheme("wear").path(path).build()
            val items = runCatching { client.getDataItems(uri).await() }.getOrNull() ?: continue
            try {
                items.forEach { apply(store, it) }
            } finally {
                items.release()
            }
        }
    }

    private fun themeFrom(map: DataMap): ThemeSettings {
        val accent = map.getString(SyncProtocol.Theme.ACCENT)
            ?.let { runCatching { it.toColorInt().toLong() and 0xFFFFFFFFL }.getOrNull() }
        return ThemeSettings(
            accent = accent ?: ThemeSettings().accent,
            borderStyle = if (map.getString(SyncProtocol.Theme.BORDER_STYLE) == "pointier") {
                BorderStyle.Pointier
            } else {
                BorderStyle.Round
            },
            textScale = map.getFloat(SyncProtocol.Theme.TEXT_SCALE, 1f).coerceIn(0.8f, 1.4f),
            language = map.getString(SyncProtocol.Theme.LANGUAGE)?.takeIf { it.isNotEmpty() },
        )
    }

    private fun serverFrom(map: DataMap): ServerAuth? {
        val url = map.getString(SyncProtocol.Server.SERVER_URL)?.trimEnd('/') ?: return null
        if (url.isEmpty()) return null
        return ServerAuth(
            serverUrl = url,
            urls = map.getStringArrayList(SyncProtocol.Server.URLS)?.toList() ?: listOf(url),
            username = map.getString(SyncProtocol.Server.USERNAME).orEmpty(),
            token = map.getString(SyncProtocol.Server.TOKEN).orEmpty(),
            salt = map.getString(SyncProtocol.Server.SALT).orEmpty(),
            apiKey = map.getString(SyncProtocol.Server.API_KEY),
            password = map.getString(SyncProtocol.Server.PASSWORD),
            name = map.getString(SyncProtocol.Server.NAME),
            serverType = map.getString(SyncProtocol.Server.TYPE),
            jfToken = map.getString(SyncProtocol.Server.JF_TOKEN),
            jfUserId = map.getString(SyncProtocol.Server.JF_USER),
            jfDeviceId = map.getString(SyncProtocol.Server.JF_DEVICE),
        )
    }
}

/** Woken by the system when the phone writes under /resonus, app open or not. */
class PhoneSyncService : WearableListenerService() {
    override fun onDataChanged(events: DataEventBuffer) {
        val store = (application as ResonusWearApp).settings
        events.forEach { event ->
            when (event.type) {
                DataEvent.TYPE_CHANGED -> PhoneSync.apply(store, event.dataItem)
                DataEvent.TYPE_DELETED -> PhoneSync.forget(store, event.dataItem.uri.path)
            }
        }
    }
}
