package com.juananzzz.resonus.wear.sync

import kotlinx.serialization.Serializable

/** What the phone's theme says, reduced to what a true-black watch can use. */
@Serializable
data class ThemeSettings(
    /** ARGB. Resonus' default green until the phone says otherwise. */
    val accent: Long = 0xFF1DB954,
    val borderStyle: BorderStyle = BorderStyle.Round,
    val textScale: Float = 1f,
)

@Serializable
enum class BorderStyle { Round, Pointier }

/** The active server profile, as handed over by the phone. */
@Serializable
data class ServerAuth(
    val serverUrl: String,
    val urls: List<String> = listOf(serverUrl),
    val username: String,
    val token: String,
    val salt: String,
    val apiKey: String? = null,
    val password: String? = null,
    val name: String? = null,
)
