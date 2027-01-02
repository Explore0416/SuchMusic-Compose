package com.suchmusic.compose.media

import com.suchmusic.compose.data.repo.MusicRepository
import com.suchmusic.compose.data.store.EqPreset
import com.suchmusic.compose.data.store.LibraryStore
import com.suchmusic.compose.data.store.PlayHistoryStore
import com.suchmusic.compose.data.store.SettingsStore
import com.suchmusic.compose.model.Lyrics
import com.suchmusic.compose.model.PlayMode
import com.suchmusic.compose.model.Song
import com.suchmusic.compose.model.Source
import kotlin.random.Random
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * 全局唯一的播放控制器（Application 级单例）。
 *
 * 并发约定：
 * - 所有公开方法只在主线程调用；异步只有 `loadJob` / `lyricsJob` / `tickerJob`
 * - 每次切歌 `loadToken++`，过期的取链 / 歌词 / 回调结果一律丢弃
 * - 进度拆到独立的 [progress] Flow，状态变化才更新 [state]
 */
class PlayerController(
    private val repo: MusicRepository,
    private val library: LibraryStore,
    private val settings: SettingsStore,
    private val engine: PlaybackEngine,
    private val focus: AudioFocus,
    private val scope: CoroutineScope,
    private val playHistory: PlayHistoryStore? = null,
) : PlaybackEngine.Callbacks {

    /** 由 AppGraph 注入：开始播放时拉起前台服务（通知 / 锁屏控制）。 */
    var onPlaybackStarted: (() -> Unit)? = null

    /** 由 AppGraph 注入：清空队列时通知服务退出。 */
    var onPlaybackStopped: (() -> Unit)? = null

    /** 由 AppGraph 注入：曲目结算完成度 / 跳过时同步给推荐反馈引擎。 */
    var onTrackFinished: ((song: Song, completion: Double) -> Unit)? = null

    private val restored = library.snapshot.savedQueue

    private val _state = MutableStateFlow(
        if (restored != null && restored.songs.isNotEmpty()) {
            val index = restored.index.coerceIn(0, restored.songs.lastIndex)
            PlayerState(
                current = restored.songs[index],
                queue = restored.songs,
                index = index,
                mode = restored.mode,
                durationMs = restored.songs[index].durationMs,
            )
        } else {
            PlayerState()
        },
    )
    val state: StateFlow<PlayerState> = _state.asStateFlow()

    private val _progress = MutableStateFlow(restored?.positionMs ?: 0L)
    val progress: StateFlow<Long> = _progress.asStateFlow()

    private var loadToken = 0
    private var preparingToken = -1
    private var readyToken = -1
    private var pendingResumeMs = restored?.positionMs ?: 0L
    private var resumeOnFocusGain = false

    private var loadJob: Job? = null
    private var lyricsJob: Job? = null
    private var tickerJob: Job? = null

    /** 当前这首是否已经记录过一次「开始播放」，用于计算完成度 / 跳过 */
    private var currentStarted = false
    private var currentFinalized = false

    init {
        engine.callbacks = this
        focus.onEvent = ::onFocusChanged
    }

    // ── 公开控制接口 ──

    fun playQueue(songs: List<Song>, startIndex: Int) {
        if (songs.isEmpty()) return
        finalizePlayed()
        val index = startIndex.coerceIn(0, songs.lastIndex)
        pendingResumeMs = 0L
        val mode = _state.value.mode
        val eq = _state.value.eqSupported
        _state.value = _state.value.copy(
            queue = songs,
            index = index,
            current = songs[index],
            mode = mode,
            eqSupported = eq,
            error = null,
        )
        loadCurrent()
    }

    /** 下一首播放：插到当前曲目之后；若队列为空则直接开始播放。 */
    fun enqueueNext(song: Song) {
        val snapshot = _state.value
        if (snapshot.queue.isEmpty() || snapshot.current == null) {
            playQueue(listOf(song), 0)
            return
        }
        if (snapshot.current.key == song.key) return
        val existingIdx = snapshot.queue.indexOfFirst { it.key == song.key }
        val nextQueue = snapshot.queue.toMutableList()
        var currentIdx = snapshot.index
        if (existingIdx >= 0) {
            nextQueue.removeAt(existingIdx)
            if (existingIdx < currentIdx) currentIdx--
        }
        val insertAt = (currentIdx + 1).coerceIn(0, nextQueue.size)
        nextQueue.add(insertAt, song)
        _state.value = snapshot.copy(queue = nextQueue, index = currentIdx)
        persistQueue()
    }

    /** 追加到当前队列末尾（若队列为空直接播放）。 */
    fun addToQueueEnd(song: Song) {
        val snapshot = _state.value
        if (snapshot.queue.isEmpty() || snapshot.current == null) {
            playQueue(listOf(song), 0)
            return
        }
        if (snapshot.queue.any { it.key == song.key }) return
        _state.value = snapshot.copy(queue = snapshot.queue + song)
        persistQueue()
    }

    fun playAt(index: Int) {
        val songs = _state.value.queue
        if (index !in songs.indices) return
        playQueue(songs, index)
    }

    fun toggle() {
        val snapshot = _state.value
        if (snapshot.current == null) return
        if (snapshot.error != null) {
            loadCurrent(_progress.value)
            return
        }
        if (readyToken == loadToken && readyToken >= 0) {
            if (snapshot.isPlaying) {
                pauseInternal()
            } else {
                focus.request()
                engine.setVolume(lastVolume)
                engine.play()
                _state.value = _state.value.copy(isPlaying = true)
                ensureTicker(loadToken)
                onPlaybackStarted?.invoke()
            }
        } else if (!snapshot.isBuffering) {
            // 恢复上次播放现场（尚未加载音源）或已自然播完
            loadCurrent(_progress.value)
        }
        // 正在缓冲时点击忽略（加载完成会自动开始播放）
    }

    fun playNext() = advance(1)

    fun playPrevious() {
        val snapshot = _state.value
        if (snapshot.queue.isEmpty()) return
        if (readyToken == loadToken && readyToken >= 0 && _progress.value > RESTART_THRESHOLD_MS) {
            seekTo(0L)
        } else {
            advance(-1)
        }
    }

    fun seekTo(positionMs: Long) {
        val snapshot = _state.value
        if (snapshot.current == null) return
        val duration = snapshot.durationMs
        val target = if (duration > 0L) positionMs.coerceIn(0L, duration) else positionMs.coerceAtLeast(0L)
        if (readyToken == loadToken && readyToken >= 0) engine.seekTo(target)
        _progress.value = target
        persistQueue()
    }

    fun seekToFraction(fraction: Float) {
        val duration = _state.value.durationMs
        if (duration > 0L) seekTo((fraction.coerceIn(0f, 1f) * duration).toLong())
    }

    fun setMode(mode: PlayMode) {
        if (_state.value.mode == mode) return
        _state.value = _state.value.copy(mode = mode)
        persistQueue()
    }

    fun cycleMode() = setMode(_state.value.mode.next())

    fun applyEqualizer(preset: EqPreset) {
        val supported = engine.applyEqualizer(preset)
        _state.value = _state.value.copy(eqSupported = supported)
    }

    fun removeAt(index: Int) {
        val snapshot = _state.value
        if (index !in snapshot.queue.indices) return
        val queue = snapshot.queue.toMutableList().also { it.removeAt(index) }
        if (queue.isEmpty()) {
            stopAndClear()
            return
        }
        when {
            index < snapshot.index -> {
                _state.value = snapshot.copy(queue = queue, index = snapshot.index - 1)
            }

            index == snapshot.index -> {
                finalizePlayed()
                val nextIndex = index.coerceAtMost(queue.lastIndex)
                _state.value = snapshot.copy(
                    queue = queue,
                    index = nextIndex,
                    current = queue[nextIndex],
                    error = null,
                )
                loadCurrent()
                return
            }

            else -> {
                _state.value = snapshot.copy(queue = queue)
            }
        }
        persistQueue()
    }

    fun clearQueue() = stopAndClear()

    fun retry() {
        if (_state.value.current != null) loadCurrent(_progress.value)
    }

    fun release() {
        finalizePlayed()
        loadToken++
        loadJob?.cancel()
        lyricsJob?.cancel()
        stopTicker()
        focus.abandon()
        engine.release()
    }

    // ── 内部实现 ──

    private fun loadCurrent(resumeMs: Long = 0L) {
        val song = _state.value.current ?: return
        loadJob?.cancel()
        lyricsJob?.cancel()
        stopTicker()
        val token = ++loadToken
        readyToken = -1
        preparingToken = -1
        pendingResumeMs = resumeMs

        _state.value = _state.value.copy(
            isBuffering = true,
            isPlaying = false,
            error = null,
            durationMs = song.durationMs.takeIf { it > 0L } ?: _state.value.durationMs,
            lyrics = Lyrics.Empty,
            lyricsLoading = song.source != Source.Local,
        )

        loadLyrics(song, token)

        loadJob = scope.launch {
            val result = repo.resolveUrl(song)
            if (token != loadToken) return@launch
            val url = result.getOrNull()
            if (url == null) {
                fail(result.exceptionOrNull()?.message ?: "无法获取播放地址")
                return@launch
            }
            preparingToken = token
            engine.prepare(url)
        }
    }

    private fun loadLyrics(song: Song, token: Int) {
        if (song.source == Source.Local) return
        lyricsJob = scope.launch {
            val lyrics = repo.lyrics(song).getOrDefault(Lyrics.Empty)
            if (token == loadToken) {
                _state.value = _state.value.copy(lyrics = lyrics, lyricsLoading = false)
            }
        }
    }

    private fun ensureTicker(token: Int) {
        tickerJob?.cancel()
        tickerJob = scope.launch {
            var ticks = 0
            while (isActive && token == loadToken) {
                delay(TICK_MS)
                if (!_state.value.isPlaying) break
                val position = engine.positionMs
                if (position != _progress.value) _progress.value = position
                if (++ticks % PERSIST_EVERY_TICKS == 0) persistQueue()
            }
        }
    }

    private fun stopTicker() {
        tickerJob?.cancel()
        tickerJob = null
    }

    private fun pauseInternal() {
        engine.pause()
        stopTicker()
        if (_state.value.isPlaying) {
            _state.value = _state.value.copy(isPlaying = false)
        }
        persistQueue()
        // 收回焦点，避免占用其它应用的音频焦点；恢复播放时重新申请
        focus.abandon()
    }

    private fun advance(step: Int) {
        val snapshot = _state.value
        val queue = snapshot.queue
        if (queue.isEmpty() || snapshot.index !in queue.indices) return
        finalizePlayed()
        val mode = snapshot.mode

        val target: Int = when (mode) {
            PlayMode.Shuffle -> randomOther(snapshot.index, queue.size)
            PlayMode.RepeatAll -> ((snapshot.index + step) % queue.size + queue.size) % queue.size
            PlayMode.RepeatOne -> snapshot.index + step
            PlayMode.Sequential -> snapshot.index + step
        }

        if (target !in queue.indices) {
            if (step > 0) {
                finishQueueAtEnd()
            } else if (readyToken == loadToken && readyToken >= 0) {
                engine.seekTo(0L)
                _progress.value = 0L
                snapshot.current?.let { markStarted(it) }
            } else {
                loadCurrent(0L)
            }
            return
        }

        if (target == snapshot.index) {
            // 单曲队列 / 列表循环只有一首：从头再放
            if (readyToken == loadToken && readyToken >= 0) {
                engine.seekTo(0L)
                _progress.value = 0L
                if (!snapshot.isPlaying) {
                    engine.play()
                    _state.value = _state.value.copy(isPlaying = true)
                    ensureTicker(loadToken)
                    onPlaybackStarted?.invoke()
                }
                snapshot.current?.let { markStarted(it) }
            } else {
                loadCurrent(0L)
            }
            return
        }

        _state.value = snapshot.copy(index = target, current = queue[target], error = null)
        loadCurrent()
    }

    private fun finishQueueAtEnd() {
        loadToken++
        preparingToken = -1
        readyToken = -1
        loadJob?.cancel()
        stopTicker()
        engine.stop()
        focus.abandon()
        _progress.value = 0L
        _state.value = _state.value.copy(isPlaying = false, isBuffering = false)
        persistQueue()
    }

    private fun stopAndClear() {
        finalizePlayed()
        loadToken++
        preparingToken = -1
        readyToken = -1
        loadJob?.cancel()
        lyricsJob?.cancel()
        stopTicker()
        engine.stop()
        focus.abandon()
        _progress.value = 0L
        val mode = _state.value.mode
        val eq = _state.value.eqSupported
        _state.value = PlayerState(mode = mode, eqSupported = eq)
        library.saveQueue(emptyList(), 0, 0L, mode)
        onPlaybackStopped?.invoke()
    }

    private fun fail(message: String) {
        stopTicker()
        readyToken = -1
        preparingToken = -1
        focus.abandon()
        _state.value = _state.value.copy(
            isPlaying = false,
            isBuffering = false,
            error = message,
        )
    }

    private fun markStarted(song: Song) {
        currentStarted = true
        currentFinalized = false
        val hour = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY)
        playHistory?.recordStart(song, hour)
    }

    private fun finalizePlayed(completion: Double? = null) {
        if (!currentStarted || currentFinalized) return
        val song = _state.value.current ?: return
        val duration = _state.value.durationMs
        val ratio = completion ?: if (duration > 0L) {
            _progress.value.toDouble() / duration.toDouble()
        } else {
            0.0
        }
        playHistory?.recordFinish(song.key, ratio)
        onTrackFinished?.invoke(song, ratio)
        currentFinalized = true
    }

    private fun persistQueue() {
        val snapshot = _state.value
        library.saveQueue(snapshot.queue, snapshot.index, _progress.value, snapshot.mode)
    }

    private fun randomOther(currentIndex: Int, size: Int): Int {
        if (size <= 1) return currentIndex
        var candidate = Random.nextInt(size)
        if (candidate == currentIndex) candidate = (candidate + 1) % size
        return candidate
    }

    private fun onFocusChanged(event: FocusEvent) {
        when (event) {
            FocusEvent.Duck -> {
                engine.setVolume(DUCK_VOLUME)
            }

            FocusEvent.Loss -> {
                resumeOnFocusGain = false
                if (_state.value.isPlaying) pauseInternal()
                focus.abandon()
            }

            FocusEvent.LossTransient -> {
                resumeOnFocusGain = _state.value.isPlaying
                if (_state.value.isPlaying) pauseInternal()
            }

            FocusEvent.Gain -> {
                engine.setVolume(lastVolume)
                if (resumeOnFocusGain && !_state.value.isPlaying && readyToken == loadToken && readyToken >= 0) {
                    engine.play()
                    _state.value = _state.value.copy(isPlaying = true)
                    ensureTicker(loadToken)
                    onPlaybackStarted?.invoke()
                }
                resumeOnFocusGain = false
            }
        }
    }

    // ── PlaybackEngine.Callbacks ──

    override fun onPrepared(durationMs: Long) {
        if (preparingToken != loadToken) return
        readyToken = loadToken
        val song = _state.value.current ?: return
        val duration = durationMs.takeIf { it > 0L } ?: _state.value.durationMs
        val resumeAt = pendingResumeMs
        pendingResumeMs = 0L

        _state.value = _state.value.copy(
            isBuffering = false,
            isPlaying = true,
            durationMs = duration,
            error = null,
        )
        if (resumeAt > 0L) {
            val target = if (duration > 0L) resumeAt.coerceAtMost(duration) else resumeAt
            engine.seekTo(target)
            _progress.value = target
        } else {
            _progress.value = 0L
        }
        val eqSupported = engine.applyEqualizer(settings.state.value.eqPreset)
        _state.value = _state.value.copy(eqSupported = eqSupported)
        focus.request()
        engine.setVolume(lastVolume)
        engine.play()
        ensureTicker(loadToken)
        onPlaybackStarted?.invoke()
        library.addRecent(song)
        markStarted(song)
        persistQueue()
    }

    override fun onCompletion() {
        val snapshot = _state.value
        if (snapshot.current == null) return
        if (preparingToken != loadToken && readyToken != loadToken) return
        finalizePlayed(1.0)
        if (snapshot.mode == PlayMode.RepeatOne) {
            engine.seekTo(0L)
            _progress.value = 0L
            if (!snapshot.isPlaying) {
                engine.play()
                _state.value = snapshot.copy(isPlaying = true)
                ensureTicker(loadToken)
                onPlaybackStarted?.invoke()
            }
            markStarted(snapshot.current)
        } else {
            advance(1)
        }
    }

    override fun onError(message: String) {
        if (preparingToken == loadToken || readyToken == loadToken) fail(message)
    }

    override fun onBufferingChanged(buffering: Boolean) {
        if (preparingToken == loadToken || readyToken == loadToken) {
            if (_state.value.isBuffering != buffering) {
                _state.value = _state.value.copy(isBuffering = buffering)
            }
        }
    }

    private var lastVolume: Float = 1f

    companion object {
        const val TICK_MS = 200L
        private const val PERSIST_EVERY_TICKS = 25
        private const val RESTART_THRESHOLD_MS = 3_000L
        private const val DUCK_VOLUME = 0.25f
    }
}
