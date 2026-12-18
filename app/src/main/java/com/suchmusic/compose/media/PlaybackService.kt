package com.suchmusic.compose.media

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.media.MediaMetadata
import android.media.session.MediaSession
import android.media.session.PlaybackState as SystemPlaybackState
import android.os.Build
import android.os.IBinder
import com.suchmusic.compose.MainActivity
import com.suchmusic.compose.R
import com.suchmusic.compose.SuchMusicApp
import com.suchmusic.compose.model.Song
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * 后台播放前台服务：持有 `MediaSession`（锁屏 / 蓝牙 / 系统媒体控制）与媒体通知。
 *
 * 播放本身由进程级 [PlayerController] 持有；服务只做「通知 + 会话」的投影，
 * 系统回调统一转回控制器方法。
 */
class PlaybackService : Service() {

    private lateinit var playerController: PlayerController
    private lateinit var artwork: ArtworkLoader
    private lateinit var session: MediaSession
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private var foregroundStarted = false
    private var lastMetadataKey: String? = null
    private var lastSessionSecond = -1L
    private var progressJob: Job? = null

    override fun onCreate() {
        super.onCreate()
        val graph = (application as SuchMusicApp).graph
        playerController = graph.playerController
        artwork = graph.artworkLoader
        createChannel()

        session = MediaSession(this, "SuchMusic").apply {
            setCallback(object : MediaSession.Callback() {
                override fun onPlay() {
                    if (!playerController.state.value.isPlaying) playerController.toggle()
                }

                override fun onPause() {
                    if (playerController.state.value.isPlaying) playerController.toggle()
                }

                override fun onSkipToNext() = playerController.playNext()

                override fun onSkipToPrevious() = playerController.playPrevious()

                override fun onSeekTo(pos: Long) = playerController.seekTo(pos)

                override fun onStop() = playerController.clearQueue()
            })
            isActive = true
        }

        scope.launch {
            playerController.state.collect { state ->
                if (state.current == null) {
                    stopSelfSafely()
                    return@collect
                }
                updateMetadata(state.current, state.durationMs)
                updateSessionState(state, playerController.progress.value)
                if (state.isPlaying) ensureForeground()
                notifyState(state)
            }
        }
        progressJob = scope.launch {
            playerController.progress.collect { position ->
                val state = playerController.state.value
                val second = position / 1000L
                if (state.current != null && second != lastSessionSecond) {
                    lastSessionSecond = second
                    updateSessionState(state, position)
                }
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> {
                val state = playerController.state.value
                if (state.current == null) {
                    stopSelfSafely()
                } else {
                    ensureForeground()
                }
            }

            ACTION_TOGGLE -> playerController.toggle()
            ACTION_NEXT -> playerController.playNext()
            ACTION_PREVIOUS -> playerController.playPrevious()
            ACTION_PAUSE -> if (playerController.state.value.isPlaying) playerController.toggle()
            ACTION_STOP -> {
                playerController.clearQueue()
                stopSelfSafely()
            }
        }
        return START_NOT_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        progressJob?.cancel()
        scope.cancel()
        runCatching { session.isActive = false; session.release() }
        foregroundStarted = false
        super.onDestroy()
    }

    // ── 通知 / 会话 ──

    private fun createChannel() {
        val manager = getSystemService(NotificationManager::class.java) ?: return
        val channel = NotificationChannel(CHANNEL_ID, getString(R.string.channel_name), NotificationManager.IMPORTANCE_LOW).apply {
            description = getString(R.string.channel_desc)
            setShowBadge(false)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        }
        manager.createNotificationChannel(channel)
    }

    private fun ensureForeground() {
        if (foregroundStarted) return
        val notification = buildNotification(playerController.state.value)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
        foregroundStarted = true
    }

    private fun notifyState(state: PlayerState) {
        val manager = getSystemService(NotificationManager::class.java) ?: return
        if (state.current == null) return
        runCatching { manager.notify(NOTIFICATION_ID, buildNotification(state)) }
    }

    private fun stopSelfSafely() {
        if (foregroundStarted) {
            stopForeground(STOP_FOREGROUND_REMOVE)
            foregroundStarted = false
        }
        runCatching { stopSelf() }
    }

    private fun buildNotification(state: PlayerState): Notification {
        val song = state.current ?: Song.Empty
        val contentIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

        val prevIntent = actionIntent(ACTION_PREVIOUS, REQUEST_PREVIOUS)
        val toggleIntent = actionIntent(ACTION_TOGGLE, REQUEST_TOGGLE)
        val nextIntent = actionIntent(ACTION_NEXT, REQUEST_NEXT)

        val builder = Notification.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_music)
            .setContentTitle(song.name.ifBlank { "SuchMusic" })
            .setContentText(if (state.error != null) state.error else song.artist)
            .setContentIntent(contentIntent)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setCategory(Notification.CATEGORY_TRANSPORT)
            .setShowWhen(false)
            .setOnlyAlertOnce(true)
            .setOngoing(state.isPlaying)
            .addAction(Notification.Action.Builder(R.drawable.ic_skip_previous, "上一首", prevIntent).build())
            .addAction(
                Notification.Action.Builder(
                    if (state.isPlaying) R.drawable.ic_pause else R.drawable.ic_play,
                    if (state.isPlaying) "暂停" else "播放",
                    toggleIntent,
                ).build(),
            )
            .addAction(Notification.Action.Builder(R.drawable.ic_skip_next, "下一首", nextIntent).build())
            .setStyle(
                Notification.MediaStyle()
                    .setMediaSession(session.sessionToken)
                    .setShowActionsInCompactView(0, 1, 2),
            )

        artwork.peek(song.coverUrl)?.let { bitmap -> setLargeIconSafely(builder, bitmap) }
        return builder.build()
    }

    private fun setLargeIconSafely(builder: Notification.Builder, bitmap: Bitmap) {
        runCatching { builder.setLargeIcon(bitmap) }
    }

    private fun actionIntent(action: String, requestCode: Int): PendingIntent =
        PendingIntent.getService(
            this,
            requestCode,
            Intent(this, PlaybackService::class.java).setAction(action),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

    private fun updateMetadata(song: Song, durationMs: Long) {
        val metadataKey = "${song.key}#$durationMs"
        if (metadataKey == lastMetadataKey) return
        lastMetadataKey = metadataKey
        val builder = MediaMetadata.Builder()
            .putString(MediaMetadata.METADATA_KEY_TITLE, song.name)
            .putString(MediaMetadata.METADATA_KEY_ARTIST, song.artist)
            .putString(MediaMetadata.METADATA_KEY_ALBUM, song.album)
            .putLong(MediaMetadata.METADATA_KEY_DURATION, durationMs)
        artwork.peek(song.coverUrl)?.let { bitmap ->
            runCatching { builder.putBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART, bitmap) }
        }
        runCatching { session.setMetadata(builder.build()) }
    }

    private fun updateSessionState(state: PlayerState, positionMs: Long) {
        val playbackState = when {
            state.isBuffering -> SystemPlaybackState.STATE_BUFFERING
            state.isPlaying -> SystemPlaybackState.STATE_PLAYING
            state.error != null -> SystemPlaybackState.STATE_ERROR
            else -> SystemPlaybackState.STATE_PAUSED
        }
        val speed = if (state.isPlaying) 1f else 0f
        val actions = SystemPlaybackState.ACTION_PLAY or
            SystemPlaybackState.ACTION_PAUSE or
            SystemPlaybackState.ACTION_PLAY_PAUSE or
            SystemPlaybackState.ACTION_SEEK_TO or
            SystemPlaybackState.ACTION_SKIP_TO_NEXT or
            SystemPlaybackState.ACTION_SKIP_TO_PREVIOUS or
            SystemPlaybackState.ACTION_STOP
        val builder = SystemPlaybackState.Builder()
            .setActions(actions)
            .setState(playbackState, positionMs.coerceAtLeast(0L), speed)
            .setErrorMessage(if (playbackState == SystemPlaybackState.STATE_ERROR) state.error else null)
        runCatching { session.setPlaybackState(builder.build()) }
    }

    companion object {
        const val CHANNEL_ID = "suchmusic.playback"
        const val NOTIFICATION_ID = 1001
        const val ACTION_START = "com.suchmusic.compose.action.START"
        const val ACTION_TOGGLE = "com.suchmusic.compose.action.TOGGLE"
        const val ACTION_NEXT = "com.suchmusic.compose.action.NEXT"
        const val ACTION_PREVIOUS = "com.suchmusic.compose.action.PREVIOUS"
        const val ACTION_PAUSE = "com.suchmusic.compose.action.PAUSE"
        const val ACTION_STOP = "com.suchmusic.compose.action.STOP"

        private const val REQUEST_PREVIOUS = 1
        private const val REQUEST_TOGGLE = 2
        private const val REQUEST_NEXT = 3

        fun start(context: Context) {
            runCatching {
                context.startForegroundService(
                    Intent(context, PlaybackService::class.java).setAction(ACTION_START),
                )
            }
        }

        fun stop(context: Context) {
            runCatching { context.stopService(Intent(context, PlaybackService::class.java)) }
        }
    }
}
