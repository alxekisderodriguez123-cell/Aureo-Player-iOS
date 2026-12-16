package com.xanderai.lumaplayer.playback

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.audio.TeeAudioProcessor
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.xanderai.lumaplayer.LumaApplication
import com.xanderai.lumaplayer.MainActivity
import com.xanderai.lumaplayer.R
import com.xanderai.lumaplayer.widget.LumaWidgetProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

@OptIn(UnstableApi::class)
class LumaMediaService : MediaSessionService() {

    private var mediaSession: MediaSession? = null
    private var exoPlayer: ExoPlayer? = null
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    companion object {
        const val CHANNEL_ID = "luma_playback_channel"
        const val ACTION_PLAY_PAUSE = "com.xanderai.lumaplayer.ACTION_PLAY_PAUSE"
        const val ACTION_NEXT = "com.xanderai.lumaplayer.ACTION_NEXT"
        const val ACTION_PREV = "com.xanderai.lumaplayer.ACTION_PREV"

        @Volatile
        var activePlayer: ExoPlayer? = null
            private set
    }

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
        val app = application as LumaApplication

        val renderersFactory = object : DefaultRenderersFactory(this) {
            override fun buildAudioSink(
                context: Context,
                enableFloatOutput: Boolean,
                enableAudioTrackPlaybackParams: Boolean
            ): AudioSink {
                return DefaultAudioSink.Builder(context)
                    .setAudioProcessors(arrayOf(TeeAudioProcessor(app.audioSpectrumSink)))
                    .setEnableFloatOutput(enableFloatOutput)
                    .setEnableAudioTrackPlaybackParams(enableAudioTrackPlaybackParams)
                    .build()
            }
        }

        val audioAttributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .build()

        val player = ExoPlayer.Builder(this, renderersFactory)
            .setAudioAttributes(audioAttributes, true)
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_LOCAL)
            .setPauseAtEndOfMediaItems(false)
            .build()

        exoPlayer = player
        activePlayer = player

        player.addListener(object : Player.Listener {
            override fun onAudioSessionIdChanged(audioSessionId: Int) {
                serviceScope.launch {
                    val eqState = app.preferences.equalizerFlow.first()
                    app.equalizerManager.attachToSession(audioSessionId, eqState)
                }
            }

            override fun onIsPlayingChanged(isPlaying: Boolean) {
                if (!isPlaying) {
                    app.audioSpectrumSink.reset()
                }
                notifyWidgetUpdate(player)
            }

            override fun onMediaItemTransition(mediaItem: androidx.media3.common.MediaItem?, reason: Int) {
                notifyWidgetUpdate(player)
            }
        })

        // Observe live equalizer and gapless settings
        serviceScope.launch {
            app.preferences.equalizerFlow.collect { eqState ->
                if (player.audioSessionId != C.AUDIO_SESSION_ID_UNSET) {
                    app.equalizerManager.attachToSession(player.audioSessionId, eqState)
                } else {
                    app.equalizerManager.applyState(eqState)
                }
            }
        }

        serviceScope.launch {
            app.preferences.settingsFlow.collect { settings ->
                player.pauseAtEndOfMediaItems = !settings.gaplessPlayback
            }
        }

        val launchIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val sessionActivity = PendingIntent.getActivity(
            this,
            0,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        mediaSession = MediaSession.Builder(this, player)
            .setSessionActivity(sessionActivity)
            .build()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_PLAY_PAUSE -> {
                exoPlayer?.let { p ->
                    if (p.isPlaying) p.pause() else p.play()
                    notifyWidgetUpdate(p)
                }
            }
            ACTION_NEXT -> {
                exoPlayer?.let { p ->
                    if (p.hasNextMediaItem()) p.seekToNextMediaItem()
                    notifyWidgetUpdate(p)
                }
            }
            ACTION_PREV -> {
                exoPlayer?.let { p ->
                    if (p.currentPosition > 3000L) p.seekTo(0L)
                    else if (p.hasPreviousMediaItem()) p.seekToPreviousMediaItem()
                    notifyWidgetUpdate(p)
                }
            }
        }
        return super.onStartCommand(intent, flags, startId)
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? {
        return mediaSession
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        val app = application as LumaApplication
        val player = exoPlayer
        serviceScope.launch {
            val bgEnabled = app.preferences.settingsFlow.first().backgroundPlayback
            if (!bgEnabled || player == null || !player.playWhenReady) {
                stopSelf()
            }
        }
    }

    override fun onDestroy() {
        val app = application as LumaApplication
        app.equalizerManager.release()
        app.audioSpectrumSink.reset()
        mediaSession?.run {
            player.release()
            release()
        }
        mediaSession = null
        exoPlayer = null
        activePlayer = null
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun notifyWidgetUpdate(player: Player) {
        val meta = player.currentMediaItem?.mediaMetadata
        LumaWidgetProvider.updateAllWidgets(
            context = this,
            title = meta?.title?.toString() ?: getString(R.string.no_track_playing),
            subtitle = meta?.artist?.toString() ?: getString(R.string.tap_to_open),
            isPlaying = player.isPlaying
        )
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.notification_channel_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = getString(R.string.notification_channel_desc)
                setShowBadge(false)
            }
            val manager = getSystemService(NotificationManager::class.java)
            manager?.createNotificationChannel(channel)
        }
    }
}
