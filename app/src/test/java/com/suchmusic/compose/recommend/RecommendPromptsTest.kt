package com.suchmusic.compose.recommend

import com.suchmusic.compose.data.store.LibrarySnapshot
import com.suchmusic.compose.data.store.PlayHistorySnapshot
import com.suchmusic.compose.data.store.PlayStat
import com.suchmusic.compose.model.PlaylistDetail
import com.suchmusic.compose.model.Song
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RecommendPromptsTest {

    private fun profile(
        hour: Int = 23,
        minute: Int = 40,
        weekday: Int = 6,
        now: Long = 1_800_000_000_000L,
    ): TasteProfile = TasteProfileBuilder.build(
        history = PlayHistorySnapshot(
            entries = listOf(
                PlayStat(
                    song = Song("1", "晴天", "周杰伦", "叶惠美", durationMs = 269_000),
                    count = 22,
                    lastPlayedAt = now,
                    completionSum = 20.0,
                    completionCount = 20,
                ),
            ),
        ),
        library = LibrarySnapshot(liked = listOf(Song("2", "七里香", "周杰伦", "七里香"))),
        hour = hour,
        minute = minute,
        weekday = weekday,
        nowMillis = now,
    )

    @Test
    fun `tag prompt keeps tested format and ends with think prefix`() {
        val prompt = RecommendPrompts.tagPrompt(profile())
        assertTrue(prompt.startsWith("<|im_start|>system\n"))
        assertTrue(prompt.contains("可选标签：${RecommendPrompts.TAGS.joinToString("、")}"))
        assertTrue(prompt.contains("此刻最合适的标签是<|im_end|>"))
        assertTrue(prompt.endsWith(RecommendPrompts.THINK_PREFIX))
        assertEquals(" thinking\n\n</think>\n\n", RecommendPrompts.THINK_PREFIX)
    }

    @Test
    fun `softmax normalizes and preserves ordering`() {
        val probabilities = RecommendPrompts.softmax(floatArrayOf(1f, 2f, 3f))
        assertEquals(1f, probabilities.sum(), 1e-4f)
        assertTrue(probabilities[2] > probabilities[1])
        assertTrue(probabilities[1] > probabilities[0])
    }

    @Test
    fun `rankTags keeps confident labels in order and at least two`() {
        val scores = FloatArray(RecommendPrompts.TAGS.size) { -8f }
        scores[RecommendPrompts.TAGS.indexOf("治愈")] = -0.4f
        scores[RecommendPrompts.TAGS.indexOf("夜晚")] = -1.0f
        scores[RecommendPrompts.TAGS.indexOf("华语")] = -1.3f
        val ranked = RecommendPrompts.rankTags(scores)
        assertEquals("治愈", ranked.first().first)
        assertTrue(ranked.size in 2..4)
        assertTrue(ranked.any { it.first == "夜晚" })
        assertTrue(ranked.zipWithNext().all { (a, b) -> a.second >= b.second })
    }

    @Test
    fun `rankTags rejects wrong score size`() {
        assertTrue(RecommendPrompts.rankTags(floatArrayOf(1f, 2f)).isEmpty())
    }

    @Test
    fun `zScores centers and clamps`() {
        val z = RecommendPrompts.zScores(floatArrayOf(1f, 2f, 3f, 100f))
        assertEquals(0f, z.average().toFloat(), 1e-3f)
        assertTrue(z.max() <= 2.5f)
        assertTrue(z.min() >= -2.5f)
        assertTrue(RecommendPrompts.zScores(emptyList()).isEmpty())
    }

    @Test
    fun `noise title filter catches covers instrumentals and lives`() {
        assertTrue(RecommendPrompts.isNoiseTitle("晴天 (伴奏)"))
        assertTrue(RecommendPrompts.isNoiseTitle("晴天 (Live)"))
        assertTrue(RecommendPrompts.isNoiseTitle("告白气球 0.8x"))
        assertTrue(RecommendPrompts.isNoiseTitle("夜曲 DJ版"))
        assertTrue(RecommendPrompts.isNoiseTitle("雨声助眠白噪音"))
        assertTrue(RecommendPrompts.isNoiseTitle("翻唱：晴天"))
        assertFalse(RecommendPrompts.isNoiseTitle("晴天"))
        assertFalse(RecommendPrompts.isNoiseTitle("不能说的秘密"))
        assertFalse(RecommendPrompts.isNoiseTitle("以父之名"))
    }

    @Test
    fun `candidate validation checks duration artist count and noise`() {
        val ok = Song("1", "晴天", "周杰伦", "叶惠美", durationMs = 269_000)
        assertTrue(RecommendPrompts.isValidCandidate(ok))
        assertFalse(RecommendPrompts.isValidCandidate(ok.copy(durationMs = 20_000)))
        assertFalse(RecommendPrompts.isValidCandidate(ok.copy(durationMs = 600_000)))
        assertFalse(RecommendPrompts.isValidCandidate(ok.copy(name = "晴天 (伴奏)")))
        assertFalse(RecommendPrompts.isValidCandidate(ok.copy(artist = "A / B / C / D")))
        assertTrue(RecommendPrompts.isValidCandidate(ok.copy(artist = "周杰伦 / 费玉清")))
    }

    @Test
    fun `identity normalizes title punctuation and primary artist`() {
        val a = Song("1", "晴天（Live）", "周杰伦 / 费玉清")
        val b = Song("2", "晴天 live", "周杰伦 / 其他人")
        assertEquals(RecommendPrompts.songIdentity(a), RecommendPrompts.songIdentity(b))
        assertEquals("周杰伦", TasteProfileBuilder.primaryArtist("周杰伦 / 费玉清"))
    }

    @Test
    fun `fallback tags follow time slot`() {
        assertEquals("夜晚", RecommendPrompts.fallbackTags(profile(hour = 23)).first())
        assertEquals("清晨", RecommendPrompts.fallbackTags(profile(hour = 6)).first())
        assertEquals("学习", RecommendPrompts.fallbackTags(profile(hour = 10)).first())
    }

    @Test
    fun `mood label prefers specific tags over generic ones`() {
        assertEquals("治愈 · 夜晚", RecommendPrompts.moodLabel(listOf("治愈", "夜晚", "华语"), "夜晚"))
        assertEquals("流行 · 经典", RecommendPrompts.moodLabel(listOf("华语", "流行", "经典"), "下午"))
        assertEquals("流行 · 快乐", RecommendPrompts.moodLabel(listOf("流行", "快乐", "民族", "舞曲"), "下午"))
        assertEquals("粤语 · 经典", RecommendPrompts.moodLabel(listOf("粤语", "经典", "流行", "怀旧"), "早上"))
        assertEquals("夜晚 · 放松", RecommendPrompts.moodLabel(emptyList(), "夜晚"))
    }

    @Test
    fun `playlist score prefers higher match earlier track and popular playlist`() {
        val detail = PlaylistDetail(id = "1", name = "深夜", coverUrl = null)
        val base = RecommendPrompts.playlistTrackScore(detail, 0, 5_000_000L, 2)
        val lowerMatch = RecommendPrompts.playlistTrackScore(detail, 0, 5_000_000L, 1)
        val laterTrack = RecommendPrompts.playlistTrackScore(detail, 25, 5_000_000L, 2)
        val lessPopular = RecommendPrompts.playlistTrackScore(detail, 0, 1_000L, 2)
        assertTrue(base > lowerMatch)
        assertTrue(base > laterTrack)
        assertTrue(base > lessPopular)
    }

    @Test
    fun `summary mentions artists and mood`() {
        val p = profile()
        val text = RecommendPrompts.summary(p, listOf("治愈", "夜晚", "华语"), usedModel = true)
        assertTrue(text.contains("周杰伦"))
        assertTrue(text.contains("本机小模型"))
        val cold = RecommendPrompts.summary(
            TasteProfileBuilder.build(
                history = PlayHistorySnapshot(),
                library = LibrarySnapshot(),
                calendar = Calendar.getInstance(TimeZone.getTimeZone("UTC"), Locale.CHINA).apply {
                    set(2026, Calendar.DECEMBER, 25, 15, 0)
                },
            ),
            listOf("流行", "放松"),
            usedModel = false,
        )
        assertTrue(cold.contains("还没有"))
    }

    private fun profileWithArtists(
        artists: List<String>,
        hour: Int,
        history: List<PlayStat>? = null,
    ): TasteProfile {
        val entries = history ?: artists.mapIndexed { index, name ->
            val song = Song(
                id = "a$index",
                name = "代表曲$index",
                artist = name,
                durationMs = 200_000,
            )
            PlayStat(
                song = song,
                count = 20 - index * 5,
                lastPlayedAt = 1_800_000_000_000L - index * 1000L,
                completionSum = (20 - index * 5) * 0.9,
                completionCount = 20 - index * 5,
            )
        }
        return TasteProfileBuilder.build(
            history = PlayHistorySnapshot(entries = entries),
            library = LibrarySnapshot(),
            hour = hour,
            minute = 0,
            weekday = 6,
            nowMillis = 1_800_000_000_000L,
        )
    }

    @Test
    fun `taste hints translate known artists to style tags`() {
        val jay = TasteHints.affinity(profileWithArtists(listOf("周杰伦", "陈奕迅"), 23))
        assertTrue(jay.isNotEmpty())
        assertTrue(jay.keys.take(3).contains("华语"))
        assertTrue(jay.containsKey("粤语"))
        val gym = TasteHints.affinity(profileWithArtists(listOf("凤凰传奇", "大张伟"), 16))
        assertTrue(gym.keys.take(4).any { it == "民族" || it == "快乐" || it == "舞曲" })
        assertTrue(TasteHints.affinity(profileWithArtists(listOf("某位独立音乐人"), 16)).isEmpty())
    }

    @Test
    fun `fused tag scores resist weak llm priors and keep taste`() {
        fun llmScores(top: String, second: String? = null): FloatArray {
            val scores = FloatArray(RecommendPrompts.TAGS.size) { -6f }
            scores[RecommendPrompts.TAGS.indexOf(top)] = -1.2f
            if (second != null) scores[RecommendPrompts.TAGS.indexOf(second)] = -3.0f
            return scores
        }

        // 健身/广场舞型用户：模型仍只会押「治愈」，但融合后应落在动感标签上
        val gym = profileWithArtists(listOf("凤凰传奇", "大张伟", "邓紫棋"), 16)
        val gymTags = RecommendPrompts.combineTagScores(gym, llmScores("治愈", "轻音乐")).map { it.first }
        assertTrue("融合结果=$gymTags", gymTags.take(3).any { it in setOf("流行", "民族", "舞曲", "快乐", "兴奋") })
        assertTrue("融合结果=$gymTags", gymTags.first() != "治愈")
        assertTrue("融合结果=$gymTags", gymTags.none { it == "夜晚" })

        // 深夜周杰伦/陈奕迅：保留模型对「夜晚」的判断，同时带上华语/粤语
        val night = profileWithArtists(listOf("周杰伦", "陈奕迅"), 23)
        val nightTags = RecommendPrompts.combineTagScores(night, llmScores("夜晚", "治愈")).map { it.first }
        assertTrue("融合结果=$nightTags", nightTags.take(2).any { it == "夜晚" || it == "华语" })
        assertTrue("融合结果=$nightTags", nightTags.any { it == "华语" || it == "流行" })

        // 通勤听港乐：清晨 + 粤语都要在
        val commute = profileWithArtists(listOf("陈奕迅", "张学友", "Beyond"), 8)
        val commuteTags = RecommendPrompts.combineTagScores(commute, llmScores("清晨", "治愈")).map { it.first }
        assertTrue("融合结果=$commuteTags", commuteTags.take(3).any { it == "清晨" || it == "粤语" })
        assertTrue("融合结果=$commuteTags", commuteTags.any { it == "粤语" || it == "怀旧" || it == "经典" })

        // 怀旧歌手：不会被模型拉成治愈
        val old = profileWithArtists(listOf("罗大佑", "李宗盛"), 19)
        val oldTags = RecommendPrompts.combineTagScores(old, llmScores("治愈", "浪漫")).map { it.first }
        assertTrue("融合结果=$oldTags", oldTags.take(3).any { it in setOf("怀旧", "经典", "民谣") })

        // 冷启动：更信时段，不被模型带到深夜治愈
        val cold = TasteProfileBuilder.build(
            history = PlayHistorySnapshot(),
            library = LibrarySnapshot(),
            hour = 15,
            minute = 0,
            weekday = 6,
            nowMillis = 1L,
        )
        val coldTags = RecommendPrompts.combineTagScores(cold, llmScores("治愈", "夜晚")).map { it.first }
        assertTrue("融合结果=$coldTags", coldTags.first() in setOf("放松", "流行", "快乐", "华语"))
        assertTrue("融合结果=$coldTags", coldTags.none { it == "夜晚" })
    }
}
