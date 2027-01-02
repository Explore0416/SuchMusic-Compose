package com.suchmusic.compose.kugou

import com.suchmusic.compose.model.Source
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class KugouParserTest {

    @Test
    fun `complexsearch maps FileHash and MixSongID and Image placeholder`() {
        val json = """
            {"status":1,"error_code":0,"data":{"lists":[
              {"SongName":"晴天","SingerName":"周杰伦","FileHash":"B3A52A7A958BF0AED0EBFBA2E9A818B7",
               "AlbumID":"966846","MixSongID":"32100650","AlbumName":"叶惠美",
               "Image":"http://imge.kugou.com/stdmusic/{size}/a.jpg","Duration":269,"Privilege":10}
            ]}}
        """.trimIndent()
        val songs = KugouParser.parseSearch(json, KugouPlatform.Lite)
        assertEquals(1, songs.size)
        val s = songs[0]
        assertEquals("b3a52a7a958bf0aed0ebfba2e9a818b7", s.hash)
        assertEquals(s.hash, s.id)
        assertEquals("966846", s.albumId)
        assertEquals("32100650", s.albumAudioId)
        assertEquals(269_000L, s.durationMs)
        assertEquals(Source.Kugou, s.source)
        assertEquals("http://imge.kugou.com/stdmusic/480/a.jpg", s.coverUrl)
        assertEquals(1, s.fee)
        assertTrue(s.isVip)
    }

    @Test
    fun `mobilecdn filename fallback splits artist and strips extension`() {
        val json = """{"data":{"info":[{"FileHash":"aabbccddeeff00112233445566778899","filename":"周杰伦 - 晴天.mp3","duration":269,"imgurl":"//c.cn/{size}/x.jpg"}]}}"""
        val s = KugouParser.parseSearch(json, KugouPlatform.Standard).single()
        assertEquals("晴天", s.name)
        assertEquals("周杰伦", s.artist)
        assertEquals(269_000L, s.durationMs)
        assertEquals("https://c.cn/480/x.jpg", s.coverUrl)
        assertEquals(Source.KugouStd, s.source)
    }

    @Test
    fun `play url distinguishes full file from preview segment`() {
        val full = """{"status":1,"priv_status":1,"timeLength":244,"url":["http://fs.youthandroid2.kugou.com/xxx/yp/full/ap3116.mp3"]}"""
        val r1 = KugouParser.extractPlayUrl(full)
        assertFalse(r1.isPreview)
        assertTrue(r1.url!!.contains("/yp/full/"))

        // 60s 试听：priv_status=0 且路径 /p_0_...，timeLength 仍写整曲 269s
        val preview = """{"status":1,"priv_status":0,"timeLength":269,"url":["http://fs.youthandroid2.kugou.com/xxx/yp/p_0_960115/ap3116.mp3"]}"""
        val r2 = KugouParser.extractPlayUrl(preview)
        assertTrue(r2.isPreview)
        assertTrue(r2.url!!.contains("/p_"))

        // 无 url 的 status=2
        val empty = """{"status":2,"priv_status":0}"""
        val r3 = KugouParser.extractPlayUrl(empty)
        assertNull(r3.url)

        // data 包裹与字符串 url
        val nested = """{"status":1,"priv_status":1,"data":{"play_url":"https://cdn.test/song.mp3"}}"""
        assertEquals("https://cdn.test/song.mp3", KugouParser.extractPlayUrl(nested).url)
    }

    @Test
    fun `playlist songs split on last separator and keep hash`() {
        val json = """{"status":1,"data":{"songs":[
            {"name":"A - B - 歌名","hash":"E0C5CB773B8AF6DB6AF635D91798D9A6","timelen":200000,"album_id":"12","add_mixsongid":"99"}
        ]}}"""
        val s = KugouParser.parsePlaylistSongs(json, KugouPlatform.Lite).single()
        assertEquals("A - B", s.artist)
        assertEquals("歌名", s.name)
        assertEquals("e0c5cb773b8af6db6af635d91798d9a6", s.hash)
        assertEquals("99", s.albumAudioId)
        assertEquals(200_000L, s.durationMs)
    }

    @Test
    fun `user playlists normalize non collection id and ranks parse`() {
        val up = """{"data":{"info":[{"listid":"6550427","name":"我的收藏","songcount":12}]}}"""
        val p = KugouParser.parseUserPlaylists(up, KugouPlatform.Lite).single()
        assertEquals("collection_3_6550427_1_0", p.id)
        assertEquals(12, p.trackCount)

        val ranks = """{"data":{"info":[{"rankid":8888,"rankname":"酷狗飙升榜","play_times":12345}]}}"""
        val r = KugouParser.parseRanks(ranks, KugouPlatform.Lite).single()
        assertTrue(r.isChart)
        assertEquals("8888", r.id)
    }

    @Test
    fun `playlist id parser handles link and listid query`() {
        assertEquals("collection_3_1029008002_71_0", KugouApi.parsePlaylistId("https://t1.kugou.com/su/xxx collection_3_1029008002_71_0"))
        assertEquals("collection_3_123_456_0", KugouApi.parsePlaylistId("https://www.kugou.com/yy/special/single/1.html?listid=collection_3_123_456_0"))
        assertNull(KugouApi.parsePlaylistId("随便一段文字"))
    }

    @Test
    fun `parses and deduplicates kugou hot searches`() {
        val json = """{"status":1,"data":{"info":[{"keyword":" 周杰伦 "},{"keyword":"周杰伦"},{"keyword":""},{"keyword":"稻香"}]}}"""
        assertEquals(listOf("周杰伦", "稻香"), KugouParser.parseHotSearches(json))
    }
}
