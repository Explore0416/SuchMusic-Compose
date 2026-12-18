package com.suchmusic.compose.player

import com.suchmusic.compose.data.model.Lyrics
import com.suchmusic.compose.data.model.PlaylistDetail
import com.suchmusic.compose.data.model.PlaylistSummary
import com.suchmusic.compose.data.model.SearchPage
import com.suchmusic.compose.data.model.Song
import com.suchmusic.compose.data.repo.MusicRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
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

@OptIn(ExperimentalCoroutinesApi::class)
class PlayerControllerTest {

    private val songA = Song(id = "1", name = "晴天", artist = "周杰伦", durationMs = 200_000L)
    private val songB = Song(id = "2", name = "稻香", artist = "周杰伦", durationMs = 180_000L)
    private val songC = Song(id = "3", name = "七里香", artist = "周杰伦", durationMs = 170_000L)

    private fun TestScope.newController(
        audio: FakeAudioPlayer,
        repo: FakeMusicRepository,
    ): DefaultPlayerController = DefaultPlayerController(
        audio = audio,
        repo = repo,
        scope = CoroutineScope(StandardTestDispatcher(testScheduler)),
    )

    @Test
    fun playQueue_resolvesUrl_andStartsAfterPrepared() = runTest {
        val audio = FakeAudioPlayer()
        val repo = FakeMusicRepository()
        val controller = newController(audio, repo)

        controller.playQueue(listOf(songA, songB), 0)
        runCurrent()

        assertEquals(listOf("https://audio.example.com/1.mp3"), audio.sources)
        assertEquals(1, audio.prepareCount)
        assertFalse(controller.state.value.isPlaying)
        assertTrue(controller.state.value.isBuffering)

        audio.completePreparation()
        runCurrent()

        assertTrue(controller.state.value.isPlaying)
        assertFalse(controller.state.value.isBuffering)
        assertEquals(1, audio.startCount)
        controller.release()
    }

    @Test
    fun toggle_pausesAndResumes() = runTest {
        val audio = FakeAudioPlayer()
        val repo = FakeMusicRepository()
        val controller = newController(audio, repo)
        controller.playQueue(listOf(songA), 0)
        runCurrent()
        audio.completePreparation()
        runCurrent()

        controller.toggle()
        runCurrent()
        assertFalse(controller.state.value.isPlaying)
        assertEquals(1, audio.pauseCount)

        controller.toggle()
        runCurrent()
        assertTrue(controller.state.value.isPlaying)
        assertEquals(2, audio.startCount)
        controller.release()
    }

    @Test
    fun completion_sequential_movesToNextSong() = runTest {
        val audio = FakeAudioPlayer()
        val repo = FakeMusicRepository()
        val controller = newController(audio, repo)
        controller.playQueue(listOf(songA, songB), 0)
        runCurrent()
        audio.completePreparation()
        runCurrent()

        audio.onCompletion?.invoke()
        runCurrent()

        assertEquals(1, controller.state.value.index)
        assertEquals("2", controller.state.value.current?.id)
        assertEquals(2, audio.prepareCount)
        controller.release()
    }

    @Test
    fun completion_repeatOne_replaysSameSong() = runTest {
        val audio = FakeAudioPlayer()
        val repo = FakeMusicRepository()
        val controller = newController(audio, repo)
        controller.setMode(PlayMode.RepeatOne)
        controller.playQueue(listOf(songA, songB), 0)
        runCurrent()
        audio.completePreparation()
        runCurrent()

        audio.onCompletion?.invoke()
        runCurrent()

        assertEquals(0, controller.state.value.index)
        assertEquals("1", controller.state.value.current?.id)
        assertTrue(audio.seekTargets.contains(0L))
        assertTrue(audio.startCount >= 2)
        controller.release()
    }

    @Test
    fun completion_repeatAll_wrapsToQueueHead() = runTest {
        val audio = FakeAudioPlayer()
        val repo = FakeMusicRepository()
        val controller = newController(audio, repo)
        controller.setMode(PlayMode.RepeatAll)
        controller.playQueue(listOf(songA, songB), 1)
        runCurrent()
        audio.completePreparation()
        runCurrent()

        audio.onCompletion?.invoke()
        runCurrent()

        assertEquals(0, controller.state.value.index)
        assertEquals("1", controller.state.value.current?.id)
        controller.release()
    }

    @Test
    fun removeAt_keepsCurrentSongAndIndex() = runTest {
        val audio = FakeAudioPlayer()
        val repo = FakeMusicRepository()
        val controller = newController(audio, repo)
        controller.playQueue(listOf(songA, songB, songC), 1)
        runCurrent()
        audio.completePreparation()
        runCurrent()

        controller.removeAt(0)
        runCurrent()

        assertEquals(0, controller.state.value.index)
        assertEquals("2", controller.state.value.current?.id)
        assertEquals(2, controller.state.value.queue.size)

        controller.removeAt(0)
        runCurrent()
        assertEquals(0, controller.state.value.index)
        assertEquals("3", controller.state.value.current?.id)
        controller.release()
    }

    @Test
    fun resolveFailure_setsErrorAndStopsPlaying() = runTest {
        val audio = FakeAudioPlayer()
        val repo = FakeMusicRepository().apply {
            urlResult = Result.failure(IllegalStateException("无法获取播放地址"))
        }
        val controller = newController(audio, repo)

        controller.playQueue(listOf(songA), 0)
        runCurrent()

        val state = controller.state.value
        assertNotNull(state.error)
        assertTrue(state.error!!.contains("无法获取播放地址"))
        assertFalse(state.isPlaying)
        assertFalse(state.isBuffering)
        assertEquals(0, audio.prepareCount)
        controller.release()
    }

    @Test
    fun playQueueTwice_doesNotStartTwice() = runTest {
        val audio = FakeAudioPlayer()
        val repo = FakeMusicRepository()
        val controller = newController(audio, repo)

        controller.playQueue(listOf(songA, songB), 0)
        runCurrent()
        controller.playQueue(listOf(songA, songB), 1)
        runCurrent()

        // 上一次的 onPrepared 已过期，不应触发 start
        audio.completePreparation()
        runCurrent()

        assertEquals(1, audio.startCount)
        assertEquals("2", controller.state.value.current?.id)
        controller.release()
    }

    @Test
    fun release_stopsTicker() = runTest {
        val audio = FakeAudioPlayer()
        val repo = FakeMusicRepository()
        val controller = newController(audio, repo)
        controller.playQueue(listOf(songA), 0)
        runCurrent()
        audio.completePreparation()
        runCurrent()

        audio.fakePosition = 500L
        advanceTimeBy(400L)
        runCurrent()
        assertEquals(500L, controller.state.value.positionMs)

        controller.release()
        runCurrent()
        audio.fakePosition = 900L
        advanceTimeBy(1_000L)
        runCurrent()
        assertEquals(500L, controller.state.value.positionMs)
    }

    @Test
    fun seekTo_updatesPosition() = runTest {
        val audio = FakeAudioPlayer()
        // 真实 MediaPlayer 在 prepare 后会给出曲子真实时长；fake 默认 1s，
        // 不设成与 songA 一致的话 seekTo(12s) 会被夹到 1s，断言必挂。
        audio.fakeDuration = 200_000L
        val repo = FakeMusicRepository()
        val controller = newController(audio, repo)
        controller.playQueue(listOf(songA), 0)
        runCurrent()
        audio.completePreparation()
        runCurrent()

        controller.seekTo(12_000L)
        runCurrent()

        assertTrue(audio.seekTargets.contains(12_000L))
        assertEquals(12_000L, controller.state.value.positionMs)
        controller.release()
    }

    @Test
    fun clearQueue_resetsStateButKeepsMode() = runTest {
        val audio = FakeAudioPlayer()
        val repo = FakeMusicRepository()
        val controller = newController(audio, repo)
        controller.setMode(PlayMode.Shuffle)
        controller.playQueue(listOf(songA), 0)
        runCurrent()
        audio.completePreparation()
        runCurrent()

        controller.clearQueue()
        runCurrent()

        assertNull(controller.state.value.current)
        assertTrue(controller.state.value.queue.isEmpty())
        assertEquals(PlayMode.Shuffle, controller.state.value.mode)
        controller.release()
    }

    @Test
    fun playPrevious_atQueueHead_isNoOp() = runTest {
        val audio = FakeAudioPlayer()
        val repo = FakeMusicRepository()
        val controller = newController(audio, repo)
        controller.playQueue(listOf(songA, songB), 0)
        runCurrent()
        audio.completePreparation()
        runCurrent()

        controller.playPrevious()
        runCurrent()

        assertEquals(0, controller.state.value.index)
        assertEquals("1", controller.state.value.current?.id)
        controller.release()
    }
}

/** 测试用音频播放器：不碰 MediaPlayer，回调由测试显式触发。 */
class FakeAudioPlayer : AudioPlayer {

    val sources = mutableListOf<String>()
    val seekTargets = mutableListOf<Long>()
    var prepareCount = 0
    var startCount = 0
    var pauseCount = 0
    var stopCount = 0
    var released = false
    var fakePosition: Long = 0L
    var fakeDuration: Long = 1_000L

    private val preparedCallbacks = mutableListOf<() -> Unit>()

    override var onCompletion: (() -> Unit)? = null
    override var onError: ((String) -> Unit)? = null

    override fun setSource(url: String) {
        sources += url
    }

    override fun prepare(onPrepared: () -> Unit, onError: (String) -> Unit) {
        prepareCount++
        preparedCallbacks += onPrepared
    }

    /** 触发所有挂起的 onPrepared（旧曲目的回调由 controller 的 token 拦掉）。 */
    fun completePreparation() {
        val callbacks = preparedCallbacks.toList()
        preparedCallbacks.clear()
        callbacks.forEach { it() }
    }

    override fun start() {
        startCount++
    }

    override fun pause() {
        pauseCount++
    }

    override fun stop() {
        stopCount++
    }

    override fun seekTo(positionMs: Long) {
        seekTargets += positionMs
        fakePosition = positionMs
    }

    override fun release() {
        released = true
    }

    override val positionMs: Long get() = fakePosition

    override val durationMs: Long get() = fakeDuration
}

/** 测试用仓储：默认成功，可按测试需要改结果。 */
class FakeMusicRepository : MusicRepository {

    var urlResult: Result<String> = Result.success("https://audio.example.com/1.mp3")
    var lyricsResult: Result<Lyrics> = Result.success(Lyrics.Empty)
    var resolveCalls = 0

    override suspend fun search(keyword: String, offset: Int, limit: Int): Result<SearchPage> =
        Result.success(SearchPage(emptyList(), 0, offset, limit))

    override suspend fun hotSearches(): Result<List<String>> = Result.success(emptyList())

    override suspend fun topLists(limit: Int): Result<List<PlaylistSummary>> = Result.success(emptyList())

    override suspend fun hotSongs(limit: Int): Result<List<Song>> = Result.success(emptyList())

    override suspend fun playlistDetail(id: String): Result<PlaylistDetail> =
        Result.success(PlaylistDetail(id, "", null, emptyList()))

    override suspend fun songDetail(id: String): Result<Song?> = Result.success(null)

    override suspend fun resolvePlayUrl(song: Song): Result<String> {
        resolveCalls++
        return urlResult
    }

    override suspend fun lyrics(song: Song): Result<Lyrics> = lyricsResult
}
