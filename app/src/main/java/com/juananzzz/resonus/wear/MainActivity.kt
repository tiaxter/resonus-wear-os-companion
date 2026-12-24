package com.juananzzz.resonus.wear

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
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private lateinit var player: PlayerConnection

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val app = application as ResonusWearApp
        player = PlayerConnection(this, lifecycleScope)
        // On the app's scope, so the goodbye still goes out as the activity closes.
        val phone = PhonePlayer(this, app.appScope)
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                app.settings.onPhone.collectLatest { if (it) phone.listen() }
            }
        }
        setContent {
            val theme by app.settings.theme.collectAsStateWithLifecycle()
            val onPhone by app.settings.onPhone.collectAsStateWithLifecycle()
            val server by app.settings.server.collectAsStateWithLifecycle()
            ResonusWearTheme(theme) {
                ResonusWearNav(
                    server = server,
                    player = if (onPhone) phone else player,
                    onPhone = onPhone,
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
