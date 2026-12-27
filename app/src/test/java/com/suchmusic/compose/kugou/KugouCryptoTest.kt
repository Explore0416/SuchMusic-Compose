package com.suchmusic.compose.kugou

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class KugouCryptoTest {

    @Test
    fun `aes playlist roundtrip`() {
        val plain = "{\"availableRamSize\":4983533568,\"brand\":\"Redmi\",\"uuid\":\"test-guid\"}"
        val (key, base64) = KugouCrypto.playlistAesEncrypt(plain)
        assertEquals(6, key.length)
        assertEquals(plain, KugouCrypto.playlistAesDecrypt(java.util.Base64.getDecoder().decode(base64), key))
    }

    @Test
    fun `rsa pkcs1 encrypt produces fixed length hex with random padding`() {
        val session = "{\"aes\":\"abc123\",\"uid\":0,\"token\":\"\"}".toByteArray(Charsets.UTF_8)
        val h1 = KugouCrypto.rsaPkcs1EncryptHex(session, KugouConfig.LITE_RSA_PEM)
        val h2 = KugouCrypto.rsaPkcs1EncryptHex(session, KugouConfig.LITE_RSA_PEM)
        assertEquals(256, h1.length)
        assertTrue(h1.all { it in "0123456789abcdef" })
        assertTrue(h1 != h2)
    }
}
