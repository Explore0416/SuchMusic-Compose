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
import android.graphics.drawable.Icon
import android.media.MediaMetadata
import android.media.session.MediaSession
import android.media.session.PlaybackState as SystemPlaybackState
import android.os.Build
import android.os.Bundle
import android.os.IBinder
import com.suchmusic.compose.MainActivity
import com.suchmusic.compose.R
import com.suchmusic.compose.SuchMusicApp
import com.suchmusic.compose.model.Lyrics
import com.suchmusic.compose.model.Song
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/**
 * 后台播放前台服务：持有 `MediaSession`（锁屏 / 蓝牙 / 系统媒体控制 / ColorOS & OriginOS 完整歌词元数据）
 * 与双通道通知：
 * 1. [NOTIFICATION_ID]：标准 `MediaStyle` 前台播放控制卡片；
 * 2. [ISLAND_NOTIFICATION_ID]：独立无 `MediaStyle` 的「灵动岛 / 实况歌词胶囊」通知（小米超级岛 / vivo 原子岛 / 魅族状态栏 / Android 16+ Live Updates）。
 */
class PlaybackService : Service() {

    private lateinit var playerController: PlayerController
    private lateinit var artwork: ArtworkLoader
    private lateinit var session: MediaSession
    private lateinit var graph: com.suchmusic.compose.AppGraph
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private var foregroundStarted = false
    private var lastMetadataSignature: String? = null
    private var lastVivoLrcSignature: String? = null
    private var lastSessionSecond = -1L
    private var progressJob: Job? = null

    private val brand: IslandBrand by lazy { IslandLyrics.currentBrand() }
    private var islandLyricsEnabled = true
    private var islandCapsuleActive = false
    private var lastLyricLine: String? = null
    private var lastLyricSongKey: String? = null

    private val supportsDedicatedIslandCapsule: Boolean
        get() = Build.VERSION.SDK_INT >= 36 ||
            brand == IslandBrand.Xiaomi ||
            brand == IslandBrand.Vivo ||
            brand == IslandBrand.Meizu

    override fun onCreate() {
        super.onCreate()
        graph = (application as SuchMusicApp).graph
        playerController = graph.playerController
        artwork = graph.artworkLoader
        islandLyricsEnabled = graph.settingsStore.state.value.islandLyrics
        createChannels()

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
                updateMetadata(state.current, state.durationMs, state.lyrics)
                updateSessionState(state, playerController.progress.value)
                if (state.isPlaying) ensureForeground()
                notifyState(state)
            }
        }
        progressJob = scope.launch {
            playerController.progress.collect { position ->
                val state = playerController.state.value
                if (state.current == null) return@collect
                val second = position / 1000L
                if (second != lastSessionSecond) {
                    lastSessionSecond = second
                    updateSessionState(state, position)
                }
                // 每次 200ms 进度推进即时检测跨句（仅在句变更时发通知），确保灵动岛歌词精准卡点不延迟
                refreshLyricLineIfNeeded(state, position)
            }
        }
        // 设置里切换「灵动岛歌词」时，立刻按新开关重绘当前通知与胶囊，不必等下一句
        scope.launch {
            graph.settingsStore.state
                .map { it.islandLyrics }
                .distinctUntilChanged()
                .drop(1)
                .collect { enabled ->
                    islandLyricsEnabled = enabled
                    val state = playerController.state.value
                    if (state.current != null) {
                        notifyState(state)
                    } else if (!enabled) {
                        dismissIslandCapsule(Song.Empty)
                    }
                }
        }
    }

    /** 当前应展示在通知 / 灵动岛上的歌词；关闭开关、无歌词或尚未开唱时返回 null。 */
    private fun lyricAt(state: PlayerState, positionMs: Long): String? {
        if (!islandLyricsEnabled) return null
        val song = state.current ?: return null
        if (state.lyrics.isEmpty) return null
        if (lastLyricSongKey != song.key) {
            lastLyricSongKey = song.key
            lastLyricLine = null
        }
        return IslandLyrics.currentLine(state.lyrics, positionMs)
    }

    private fun refreshLyricLineIfNeeded(state: PlayerState, positionMs: Long) {
        val lyric = lyricAt(state, positionMs)
        if (lyric != lastLyricLine) {
            lastLyricLine = lyric
            notifyState(state)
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
        dismissIslandCapsule(playerController.state.value.current ?: Song.Empty)
        try {
            session.isActive = false
            session.release()
        } catch (_: Throwable) {
        }
        foregroundStarted = false
        super.onDestroy()
    }

    // ── 通知 / 会话 ──

    private fun createChannels() {
        val manager = getSystemService(NotificationManager::class.java) ?: return
        val playbackChannel = NotificationChannel(
            CHANNEL_ID,
            getString(R.string.channel_name),
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = getString(R.string.channel_desc)
            setShowBadge(false)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        }
        manager.createNotificationChannel(playbackChannel)

        // 独立灵动岛 / Android 16 Live Updates 静默频道：IMPORTANCE_DEFAULT 且关闭声音与震动，
        // 避免 IMPORTANCE_MIN 被系统拒升实况胶囊，同时绝不响铃打扰。
        val islandChannel = NotificationChannel(
            ISLAND_CHANNEL_ID,
            getString(R.string.island_channel_name),
            NotificationManager.IMPORTANCE_DEFAULT,
        ).apply {
            description = getString(R.string.island_channel_desc)
            setSound(null, null)
            enableVibration(false)
            enableLights(false)
            setShowBadge(false)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        }
        manager.createNotificationChannel(islandChannel)
    }

    private fun ensureForeground() {
        if (foregroundStarted) return
        val state = playerController.state.value
        val notification = buildMediaNotification(state, lyricAt(state, playerController.progress.value))
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
        foregroundStarted = true
    }

    private fun notifyState(state: PlayerState) {
        val manager = getSystemService(NotificationManager::class.java) ?: return
        val song = state.current ?: return
        val position = playerController.progress.value
        val lyric = lyricAt(state, position)
        lastLyricLine = lyric
        try {
            manager.notify(NOTIFICATION_ID, buildMediaNotification(state, lyric))
        } catch (_: Throwable) {
        }
        syncIslandCapsule(manager, state, song, lyric, position)
    }

    private fun syncIslandCapsule(
        manager: NotificationManager,
        state: PlayerState,
        song: Song,
        lyric: String?,
        positionMs: Long,
    ) {
        if (!supportsDedicatedIslandCapsule || !islandLyricsEnabled || !state.isPlaying || lyric.isNullOrBlank()) {
            dismissIslandCapsule(song)
            return
        }
        val progressPercent = if (state.durationMs > 0L) {
            ((positionMs.coerceIn(0L, state.durationMs) * 100L) / state.durationMs).toInt()
        } else {
            -1
        }
        val cover = artwork.peek(song.coverUrl)
        val notification = buildIslandCapsuleNotification(
            song = song,
            lyric = lyric,
            progressPercent = progressPercent,
            cover = cover,
            ending = false,
        )
        try {
            manager.notify(ISLAND_NOTIFICATION_ID, notification)
            islandCapsuleActive = true
        } catch (_: Throwable) {
        }
    }

    private fun dismissIslandCapsule(song: Song) {
        if (!islandCapsuleActive) return
        val manager = getSystemService(NotificationManager::class.java) ?: return
        islandCapsuleActive = false
        try {
            if (brand == IslandBrand.Xiaomi || brand == IslandBrand.Vivo) {
                val endNotif = buildIslandCapsuleNotification(
                    song = song,
                    lyric = "",
                    progressPercent = -1,
                    cover = null,
                    ending = true,
                )
                manager.notify(ISLAND_NOTIFICATION_ID, endNotif)
            }
            manager.cancel(ISLAND_NOTIFICATION_ID)
        } catch (_: Throwable) {
        }
    }

    private fun stopSelfSafely() {
        dismissIslandCapsule(playerController.state.value.current ?: Song.Empty)
        if (foregroundStarted) {
            stopForeground(STOP_FOREGROUND_REMOVE)
            foregroundStarted = false
        }
        try {
            stopSelf()
        } catch (_: Throwable) {
        }
    }

    private fun mainContentIntent(): PendingIntent = PendingIntent.getActivity(
        this,
        0,
        Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private fun buildMediaNotification(state: PlayerState, lyric: String?): Notification {
        val song = state.current ?: Song.Empty
        val prevIntent = actionIntent(ACTION_PREVIOUS, REQUEST_PREVIOUS)
        val toggleIntent = actionIntent(ACTION_TOGGLE, REQUEST_TOGGLE)
        val nextIntent = actionIntent(ACTION_NEXT, REQUEST_NEXT)

        val builder = Notification.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_music)
            .setContentTitle(song.name.ifBlank { "SuchMusic" })
            .setContentText(
                when {
                    state.error != null -> state.error
                    lyric != null -> lyric
                    else -> song.artist
                },
            )
            .setContentIntent(mainContentIntent())
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setCategory(Notification.CATEGORY_TRANSPORT)
            .setShowWhen(false)
            .setOnlyAlertOnce(true)
            .setOngoing(state.isPlaying)
            .addAction(
                Notification.Action.Builder(
                    Icon.createWithResource(this, R.drawable.ic_skip_previous),
                    "上一首",
                    prevIntent,
                ).build(),
            )
            .addAction(
                Notification.Action.Builder(
                    Icon.createWithResource(this, if (state.isPlaying) R.drawable.ic_pause else R.drawable.ic_play),
                    if (state.isPlaying) "暂停" else "播放",
                    toggleIntent,
                ).build(),
            )
            .addAction(
                Notification.Action.Builder(
                    Icon.createWithResource(this, R.drawable.ic_skip_next),
                    "下一首",
                    nextIntent,
                ).build(),
            )
            .setStyle(
                Notification.MediaStyle()
                    .setMediaSession(session.sessionToken)
                    .setShowActionsInCompactView(0, 1, 2),
            )

        if (lyric != null) {
            try {
                builder.setSubText(song.artist.takeIf { it.isNotBlank() })
            } catch (_: Throwable) {
            }
        }
        artwork.peek(song.coverUrl)?.let { bitmap -> setLargeIconSafely(builder, bitmap) }
        return builder.build()
    }

    private fun buildIslandCapsuleNotification(
        song: Song,
        lyric: String,
        progressPercent: Int,
        cover: Bitmap?,
        ending: Boolean,
    ): Notification {
        val title = song.name.ifBlank { "SuchMusic" }
        val builder = Notification.Builder(this, ISLAND_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_music)
            .setContentTitle(if (ending) title else lyric.ifBlank { title })
            .setContentText(
                if (song.artist.isNotBlank()) "$title · ${song.artist}" else title,
            )
            .setContentIntent(mainContentIntent())
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setCategory(Notification.CATEGORY_STATUS)
            .setShowWhen(false)
            .setOnlyAlertOnce(true)
            .setOngoing(!ending)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            builder.setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE)
        }
        if (cover != null && !ending) {
            setLargeIconSafely(builder, cover)
        }
        IslandLyrics.applyIslandCapsuleExtras(
            context = this,
            builder = builder,
            brand = brand,
            songTitle = title,
            artist = song.artist,
            lyric = lyric,
            progressPercent = progressPercent,
            cover = cover,
            ending = ending,
        )
        val notification = builder.build()
        IslandLyrics.applyPostBuildFlags(notification, brand, ending)
        return notification
    }

    private fun setLargeIconSafely(builder: Notification.Builder, bitmap: Bitmap) {
        try {
            builder.setLargeIcon(bitmap)
        } catch (_: Throwable) {
        }
    }

    private fun actionIntent(action: String, requestCode: Int): PendingIntent =
        PendingIntent.getService(
            this,
            requestCode,
            Intent(this, PlaybackService::class.java).setAction(action),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

    private fun updateMetadata(song: Song, durationMs: Long, lyrics: Lyrics) {
        val cover = artwork.peek(song.coverUrl)
        val metadataSignature = "${song.key}#$durationMs#${lyrics.lines.size}#${lyrics.hasTranslation}#${cover != null}"
        if (metadataSignature == lastMetadataSignature) return
        lastMetadataSignature = metadataSignature

        val plainLrc = IslandLyrics.buildPlainLrcText(lyrics)
        val colorOsJson = IslandLyrics.buildColorOsLyricInfoJson(song, lyrics)
            ?: IslandLyrics.buildColorOsNoLyricInfoJson(song)

        val builder = MediaMetadata.Builder()
            .putString(MediaMetadata.METADATA_KEY_MEDIA_ID, song.key)
            .putString(MediaMetadata.METADATA_KEY_TITLE, song.name)
            .putString(MediaMetadata.METADATA_KEY_ARTIST, song.artist)
            .putString(MediaMetadata.METADATA_KEY_ALBUM, song.album)
            .putLong(MediaMetadata.METADATA_KEY_DURATION, durationMs)
            // vivo OriginOS 原子随身听 / 原子岛能力位掩码
            .putLong(IslandLyrics.VIVO_SUPPORT_EVENT_KEY, IslandLyrics.VIVO_SUPPORT_EVENT_ALL)
            // OPPO / 一加 / 真我 ColorOS 15/16/17 流体云完整歌词 JSON
            .putString(IslandLyrics.LYRIC_INFO_KEY, colorOsJson)

        val coverUrl = song.coverUrl?.trim()
        if (!coverUrl.isNullOrEmpty() && (coverUrl.startsWith("http://") || coverUrl.startsWith("https://"))) {
            builder.putString(MediaMetadata.METADATA_KEY_ART_URI, coverUrl)
            builder.putString(MediaMetadata.METADATA_KEY_ALBUM_ART_URI, coverUrl)
        }
        if (plainLrc != null) {
            // 通用 Android / OriginOS / 车载 CarLink 完整时间轴 LRC
            builder.putString(IslandLyrics.ANDROID_LYRIC_KEY, plainLrc)
            builder.putString(IslandLyrics.UCAR_LYRICS_WHOLE_KEY, plainLrc)
            builder.putLong(IslandLyrics.UCAR_LYRICS_STATUS_KEY, 0L)
            if (song.name.isNotBlank()) builder.putString(IslandLyrics.UCAR_TITLE_KEY, song.name)
            if (song.artist.isNotBlank()) builder.putString(IslandLyrics.UCAR_ARTIST_KEY, song.artist)
        }
        if (cover != null) {
            try {
                builder.putBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART, cover)
            } catch (_: Throwable) {
            }
        }
        try {
            session.setMetadata(builder.build())
        } catch (_: Throwable) {
        }

        // vivo OriginOS 原子随身听 / 原子岛实时歌词事件
        val vivoParams = IslandLyrics.buildVivoLrcChangeParams(plainLrc, song.key)
        val vivoSig = "${song.key}#${plainLrc?.length ?: 0}"
        if (vivoParams != null && vivoSig != lastVivoLrcSignature) {
            lastVivoLrcSignature = vivoSig
            try {
                val extras = Bundle().apply {
                    vivoParams.forEach { (k, v) -> putString(k, v) }
                }
                session.setExtras(extras)
            } catch (_: Throwable) {
            }
        }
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
        try {
            session.setPlaybackState(builder.build())
        } catch (_: Throwable) {
        }
    }

    companion object {
        const val CHANNEL_ID = "suchmusic.playback"
        const val ISLAND_CHANNEL_ID = "suchmusic.island_lyrics"
        const val NOTIFICATION_ID = 1001
        const val ISLAND_NOTIFICATION_ID = 1002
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
            try {
                context.startForegroundService(
                    Intent(context, PlaybackService::class.java).setAction(ACTION_START),
                )
            } catch (_: Throwable) {
            }
        }

        fun stop(context: Context) {
            try {
                context.stopService(Intent(context, PlaybackService::class.java))
            } catch (_: Throwable) {
            }
        }
    }
}
