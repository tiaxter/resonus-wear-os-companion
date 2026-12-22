package com.juananzzz.resonus.wear

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.juananzzz.resonus.wear.playback.PlayerConnection
import com.juananzzz.resonus.wear.theme.ResonusWearTheme
import com.juananzzz.resonus.wear.ui.ResonusWearNav

class MainActivity : ComponentActivity() {
    private lateinit var player: PlayerConnection

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val app = application as ResonusWearApp
        player = PlayerConnection(this, lifecycleScope)
        setContent {
            val theme by app.settings.theme.collectAsStateWithLifecycle()
            val server by app.settings.server.collectAsStateWithLifecycle()
            ResonusWearTheme(theme) {
                ResonusWearNav(server = server, player = player)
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
