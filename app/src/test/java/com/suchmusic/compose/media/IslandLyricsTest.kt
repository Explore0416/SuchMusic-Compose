package com.suchmusic.compose.media

import com.suchmusic.compose.model.LyricLine
import com.suchmusic.compose.model.Lyrics
import com.suchmusic.compose.model.Song
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class IslandLyricsTest {

    private val lyrics = Lyrics(
        lines = listOf(
            LyricLine(1_000L, "晴天"),
            LyricLine(5_000L, "故事的小黄花", "The little yellow flower"),
            LyricLine(9_000L, "从出生那年就飘着", "这是一句特别特别长的翻译用来验证超过合并阈值时只显示原文"),
            LyricLine(13_000L, "   "),
            LyricLine(17_000L, "吹着前奏望着天空", "The prelude blows"),
        ),
        hasTranslation = true,
    )

    private val sampleSong = Song(
        id = "186016",
        name = "晴天",
        artist = "周杰伦",
        album = "叶惠美",
        durationMs = 269_000L,
    )

    @Test
    fun `detects mainstream OEM brands including sub-brands`() {
        assertEquals(IslandBrand.Xiaomi, IslandLyrics.detectBrand("Xiaomi", "Xiaomi"))
        assertEquals(IslandBrand.Xiaomi, IslandLyrics.detectBrand("Redmi", "Redmi"))
        assertEquals(IslandBrand.Xiaomi, IslandLyrics.detectBrand("Xiaomi", "POCO"))
        assertEquals(IslandBrand.Vivo, IslandLyrics.detectBrand("vivo", "vivo"))
        assertEquals(IslandBrand.Vivo, IslandLyrics.detectBrand("vivo", "iQOO"))
        assertEquals(IslandBrand.Oppo, IslandLyrics.detectBrand("OPPO", "OPPO"))
        assertEquals(IslandBrand.Oppo, IslandLyrics.detectBrand("OnePlus", "OnePlus"))
        assertEquals(IslandBrand.Oppo, IslandLyrics.detectBrand("realme", "realme"))
        assertEquals(IslandBrand.Meizu, IslandLyrics.detectBrand("meizu", "Flyme"))
        assertEquals(IslandBrand.Honor, IslandLyrics.detectBrand("HONOR", "HONOR"))
        assertEquals(IslandBrand.Huawei, IslandLyrics.detectBrand("HUAWEI", "HUAWEI"))
        assertEquals(IslandBrand.Samsung, IslandLyrics.detectBrand("samsung", "samsung"))
        assertEquals(IslandBrand.Generic, IslandLyrics.detectBrand("Google", "google"))
        assertEquals(IslandBrand.Generic, IslandLyrics.detectBrand(null, null))
    }

    @Test
    fun `returns null before first line and on blank or empty lyrics`() {
        assertNull(IslandLyrics.currentLine(lyrics, 0L))
        assertNull(IslandLyrics.currentLine(lyrics, 500L))
        assertNull(IslandLyrics.currentLine(lyrics, 13_500L))
        assertNull(IslandLyrics.currentLine(Lyrics.Empty, 10_000L))
    }

    @Test
    fun `shows original line and merges short translation`() {
        assertEquals("晴天", IslandLyrics.currentLine(lyrics, 1_500L))
        assertEquals("故事的小黄花 · The little yellow flower", IslandLyrics.currentLine(lyrics, 5_000L))
    }

    @Test
    fun `drops translation when combined text would be too long`() {
        assertEquals("从出生那年就飘着", IslandLyrics.currentLine(lyrics, 9_500L))
    }

    @Test
    fun `translation equal to original is not duplicated`() {
        val same = Lyrics(listOf(LyricLine(1_000L, "晴天", "晴天")))
        assertEquals("晴天", IslandLyrics.currentLine(same, 2_000L))
    }

    @Test
    fun `builds valid HyperOS 3 Super Island param_v2 and param_island schema`() {
        val raw = IslandLyrics.buildXiaomiFocusParamJson(
            songTitle = "晴天",
            artist = "周杰伦",
            lyric = "故事的小黄花",
            hasIslandPic = true,
            ending = false,
        )
        val v2 = JSONObject(raw).getJSONObject("param_v2")
        assertEquals("lyric_display", v2.getString("business"))
        assertEquals("故事的小黄花", v2.getString("ticker"))
        assertEquals("miui.focus.pic_app", v2.getString("tickerPic"))
        assertTrue(v2.getBoolean("updatable"))
        assertFalse(v2.getBoolean("enableFloat"))

        val baseInfo = v2.getJSONObject("baseInfo")
        assertEquals("故事的小黄花", baseInfo.getString("title"))
        assertEquals("晴天 · 周杰伦", baseInfo.getString("content"))

        val island = v2.getJSONObject("param_island")
        assertEquals(1, island.getInt("islandProperty"))
        val big = island.getJSONObject("bigIslandArea")
        assertEquals("晴天", big.getJSONObject("imageTextInfoLeft").getJSONObject("textInfo").getString("title"))
        assertEquals("miui.focus.pic_island", big.getJSONObject("imageTextInfoLeft").getJSONObject("picInfo").getString("pic"))
        assertEquals("故事的小黄花", big.getJSONObject("textInfo").getString("title"))
        assertEquals("miui.focus.pic_island", island.getJSONObject("smallIslandArea").getJSONObject("picInfo").getString("pic"))

        val endJson = JSONObject(
            IslandLyrics.buildXiaomiFocusParamJson("晴天", "周杰伦", "", hasIslandPic = false, ending = true),
        ).getJSONObject("param_v2")
        assertTrue(endJson.getBoolean("cancel"))
    }

    @Test
    fun `builds ColorOS lyricInfo JSON and noLyric placeholder`() {
        val json = IslandLyrics.buildColorOsLyricInfoJson(sampleSong, lyrics)
        assertNotNull(json)
        val obj = JSONObject(json!!)
        assertEquals("晴天", obj.getString("songName"))
        assertEquals("周杰伦", obj.getString("artist"))
        assertEquals("ne:186016", obj.getString("songId"))
        assertFalse(obj.getBoolean("noLyric"))
        assertTrue(obj.getString("lyric").contains("[00:05.000]故事的小黄花"))
        assertTrue(obj.getString("translation").contains("[00:05.000]The little yellow flower"))

        val emptyObj = JSONObject(IslandLyrics.buildColorOsNoLyricInfoJson(sampleSong))
        assertTrue(emptyObj.getBoolean("noLyric"))
        assertEquals("晴天", emptyObj.getString("songName"))
    }

    @Test
    fun `builds vivo vivomusicmix lrc change params and compact capsule text`() {
        val plain = IslandLyrics.buildPlainLrcText(lyrics)
        assertNotNull(plain)
        assertTrue(plain!!.contains("[00:01.000]晴天"))
        assertFalse(plain.contains("00:13.000"))

        val params = IslandLyrics.buildVivoLrcChangeParams(plain, "ne:186016")
        assertNotNull(params)
        assertEquals(IslandLyrics.VIVO_ACTION_LRC_CHANGE, params!![IslandLyrics.VIVO_EXTRA_KEY_ACTION])
        assertEquals("ne:186016", params[IslandLyrics.VIVO_EXTRA_KEY_MEDIA_ID])
        assertEquals(plain, params[IslandLyrics.VIVO_EXTRA_KEY_LYRIC])

        // 7 Chinese chars = weight 14; 8th char is truncated
        assertEquals("故事的小黄花从", IslandLyrics.compactForCapsule("故事的小黄花从出生那年就飘着", maxWeight = 14))
    }
}
