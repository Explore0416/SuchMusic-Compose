package com.suchmusic.compose.recommend

import com.suchmusic.compose.data.repo.RecommendationSource
import com.suchmusic.compose.data.store.LibraryStore
import com.suchmusic.compose.data.store.MemoryKeyValueStore
import com.suchmusic.compose.data.store.PlayHistoryStore
import com.suchmusic.compose.data.store.RecommendationStore
import com.suchmusic.compose.model.AlbumSummary
import com.suchmusic.compose.model.ArtistSummary
import com.suchmusic.compose.model.PlaylistDetail
import com.suchmusic.compose.model.PlaylistSummary
import com.suchmusic.compose.model.Song
import java.io.File
import java.nio.file.Files
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class RecommendationEngineTest {

    private fun song(id: Int, name: String, artist: String, album: String = "专辑$id", duration: Long = 210_000L) =
        Song(id = id.toString(), name = name, artist = artist, album = album, durationMs = duration, fee = 0)

    private val jayQingtian = song(1, "晴天", "周杰伦", "叶惠美", 269_000L)
    private val jayYifu = song(2, "以父之名", "周杰伦", "叶惠美")
    private val jayDongfeng = song(3, "东风破", "周杰伦", "叶惠美")
    private val jayShuangjiegun = song(5, "双截棍", "周杰伦", "范特西")
    private val jayJiekou = song(7, "借口", "周杰伦", "七里香")
    private val jayGeqian = song(8, "搁浅", "周杰伦", "七里香")
    private val jayYuanYouHui = song(9, "园游会", "周杰伦", "七里香")
    private val easonShinian = song(10, "十年", "陈奕迅", "黑白灰", 205_000L)
    private val easonFuji = song(11, "富士山下", "陈奕迅", "What's Going On…?")
    private val xueActor = song(12, "演员", "薛之谦", "绅士")
    private val puShu = song(13, "平凡之路", "朴树", "猎户星座")
    private val maoXiaoChou = song(14, "消愁", "毛不易", "平凡的一天")
    private val dengPaomo = song(15, "泡沫", "邓紫棋", "Xposed")
    private val liNianShao = song(16, "年少有为", "李荣浩", "耳朵")
    private val zhaoChengdu = song(17, "成都", "赵雷", "无法长大")
    private val noiseLive = song(18, "晴天 (Live)", "周杰伦")
    private val noiseAccomp = song(19, "晴天 (伴奏)", "周杰伦")

    private val playlistTracks = listOf(
        easonShinian, easonFuji, xueActor, puShu, maoXiaoChou, dengPaomo,
        liNianShao, zhaoChengdu, noiseLive, noiseAccomp,
    )

    private val fakeSource = object : RecommendationSource {
        override suspend fun searchArtist(name: String): ArtistSummary? =
            if (name == "周杰伦") ArtistSummary(id = "100", name = "周杰伦") else null

        override suspend fun artistAlbums(artistId: String): List<AlbumSummary> = listOf(
            AlbumSummary(id = "al1", name = "叶惠美", size = 11),
            AlbumSummary(id = "al2", name = "七里香", size = 10),
        )

        override suspend fun albumSongs(albumId: String): List<Song> = when (albumId) {
            "al1" -> listOf(jayQingtian, jayYifu, jayDongfeng, noiseAccomp)
            "al2" -> listOf(jayShuangjiegun, jayJiekou, jayGeqian, jayYuanYouHui)
            else -> emptyList()
        }

        override suspend fun categoryPlaylists(category: String, limit: Int): List<PlaylistSummary> = listOf(
            PlaylistSummary(
                id = "pl-$category",
                name = "深夜华语治愈",
                coverUrl = null,
                trackCount = 50,
                playCount = 5_000_000L,
            ),
        )

        override suspend fun playlistDetail(id: String): Result<PlaylistDetail> = Result.success(
            PlaylistDetail(
                id = id,
                name = "深夜华语治愈",
                coverUrl = null,
                tags = listOf("夜晚", "治愈", "华语"),
                tracks = playlistTracks.map { it.copy(id = "${it.id}-$id") },
            ),
        )

        override suspend fun hotSongs(limit: Int): List<Song> = listOf(
            song(90, "起风了", "买辣椒也用券"),
            song(91, "光年之外", "邓紫棋"),
        )
    }

    private fun newEngine(
        prefs: MemoryKeyValueStore = MemoryKeyValueStore(),
        history: PlayHistoryStore,
        library: LibraryStore,
    ): Triple<RecommendationEngine, RecommendationStore, File> {
        val dir = Files.createTempDirectory("suchmusic-models").toFile()
        val modelManager = ModelManager(File(dir, "models"), kotlinx.coroutines.CoroutineScope(Dispatchers.Unconfined))
        val cache = RecommendationStore(prefs, library)
        val engine = RecommendationEngine(
            source = fakeSource,
            history = history,
            library = library,
            models = modelManager,
            cache = cache,
            uiDispatcher = Dispatchers.Unconfined,
        )
        return Triple(engine, cache, dir)
    }

    @Test
    fun `recommendation favors favorite artist excludes heard and keeps diversity`() = runTest {
        val prefs = MemoryKeyValueStore()
        val history = PlayHistoryStore(MemoryKeyValueStore())
        val library = LibraryStore(prefs)
        val now = System.currentTimeMillis()
        repeat(12) {
            history.recordStart(jayQingtian, hour = 23, now = now - it * 1000L)
            history.recordFinish(jayQingtian.key, 0.9)
        }
        repeat(8) {
            history.recordStart(easonShinian, hour = 23, now = now - 50_000L - it * 1000L)
            history.recordFinish(easonShinian.key, 0.85)
        }
        library.toggleLike(jayQingtian)
        library.addRecent(jayQingtian)

        val (engine, cache, dir) = newEngine(prefs, history, library)
        val stages = mutableListOf<RecommendStage>()
        val result = engine.generate { stages += it.stage }

        assertTrue(result.exceptionOrNull()?.stackTraceToString(), result.isSuccess)
        val rec = result.getOrThrow()
        assertTrue(rec.songs.size in 6..8)
        assertTrue(rec.mood.isNotBlank())
        assertTrue(rec.summary.contains("周杰伦"))
        assertTrue(rec.tags.isNotEmpty())
        assertTrue(rec.tags.all { it in RecommendPrompts.TAGS })
        assertTrue(rec.fromModel.not()) // JVM 测试环境没有原生库，走轻量兜底
        assertTrue(stages.contains(RecommendStage.Reading))
        assertTrue(stages.contains(RecommendStage.Assembling))

        // 听过的歌不再推荐；噪声版本被过滤
        assertTrue(rec.songs.none { it.song.name == "晴天" })
        assertTrue(rec.songs.none { it.song.name.contains("伴奏") || it.song.name.contains("Live") })

        // 同一歌手最多 2 首，同一首歌不重复
        val perArtist = rec.songs.groupingBy { TasteProfileBuilder.primaryArtist(it.song.artist) }.eachCount()
        assertTrue(perArtist.values.all { it <= 2 })
        assertEquals(rec.songs.size, rec.songs.map { it.song.name }.distinct().size)

        // 一定有常听歌手（周杰伦）的歌，且推荐理由与来源都齐全
        val favoriteSongs = rec.songs.filter { it.origin.contains("常听歌手") }
        assertTrue(favoriteSongs.any { TasteProfileBuilder.primaryArtist(it.song.artist) == "周杰伦" })
        assertTrue(favoriteSongs.all { TasteProfileBuilder.primaryArtist(it.song.artist) in setOf("周杰伦", "陈奕迅") })
        assertTrue(rec.songs.all { it.reason.isNotBlank() && it.origin.isNotBlank() })

        // 结果写入缓存并同步到 cached 流
        assertEquals(rec, engine.cached.value)
        assertNotNull(cache.load())
        assertEquals(rec.songs.map { it.song.id }, cache.load()!!.songs.map { it.song.id })

        dir.deleteRecursively()
    }

    @Test
    fun `cold start still returns songs from tag playlists`() = runTest {
        val prefs = MemoryKeyValueStore()
        val history = PlayHistoryStore(MemoryKeyValueStore())
        val library = LibraryStore(prefs)
        val (engine, cache, dir) = newEngine(prefs, history, library)
        val result = engine.generate { }
        assertTrue(result.exceptionOrNull()?.stackTraceToString(), result.isSuccess)
        val rec = result.getOrThrow()
        assertTrue(rec.coldStart)
        assertTrue(rec.songs.isNotEmpty())
        assertTrue(rec.tags.isNotEmpty())
        assertNotNull(cache.load())
        // 冷启动没有常听歌手，不应出现「常听歌手」来源
        assertFalse(rec.songs.any { it.origin.contains("常听歌手") })
        dir.deleteRecursively()
    }

    @Test
    fun `dislike removes song immediately and excludes it on next generate while similarSongs recall works`() = runTest {
        val prefs = MemoryKeyValueStore()
        val history = PlayHistoryStore(MemoryKeyValueStore())
        val library = LibraryStore(prefs)
        val feedback = com.suchmusic.compose.data.store.TasteFeedbackStore(MemoryKeyValueStore())
        val now = System.currentTimeMillis()

        repeat(6) {
            history.recordStart(jayQingtian, hour = 22, now = now - it * 1000L)
            history.recordFinish(jayQingtian.key, 0.95)
        }
        library.toggleLike(jayQingtian)

        val simiTrack = song(501, "修炼爱情", "林俊杰", "因你而在")
        val sourceWithSimi = object : RecommendationSource by fakeSource {
            override suspend fun similarSongs(songId: String, limit: Int): List<Song> = listOf(simiTrack)
            override suspend fun artistTopSongs(artistId: String): List<Song> = listOf(jayJiekou, jayGeqian)
        }

        val dir = Files.createTempDirectory("suchmusic-models-simi").toFile()
        val modelManager = ModelManager(File(dir, "models"), kotlinx.coroutines.CoroutineScope(Dispatchers.Unconfined))
        val cache = RecommendationStore(prefs, library)
        val engine = RecommendationEngine(
            source = sourceWithSimi,
            history = history,
            library = library,
            models = modelManager,
            cache = cache,
            uiDispatcher = Dispatchers.Unconfined,
            feedback = feedback,
        )

        val first = engine.generate(preferredTag = "治愈") {}.getOrThrow()
        assertTrue(first.tags.contains("治愈"))
        assertTrue(first.songs.any { it.song.id == "501" })

        val toDislike = first.songs.first().song
        engine.dislike(toDislike)
        assertTrue(engine.cached.value!!.songs.none { it.song.key == toDislike.key })

        val second = engine.generate {}.getOrThrow()
        assertTrue(second.songs.none { it.song.name == toDislike.name })
        dir.deleteRecursively()
    }
}
