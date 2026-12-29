package com.aura.ai.media

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.drawable.Icon
import android.media.MediaMetadata
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.os.Build
import android.os.IBinder
import com.aura.ai.R
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.*
import javax.inject.Inject

/**
 * Keeps read-aloud running while the app is in the background. It owns no speech logic: [TtsController] does the speaking,
 * and this foreground service only mirrors its state in a media notification and a [MediaSession] (so headset and Bluetooth
 * buttons work). It stops itself when playback ends, and when the app's task is swiped away.
 *
 * Privacy: the notification never contains message text (it is shown on the lock screen); it only shows progress.
 */
@AndroidEntryPoint
class SpeechPlaybackService : Service() {
    @Inject lateinit var tts: TtsController
    private var session: MediaSession? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var watcher: Job? = null

    companion object {
        private const val CHANNEL = "speech_playback"
        private const val NOTIFICATION_ID = 4101
        private const val A_PAUSE = "com.aura.ai.speech.PAUSE"
        private const val A_RESUME = "com.aura.ai.speech.RESUME"
        private const val A_NEXT = "com.aura.ai.speech.NEXT"
        private const val A_PREV = "com.aura.ai.speech.PREV"
        private const val A_STOP = "com.aura.ai.speech.STOP"

        /** Called when playback begins while the app is visible (the only time Android lets us start a foreground service). */
        fun start(ctx: Context) {
            try { ctx.startForegroundService(Intent(ctx, SpeechPlaybackService::class.java)) }
            catch (e: IllegalStateException) { /* not allowed right now: reading still works while the app is open */ }
            catch (e: SecurityException) { }
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CHANNEL, getString(R.string.speech_channel_name), NotificationManager.IMPORTANCE_LOW).apply { setShowBadge(false) })
        session = MediaSession(this, "AuraSpeech").apply {
            setCallback(object : MediaSession.Callback() {
                override fun onPlay() = tts.resume()
                override fun onPause() = tts.pause()
                override fun onSkipToNext() = tts.next()
                override fun onSkipToPrevious() = tts.previous()
                override fun onStop() = tts.stop()
            })
            setMetadata(MediaMetadata.Builder().putString(MediaMetadata.METADATA_KEY_TITLE, getString(R.string.speech_reading)).build())
            isActive = true
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            A_PAUSE -> tts.pause(); A_RESUME -> tts.resume(); A_NEXT -> tts.next(); A_PREV -> tts.previous(); A_STOP -> tts.stop()
        }
        val pb = tts.playback.value
        // Android requires startForeground() soon after startForegroundService(), even if we are about to stop.
        val n = build(pb)
        if (Build.VERSION.SDK_INT >= 29) startForeground(NOTIFICATION_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK) else startForeground(NOTIFICATION_ID, n)
        if (pb == null) { shutDown(); return START_NOT_STICKY }
        if (watcher == null) watcher = scope.launch { tts.playback.collect { update(it) } }
        return START_NOT_STICKY
    }

    private fun update(pb: TtsController.Playback?) {
        if (pb == null) { shutDown(); return }
        session?.setPlaybackState(
            PlaybackState.Builder()
                .setActions(PlaybackState.ACTION_PLAY or PlaybackState.ACTION_PAUSE or PlaybackState.ACTION_PLAY_PAUSE or PlaybackState.ACTION_SKIP_TO_NEXT or PlaybackState.ACTION_SKIP_TO_PREVIOUS or PlaybackState.ACTION_STOP)
                .setState(if (pb.paused) PlaybackState.STATE_PAUSED else PlaybackState.STATE_PLAYING, PlaybackState.PLAYBACK_POSITION_UNKNOWN, 1f).build(),
        )
        getSystemService(NotificationManager::class.java).notify(NOTIFICATION_ID, build(pb))
    }

    private fun shutDown() {
        watcher?.cancel(); watcher = null
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun action(icon: Int, label: Int, a: String): Notification.Action =
        Notification.Action.Builder(
            Icon.createWithResource(this, icon), getString(label),
            PendingIntent.getService(this, a.hashCode(), Intent(this, SpeechPlaybackService::class.java).setAction(a), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT),
        ).build()

    private fun build(pb: TtsController.Playback?): Notification {
        val open = packageManager.getLaunchIntentForPackage(packageName)?.let {
            PendingIntent.getActivity(this, 0, it, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        }
        val paused = pb?.paused == true
        val b = Notification.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_speech)
            .setContentTitle(getString(R.string.app_name))
            .setContentText(if (pb != null) getString(R.string.speech_progress, pb.index + 1, pb.total) else getString(R.string.speech_reading))
            .setSubText(getString(R.string.speech_reading))
            .setContentIntent(open)
            .setOnlyAlertOnce(true)
            .setOngoing(!paused)
            .setCategory(Notification.CATEGORY_TRANSPORT)
            .setVisibility(Notification.VISIBILITY_PRIVATE)
            .addAction(action(android.R.drawable.ic_media_previous, R.string.speech_prev, A_PREV))
            .addAction(if (paused) action(android.R.drawable.ic_media_play, R.string.speech_play, A_RESUME) else action(android.R.drawable.ic_media_pause, R.string.speech_pause, A_PAUSE))
            .addAction(action(android.R.drawable.ic_media_next, R.string.speech_next, A_NEXT))
            .addAction(action(android.R.drawable.ic_menu_close_clear_cancel, R.string.stop_speaking, A_STOP))
        session?.let { b.setStyle(Notification.MediaStyle().setMediaSession(it.sessionToken).setShowActionsInCompactView(0, 1, 2)) }
        return b.build()
    }

    /** The user swiped the app away: stop reading instead of leaving an orphaned service. */
    override fun onTaskRemoved(rootIntent: Intent?) { tts.stop(); shutDown(); super.onTaskRemoved(rootIntent) }

    override fun onDestroy() {
        scope.cancel()
        session?.run { isActive = false; release() }; session = null
        super.onDestroy()
    }
}
