package com.suchmusic.compose.recommend

import com.suchmusic.compose.data.store.MemoryKeyValueStore
import com.suchmusic.compose.data.store.TasteFeedbackStore
import com.suchmusic.compose.model.Song
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TasteFeedbackStoreTest {

    private fun song(id: String, name: String, artist: String) = Song(
        id = id,
        name = name,
        artist = artist,
        album = "专辑$id",
        durationMs = 210_000L,
    )

    @Test
    fun `recordDislike blocks song lowers weights and expires after 30 days`() {
        var now = 1_000_000L
        val kv = MemoryKeyValueStore()
        val store = TasteFeedbackStore(kv, clock = { now })
        val s = song("1", "夜曲", "周杰伦")
        val id = RecommendPrompts.songIdentity(s)

        store.recordDislike(s, listOf("夜晚", "华语"))
        assertTrue(store.isDisliked(id))
        assertEquals(1, store.dislikedCount())
        assertTrue(store.artistDelta("周杰伦") < 0.0)
        assertTrue((store.tagWeightsSnapshot()["夜晚"] ?: 0.0) < 0.0)

        // Persists across instances
        val reloaded = TasteFeedbackStore(kv, clock = { now })
        assertTrue(reloaded.isDisliked(id))
        assertTrue(reloaded.artistDelta("周杰伦") < 0.0)

        // Expires after 30 days
        now += 31L * 24 * 60 * 60 * 1000L
        assertFalse(store.isDisliked(id))
    }

    @Test
    fun `recordLike clears dislike and boosts artist and tags`() {
        val store = TasteFeedbackStore(MemoryKeyValueStore())
        val s = song("2", "七里香", "周杰伦")
        val id = RecommendPrompts.songIdentity(s)

        store.recordDislike(s, listOf("华语"))
        assertTrue(store.isDisliked(id))

        store.recordLike(s, listOf("华语", "浪漫"))
        assertFalse(store.isDisliked(id))
        assertTrue((store.tagWeightsSnapshot()["浪漫"] ?: 0.0) > 0.0)
    }

    @Test
    fun `recordPlaybackOutcome rewards high completion and penalizes early skips`() {
        val store = TasteFeedbackStore(MemoryKeyValueStore())
        val good = song("3", "晴天", "周杰伦")
        val skipped = song("4", "某歌", "歌手B")
        val mid = song("5", "中等", "歌手C")

        store.recordPlaybackOutcome(good, completion = 0.92)
        store.recordPlaybackOutcome(skipped, completion = 0.12)
        store.recordPlaybackOutcome(mid, completion = 0.55)

        assertTrue(store.artistDelta("周杰伦") > 0.0)
        assertTrue(store.artistDelta("歌手B") < 0.0)
        assertEquals(0.0, store.artistDelta("歌手C"), 1e-9)
    }

    @Test
    fun `recordRecommended cools down songs for 24h and clear resets all`() {
        var now = 10_000L
        val store = TasteFeedbackStore(MemoryKeyValueStore(), clock = { now })
        val s = song("6", "稻香", "周杰伦")
        val id = RecommendPrompts.songIdentity(s)

        store.recordRecommended(listOf(s))
        assertTrue(store.isRecentlyRecommended(id))

        now += 25L * 60 * 60 * 1000L
        assertFalse(store.isRecentlyRecommended(id))

        store.recordDislike(s, listOf("华语"))
        store.clear()
        assertEquals(0, store.dislikedCount())
        assertEquals(0.0, store.artistDelta("周杰伦"), 1e-9)
        assertTrue(store.tagWeightsSnapshot().isEmpty())
    }
}
