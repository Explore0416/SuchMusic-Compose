package com.suchmusic.compose.kugou

import com.suchmusic.compose.data.net.HttpFetcher
import com.suchmusic.compose.data.net.NeteaseApi
import com.suchmusic.compose.data.repo.NeteaseRepository
import com.suchmusic.compose.data.repo.MusicSourceRouter
import com.suchmusic.compose.data.store.MemoryKeyValueStore
import com.suchmusic.compose.data.store.SourceSettings
import com.suchmusic.compose.model.Source
import java.net.URLDecoder
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class KugouFlowTest {

    @Test
    fun `song matcher requires exact or related name with artist overlap`() {
        val candidates = listOf(
            com.suchmusic.compose.model.Song(id = "1", name = "晴天 (Live)", artist = "别的歌手"),
            com.suchmusic.compose.model.Song(id = "2", name = "晴天", artist = "周杰伦"),
            com.suchmusic.compose.model.Song(id = "3", name = "晴天 (伴奏)", artist = "周杰伦"),
        )
        assertEquals("2", SongMatcher.pickBestMatch("晴天", "周杰伦", candidates)?.id)
        assertNull(SongMatcher.pickBestMatch("夜曲", "周杰伦", candidates))
    }

    @Test
    fun `credentials isolate platforms and clean prefix`() {
        val store = MemoryKeyValueStore()
        val creds = KugouCredentials(store)
        assertTrue(creds.save(KugouPlatform.Lite, "token=abc 123", "userid=9988"))
        assertTrue(creds.account(KugouPlatform.Lite).isLoggedIn)
        assertTrue(!creds.account(KugouPlatform.Standard).isLoggedIn)
        // 重新实例化后仍持久化
        val reloaded = KugouCredentials(store)
        assertEquals("abc123", reloaded.account(KugouPlatform.Lite).token)
        assertEquals("9988", reloaded.account(KugouPlatform.Lite).userId)
        creds.clear(KugouPlatform.Lite)
        assertTrue(!creds.account(KugouPlatform.Lite).isLoggedIn)

        val (t, u) = KugouCredentials.parsePastedText("""{"token":"xyz999","user_id":"5544"}""")
        assertEquals("xyz999", t)
        assertEquals("5544", u)
    }

    @Test
    fun `source settings persist and ignore local`() {
        val store = MemoryKeyValueStore()
        val s = SourceSettings(store)
        assertEquals(Source.Netease, s.current.value)
        assertTrue(s.fallbackEnabled.value)
        s.setCurrent(Source.Kugou)
        s.setFallbackEnabled(false)
        s.setCurrent(Source.Local)
        val reloaded = SourceSettings(store)
        assertEquals(Source.Kugou, reloaded.current.value)
        assertTrue(!reloaded.fallbackEnabled.value)
    }

    @Test
    fun `device registration posts uuid guid and stores dfid for reuse`() = runBlocking {
        val store = MemoryKeyValueStore()
        var capturedAesKey: String? = null
        var transportCalls = 0
        var capturedUrl = ""

        val transport = KugouTransport { _, url, _, body, _ ->
            transportCalls++
            capturedUrl = url
            assertNotNull(body)
            val key = capturedAesKey!!
            // 模拟服务端用同一个 AES 密钥加密返回 JSON
            val md5 = KugouSign.md5Hex(key)
            val cipher = Cipher.getInstance("AES/CBC/PKCS5Padding")
            cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(md5.substring(0, 16).toByteArray(), "AES"), IvParameterSpec(md5.substring(16, 32).toByteArray()))
            val respJson = """{"status":1,"data":{"dfid":"RealDfid1234567890abc"}}""".toByteArray()
            KugouHttpResponse(200, cipher.doFinal(respJson))
        }
        val rsaFake: (ByteArray, String) -> String = { bytes, _ ->
            capturedAesKey = JSONObject(String(bytes)).getString("aes")
            "ab".repeat(128)
        }
        val dm = KugouDeviceManager(store, transport, rsaFake)
        val dfid = dm.ensureDfid(KugouPlatform.Lite)
        assertEquals("RealDfid1234567890abc", dfid)
        assertTrue(transportCalls >= 1)

        // 检查请求 query 里 uuid 是真实 guid 而非 '-'，dfid 为空串
        val query = capturedUrl.substringAfter("?").split("&").associate { part ->
            val (k, v) = part.split("=", limit = 2)
            URLDecoder.decode(k, "UTF-8") to URLDecoder.decode(v, "UTF-8")
        }
        assertEquals(dm.guid, query["uuid"])
        assertEquals("", query["dfid"])
        assertEquals(dm.mid, query["mid"])

        // 第二次调用直接命中缓存，不发请求
        val callsBefore = transportCalls
        assertEquals(dfid, dm.ensureDfid(KugouPlatform.Lite))
        assertEquals(callsBefore, transportCalls)
    }

    @Test
    fun `router falls back to netease counterpart when kugou only gives preview and keeps full kugou songs`() = runBlocking {
        val store = MemoryKeyValueStore()
        store.putString("kugou.dfid.lite", "DfidTest123456")
        val creds = KugouCredentials(store)
        val dm = KugouDeviceManager(store)
        val settings = SourceSettings(store)

        // 酷狗假服务器：hash 以 "aaa" 开头返回完整 /yp/full/，其余只给 /p_ 片段
        val kugouTransport = KugouTransport { _, url, _, _, _ ->
            val hashParam = Regex("[?&]hash=([^&]+)").find(url)?.groupValues?.get(1).orEmpty()
            val resp = if (hashParam.startsWith("aaa")) {
                """{"status":1,"priv_status":1,"url":["https://kg.cdn.test/yp/full/song.mp3"]}"""
            } else {
                """{"status":1,"priv_status":0,"timeLength":200,"url":["https://kg.cdn.test/yp/p_0_960115/song.mp3"]}"""
            }
            KugouHttpResponse(200, resp.toByteArray())
        }

        // 网易云假 HTTP：搜索返回周杰伦晴天 id=186016，外链 302 给出完整直链
        val neHttp = object : HttpFetcher {
            override suspend fun get(url: String, headers: Map<String, String>) = throw RuntimeException("offline")
            override suspend fun postForm(url: String, form: Map<String, String>, headers: Map<String, String>): String {
                return """{"code":200,"result":{"songCount":1,"songs":[{"id":186016,"name":"晴天","dt":269000,"ar":[{"name":"周杰伦"}],"al":{"name":"叶惠美"}}]}}"""
            }
            override suspend fun resolveRedirect(url: String, headers: Map<String, String>) = "https://ne.cdn.test/full-186016.mp3"
            override suspend fun getBytes(url: String, headers: Map<String, String>) = null
        }
        val neRepo = NeteaseRepository(NeteaseApi(neHttp), com.suchmusic.compose.data.net.GdStudioApi(neHttp))
        val liteApi = KugouApi(KugouPlatform.Lite, dm, creds, kugouTransport)
        val router = MusicSourceRouter(neRepo, liteApi, liteApi, settings)

        // 1. 酷狗完整歌曲：直接走酷狗，不回退
        val kugouFull = com.suchmusic.compose.model.Song(
            id = "aaa111", name = "所念皆星河", artist = "房东的猫", hash = "aaa111", source = Source.Kugou,
        )
        assertEquals("https://kg.cdn.test/yp/full/song.mp3", router.resolveUrl(kugouFull).getOrNull())

        // 2. 酷狗 VIP 只给片段：回退到网易云完整地址
        val kugouVip = com.suchmusic.compose.model.Song(
            id = "bbb222", name = "晴天", artist = "周杰伦", hash = "bbb222", source = Source.Kugou,
        )
        assertEquals("https://ne.cdn.test/full-186016.mp3", router.resolveUrl(kugouVip).getOrNull())

        // 3. 关闭回退后：给试听片段地址（而非失败），由提示告知用户
        router.setFallbackEnabled(false)
        assertEquals("https://kg.cdn.test/yp/p_0_960115/song.mp3", router.resolveUrl(kugouVip).getOrNull())

        // 4. 酷狗搜索路由（currentSource 设为 Kugou 时）
        router.switchSource(Source.Kugou)
        assertEquals(Source.Kugou, router.currentSource.value)
    }
}
