package com.juananzzz.resonus.wear.playback

import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSourceBitmapLoader
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.google.common.util.concurrent.MoreExecutors
import com.juananzzz.resonus.wear.ResonusWearApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import java.util.concurrent.Executors

/**
 * Standalone playback: the watch streams from the server itself. The session
 * is what the system's media controls, the Ongoing Activity and the crown's
 * volume talk to.
 */
class PlaybackService : MediaSessionService() {
    private var session: MediaSession? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    @OptIn(UnstableApi::class)
    override fun onCreate() {
        super.onCreate()
        // The app's own way to the server, that finds which address answers.
        val source = OkHttpDataSource.Factory((application as ResonusWearApp).http)
        val player = ExoPlayer.Builder(this)
            .setMediaSourceFactory(DefaultMediaSourceFactory(source))
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(C.USAGE_MEDIA)
                    .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                    .build(),
                /* handleAudioFocus = */ true,
            )
            .setHandleAudioBecomingNoisy(true)
            // Wear OS: no playing out of the watch speaker. With nothing
            // suitable connected, the player asks for Bluetooth headphones
            // through the system output switcher instead of starting.
            .setSuppressPlaybackOnUnsuitableOutput(true)
            // Screen off, the watch dozes: without this the next song may not
            // load and the sleep timer may come late.
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .build()
        keepSleepTimer(player)
        session = MediaSession.Builder(this, player)
            .setBitmapLoader(
                DataSourceBitmapLoader(MoreExecutors.listeningDecorator(Executors.newSingleThreadExecutor()), source),
            )
            .build()
    }

    @OptIn(UnstableApi::class)
    private fun keepSleepTimer(player: ExoPlayer) {
        player.addListener(object : Player.Listener {
            override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
                if (reason == Player.PLAY_WHEN_READY_CHANGE_REASON_END_OF_MEDIA_ITEM) SleepTimer.clear()
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_ENDED) SleepTimer.clear()
            }
        })
        scope.launch {
            SleepTimer.state.collectLatest { sleep ->
                player.pauseAtEndOfMediaItems = sleep.atSongEnd
                if (sleep.endsAt != null) {
                    delay(sleep.endsAt - System.currentTimeMillis())
                    player.pause()
                    SleepTimer.clear()
                }
            }
        }
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = session

    override fun onTaskRemoved(rootIntent: android.content.Intent?) {
        val player = session?.player
        if (player == null || !player.playWhenReady || player.mediaItemCount == 0) stopSelf()
    }

    override fun onDestroy() {
        scope.cancel()
        SleepTimer.clear()
        session?.run {
            player.release()
            release()
        }
        session = null
        super.onDestroy()
    }
}
