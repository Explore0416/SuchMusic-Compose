package com.suchmusic.compose.data.net

import com.suchmusic.compose.model.Source
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class NeteaseParserTest {

    @Test
    fun `parses cloud search with ar al dt fields`() {
        val json = """
            {"code":200,"result":{"songCount":336,"songs":[
              {"id":2668397359,"name":"晴天","fee":8,"dt":270738,
               "ar":[{"name":"周杰伦"},{"name":"伴奏"}],
               "al":{"name":"晴天专辑","picUrl":"http://p3.music.126.net/a.jpg"}},
              {"id":0,"name":"无效项"},
              {"id":"123","name":"","ar":[],"al":{"name":"","picUrl":""}}
            ]}}
        """.trimIndent()
        val page = NeteaseParser.parseCloudSearch(json, offset = 0, limit = 20)
        assertEquals(336, page.total)
        assertEquals(1, page.items.size)
        val song = page.items[0]
        assertEquals("2668397359", song.id)
        assertEquals("晴天", song.name)
        assertEquals("周杰伦 / 伴奏", song.artist)
        assertEquals("晴天专辑", song.album)
        assertEquals("https://p3.music.126.net/a.jpg", song.coverUrl)
        assertEquals(270_738L, song.durationMs)
        assertEquals(8, song.fee)
        assertEquals("ne:2668397359", song.key)
        assertTrue(page.hasMore)
    }

    @Test
    fun `parses search web with artists album duration fields`() {
        val json = """
            {"code":200,"result":{"songCount":1,"songs":[
              {"id":42,"name":"夜曲","duration":226000,"fee":0,
               "artists":[{"name":"周杰伦"}],
               "album":{"name":"十一月的萧邦","picUrl":"https://x/y.jpg"}}
            ]}}
        """.trimIndent()
        val page = NeteaseParser.parseSearchWeb(json, offset = 20, limit = 20)
        val song = page.items.single()
        assertEquals("周杰伦", song.artist)
        assertEquals("十一月的萧邦", song.album)
        assertEquals(226_000L, song.durationMs)
        // offset 20 + 1 >= total 1 → 没有下一页
        assertFalse(page.hasMore)
        assertFalse(page.hasMore)
        assertEquals(false, page.copy(offset = 40).hasMore)
    }

    @Test
    fun `hasMore is false when items empty`() {
        val page = NeteaseParser.parseCloudSearch("""{"code":200,"result":{"songCount":100,"songs":[]}}""", 0, 20)
        assertFalse(page.hasMore)
        assertEquals(100, page.total)
    }

    @Test
    fun `parses hot searches and trims duplicates`() {
        val json = """
            {"code":200,"result":{"hots":[
              {"first":" 晴天 "},{"first":"晴天"},{"first":""},{"first":"夜曲"}
            ]}}
        """.trimIndent()
        assertEquals(listOf("晴天", "夜曲"), NeteaseParser.parseHotSearch(json))
    }

    @Test
    fun `parses charts with update frequency and play count`() {
        val json = """
            {"code":200,"list":[
              {"id":19723756,"name":"飙升榜","coverImgUrl":"http://p1.music.126.net/c.jpg",
               "trackCount":100,"playCount":6542851072,"updateFrequency":"刚刚更新","description":"热度上升最快"},
              {"name":"no id"}
            ]}
        """.trimIndent()
        val charts = NeteaseParser.parseCharts(json)
        val chart = charts.single()
        assertEquals("19723756", chart.id)
        assertEquals("飙升榜", chart.name)
        assertEquals("https://p1.music.126.net/c.jpg", chart.coverUrl)
        assertEquals(100, chart.trackCount)
        assertEquals(6_542_851_072L, chart.playCount)
        assertEquals("刚刚更新", chart.updateFrequency)
        assertEquals("热度上升最快", chart.description)
        assertTrue(chart.isChart)
    }

    @Test
    fun `parses recommend playlists`() {
        val json = """
            {"code":200,"result":[
              {"id":17859150571,"name":"R&B and RMB","picUrl":"https://p4.music.126.net/p.jpg",
               "playCount":20797.0,"trackCount":47,"copywriter":"编辑推荐"}
            ]}
        """.trimIndent()
        val list = NeteaseParser.parseRecommendPlaylists(json)
        val playlist = list.single()
        assertEquals("17859150571", playlist.id)
        assertEquals("R&B and RMB", playlist.name)
        assertEquals("https://p4.music.126.net/p.jpg", playlist.coverUrl)
        assertEquals(20_797L, playlist.playCount)
        assertEquals(47, playlist.trackCount)
        assertEquals("编辑推荐", playlist.description)
        assertFalse(playlist.isChart)
    }

    @Test
    fun `parses new songs from nested song object with fallback pic`() {
        val json = """
            {"code":200,"result":[
              {"id":3462903358,"picUrl":"https://p1.music.126.net/fallback.jpg",
               "song":{"id":3462903358,"name":"成全","fee":8,"duration":220753,
                 "artists":[{"name":"江辰"}],
                 "album":{"name":"成全","picUrl":""}}}
            ]}
        """.trimIndent()
        val songs = NeteaseParser.parseNewSongs(json)
        val song = songs.single()
        assertEquals("成全", song.name)
        assertEquals("江辰", song.artist)
        assertEquals("成全", song.album)
        assertEquals(220_753L, song.durationMs)
        assertEquals("https://p1.music.126.net/fallback.jpg", song.coverUrl)
        assertEquals(Source.Netease, song.source)
    }

    @Test
    fun `parses playlist detail v6 shape`() {
        val json = """
            {"code":200,"playlist":{
              "id":19723756,"name":"飙升榜","coverImgUrl":"http://p1.music.126.net/c.jpg",
              "description":"每日更新","playCount":6542853632,"updateFrequency":"每天更新",
              "tracks":[
                {"id":3435097015,"name":"Love You Till the End","fee":8,"dt":140086,
                 "ar":[{"name":"PPF"}],"al":{"name":"Love You","picUrl":"http://p4.music.126.net/a.jpg"}}
              ]}}
        """.trimIndent()
        val detail = NeteaseParser.parsePlaylistDetail(json, fallbackId = "x")
        assertEquals("19723756", detail.id)
        assertEquals("飙升榜", detail.name)
        assertEquals("https://p1.music.126.net/c.jpg", detail.coverUrl)
        assertEquals("每日更新", detail.description)
        assertEquals(6_542_853_632L, detail.playCount)
        assertEquals("每天更新", detail.updateFrequency)
        val track = detail.tracks.single()
        assertEquals("Love You Till the End", track.name)
        assertEquals("PPF", track.artist)
        assertEquals(140_086L, track.durationMs)
        assertEquals("Love You", track.album)
    }

    @Test
    fun `playlist detail without playlist returns fallback id`() {
        val detail = NeteaseParser.parsePlaylistDetail("""{"code":200}""", fallbackId = "abc")
        assertEquals("abc", detail.id)
        assertTrue(detail.tracks.isEmpty())
    }

    @Test
    fun `parses lyrics with translation and nolyric flag`() {
        val json = """
            {"code":200,"lrc":{"lyric":"[00:01.00]hello"},"tlyric":{"lyric":"[00:01.00]你好"}}
        """.trimIndent()
        val (lrc, tr) = NeteaseParser.parseLyrics(json)
        assertEquals("[00:01.00]hello", lrc)
        assertEquals("[00:01.00]你好", tr)

        val (lrc2, tr2) = NeteaseParser.parseLyrics("""{"code":200,"nolyric":true}""")
        assertEquals("", lrc2)
        assertNull(tr2)
    }

    @Test
    fun `parses mirror search with seconds duration normalization`() {
        val json = """
            [{"id":"2668397359","name":"晴天","artist":["RyaVocal"],"album":"晴天","duration":270},
             {"id":"2","name":"短","artist":[],"album":"","duration":0},
             {"name":"没有 id"}]
        """.trimIndent()
        val songs = NeteaseParser.parseMirrorSearch(json)
        assertEquals(2, songs.size)
        assertEquals("RyaVocal", songs[0].artist)
        assertEquals(270_000L, songs[0].durationMs)
        assertEquals("未知歌手", songs[1].artist)
        assertEquals(0L, songs[1].durationMs)
    }

    @Test
    fun `normalizes urls and rejects unplayable ones`() {
        assertEquals("https://a/b.mp3", NeteaseParser.normalizeUrl("http://a/b.mp3"))
        assertEquals("https://a/b.mp3", NeteaseParser.normalizeUrl(" https://a/b.mp3 "))
        assertNull(NeteaseParser.normalizeUrl(""))
        assertNull(NeteaseParser.normalizeUrl("null"))
        assertNull(NeteaseParser.normalizeUrl(null))

        assertTrue(NeteaseParser.isPlayableUrl("https://m7.music.126.net/x.mp3"))
        assertFalse(NeteaseParser.isPlayableUrl("http://music.163.com/404"))
        assertFalse(NeteaseParser.isPlayableUrl(""))
        assertFalse(NeteaseParser.isPlayableUrl("content://media/1"))
    }

    @Test
    fun `non 200 code throws HttpException with message`() {
        try {
            NeteaseParser.parseHotSearch("""{"code":-462,"message":"请完成验证操作"}""")
            fail("expected HttpException")
        } catch (e: HttpException) {
            assertEquals(-462, e.code)
            assertEquals("请完成验证操作", e.message)
        }
    }

    @Test
    fun `missing result fields degrade to empty collections`() {
        assertTrue(NeteaseParser.parseCharts("""{"code":200}""").isEmpty())
        assertTrue(NeteaseParser.parseRecommendPlaylists("""{"code":200}""").isEmpty())
        assertTrue(NeteaseParser.parseNewSongs("""{"code":200}""").isEmpty())
        assertTrue(NeteaseParser.parseHotSearch("""{"code":200}""").isEmpty())
        assertEquals(0, NeteaseParser.parseCloudSearch("""{"code":200}""", 0, 20).items.size)
    }

    @Test
    fun `parses hot search detail search suggest and default keyword`() {
        val hotDetail = """{"code":200,"data":[{"searchWord":" 晴天 "},{"searchWord":"晴天"},{"searchWord":"起风了"}]}"""
        assertEquals(listOf("晴天", "起风了"), NeteaseParser.parseHotSearchDetail(hotDetail))

        val mobileSuggest = """{"code":200,"result":{"allMatch":[{"keyword":"周杰伦 晴天"},{"keyword":"周杰伦 晴天"},{"keyword":"周杰伦 稻香"}]}}"""
        assertEquals(listOf("周杰伦 晴天", "周杰伦 稻香"), NeteaseParser.parseSearchSuggest(mobileSuggest))

        val webSuggest = """
            {"code":200,"result":{
              "artists":[{"name":"周杰伦"}],
              "songs":[{"name":"七里香","artists":[{"name":"周杰伦"}]}]
            }}
        """.trimIndent()
        assertEquals(listOf("七里香 周杰伦", "周杰伦"), NeteaseParser.parseSearchSuggestWeb(webSuggest))

        val defaultKw = """{"code":200,"data":{"showKeyword":"大家都在搜：稻香","realkeyword":"稻香"}}"""
        assertEquals("稻香", NeteaseParser.parseDefaultSearchKeyword(defaultKw))
    }

    @Test
    fun `parses similar songs and artist top songs`() {
        val simiJson = """
            {"code":200,"songs":[
              {"id":101,"name":"枫","duration":275000,"fee":8,
               "artists":[{"name":"周杰伦"}],
               "album":{"name":"十一月的萧邦","picUrl":"http://p1.music.126.net/f.jpg"}}
            ]}
        """.trimIndent()
        val simi = NeteaseParser.parseSimilarSongs(simiJson)
        assertEquals(1, simi.size)
        assertEquals("枫", simi[0].name)
        assertEquals("周杰伦", simi[0].artist)
        assertEquals("https://p1.music.126.net/f.jpg", simi[0].coverUrl)

        val topJson = """
            {"code":200,"songs":[
              {"id":202,"name":"反方向的钟","dt":258000,"fee":0,
               "ar":[{"name":"周杰伦"}],
               "al":{"name":"Jay","picUrl":"https://p2.music.126.net/j.jpg"}}
            ]}
        """.trimIndent()
        val top = NeteaseParser.parseArtistTopSongs(topJson)
        assertEquals(1, top.size)
        assertEquals("反方向的钟", top[0].name)
        assertEquals(258_000L, top[0].durationMs)
    }
}
