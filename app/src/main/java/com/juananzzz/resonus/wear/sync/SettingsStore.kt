package com.juananzzz.resonus.wear.sync

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.json.Json

/**
 * The last theme and server the phone handed over, kept on the watch so the
 * app looks right and plays even with the phone out of reach.
 *
 * One process-wide instance (see [ResonusWearApp]): the sync service writes,
 * the UI and the player read the flows.
 */
class SettingsStore(context: Context) {
    private val prefs: SharedPreferences =
        context.getSharedPreferences("resonus_sync", Context.MODE_PRIVATE)
    private val json = Json { ignoreUnknownKeys = true }

    private val _theme = MutableStateFlow(readTheme())
    val theme: StateFlow<ThemeSettings> = _theme.asStateFlow()

    private val _server = MutableStateFlow(readServer())
    val server: StateFlow<ServerAuth?> = _server.asStateFlow()

    private val _onPhone = MutableStateFlow(prefs.getBoolean(KEY_ON_PHONE, false))
    /** The source switch: true to control the phone, false to play on the watch. */
    val onPhone: StateFlow<Boolean> = _onPhone.asStateFlow()

    fun setOnPhone(value: Boolean) {
        prefs.edit().putBoolean(KEY_ON_PHONE, value).apply()
        _onPhone.value = value
    }

    fun setTheme(value: ThemeSettings) {
        prefs.edit().putString(KEY_THEME, json.encodeToString(ThemeSettings.serializer(), value)).apply()
        _theme.value = value
    }

    fun setServer(value: ServerAuth?) {
        prefs.edit().apply {
            if (value == null) remove(KEY_SERVER)
            else putString(KEY_SERVER, json.encodeToString(ServerAuth.serializer(), value))
        }.apply()
        _server.value = value
    }

    private fun readTheme(): ThemeSettings =
        prefs.getString(KEY_THEME, null)
            ?.let { runCatching { json.decodeFromString(ThemeSettings.serializer(), it) }.getOrNull() }
            ?: ThemeSettings()

    private fun readServer(): ServerAuth? =
        prefs.getString(KEY_SERVER, null)
            ?.let { runCatching { json.decodeFromString(ServerAuth.serializer(), it) }.getOrNull() }

    private companion object {
        const val KEY_THEME = "theme"
        const val KEY_SERVER = "server"
        const val KEY_ON_PHONE = "onPhone"
    }
}
