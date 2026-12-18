package com.suchmusic.compose.data

import com.suchmusic.compose.data.api.GdStudioApi
import com.suchmusic.compose.data.api.NeteaseApi
import com.suchmusic.compose.data.model.Song
import com.suchmusic.compose.data.repo.NeteaseMusicRepository
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NeteaseMusicRepositoryTest {

    private val song = Song(id = "1901371647", name = "晴天", artist = "周杰伦")

    @Test
    fun resolvePlayUrl_prefersOuterRedirect() = runTest {
        val http = FakeHttpFetcher().apply {
            onRedirect = { "https://m701.music.126.net/a.mp3" }
        }
        val repo = NeteaseMusicRepository(NeteaseApi(http), GdStudioApi(http))

        val result = repo.resolvePlayUrl(song)

        assertTrue(result.isSuccess)
        assertEquals("https://m701.music.126.net/a.mp3", result.getOrNull())
        // 走了 outer 就不会再碰镜像/enhance
        assertEquals(1, http.requests.size)
    }

    @Test
    fun resolvePlayUrl_fallsBackToMirrorWhenOuterFails() = runTest {
        val http = FakeHttpFetcher().apply {
            onRedirect = { null }                                   // outer 无 302
            onGet = { url -> if (url.contains("gdstudio")) MIRROR_URL_JSON else error("unexpected $url") }
        }
        val repo = NeteaseMusicRepository(NeteaseApi(http), GdStudioApi(http))

        val result = repo.resolvePlayUrl(song)

        assertTrue(result.isSuccess)
        assertEquals("https://api.example.com/mirror.mp3", result.getOrNull())
        assertTrue(http.requests.any { it.url.contains("types=url") })
    }

    @Test
    fun resolvePlayUrl_treats404RedirectAsFailure() = runTest {
        val http = FakeHttpFetcher().apply {
            onRedirect = { "https://music.163.com/404" }
            onGet = { url -> if (url.contains("gdstudio")) """{"url":""}""" else error("unexpected $url") }
            onPost = { _, _ -> """{"code":200,"data":[{"url":null}]}""" }
        }
        val repo = NeteaseMusicRepository(NeteaseApi(http), GdStudioApi(http))

        val result = repo.resolvePlayUrl(song)

        assertTrue(result.isFailure)
    }

    @Test
    fun resolvePlayUrl_usesEnhanceAsLastResort() = runTest {
        val http = FakeHttpFetcher().apply {
            onRedirect = { null }
            onGet = { """{"url":""}""" }
            onPost = { _, _ -> """{"code":200,"data":[{"url":"http://m8.music.126.net/enhance.mp3"}]}""" }
        }
        val repo = NeteaseMusicRepository(NeteaseApi(http), GdStudioApi(http))

        val result = repo.resolvePlayUrl(song)

        assertTrue(result.isSuccess)
        assertEquals("https://m8.music.126.net/enhance.mp3", result.getOrNull())
    }

    @Test
    fun search_fallsBackToMirrorSearch() = runTest {
        val http = FakeHttpFetcher().apply {
            onPost = { _, _ -> throw IllegalStateException("-462 请完成验证操作") }
            onGet = { url ->
                when {
                    url.contains("api.php") -> MIRROR_SEARCH_JSON
                    else -> error("unexpected $url")
                }
            }
        }
        val repo = NeteaseMusicRepository(NeteaseApi(http), GdStudioApi(http))

        val result = repo.search("晴天", offset = 0)

        assertTrue(result.isSuccess)
        val page = result.getOrThrow()
        assertEquals(1, page.items.size)
        assertEquals("晴天", page.items[0].name)
    }

    @Test
    fun hotSongs_usesSoaringList() = runTest {
        val http = FakeHttpFetcher().apply {
            onGet = { PLAYLIST_DETAIL_JSON }
        }
        val repo = NeteaseMusicRepository(NeteaseApi(http), GdStudioApi(http))

        val result = repo.hotSongs(limit = 5)

        assertTrue(result.isSuccess)
        assertEquals(1, result.getOrThrow().size)
        assertTrue(http.requests.first().url.contains(NeteaseMusicRepository.SOARING_LIST_ID))
    }

    private companion object {
        const val MIRROR_URL_JSON = """{"url":"http://api.example.com/mirror.mp3"}"""

        const val MIRROR_SEARCH_JSON = """
        [
          {"id": 1901371647, "name": "晴天", "artist": ["周杰伦"], "album": "叶惠美", "duration": 269}
        ]
        """

        const val PLAYLIST_DETAIL_JSON = """
        {
          "code": 200,
          "result": {
            "id": 19723756,
            "name": "飙升榜",
            "tracks": [
              {"id": 1, "name": "晴天", "artists": [{"name": "周杰伦"}], "album": {"name": "叶惠美"}, "duration": 269000}
            ]
          }
        }
        """
    }
}
