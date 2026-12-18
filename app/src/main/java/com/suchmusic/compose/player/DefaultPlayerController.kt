package com.suchmusic.compose.player

import android.util.Log
import com.suchmusic.compose.data.model.Lyrics
import com.suchmusic.compose.data.model.Song
import com.suchmusic.compose.data.repo.MusicRepository
import kotlin.random.Random
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * 播放控制器实现（ARCH §7.1）。
 *
 * 约定：所有公开方法只在主线程调用（`scope` = `Dispatchers.Main.immediate`），
 * 异步只有 `loadJob` / `tickerJob`，用 `Job.cancel()` 保证切歌顺序。
 */
class DefaultPlayerController(
    private val audio: AudioPlayer,
    private val repo: MusicRepository,
    private val scope: CoroutineScope,
) : PlayerController {

    private val _state = MutableStateFlow(PlayerState())
    override val state: StateFlow<PlayerState> = _state.asStateFlow()

    private var loadJob: Job? = null
    private var tickerJob: Job? = null

    /** 每次切歌自增：过期的异步回调/取链结果一律丢弃 */
    private var loadToken: Int = 0

    init {
        audio.onCompletion = { handleCompletion() }
        audio.onError = { message -> fail(message) }
    }

    override fun playQueue(songs: List<Song>, startIndex: Int) {
        if (songs.isEmpty()) return
        val index = startIndex.coerceIn(0, songs.lastIndex)
        _state.update {
            it.copy(queue = songs, index = index, current = songs[index], error = null)
        }
        loadCurrent()
    }

    override fun toggle() {
        val snapshot = _state.value
        val song = snapshot.current ?: return
        when {
            snapshot.error != null -> {
                // 出错后点播放 = 重试当前曲目
                loadCurrent()
            }
            snapshot.isBuffering -> Unit
            snapshot.isPlaying -> {
                audio.pause()
                stopTicker()
                _state.update { it.copy(isPlaying = false) }
            }
            else -> {
                audio.start()
                _state.update { it.copy(isPlaying = true, error = null) }
                ensureTicker(loadToken)
            }
        }
        Log.d(TAG, "toggle -> ${_state.value.isPlaying} (${song.key})")
    }

    override fun playNext() = advance(1)

    override fun playPrevious() = advance(-1)

    override fun seekTo(positionMs: Long) {
        val snapshot = _state.value
        if (snapshot.current == null) return
        val target = positionMs.coerceIn(0L, snapshot.durationMs.coerceAtLeast(0L))
        audio.seekTo(target)
        _state.update { it.copy(positionMs = target) }
    }

    override fun setMode(mode: PlayMode) = _state.update { it.copy(mode = mode) }

    override fun removeAt(index: Int) {
        val snapshot = _state.value
        if (index !in snapshot.queue.indices) return
        val queue = snapshot.queue.toMutableList().also { it.removeAt(index) }
        if (queue.isEmpty()) {
            stopPlayback()
            _state.update {
                it.copy(queue = emptyList(), index = -1, current = null, isPlaying = false, positionMs = 0L)
            }
            return
        }
        when {
            index < snapshot.index -> _state.update { it.copy(queue = queue, index = snapshot.index - 1) }
            index == snapshot.index -> {
                val next = index.coerceAtMost(queue.lastIndex)
                _state.update { it.copy(queue = queue, index = next, current = queue[next]) }
                loadCurrent()
            }
            else -> _state.update { it.copy(queue = queue) }
        }
    }

    override fun clearQueue() {
        stopPlayback()
        _state.update {
            PlayerState(mode = it.mode)
        }
    }

    override fun overrideLyrics(lyrics: Lyrics) {
        _state.update { it.copy(lyrics = lyrics) }
    }

    override fun release() {
        loadToken++
        loadJob?.cancel()
        loadJob = null
        stopTicker()
        audio.release()
    }

    // ── 内部实现 ──

    /** 载入当前曲目：取链 → 准备 → 起播；歌词并行获取，失败不影响播放。 */
    private fun loadCurrent() {
        val song = _state.value.current ?: return
        loadJob?.cancel()
        stopTicker()
        val token = ++loadToken
        _state.update {
            it.copy(
                isBuffering = true,
                isPlaying = false,
                positionMs = 0L,
                durationMs = song.durationMs,
                lyrics = Lyrics.Empty,
                error = null,
            )
        }

        loadJob = scope.launch {
            val result = repo.resolvePlayUrl(song)
            val url = result.getOrNull()
            if (token != loadToken) return@launch
            if (url == null) {
                fail("无法获取播放地址：${result.exceptionOrNull()?.message ?: "网络异常"}")
                return@launch
            }
            audio.setSource(url)
            audio.prepare(
                onPrepared = {
                    if (token == loadToken) {
                        _state.update { current ->
                            current.copy(
                                isBuffering = false,
                                isPlaying = true,
                                durationMs = audio.durationMs.takeIf { it > 0L } ?: current.durationMs,
                            )
                        }
                        audio.start()
                        ensureTicker(token)
                    }
                },
                onError = { message ->
                    if (token == loadToken) fail(message)
                },
            )

            // 歌词：失败只记日志，不当作播放失败
            repo.lyrics(song).onSuccess { lyrics ->
                if (token == loadToken) _state.update { it.copy(lyrics = lyrics) }
            }
        }
    }

    /** 进度轮询：只在播放时跑，250ms 一次。 */
    private fun ensureTicker(token: Int) {
        tickerJob?.cancel()
        tickerJob = scope.launch {
            while (isActive) {
                delay(TICK_MS)
                if (token != loadToken) break
                val position = audio.positionMs
                val duration = audio.durationMs
                _state.update { current ->
                    current.copy(
                        positionMs = position,
                        durationMs = if (duration > 0L) duration else current.durationMs,
                    )
                }
            }
        }
    }

    private fun stopTicker() {
        tickerJob?.cancel()
        tickerJob = null
    }

    private fun handleCompletion() {
        val snapshot = _state.value
        if (snapshot.current == null) return
        when (snapshot.mode) {
            PlayMode.RepeatOne -> {
                audio.seekTo(0L)
                audio.start()
                _state.update { it.copy(positionMs = 0L, isPlaying = true) }
                ensureTicker(loadToken)
            }
            else -> advance(1)
        }
    }

    private fun advance(step: Int) {
        val snapshot = _state.value
        val queue = snapshot.queue
        if (queue.isEmpty() || snapshot.index !in queue.indices) return
        val next = when (snapshot.mode) {
            PlayMode.RepeatAll -> ((snapshot.index + step) % queue.size + queue.size) % queue.size
            PlayMode.Shuffle -> if (queue.size == 1) 0 else randomOther(snapshot.index, queue.size)
            else -> snapshot.index + step
        }
        if (next < 0) return                       // 顺序播放到开头：停住不动
        if (next > queue.lastIndex) {              // 顺序播放到末尾：停下
            stopPlayback()
            _state.update { it.copy(isPlaying = false, positionMs = it.durationMs) }
            return
        }
        _state.update { it.copy(index = next, current = queue[next]) }
        loadCurrent()
    }

    private fun randomOther(currentIndex: Int, size: Int): Int {
        var candidate = Random.nextInt(size)
        if (candidate == currentIndex) candidate = (candidate + 1) % size
        return candidate
    }

    private fun stopPlayback() {
        loadToken++
        loadJob?.cancel()
        loadJob = null
        stopTicker()
        audio.stop()
    }

    private fun fail(message: String) {
        stopTicker()
        _state.update {
            it.copy(isPlaying = false, isBuffering = false, error = message)
        }
    }

    private companion object {
        const val TAG = "SuchMusic"
        const val TICK_MS = 250L
    }
}
