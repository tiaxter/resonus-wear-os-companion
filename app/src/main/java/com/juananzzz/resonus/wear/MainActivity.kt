package com.juananzzz.resonus.wear

import android.content.Context
import android.content.res.Configuration
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.getValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.juananzzz.resonus.wear.playback.PhonePlayer
import com.juananzzz.resonus.wear.playback.PlayerConnection
import com.juananzzz.resonus.wear.theme.ResonusWearTheme
import com.juananzzz.resonus.wear.ui.ResonusWearNav
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.util.Locale

class MainActivity : ComponentActivity() {
    private lateinit var player: PlayerConnection

    /** The language the texts are in: Resonus' on the phone, or null for the watch's own. */
    private var language: String? = null

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(newBase)
        language = (newBase.applicationContext as ResonusWearApp).settings.theme.value.language
        language?.let { tag ->
            applyOverrideConfiguration(Configuration().apply { setLocale(Locale.forLanguageTag(tag)) })
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val app = application as ResonusWearApp
        player = PlayerConnection(this, lifecycleScope) { app.direct.value }
        // On the app's scope, so the goodbye still goes out as the activity closes.
        val phone = PhonePlayer(this, app.appScope)
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                app.settings.onPhone.collectLatest { if (it) phone.listen() }
            }
        }
        // Resources take their language as the activity is made: another one, another activity.
        lifecycleScope.launch {
            app.settings.theme.first { it.language != language }
            recreate()
        }
        setContent {
            val theme by app.settings.theme.collectAsStateWithLifecycle()
            val client by app.client.collectAsStateWithLifecycle()
            ResonusWearTheme(theme) {
                ResonusWearNav(
                    client = client,
                    account = app.settings.server,
                    watch = player,
                    phone = phone,
                    onPhone = app.settings.onPhone,
                    onSource = app.settings::setOnPhone,
                )
            }
        }
    }

    override fun onStart() {
        super.onStart()
        player.connect()
    }

    override fun onStop() {
        // Playback goes on in the service; only the UI's handle is let go.
        player.release()
        super.onStop()
    }
}
