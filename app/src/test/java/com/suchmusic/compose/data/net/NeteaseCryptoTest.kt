package com.suchmusic.compose.data.net

import java.util.Base64
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NeteaseCryptoTest {

    @Test
    fun `eapiParams produces deterministic uppercase hex AES-128-ECB block`() {
        val p1 = NeteaseCrypto.eapiParams("/api/cloudsearch/pc", """{"s":"晴天","type":1}""")
        val p2 = NeteaseCrypto.eapiParams("/api/cloudsearch/pc", """{"s":"晴天","type":1}""")
        val hex = p1["params"]
        assertNotNull(hex)
        assertEquals(hex, p2["params"])
        assertTrue(hex!!.length >= 64)
        assertEquals(0, hex.length % 32)
        assertTrue(hex.all { it in '0'..'9' || it in 'A'..'F' })
    }

    @Test
    fun `encodeAnonymousUsername keeps URL-safe Base64 padding and encodes deviceId`() {
        val deviceId = "0123456789ABCDEF0123456789ABCDEF"
        val encoded = NeteaseCrypto.encodeAnonymousUsername(deviceId)
        assertFalse(encoded.contains('+'))
        assertFalse(encoded.contains('/'))
        // Length must be multiple of 4 (padding preserved)
        assertEquals(0, encoded.length % 4)
        val decoded = String(
            Base64.getUrlDecoder().decode(encoded),
            Charsets.UTF_8,
        )
        assertTrue(decoded.startsWith("$deviceId "))
        val hashPart = decoded.substringAfter(' ')
        assertEquals(24, hashPart.length)
        assertTrue(hashPart.endsWith("=="))
    }

    @Test
    fun `generateDeviceId returns 32 uppercase hex characters`() {
        val id = NeteaseCrypto.generateDeviceId()
        assertEquals(32, id.length)
        assertTrue(id.all { it in '0'..'9' || it in 'A'..'F' })
    }

    @Test
    fun `extractSessionCookies extracts session cookies and ignores attributes`() {
        val cookies = NeteaseCrypto.extractSessionCookies(
            listOf(
                "MUSIC_A=abc123; Max-Age=1296000; Path=/; HttpOnly",
                "NMTID=xyz789; Path=/",
                "__csrf=csrf_tok; Path=/",
                "UNRELATED=ignore_me; Path=/",
                "MUSIC_A=updated456; Path=/",
            ),
        )
        assertEquals(
            mapOf(
                "MUSIC_A" to "updated456",
                "NMTID" to "xyz789",
                "__csrf" to "csrf_tok",
            ),
            cookies,
        )
    }

    @Test
    fun `TtlCache respects expiry and LRU eviction`() {
        var now = 1_000L
        val cache = TtlCache<String, String>(maxEntries = 2, clock = { now })

        cache.put("a", "1", ttlMs = 500L)
        cache.put("b", "2", ttlMs = 500L)
        assertEquals("1", cache.get("a")) // touches "a", making "b" LRU

        cache.put("c", "3", ttlMs = 500L) // evicts "b"
        assertNull(cache.get("b"))
        assertEquals("1", cache.get("a"))
        assertEquals("3", cache.get("c"))

        now += 600L // past TTL
        assertNull(cache.get("a"))
        assertNull(cache.get("c"))
    }
}
