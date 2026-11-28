package com.oeemre.player

import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService

class PlaybackService : MediaSessionService() {
    private var session: MediaSession? = null
    private val handler = Handler(Looper.getMainLooper())
    @Volatile var sleepEnd = 0L; private set
    private val sleepRunnable = Runnable { session?.player?.pause(); sleepEnd = 0L }

    companion object {
        @Volatile var instance: PlaybackService? = null
        @Volatile var fx: Fx? = null
    }

    override fun onCreate() {
        super.onCreate()
        instance = this
        val player = ExoPlayer.Builder(this)
            // handleAudioFocus = false -> başka uygulamada video açılınca müzik DURMAZ
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(C.USAGE_MEDIA)
                    .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                    .build(),
                false
            )
            .setHandleAudioBecomingNoisy(true)
            .build()

        val effects = Fx(getSharedPreferences("prefs", MODE_PRIVATE))
        fx = effects
        effects.attach(player.audioSessionId)
        player.addListener(object : Player.Listener {
            override fun onAudioSessionIdChanged(audioSessionId: Int) { effects.attach(audioSessionId) }
        })
        session = MediaSession.Builder(this, player).build()
    }

    fun startSleep(minutes: Int) {
        handler.removeCallbacks(sleepRunnable)
        if (minutes <= 0) { sleepEnd = 0L; return }
        sleepEnd = SystemClock.elapsedRealtime() + minutes * 60_000L
        handler.postDelayed(sleepRunnable, minutes * 60_000L)
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = session

    override fun onDestroy() {
        handler.removeCallbacks(sleepRunnable)
        fx?.release(); fx = null
        instance = null
        session?.run { player.release(); release() }
        session = null
        super.onDestroy()
    }
}
