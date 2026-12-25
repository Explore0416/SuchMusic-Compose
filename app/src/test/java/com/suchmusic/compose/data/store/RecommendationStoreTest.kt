package com.suchmusic.compose.data.store

import com.suchmusic.compose.model.Recommendation
import com.suchmusic.compose.model.RecommendedSong
import com.suchmusic.compose.model.Song
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class RecommendationStoreTest {

    @Test
    fun `round trips recommendation through json`() {
        val prefs = MemoryKeyValueStore()
        val library = LibraryStore(prefs)
        val store = RecommendationStore(prefs, library)
        val rec = Recommendation(
            mood = "治愈 · 夜晚",
            summary = "你最近常听周杰伦，适合此刻听温柔的歌。",
            tags = listOf("治愈", "夜晚", "华语"),
            songs = listOf(
                RecommendedSong(
                    song = Song(
                        id = "186016",
                        name = "晴天",
                        artist = "周杰伦",
                        album = "叶惠美",
                        coverUrl = "https://img.test/1.jpg",
                        durationMs = 269_000,
                        fee = 0,
                    ),
                    reason = "你常听周杰伦，这首藏在《叶惠美》里",
                    origin = "常听歌手",
                ),
                RecommendedSong(
                    song = Song("2", "十年", "陈奕迅", "黑白灰", durationMs = 205_000),
                    reason = "「深夜」歌单里的治愈氛围",
                    origin = "治愈歌单",
                ),
            ),
            createdAt = 1_800_000_000_000L,
            model = "Qwen3-0.6B",
            fromModel = true,
            timeLabel = "周五 23:40",
            coldStart = false,
        )

        store.save(rec)
        val loaded = store.load()
        assertNotNull(loaded)
        assertEquals(rec.mood, loaded!!.mood)
        assertEquals(rec.summary, loaded.summary)
        assertEquals(rec.tags, loaded.tags)
        assertEquals(rec.createdAt, loaded.createdAt)
        assertEquals(rec.fromModel, loaded.fromModel)
        assertEquals(rec.songs.size, loaded.songs.size)
        assertEquals("186016", loaded.songs[0].song.id)
        assertEquals("晴天", loaded.songs[0].song.name)
        assertEquals("周杰伦", loaded.songs[0].song.artist)
        assertEquals(rec.songs[0].reason, loaded.songs[0].reason)
        assertEquals(rec.songs[1].origin, loaded.songs[1].origin)
    }

    @Test
    fun `corrupt json degrades to null`() {
        val prefs = MemoryKeyValueStore()
        val library = LibraryStore(prefs)
        val store = RecommendationStore(prefs, library)
        prefs.putString("recommend.last.v1", "{not json")
        assertNull(store.load())
        store.clear()
        assertNull(store.load())
    }
}
