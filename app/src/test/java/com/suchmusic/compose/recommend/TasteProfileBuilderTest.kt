package com.suchmusic.compose.recommend

import com.suchmusic.compose.data.store.LibrarySnapshot
import com.suchmusic.compose.data.store.PlayHistorySnapshot
import com.suchmusic.compose.data.store.PlayStat
import com.suchmusic.compose.model.Song
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TasteProfileBuilderTest {

    private fun song(name: String, artist: String, album: String = "") =
        Song(id = name, name = name, artist = artist, album = album, durationMs = 200_000)

    @Test
    fun `builds artist weights recency likes and skipped from local history`() {
        val now = 1_800_000_000_000L
        val jay = song("晴天", "周杰伦", "叶惠美")
        val jj = song("江南", "林俊杰", "第二天堂")
        val eason = song("十年", "陈奕迅", "黑白灰")
        val skipped = song("说好的幸福呢", "周杰伦", "魔杰座")
        val collab = song("千里之外", "周杰伦 / 费玉清", "依然范特西")

        val history = PlayHistorySnapshot(
            entries = listOf(
                PlayStat(jay, count = 20, lastPlayedAt = now - 1_000L, completionSum = 18.0, completionCount = 18),
                PlayStat(jj, count = 9, lastPlayedAt = now - 2_000L, completionSum = 8.0, completionCount = 8),
                PlayStat(eason, count = 7, lastPlayedAt = now - 3_000L, completionSum = 6.0, completionCount = 6, skipCount = 1),
                PlayStat(skipped, count = 2, lastPlayedAt = now - 4_000L, completionSum = 0.2, completionCount = 2, skipCount = 2),
                PlayStat(collab, count = 4, lastPlayedAt = now - 40L * 24 * 3600 * 1000, completionSum = 3.0, completionCount = 3),
            ),
        )
        val library = LibrarySnapshot(
            liked = listOf(song("七里香", "周杰伦"), song("可惜没如果", "林俊杰")),
            recent = listOf(song("晴天", "周杰伦")),
        )

        val profile = TasteProfileBuilder.build(
            history = history,
            library = library,
            hour = 23,
            minute = 40,
            weekday = 6,
            nowMillis = now,
        )

        assertEquals("夜晚", profile.timeSlot)
        assertEquals("周五 23:40", profile.timeLabel)
        assertEquals("周杰伦", profile.topArtists.first().name)
        assertTrue(profile.topArtists.any { it.name == "费玉清" })
        assertTrue(profile.topArtists.first { it.name == "周杰伦" }.plays >= 20)
        assertFalse(profile.coldStart)
        assertEquals(42, profile.totalPlays)
        assertTrue(profile.skippedSongs.any { it.name == "说好的幸福呢" })
        assertTrue(profile.promptText.contains("用户常听：周杰伦"))
        assertTrue(profile.promptText.contains("最近跳过：说好的幸福呢"))
        assertTrue(profile.promptText.contains("现在是周五 23:40（夜晚）"))
        assertEquals("晴天", profile.recentSongs.first().name)
    }

    @Test
    fun `cold start marks empty profile and uses neutral prompt`() {
        val profile = TasteProfileBuilder.build(
            history = PlayHistorySnapshot(),
            library = LibrarySnapshot(),
            hour = 8,
            minute = 5,
            weekday = 2,
            nowMillis = 1L,
        )
        assertTrue(profile.coldStart)
        assertTrue(profile.topArtists.isEmpty())
        assertTrue(profile.promptText.startsWith("新用户还没有播放记录"))
        assertTrue(profile.promptText.contains("周一 08:05（清晨）"))
    }

    @Test
    fun `artist split handles separators and ignores unknown`() {
        assertEquals(listOf("周杰伦", "费玉清"), TasteProfileBuilder.splitArtists("周杰伦 / 费玉清"))
        assertEquals(listOf("A", "B", "C"), TasteProfileBuilder.splitArtists("A feat. B & C"))
        assertTrue(TasteProfileBuilder.splitArtists("未知歌手").isEmpty())
        assertEquals("未知歌手", TasteProfileBuilder.primaryArtist("未知歌手"))
    }
}
