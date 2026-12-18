package com.suchmusic.compose.data

import com.suchmusic.compose.data.api.NeteaseApi
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NeteaseApiTest {

    @Test
    fun search_postsCloudSearchWithCookieHeaderAndForm() = runTest {
        val http = FakeHttpFetcher().apply {
            onPost = { _, _ -> CLOUD_SEARCH_JSON }
        }
        val api = NeteaseApi(http)

        val page = api.search("晴天", offset = 20, limit = 20)

        assertEquals(1, http.requests.size)
        val request = http.requests.first()
        assertEquals("https://music.163.com/api/cloudsearch/pc", request.url)
        assertEquals("晴天", request.form?.get("s"))
        assertEquals("1", request.form?.get("type"))
        assertEquals("20", request.form?.get("limit"))
        assertEquals("20", request.form?.get("offset"))
        // 【关键】os=pc Cookie 必须带，否则会大面积 -462
        assertEquals("os=pc; NMTID=1", request.headers["Cookie"])
        assertEquals("https://music.163.com/", request.headers["Referer"])
        assertNotNull(request.headers["User-Agent"])
        assertEquals(1, page.items.size)
        assertEquals("晴天", page.items[0].name)
    }

    @Test
    fun search_fallsBackToSearchWebWhenCloudSearchFails() = runTest {
        val http = FakeHttpFetcher().apply {
            onPost = { _, _ -> throw IllegalStateException("-462") }
            onGet = { SEARCH_WEB_JSON }
        }
        val api = NeteaseApi(http)

        val page = api.search("晴天", offset = 0, limit = 20)

        assertEquals(2, http.requests.size)
        val fallback = http.requests.last()
        assertTrue(fallback.url.startsWith("https://music.163.com/api/search/get/web"))
        assertTrue(fallback.url.contains("type=1"))
        assertEquals("os=pc; NMTID=1", fallback.headers["Cookie"])
        assertEquals(1, page.items.size)
    }

    @Test
    fun hotSearches_requiresType1111() = runTest {
        val http = FakeHttpFetcher().apply {
            onGet = { """{"code":200,"result":{"hots":[{"first":"晴天"}]}}""" }
        }
        val api = NeteaseApi(http)

        val hots = api.hotSearches()

        assertEquals(listOf("晴天"), hots)
        assertEquals("https://music.163.com/api/search/hot?type=1111", http.requests.first().url)
    }

    @Test
    fun topLists_hitsToplistEndpoint() = runTest {
        val http = FakeHttpFetcher().apply {
            onGet = { """{"code":200,"list":[{"id":19723756,"name":"飙升榜","coverImgUrl":"http://p/top.jpg"}]}""" }
        }
        val api = NeteaseApi(http)

        val lists = api.topLists()

        assertEquals("https://music.163.com/api/toplist", http.requests.first().url)
        assertEquals("https://p/top.jpg", lists.first().coverUrl)
    }

    @Test
    fun playlistDetail_sendsIdParam() = runTest {
        val http = FakeHttpFetcher().apply {
            onGet = { """{"code":200,"result":{"id":19723756,"name":"飙升榜","tracks":[]}}""" }
        }
        val api = NeteaseApi(http)

        api.playlistDetail("19723756")

        assertEquals("https://music.163.com/api/playlist/detail?id=19723756", http.requests.first().url)
    }

    @Test
    fun songDetails_encodesIdsAndCParams() = runTest {
        val http = FakeHttpFetcher().apply {
            onPost = { _, _ -> """{"code":200,"songs":[{"id":1,"name":"a","artists":[],"album":{},"duration":1}]}""" }
        }
        val api = NeteaseApi(http)

        api.songDetails(listOf("1", "2"))

        val request = http.requests.first()
        assertEquals("https://music.163.com/api/song/detail/", request.url)
        assertEquals("[1,2]", request.form?.get("ids"))
        assertEquals("""[{"id":1},{"id":2}]""", request.form?.get("c"))
    }

    @Test
    fun lyricText_sendsLvKvTvParams() = runTest {
        val http = FakeHttpFetcher().apply {
            onGet = { """{"code":200,"lrc":{"lyric":"[00:01.00]词"},"tlyric":{"lyric":""}}""" }
        }
        val api = NeteaseApi(http)

        val (lrc, tlyric) = api.lyricText("1901371647")

        assertEquals("https://music.163.com/api/song/lyric?id=1901371647&lv=1&kv=1&tv=-1", http.requests.first().url)
        assertEquals("[00:01.00]词", lrc)
        assertEquals(null, tlyric)
    }

    @Test
    fun outerUrl_readsRedirectLocation() = runTest {
        val http = FakeHttpFetcher().apply {
            onRedirect = { "http://m701.music.126.net/xxx.mp3" }
        }
        val api = NeteaseApi(http)

        val url = api.outerUrl("1901371647")

        assertEquals("https://music.163.com/song/media/outer/url?id=1901371647.mp3", http.requests.first().url)
        assertEquals("https://m701.music.126.net/xxx.mp3", url)
    }

    @Test
    fun enhanceUrl_returnsNullWhenNoPermission() = runTest {
        val http = FakeHttpFetcher().apply {
            onPost = { _, _ -> """{"code":200,"data":[{"id":1,"url":null,"code":-110}]}""" }
        }
        val api = NeteaseApi(http)

        assertEquals(null, api.enhanceUrl("1"))
    }

    private companion object {
        const val CLOUD_SEARCH_JSON = """
        {
          "code": 200,
          "result": {
            "songCount": 1,
            "songs": [
              {
                "id": 186016,
                "name": "晴天",
                "ar": [{"name": "周杰伦"}],
                "al": {"name": "叶惠美", "picUrl": "http://p1.music.126.net/abc.jpg"},
                "dt": 269000,
                "fee": 0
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
                "id": 186016,
                "name": "晴天",
                "artists": [{"name": "周杰伦"}],
                "album": {"name": "叶惠美"},
                "duration": 269000
              }
            ]
          }
        }
        """
    }
}
