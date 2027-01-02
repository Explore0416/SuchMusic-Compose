package com.suchmusic.compose.media

import com.suchmusic.compose.data.repo.MusicRepository
import com.suchmusic.compose.data.store.EqPreset
import com.suchmusic.compose.data.store.LibraryStore
import com.suchmusic.compose.data.store.MemoryKeyValueStore
import com.suchmusic.compose.data.store.SettingsStore
import com.suchmusic.compose.model.HomeData
import com.suchmusic.compose.model.LyricLine
import com.suchmusic.compose.model.Lyrics
import com.suchmusic.compose.model.PlayMode
import com.suchmusic.compose.model.PlaylistDetail
import com.suchmusic.compose.model.SearchPage
import com.suchmusic.compose.model.Song
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private fun song(id: String) = Song(
    id = id,
    name = "歌曲$id",
    artist = "歌手$id",
    album = "专辑$id",
    coverUrl = "https://img.test/$id.jpg",
    durationMs = 180_000L,
)

private class FakeRepo : MusicRepository {
    val urls = mutableMapOf<String, String>()
    val failing = mutableSetOf<String>()
    val gates = mutableMapOf<String, CompletableDeferred<Result<String>>>()
    var resolveCount = 0
    var lyricsResult: Result<Lyrics> = Result.success(Lyrics.Empty)

    override suspend fun home(): HomeData = error("not used in tests")
    override suspend fun search(keyword: String, offset: Int, limit: Int): Result<SearchPage> =
        Result.success(SearchPage(emptyList(), 0, offset, limit))

    override suspend fun hotSearches(): Result<List<String>> = Result.success(emptyList())
    override suspend fun playlistDetail(id: String): Result<PlaylistDetail> = Result.failure(IllegalStateException("unused"))

    override suspend fun resolveUrl(song: Song): Result<String> {
        resolveCount++
        gates[song.id]?.let { return it.await() }
        if (song.id in failing) return Result.failure(IllegalStateException("无版权"))
        return Result.success(urls[song.id] ?: "https://audio.test/${song.id}.mp3")
    }

    override suspend fun lyrics(song: Song): Result<Lyrics> = lyricsResult
}

private class FakeEngine : PlaybackEngine {
    override var callbacks: PlaybackEngine.Callbacks? = null
    val preparedSources = mutableListOf<String>()
    var playCalls = 0
    var pauseCalls = 0
    var stopCalls = 0
    val seekCalls = mutableListOf<Long>()
    val volumeCalls = mutableListOf<Float>()
    val eqPresets = mutableListOf<EqPreset>()
    var eqResult = true
    var released = false
    private var pos = 0L
    private var dur = 0L

    fun finishPrepare(durationMs: Long = 180_000L) {
        dur = durationMs
        callbacks?.onPrepared(durationMs)
    }

    fun finish() { callbacks?.onCompletion() }
    fun failWith(message: String) { callbacks?.onError(message) }
    fun buffering(value: Boolean) { callbacks?.onBufferingChanged(value) }
    fun movePosition(ms: Long) { pos = ms }

    override fun prepare(source: String) { preparedSources += source }
    override fun play() { playCalls++ }
    override fun pause() { pauseCalls++ }
    override fun stop() { stopCalls++ }
    override fun seekTo(positionMs: Long) {
        seekCalls += positionMs
        pos = positionMs
    }

    override fun setVolume(volume: Float) { volumeCalls += volume }
    override fun applyEqualizer(preset: EqPreset): Boolean {
        eqPresets += preset
        return eqResult
    }

    override fun release() { released = true }
    override val positionMs: Long get() = pos
    override val durationMs: Long get() = dur
}

private class FakeFocus : AudioFocus {
    override var onEvent: ((FocusEvent) -> Unit)? = null
    var requests = 0
    var abandons = 0
    var grant = true
    override fun request(): Boolean {
        requests++
        return grant
    }

    override fun abandon() { abandons++ }
    fun emit(event: FocusEvent) { onEvent?.invoke(event) }
}

private class Fixture(
    scope: CoroutineScope,
    setupLibrary: (LibraryStore) -> Unit = {},
) {
    val kv = MemoryKeyValueStore()
    val library = LibraryStore(kv).also(setupLibrary)
    val settings = SettingsStore(kv)
    val repo = FakeRepo()
    val engine = FakeEngine()
    val focus = FakeFocus()
    var startedCount = 0
    var stoppedCount = 0
    val controller = PlayerController(repo, library, settings, engine, focus, scope).also {
        it.onPlaybackStarted = { startedCount++ }
        it.onPlaybackStopped = { stoppedCount++ }
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class PlayerControllerTest {

    private fun TestScope.fixture(setupLibrary: (LibraryStore) -> Unit = {}): Fixture =
        Fixture(backgroundScope, setupLibrary)

    @Test
    fun `playQueue resolves url then starts playback after prepared`() = runTest {
        val f = fixture()
        val songs = listOf(song("1"), song("2"))
        f.controller.playQueue(songs, 0)
        runCurrent()

        // 取链完成后已交给引擎 prepare，但未收到 onPrepared 前不开始播放
        assertEquals(listOf("https://audio.test/1.mp3"), f.engine.preparedSources)
        assertTrue(f.controller.state.value.isBuffering)
        assertFalse(f.controller.state.value.isPlaying)
        assertEquals(0, f.engine.playCalls)

        f.engine.finishPrepare(200_000L)
        runCurrent()

        val state = f.controller.state.value
        assertEquals("https://audio.test/1.mp3", f.engine.preparedSources.single())
        assertTrue(state.isPlaying)
        assertFalse(state.isBuffering)
        assertEquals(200_000L, state.durationMs)
        assertEquals(1, f.engine.playCalls)
        assertEquals(1, f.focus.requests)
        assertEquals(1, f.startedCount)
        assertEquals(listOf("ne:1"), f.library.snapshot.recent.map { it.key })
        assertNotNull(f.library.snapshot.savedQueue)
        assertEquals(0L, f.controller.progress.value)
    }

    @Test
    fun `toggle pauses and resumes without re-resolving`() = runTest {
        val f = fixture()
        f.controller.playQueue(listOf(song("1")), 0)
        runCurrent()
        f.engine.finishPrepare()
        runCurrent()
        val resolves = f.repo.resolveCount

        f.controller.toggle()
        runCurrent()
        assertFalse(f.controller.state.value.isPlaying)
        assertEquals(1, f.engine.pauseCalls)
        assertTrue(f.focus.abandons >= 1)

        f.controller.toggle()
        runCurrent()
        assertTrue(f.controller.state.value.isPlaying)
        assertEquals(2, f.engine.playCalls)
        assertEquals(resolves, f.repo.resolveCount)
        assertEquals(2, f.focus.requests)
    }

    @Test
    fun `restores saved queue without autoplay and resumes at saved position`() = runTest {
        val songs = listOf(song("1"), song("2"), song("3"))
        val f = fixture { library ->
            library.saveQueue(songs, 1, 30_000L, PlayMode.RepeatOne)
        }
        val restored = f.controller.state.value
        assertEquals("ne:2", restored.current?.key)
        assertEquals(1, restored.index)
        assertEquals(PlayMode.RepeatOne, restored.mode)
        assertFalse(restored.isPlaying)
        assertEquals(30_000L, f.controller.progress.value)
        assertEquals(0, f.engine.preparedSources.size)
        assertEquals(0, f.repo.resolveCount)

        f.controller.toggle()
        runCurrent()
        assertEquals("https://audio.test/2.mp3", f.engine.preparedSources.single())

        f.engine.finishPrepare(240_000L)
        runCurrent()
        assertTrue(f.controller.state.value.isPlaying)
        assertEquals(listOf(30_000L), f.engine.seekCalls)
        assertEquals(30_000L, f.controller.progress.value)
        assertEquals(1, f.engine.playCalls)
    }

    @Test
    fun `next and previous wrap in repeat all mode`() = runTest {
        val f = fixture()
        f.controller.playQueue(listOf(song("1"), song("2")), 0)
        runCurrent()
        f.engine.finishPrepare()
        runCurrent()

        f.controller.playNext()
        runCurrent()
        assertEquals(1, f.controller.state.value.index)
        assertEquals("ne:2", f.controller.state.value.current?.key)
        f.engine.finishPrepare()
        runCurrent()

        f.controller.playNext()
        runCurrent()
        assertEquals(0, f.controller.state.value.index)
        assertEquals("ne:1", f.controller.state.value.current?.key)
    }

    @Test
    fun `sequential mode stops at end and can restart current`() = runTest {
        val f = fixture()
        f.controller.setMode(PlayMode.Sequential)
        f.controller.playQueue(listOf(song("1"), song("2")), 0)
        runCurrent()
        f.engine.finishPrepare()
        runCurrent()

        f.controller.playNext()
        runCurrent()
        f.engine.finishPrepare()
        runCurrent()
        assertEquals(1, f.controller.state.value.index)

        val stopsBefore = f.engine.stopCalls
        f.controller.playNext()
        runCurrent()
        assertTrue(f.engine.stopCalls > stopsBefore)
        assertFalse(f.controller.state.value.isPlaying)
        assertEquals("ne:2", f.controller.state.value.current?.key)
        assertEquals(0L, f.controller.progress.value)

        // 结束后再点播放：重新加载当前曲目
        val prepares = f.engine.preparedSources.size
        f.controller.toggle()
        runCurrent()
        assertEquals(prepares + 1, f.engine.preparedSources.size)
    }

    @Test
    fun `repeat one on completion replays same song without resolving again`() = runTest {
        val f = fixture()
        f.controller.setMode(PlayMode.RepeatOne)
        f.controller.playQueue(listOf(song("1"), song("2")), 0)
        runCurrent()
        f.engine.finishPrepare()
        runCurrent()
        val resolves = f.repo.resolveCount
        val plays = f.engine.playCalls

        f.engine.movePosition(179_000L)
        f.engine.finish()
        runCurrent()

        assertEquals(resolves, f.repo.resolveCount)
        assertEquals(0, f.controller.state.value.index)
        assertTrue(f.controller.state.value.isPlaying)
        assertTrue(f.engine.seekCalls.contains(0L))
        assertEquals(plays, f.engine.playCalls) // 已经在播放，不重复 play
        assertEquals(0L, f.controller.progress.value)
    }

    @Test
    fun `repeat all advances to next song on completion`() = runTest {
        val f = fixture()
        f.controller.setMode(PlayMode.RepeatAll)
        f.controller.playQueue(listOf(song("1"), song("2")), 0)
        runCurrent()
        f.engine.finishPrepare()
        runCurrent()

        f.engine.finish()
        runCurrent()
        assertEquals(1, f.controller.state.value.index)
        assertEquals("https://audio.test/2.mp3", f.engine.preparedSources.last())
    }

    @Test
    fun `shuffle never picks the current song when more than one exists`() = runTest {
        val f = fixture()
        f.controller.setMode(PlayMode.Shuffle)
        f.controller.playQueue(listOf(song("1"), song("2")), 0)
        runCurrent()
        f.engine.finishPrepare()
        runCurrent()
        repeat(5) {
            f.controller.playNext()
            runCurrent()
            assertEquals(1, f.controller.state.value.index)
            f.engine.finishPrepare()
            runCurrent()
            f.controller.playPrevious()
            runCurrent()
            assertEquals(0, f.controller.state.value.index)
            f.engine.finishPrepare()
            runCurrent()
        }
    }

    @Test
    fun `removing songs handles before current current and last`() = runTest {
        val f = fixture()
        f.controller.playQueue(listOf(song("1"), song("2"), song("3")), 2)
        runCurrent()
        f.engine.finishPrepare()
        runCurrent()
        val resolves = f.repo.resolveCount

        // 删除当前曲目之前的歌：下标左移，当前曲目不变、不重新加载
        f.controller.removeAt(0)
        runCurrent()
        assertEquals(listOf("ne:2", "ne:3"), f.controller.state.value.queue.map { it.key })
        assertEquals(1, f.controller.state.value.index)
        assertEquals("ne:3", f.controller.state.value.current?.key)
        assertEquals(resolves, f.repo.resolveCount)

        // 删除当前曲目：自动切到下一首并加载
        f.controller.removeAt(1)
        runCurrent()
        assertEquals(listOf("ne:2"), f.controller.state.value.queue.map { it.key })
        assertEquals(0, f.controller.state.value.index)
        assertEquals("ne:2", f.controller.state.value.current?.key)
        assertEquals("https://audio.test/2.mp3", f.engine.preparedSources.last())
        f.engine.finishPrepare()
        runCurrent()

        // 删除最后一首：清空并停止
        f.controller.removeAt(0)
        runCurrent()
        assertNull(f.controller.state.value.current)
        assertTrue(f.controller.state.value.queue.isEmpty())
        assertFalse(f.controller.state.value.isPlaying)
        assertNull(f.library.snapshot.savedQueue)
        assertEquals(1, f.stoppedCount)
        assertEquals(0L, f.controller.progress.value)
    }

    @Test
    fun `clearQueue keeps mode resets state and notifies service stop`() = runTest {
        val f = fixture()
        f.controller.setMode(PlayMode.Shuffle)
        f.controller.playQueue(listOf(song("1")), 0)
        runCurrent()
        f.engine.finishPrepare()
        runCurrent()

        f.controller.clearQueue()
        runCurrent()
        val state = f.controller.state.value
        assertNull(state.current)
        assertTrue(state.queue.isEmpty())
        assertFalse(state.isPlaying)
        assertEquals(PlayMode.Shuffle, state.mode)
        assertEquals(0L, f.controller.progress.value)
        assertEquals(1, f.stoppedCount)
        assertNull(f.library.snapshot.savedQueue)
    }

    @Test
    fun `resolve failure sets error and retry reloads`() = runTest {
        val f = fixture()
        f.repo.failing += "1"
        f.controller.playQueue(listOf(song("1")), 0)
        runCurrent()

        assertNotNull(f.controller.state.value.error)
        assertFalse(f.controller.state.value.isPlaying)
        assertFalse(f.controller.state.value.isBuffering)

        f.repo.failing.clear()
        f.controller.retry()
        runCurrent()
        assertEquals("https://audio.test/1.mp3", f.engine.preparedSources.single())
        f.engine.finishPrepare()
        runCurrent()
        assertNull(f.controller.state.value.error)
        assertTrue(f.controller.state.value.isPlaying)
    }

    @Test
    fun `engine error surfaces into state`() = runTest {
        val f = fixture()
        f.controller.playQueue(listOf(song("1")), 0)
        runCurrent()
        f.engine.failWith("播放失败（1/-1004）")
        runCurrent()
        assertEquals("播放失败（1/-1004）", f.controller.state.value.error)
        assertFalse(f.controller.state.value.isPlaying)
        assertFalse(f.controller.state.value.isBuffering)
    }

    @Test
    fun `stale resolve result is discarded when switching songs quickly`() = runTest {
        val f = fixture()
        val gateA = CompletableDeferred<Result<String>>()
        val gateB = CompletableDeferred<Result<String>>()
        f.repo.gates["1"] = gateA
        f.repo.gates["2"] = gateB

        f.controller.playQueue(listOf(song("1")), 0)
        runCurrent()
        f.controller.playQueue(listOf(song("2")), 0)
        runCurrent()

        gateA.complete(Result.success("https://audio.test/late-a.mp3"))
        runCurrent()
        assertTrue(f.engine.preparedSources.isEmpty())

        gateB.complete(Result.success("https://audio.test/b.mp3"))
        runCurrent()
        assertEquals(listOf("https://audio.test/b.mp3"), f.engine.preparedSources)
        f.engine.finishPrepare()
        runCurrent()
        assertEquals("ne:2", f.controller.state.value.current?.key)
    }

    @Test
    fun `seek clamps to duration and updates progress`() = runTest {
        val f = fixture()
        f.controller.playQueue(listOf(song("1")), 0)
        runCurrent()
        f.engine.finishPrepare(100_000L)
        runCurrent()

        f.controller.seekTo(40_000L)
        assertEquals(40_000L, f.controller.progress.value)
        assertEquals(40_000L, f.engine.seekCalls.last())

        f.controller.seekTo(999_999L)
        assertEquals(100_000L, f.controller.progress.value)

        f.controller.seekTo(-50L)
        assertEquals(0L, f.controller.progress.value)

        f.controller.seekToFraction(0.5f)
        assertEquals(50_000L, f.controller.progress.value)
    }

    @Test
    fun `previous restarts current song when played past threshold`() = runTest {
        val f = fixture()
        f.controller.setMode(PlayMode.Sequential)
        f.controller.playQueue(listOf(song("1"), song("2")), 1)
        runCurrent()
        f.engine.finishPrepare()
        runCurrent()
        val resolves = f.repo.resolveCount

        f.controller.seekTo(5_000L)
        f.controller.playPrevious()
        runCurrent()
        assertEquals(1, f.controller.state.value.index)
        assertEquals(0L, f.controller.progress.value)
        assertEquals(resolves, f.repo.resolveCount)

        // 进度已在阈值内：顺序模式下回到上一首
        f.controller.playPrevious()
        runCurrent()
        assertEquals(0, f.controller.state.value.index)
        assertEquals("https://audio.test/1.mp3", f.engine.preparedSources.last())
    }

    @Test
    fun `transient focus loss pauses and gain resumes while permanent loss does not`() = runTest {
        val f = fixture()
        f.controller.playQueue(listOf(song("1")), 0)
        runCurrent()
        f.engine.finishPrepare()
        runCurrent()
        val plays = f.engine.playCalls

        f.focus.emit(FocusEvent.LossTransient)
        runCurrent()
        assertFalse(f.controller.state.value.isPlaying)
        assertEquals(1, f.engine.pauseCalls)

        f.focus.emit(FocusEvent.Gain)
        runCurrent()
        assertTrue(f.controller.state.value.isPlaying)
        assertEquals(plays + 1, f.engine.playCalls)

        f.focus.emit(FocusEvent.Loss)
        runCurrent()
        assertFalse(f.controller.state.value.isPlaying)

        f.focus.emit(FocusEvent.Gain)
        runCurrent()
        assertFalse(f.controller.state.value.isPlaying)
    }

    @Test
    fun `duck lowers volume and gain restores it`() = runTest {
        val f = fixture()
        f.controller.playQueue(listOf(song("1")), 0)
        runCurrent()
        f.engine.finishPrepare()
        runCurrent()

        f.focus.emit(FocusEvent.Duck)
        assertEquals(0.25f, f.engine.volumeCalls.last(), 0.001f)
        f.focus.emit(FocusEvent.Gain)
        assertEquals(1f, f.engine.volumeCalls.last(), 0.001f)
    }

    @Test
    fun `buffering callback updates state only for active track`() = runTest {
        val f = fixture()
        f.controller.playQueue(listOf(song("1")), 0)
        runCurrent()
        f.engine.finishPrepare()
        runCurrent()

        f.engine.buffering(true)
        assertTrue(f.controller.state.value.isBuffering)
        f.engine.buffering(false)
        assertFalse(f.controller.state.value.isBuffering)
    }

    @Test
    fun `ticker publishes engine position while playing`() = runTest {
        val f = fixture()
        f.controller.playQueue(listOf(song("1")), 0)
        runCurrent()
        f.engine.finishPrepare(180_000L)
        runCurrent()

        f.engine.movePosition(1_250L)
        advanceTimeBy(250)
        runCurrent()
        assertEquals(1_250L, f.controller.progress.value)

        f.engine.movePosition(1_500L)
        advanceTimeBy(200)
        runCurrent()
        assertEquals(1_500L, f.controller.progress.value)
    }

    @Test
    fun `equalizer result is reflected on state`() = runTest {
        val f = fixture()
        f.engine.eqResult = false
        f.controller.applyEqualizer(EqPreset.Rock)
        assertEquals(EqPreset.Rock, f.engine.eqPresets.last())
        assertEquals(false, f.controller.state.value.eqSupported)
    }

    @Test
    fun `lyrics from repository attach to current state`() = runTest {
        val f = fixture()
        val lyrics = Lyrics(listOf(LyricLine(1_000L, "第一句", "first")), hasTranslation = true)
        f.repo.lyricsResult = Result.success(lyrics)
        f.controller.playQueue(listOf(song("1")), 0)
        runCurrent()
        f.engine.finishPrepare()
        runCurrent()
        assertEquals(lyrics, f.controller.state.value.lyrics)
        assertFalse(f.controller.state.value.lyricsLoading)
    }

    @Test
    fun `mode cycles in fixed order`() {
        assertEquals(PlayMode.RepeatAll, PlayMode.Sequential.next())
        assertEquals(PlayMode.RepeatOne, PlayMode.RepeatAll.next())
        assertEquals(PlayMode.Shuffle, PlayMode.RepeatOne.next())
        assertEquals(PlayMode.Sequential, PlayMode.Shuffle.next())
    }

    @Test
    fun `release stops engine and cancels pending work`() = runTest {
        val f = fixture()
        f.controller.playQueue(listOf(song("1")), 0)
        runCurrent()
        f.engine.finishPrepare()
        runCurrent()
        f.controller.release()
        assertTrue(f.engine.released)
        assertTrue(f.focus.abandons >= 1)
    }

    @Test
    fun `playAt and queue snapshot are saved on mode change`() = runTest {
        val f = fixture()
        f.controller.playQueue(listOf(song("1"), song("2")), 0)
        runCurrent()
        f.engine.finishPrepare()
        runCurrent()

        f.controller.playAt(1)
        runCurrent()
        assertEquals("ne:2", f.controller.state.value.current?.key)
        f.engine.finishPrepare()
        runCurrent()

        f.controller.cycleMode()
        assertEquals(PlayMode.RepeatOne, f.library.snapshot.savedQueue?.mode)
        assertEquals(1, f.library.snapshot.savedQueue?.index)
        assertEquals(PlayMode.RepeatOne, f.controller.state.value.mode)
    }

    @Test
    fun `enqueueNext inserts immediately after current and moves existing songs`() = runTest {
        val f = fixture()
        f.controller.playQueue(listOf(song("1"), song("2"), song("3")), 0)
        runCurrent()
        f.engine.finishPrepare()
        runCurrent()

        f.controller.enqueueNext(song("4"))
        assertEquals(listOf("ne:1", "ne:4", "ne:2", "ne:3"), f.controller.state.value.queue.map { it.key })
        assertEquals(0, f.controller.state.value.index)

        // Enqueueing an already-queued song moves it right after current
        f.controller.enqueueNext(song("3"))
        assertEquals(listOf("ne:1", "ne:3", "ne:4", "ne:2"), f.controller.state.value.queue.map { it.key })
        assertEquals(0, f.controller.state.value.index)
    }

    @Test
    fun `addToQueueEnd appends without interrupting playback and starts if empty`() = runTest {
        val f = fixture()
        // On empty queue, addToQueueEnd starts playback immediately
        f.controller.addToQueueEnd(song("1"))
        runCurrent()
        f.engine.finishPrepare()
        runCurrent()
        assertEquals("ne:1", f.controller.state.value.current?.key)
        assertTrue(f.controller.state.value.isPlaying)

        // On active queue, appends to end without resetting current
        f.controller.addToQueueEnd(song("2"))
        f.controller.addToQueueEnd(song("2")) // deduped
        assertEquals(listOf("ne:1", "ne:2"), f.controller.state.value.queue.map { it.key })
        assertEquals(0, f.controller.state.value.index)
    }

    @Test
    fun `onTrackFinished reports completion ratio on track completion`() = runTest {
        val f = fixture()
        val outcomes = mutableListOf<Pair<String, Double>>()
        f.controller.onTrackFinished = { s, ratio -> outcomes += s.key to ratio }

        f.controller.playQueue(listOf(song("1"), song("2")), 0)
        runCurrent()
        f.engine.finishPrepare(180_000L)
        runCurrent()
        f.engine.movePosition(180_000L)
        f.engine.finish()
        runCurrent()

        assertEquals(1, outcomes.size)
        assertEquals("ne:1", outcomes[0].first)
        assertTrue(outcomes[0].second >= 0.99)
    }
}
