package com.suchmusic.compose.kugou

import java.math.BigInteger
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import org.json.JSONObject

/** 酷狗签名计算（纯 JVM，可单元测试）。 */
object KugouSign {

    fun md5Hex(input: String): String = md5Hex(input.toByteArray(StandardCharsets.UTF_8))

    fun md5Hex(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("MD5").digest(bytes)
        val sb = StringBuilder(32)
        for (b in digest) sb.append(((b.toInt() and 0xff) + 0x100).toString(16).substring(1))
        return sb.toString()
    }

    private fun valueText(value: Any?): String = when (value) {
        null -> ""
        is Boolean -> if (value) "true" else "false"
        is JSONObject -> value.toString()
        is Map<*, *> -> JSONObject(value).toString()
        is Collection<*> -> org.json.JSONArray(value).toString()
        else -> value.toString()
    }

    /** `md5(salt + 字典序 k=v 串 + body + salt)`。 */
    fun signWithSalt(
        params: Map<String, Any?>,
        salt: String,
        body: String = "",
        sortByPair: Boolean = false,
    ): String {
        val bodyBuilder = StringBuilder()
        if (sortByPair) {
            val pairs = params.map { (k, v) -> "$k=${valueText(v)}" }.sorted()
            pairs.forEach { bodyBuilder.append(it) }
        } else {
            params.entries
                .filter { it.value != null }
                .sortedBy { it.key }
                .forEach { (k, v) -> bodyBuilder.append(k).append('=').append(valueText(v)) }
        }
        return md5Hex("$salt$bodyBuilder$body$salt")
    }

    /** Web 端签名（扫码登录等）。 */
    fun webSignature(params: Map<String, Any?>, body: String = ""): String =
        signWithSalt(params, KugouConfig.WEB_SECRET, body, sortByPair = true)

    /** Android 端签名（gateway 取链 / 榜单 / 推荐 / 歌词等）。 */
    fun androidSignature(
        params: Map<String, Any?>,
        platform: KugouPlatform,
        body: String = "",
    ): String = signWithSalt(params, KugouConfig.androidSaltOf(platform), body)

    /** 播放地址 key = md5(hash + 平台 key 盐 + appid + mid + userid)。 */
    fun playKey(hash: String, mid: String, userId: String, platform: KugouPlatform): String =
        md5Hex("${hash.lowercase()}${KugouConfig.keySaltOf(platform)}${KugouConfig.appidOf(platform)}$mid$userId")

    /** `signParamsKey` = md5(appid + android 盐 + clientver + data)。 */
    fun paramsKey(data: Any, platform: KugouPlatform): String =
        md5Hex("${KugouConfig.appidOf(platform)}${KugouConfig.androidSaltOf(platform)}${KugouConfig.clientverOf(platform)}$data")

    /** MakcRe `calculateMid`：md5(guid) 的 16 进制值转为 10 进制数字串（纯数字 mid）。 */
    fun calculateMid(guid: String): String {
        val hex = md5Hex(guid)
        return BigInteger(hex, 16).toString(10)
    }

    /** 脱敏显示：`前4****后4`。 */
    fun maskToken(token: String?): String {
        if (token.isNullOrEmpty()) return ""
        if (token.length <= 8) return token.take(1) + "****"
        return token.take(4) + "****" + token.takeLast(4)
    }
}
