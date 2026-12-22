package com.juananzzz.resonus.wear.sync

/**
 * The contract with the phone (`modules/wear-sync` in Resonus): Data Layer
 * paths and DataMap keys. Change both sides together.
 */
object SyncProtocol {
    const val PATH_THEME = "/resonus/theme"
    const val PATH_SERVER = "/resonus/server"

    object Theme {
        const val ACCENT = "accent"            // String, #RRGGBB
        const val BORDER_STYLE = "borderStyle" // String, round | pointier
        const val TEXT_SCALE = "textScale"     // Float, 0.9 … 1.3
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
    }
}
