package com.suchmusic.compose.kugou

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class KugouSignTest {

    @Test
    fun `md5 known vector`() {
        assertEquals("900150983cd24fb0d6963f7d28e17f72", KugouSign.md5Hex("abc"))
    }

    @Test
    fun `web and android signatures match reference vectors`() {
        val webParams = linkedMapOf<String, Any?>(
            "srcappid" to 2919,
            "appid" to 3116,
            "keyword" to "晴天 周杰伦",
            "platform" to "WebFilter",
            "pagesize" to 20,
            "page" to 1,
        )
        assertEquals("d1cad170ac3143aa099b034ad7011386", KugouSign.webSignature(webParams))

        val androidParams = linkedMapOf<String, Any?>(
            "appid" to 3116,
            "hash" to "b3a52a7a958bf0aed0ebfbaa9",
            "album_id" to 966846,
            "pid" to 411,
            "userid" to "0",
        )
        assertEquals(
            "5b492a3c3805101704dcf6957d9b7443",
            KugouSign.androidSignature(androidParams, KugouPlatform.Lite, body = "{\"a\":1}"),
        )
    }

    @Test
    fun `playKey and paramsKey per platform salts`() {
        assertEquals(
            "1091b53061fc6908a40847b3447d6cb5",
            KugouSign.playKey("b3a52a7a958bf0aed0ebfbaa9", "1234567890", "0", KugouPlatform.Lite),
        )
        assertEquals("13685157531af39be2c2e5c9fcc49b7f", KugouSign.paramsKey(1798288000L, KugouPlatform.Lite))
        // 标准版使用不同 key 盐
        assertNotEquals(
            KugouSign.playKey("abcd1234abcd1234abcd1234abcd1234", "mid", "0", KugouPlatform.Lite),
            KugouSign.playKey("abcd1234abcd1234abcd1234abcd1234", "mid", "0", KugouPlatform.Standard),
        )
    }

    @Test
    fun `calculateMid produces decimal digits and maskToken works`() {
        val mid = KugouSign.calculateMid("550e8400-e29b-41d4-a716-446655440000")
        assertEquals("308741372901437977228425563242293240765", mid)
        assertEquals("abcd****wxyz", KugouSign.maskToken("abcdef123456wxyz"))
    }
}
