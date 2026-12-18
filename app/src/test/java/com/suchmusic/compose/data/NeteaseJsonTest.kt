package com.suchmusic.compose.data

import com.suchmusic.compose.data.api.NeteaseJson
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NeteaseJsonTest {

    @Test
    fun parseCloudSearch_mapsAllFields() {
        val page = NeteaseJson.parseCloudSearch(CLOUD_SEARCH_JSON, offset = 0, limit = 20)

        assertEquals(2, page.items.size)
        assertEquals(2, page.total)
        assertEquals(2, page.nextOffset)
        // 本页拿满了 total，没有下一屏
        assertFalse(page.hasMore)

        val first = page.items[0]
        assertEquals("1901371647", first.id)
        assertEquals("晴天", first.name)
        assertEquals("周杰伦", first.artist)
        assertEquals("叶惠美", first.album)
        // http:// 归一成 https://
        assertEquals("https://p1.music.126.net/abc.jpg", first.coverUrl)
        assertEquals(269_000L, first.durationMs)
        assertEquals(0, first.fee)
        assertFalse(first.isVip)
    }

    @Test
    fun parseCloudSearch_vipFlag() {
        val page = NeteaseJson.parseCloudSearch(CLOUD_SEARCH_JSON, offset = 0, limit = 20)
        val second = page.items[1]
        assertEquals(1, second.fee)
        assertTrue(second.isVip)
        assertEquals("周杰伦 / 费玉清", second.artist)
    }

    @Test
    fun parseCloudSearch_hasMoreFalseWhenReachedTotal() {
        val json = """{"code":200,"result":{"songCount":2,"songs":[
            {"id":1,"name":"a","ar":[{"name":"x"}],"al":{"name":"y","picUrl":"http://p/1.jpg"},"dt":1000,"fee":0}
        ]}}"""
        val page = NeteaseJson.parseCloudSearch(json, offset = 1, limit = 20)
        assertEquals(1, page.items.size)
        assertEquals(2, page.total)
        assertEquals(2, page.nextOffset)
        assertFalse(page.hasMore)
    }

    @Test
    fun parseSearchWeb_usesLegacyFieldNames() {
        val page = NeteaseJson.parseSearchWeb(SEARCH_WEB_JSON, offset = 0, limit = 20)
        assertEquals(1, page.items.size)
        val song = page.items[0]
        assertEquals("1901371647", song.id)
        assertEquals("晴天", song.name)
        assertEquals("周杰伦", song.artist)
        assertEquals("叶惠美", song.album)
        assertEquals(269_000L, song.durationMs)
        assertNull(song.coverUrl)
    }

    @Test
    fun parseHotSearch_readsFirst() {
        val list = NeteaseJson.parseHotSearch(HOT_JSON)
        assertEquals(listOf("晴天", "稻香"), list)
    }

    @Test
    fun parseTopLists_mapsSummary() {
        val list = NeteaseJson.parseTopLists(TOPLIST_JSON)
        assertEquals(2, list.size)
        assertEquals("19723756", list[0].id)
        assertEquals("飙升榜", list[0].name)
        assertEquals("https://p1.music.126.net/top.jpg", list[0].coverUrl)
        assertEquals("每天更新", list[0].updateFrequency)
    }

    @Test
    fun parsePlaylistDetail_mapsTracks() {
        val detail = NeteaseJson.parsePlaylistDetail(PLAYLIST_DETAIL_JSON)
        assertEquals("19723756", detail.id)
        assertEquals("飙升榜", detail.name)
        assertEquals(1, detail.tracks.size)
        assertEquals("晴天", detail.tracks[0].name)
        assertEquals("周杰伦", detail.tracks[0].artist)
        assertEquals("https://p1.music.126.net/abc.jpg", detail.tracks[0].coverUrl)
    }

    @Test
    fun parseSongDetails_mapsSongs() {
        val songs = NeteaseJson.parseSongDetails(SONG_DETAIL_JSON)
        assertEquals(1, songs.size)
        assertEquals("1901371647", songs[0].id)
        assertEquals("周杰伦", songs[0].artist)
    }

    @Test
    fun parseLyrics_returnsLrcAndTranslation() {
        val (lrc, tlyric) = NeteaseJson.parseLyrics(LYRIC_JSON)
        assertTrue(lrc.contains("[00:01.00]"))
        assertNotNull(tlyric)
        assertTrue(tlyric!!.contains("你好"))
    }

    @Test
    fun parseLyrics_handlesNoLyricFlag() {
        val (lrc, tlyric) = NeteaseJson.parseLyrics("""{"code":200,"nolyric":true}""")
        assertEquals("", lrc)
        assertNull(tlyric)
    }

    @Test(expected = Exception::class)
    fun parseCloudSearch_throwsOnRiskControlCode() {
        NeteaseJson.parseCloudSearch("""{"code":-462,"message":"请完成验证操作"}""", 0, 20)
    }

    @Test
    fun normalizeUrl_upgradesHttpAndKeepsNull() {
        assertEquals("https://p1.music.126.net/a.jpg", NeteaseJson.normalizeUrl("http://p1.music.126.net/a.jpg"))
        assertEquals("https://p1.music.126.net/a.jpg", NeteaseJson.normalizeUrl("https://p1.music.126.net/a.jpg"))
        assertNull(NeteaseJson.normalizeUrl(null))
        assertNull(NeteaseJson.normalizeUrl(""))
    }

    private companion object {
        const val CLOUD_SEARCH_JSON = """
        {
          "code": 200,
          "result": {
            "songCount": 2,
            "songs": [
              {
                "id": 1901371647,
                "name": "晴天",
                "ar": [{"name": "周杰伦"}],
                "al": {"name": "叶惠美", "picUrl": "http://p1.music.126.net/abc.jpg"},
                "dt": 269000,
                "fee": 0
              },
              {
                "id": 186016,
                "name": "千里之外",
                "ar": [{"name": "周杰伦"}, {"name": "费玉清"}],
                "al": {"name": "依然范特西", "picUrl": "http://p1.music.126.net/def.jpg"},
                "dt": 243000,
                "fee": 1
              }
            ]
          }
        }
        """

        const val SEARCH_WEB_JSON = """
        {
          "code": 200,
          "result": {
            "songCount": 1,
            "songs": [
              {
                "id": 1901371647,
                "name": "晴天",
                "artists": [{"name": "周杰伦"}],
                "album": {"name": "叶惠美"},
                "duration": 269000,
                "fee": 0
              }
            ]
          }
        }
        """

        const val HOT_JSON = """
        {
          "code": 200,
          "result": {
            "hots": [
              {"first": "晴天"},
              {"first": "稻香"}
            ]
          }
        }
        """

        const val TOPLIST_JSON = """
        {
          "code": 200,
          "list": [
            {
              "id": 19723756,
              "name": "飙升榜",
              "coverImgUrl": "http://p1.music.126.net/top.jpg",
              "trackCount": 100,
              "updateFrequency": "每天更新"
            },
            {
              "id": 3779629,
              "name": "新歌榜",
              "coverImgUrl": "http://p1.music.126.net/new.jpg"
            }
          ]
        }
        """

        const val PLAYLIST_DETAIL_JSON = """
        {
          "code": 200,
          "result": {
            "id": 19723756,
            "name": "飙升榜",
            "coverImgUrl": "http://p1.music.126.net/top.jpg",
            "trackCount": 1,
            "tracks": [
              {
                "id": 1901371647,
                "name": "晴天",
                "artists": [{"name": "周杰伦"}],
                "album": {"name": "叶惠美", "picUrl": "http://p1.music.126.net/abc.jpg"},
                "duration": 269000,
                "fee": 0
              }
            ]
          }
        }
        """

        const val SONG_DETAIL_JSON = """
        {
          "code": 200,
          "songs": [
            {
              "id": 1901371647,
              "name": "晴天",
              "artists": [{"name": "周杰伦"}],
              "album": {"name": "叶惠美", "picUrl": "http://p1.music.126.net/abc.jpg"},
              "duration": 269000
            }
          ]
        }
        """

        const val LYRIC_JSON = """
        {
          "code": 200,
          "lrc": {"lyric": "[00:01.00]故事的小黄花"},
          "tlyric": {"lyric": "[00:01.00]你好"}
        }
        """
    }
}
