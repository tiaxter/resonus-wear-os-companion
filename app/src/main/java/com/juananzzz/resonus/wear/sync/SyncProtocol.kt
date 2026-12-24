package com.juananzzz.resonus.wear.sync

/**
 * The contract with the phone (`modules/wear-sync` in Resonus): Data Layer
 * paths and DataMap keys. Change both sides together.
 */
object SyncProtocol {
    const val PATH_THEME = "/resonus/theme"
    const val PATH_SERVER = "/resonus/server"

    // Remote mode. Messages, not DataItems: they only matter while someone looks.
    const val PATH_COMMAND = "/resonus/command" // watch to phone, a PhoneCommand
    const val PATH_NOW = "/resonus/now"         // phone to watch, a PhoneNow
    const val PATH_COVER = "/resonus/cover"     // phone to watch: cover key, line feed, JPEG
    const val PATH_ANSWER = "/resonus/answer"   // phone to watch: ask:part:parts, line feed, gzip

    object Theme {
        const val ACCENT = "accent"            // String, #RRGGBB
        const val BORDER_STYLE = "borderStyle" // String, round | pointier
        const val TEXT_SCALE = "textScale"     // Float, 0.9 … 1.3
        const val LANGUAGE = "language"        // String, a tag such as pt-BR. Optional
    }

    object Server {
        const val SERVER_URL = "serverUrl"
        const val URLS = "urls"         // ArrayList<String>
        const val USERNAME = "username"
        const val TOKEN = "token"       // md5(password + salt)
        const val SALT = "salt"
        const val API_KEY = "apiKey"    // optional, OpenSubsonic
        const val PASSWORD = "password" // optional, cleartext-auth profiles only
        const val NAME = "name"         // optional
        const val TYPE = "serverType"   // optional: jellyfin | navidrome | opensubsonic | ampache
        const val JF_TOKEN = "jfToken"  // these three for Jellyfin only
        const val JF_USER = "jfUserId"
        const val JF_DEVICE = "jfDeviceId"
    }
}
