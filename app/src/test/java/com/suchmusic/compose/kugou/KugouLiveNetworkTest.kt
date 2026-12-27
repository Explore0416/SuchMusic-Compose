package com.suchmusic.compose.kugou

import com.suchmusic.compose.data.store.MemoryKeyValueStore
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test

/** 线上接口连通性验证：设 KG_LIVE=1 时运行（CI 默认跳过，不依赖外部网络）。 */
class KugouLiveNetworkTest {

    @Test
    fun `live kugou concept full chain`() = runBlocking {
        assumeTrue(System.getenv("KG_LIVE") == "1")
        val store = MemoryKeyValueStore()
        val device = KugouDeviceManager(store)
        val creds = KugouCredentials(store)
        val api = KugouApi(KugouPlatform.Lite, device, creds)

        // 1. 搜索
        val list = api.search("晴天 周杰伦", limit = 5)
        assertTrue("search should return songs", list.isNotEmpty())
        println("[LIVE] search got ${list.size}: ${list.first().name} - ${list.first().artist}, hash=${list.first().hash}, mix=${list.first().albumAudioId}")

        // 2. 非 VIP 歌曲取完整直链
        val freeList = api.search("所念皆星河 房东的猫", limit = 8)
        val freeSong = freeList.firstOrNull { (it.fee ?: 1) == 0 } ?: freeList.first()
        val freeUrl = api.songUrl(freeSong)
        println("[LIVE] free song ${freeSong.name} url=$freeUrl")
        assertTrue("free song should get a non-preview full URL", freeUrl.url != null && !freeUrl.isPreview)

        // 3. VIP 歌曲未登录：应为试听或空（不崩溃，也不把片段当完整）
        val vipUrl = api.songUrl(list.first())
        println("[LIVE] vip song result: preview=${vipUrl.isPreview}, url=${vipUrl.url?.take(60)}")

        // 4. 歌词
        val lrc = api.lyricText(freeSong)
        assertTrue("lyric should be non-empty", !lrc.isNullOrBlank())
        println("[LIVE] lyric head: ${lrc!!.take(60).replace("\n", " | ")}")

        // 5. 榜单 / 推荐歌单 / 歌单歌曲 / 每日推荐
        val ranks = api.topRanks()
        println("[LIVE] ranks=${ranks.size} first=${ranks.firstOrNull()?.name}")
        assertTrue(ranks.isNotEmpty())
        val rankSongs = api.rankSongs(ranks.first().id, 20)
        println("[LIVE] rank songs=${rankSongs.size}")
        assertTrue(rankSongs.isNotEmpty())

        val pls = api.topPlaylists(10)
        println("[LIVE] top playlists=${pls.size} first=${pls.firstOrNull()?.name} id=${pls.firstOrNull()?.id}")
        assertTrue(pls.isNotEmpty())
        val psongs = api.playlistSongs(pls.first().id, 30)
        println("[LIVE] playlist songs=${psongs.size} first=${psongs.firstOrNull()?.name} - ${psongs.firstOrNull()?.artist} hash=${psongs.firstOrNull()?.hash}")
        assertTrue(psongs.isNotEmpty())

        val daily = api.dailyRecommend()
        println("[LIVE] daily recommend=${daily.size}")
        assertTrue(daily.isNotEmpty())

        // 6. 二维码与轮询
        val qr = api.createQr()
        println("[LIVE] qr key=${qr?.key} imageLen=${qr?.imageDataUri?.length}")
        assertTrue(qr != null && qr.key.isNotBlank())
        val poll = api.pollQr(qr!!.key)
        println("[LIVE] qr initial poll status=${poll?.status}")
        assertTrue(poll?.status == 1 || poll?.status == 0)
    }
}
