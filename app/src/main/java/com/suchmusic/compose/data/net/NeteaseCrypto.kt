package com.suchmusic.compose.data.net

import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.spec.SecretKeySpec
import org.json.JSONObject

/**
 * 网易云 EAPI 加密与匿名游客凭证编码（对齐 GitHub 活跃维护的 NeteaseCloudMusicApiEnhanced / MFC-Creations 2026 实现）。
 *
 * 全部基于 JDK/Android 内置 `javax.crypto` + `MessageDigest`，零第三方加密库依赖。
 */
object NeteaseCrypto {

    private val EAPI_KEY = "e82ckenh8dichen8".toByteArray(Charsets.UTF_8)
    private val ANON_XOR_KEY = "3go8&\$8*3*3h0k(2)2".toByteArray(Charsets.UTF_8)
    private val RANDOM = SecureRandom()
    private val HEX = charArrayOf('0', '1', '2', '3', '4', '5', '6', '7', '8', '9', 'a', 'b', 'c', 'd', 'e', 'f')
    private val HEX_UPPER = charArrayOf('0', '1', '2', '3', '4', '5', '6', '7', '8', '9', 'A', 'B', 'C', 'D', 'E', 'F')

    /**
     * EAPI 请求参数加密：
     * `digest = md5("nobody${apiPath}use${payloadJson}md5forencrypt")`
     * `params = AES-128-ECB-PKCS5("${apiPath}-36cd479b6b5-${payloadJson}-36cd479b6b5-${digest}", eapiKey).hexUpper()`
     */
    fun eapiParams(apiPath: String, payloadJson: String): Map<String, String> {
        val message = "nobody${apiPath}use${payloadJson}md5forencrypt"
        val digest = md5Hex(message.toByteArray(Charsets.UTF_8))
        val raw = "$apiPath-36cd479b6b5-$payloadJson-36cd479b6b5-$digest"
        val encrypted = aesEcbEncrypt(raw.toByteArray(Charsets.UTF_8), EAPI_KEY)
        return mapOf("params" to toUpperHex(encrypted))
    }

    /**
     * 生成网易云匿名注册（`/api/register/anonimous`）所需的 `username` 字段。
     *
     * 注意：官方客户端使用 URL-safe Base64 且**必须保留尾部 `=` padding**，去掉 `=` 会被服务端拒返回 400。
     */
    fun encodeAnonymousUsername(deviceId: String): String {
        val input = deviceId.toByteArray(Charsets.UTF_8)
        val xored = ByteArray(input.size) { i ->
            (input[i].toInt() xor ANON_XOR_KEY[i % ANON_XOR_KEY.size].toInt()).toByte()
        }
        val md5 = MessageDigest.getInstance("MD5").digest(xored)
        val encodedHash = base64UrlWithPadding(md5)
        val combined = "$deviceId $encodedHash".toByteArray(Charsets.UTF_8)
        return base64UrlWithPadding(combined)
    }

    /** 随机 32 位大写十六进制设备 ID。 */
    fun generateDeviceId(): String {
        val bytes = ByteArray(16)
        RANDOM.nextBytes(bytes)
        return toUpperHex(bytes)
    }

    /** 构造 EAPI 内嵌 `header` 字段 JSON。 */
    fun buildEapiHeaderJson(deviceId: String, requestId: String = nextRequestId()): String =
        JSONObject().apply {
            put("os", "pc")
            put("appver", "3.1.17.204416")
            put("osver", "Microsoft-Windows-10-Professional-build-19045-64bit")
            put("channel", "netease")
            put("deviceId", deviceId)
            put("requestId", requestId)
        }.toString()

    /** 从 `Set-Cookie` 列表里提取有效游客会话 Cookie（`MUSIC_A` / `NMTID`）。 */
    fun extractSessionCookies(setCookies: List<String>): Map<String, String> {
        val result = LinkedHashMap<String, String>()
        for (raw in setCookies) {
            val pair = raw.substringBefore(';').trim()
            val eq = pair.indexOf('=')
            if (eq <= 0) continue
            val name = pair.substring(0, eq).trim()
            val value = pair.substring(eq + 1).trim()
            if (value.isNotEmpty() && (name == "MUSIC_A" || name == "NMTID" || name == "__csrf")) {
                result[name] = value
            }
        }
        return result
    }

    private fun nextRequestId(): String = (10_000_000 + RANDOM.nextInt(89_999_999)).toString()

    private fun aesEcbEncrypt(data: ByteArray, key: ByteArray): ByteArray {
        val cipher = Cipher.getInstance("AES/ECB/PKCS5Padding")
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"))
        return cipher.doFinal(data)
    }

    private fun base64UrlWithPadding(bytes: ByteArray): String =
        Base64.getEncoder().encodeToString(bytes)
            .replace('+', '-')
            .replace('/', '_')

    internal fun md5Hex(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("MD5").digest(bytes)
        val chars = CharArray(digest.size * 2)
        for (i in digest.indices) {
            val v = digest[i].toInt() and 0xFF
            chars[i * 2] = HEX[v ushr 4]
            chars[i * 2 + 1] = HEX[v and 0x0F]
        }
        return String(chars)
    }

    private fun toUpperHex(bytes: ByteArray): String {
        val chars = CharArray(bytes.size * 2)
        for (i in bytes.indices) {
            val v = bytes[i].toInt() and 0xFF
            chars[i * 2] = HEX_UPPER[v ushr 4]
            chars[i * 2 + 1] = HEX_UPPER[v and 0x0F]
        }
        return String(chars)
    }
}
