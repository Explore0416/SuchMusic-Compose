package com.suchmusic.compose.kugou

import com.suchmusic.compose.data.store.KeyValueStore
import java.util.UUID
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONObject

/**
 * 酷狗设备注册管理（`register_dev`）。
 *
 * 为什么必须注册：酷狗取播放直链接口对未注册设备返回风控错误（`20028` / `20006`）。
 *
 * 参考 MakcRe 最新实现并实测修正：
 * - 用 `userservice.kugou.com/risk/v2/r_register_dev`（当前实测 v3 返回空 `data`）；
 * - `mid` 用 `calculateMid(guid)` 生成的纯数字串并持久化；
 * - 查询参数 `uuid` 必须传真实 `guid`（传 `'-'` 会被服务端拒返回空 data），`dfid` 传空串 `""`；
 * - body 为 AES-CBC 加密的 Base64 字符串，`p` 为 RSA-PKCS1 加密的会话串 hex。
 */
class KugouDeviceManager(
    private val store: KeyValueStore,
    private val transport: KugouTransport = UrlKugouTransport(),
    private val rsaEncrypt: (ByteArray, String) -> String = { bytes, pem ->
        KugouCrypto.rsaPkcs1EncryptHex(bytes, pem)
    },
) {

    private val registerMutex = Mutex()

    var guid: String = store.getString(KEY_GUID)?.takeIf { it.isNotBlank() } ?: UUID.randomUUID().toString()
        private set

    var mid: String = store.getString(KEY_MID)?.takeIf { it.isAllDigits() } ?: KugouSign.calculateMid(guid)
        private set

    init {
        if (store.getString(KEY_GUID).isNullOrBlank() || store.getString(KEY_MID) == null) {
            store.putString(KEY_GUID, guid)
            store.putString(KEY_MID, mid)
        }
    }

    fun isRegistered(platform: KugouPlatform): Boolean =
        !store.getString(dfidKey(platform)).isNullOrBlank()

    fun dfidOrNull(platform: KugouPlatform): String? =
        store.getString(dfidKey(platform))?.takeIf { it.isNotBlank() }

    /** 确保该平台已注册拿到真实 dfid；失败返回 null（上层可降级 `-` 做搜索）。 */
    suspend fun ensureDfid(platform: KugouPlatform): String? {
        dfidOrNull(platform)?.let { return it }
        return registerMutex.withLock {
            dfidOrNull(platform) ?: registerInternal(platform, maxAttempts = 4)
        }
    }

    /** 强制重新注册（如取链遇到风控错误时）。 */
    suspend fun forceReRegister(platform: KugouPlatform): String? = registerMutex.withLock {
        registerInternal(platform, maxAttempts = 2)
    }

    private suspend fun registerInternal(platform: KugouPlatform, maxAttempts: Int): String? {
        repeat(maxAttempts) { index ->
            val dfid = runCatching { registerOnce(platform) }.getOrNull()
            if (!dfid.isNullOrBlank()) return dfid
            if (index < maxAttempts - 1) delay(900L + index * 500L)
        }
        return null
    }

    private suspend fun registerOnce(platform: KugouPlatform): String? {
        val clienttime = System.currentTimeMillis() / 1000L
        val infoJson = deviceInfoJson()
        val (aesKey, aesBody) = KugouCrypto.playlistAesEncrypt(infoJson)
        val sessionJson = JSONObject()
            .put("aes", aesKey)
            .put("uid", 0)
            .put("token", "")
            .toString()
        val p = rsaEncrypt(sessionJson.toByteArray(Charsets.UTF_8), KugouConfig.rsaPemOf(platform))

        val params = linkedMapOf<String, Any?>(
            "dfid" to "",
            "mid" to mid,
            "uuid" to guid,
            "appid" to KugouConfig.appidOf(platform),
            "clientver" to KugouConfig.loginClientverOf(platform),
            "clienttime" to clienttime,
            "part" to 1,
            "platid" to 1,
            "p" to p,
        )
        val signed = params + ("signature" to KugouSign.androidSignature(params, platform, body = aesBody))
        val url = UrlKugouTransport.buildUrl(KugouConfig.REGISTER_URL, signed)

        val headers = buildMap {
            put("User-Agent", KugouConfig.ANDROID_UA)
            put("dfid", "")
            put("clienttime", clienttime.toString())
            put("mid", mid)
            putAll(KugouConfig.ANDROID_COMMON_HEADERS)
        }

        val response = transport.execute(
            method = "POST",
            url = url,
            headers = headers,
            body = aesBody.toByteArray(Charsets.UTF_8),
            contentType = "application/x-www-form-urlencoded",
        )
        if (response.code !in 200..299 || response.body.isEmpty()) return null

        val decrypted = runCatching {
            JSONObject(KugouCrypto.playlistAesDecrypt(response.body, aesKey))
        }.getOrNull() ?: return null

        if (decrypted.optInt("status", 0) != 1) return null
        val data = decrypted.optJSONObject("data") ?: return null
        val dfid = data.optString("dfid").trim()
        if (dfid.isEmpty() || dfid == "null") return null

        store.putString(dfidKey(platform), dfid)
        return dfid
    }

    private fun deviceInfoJson(): String = JSONObject().apply {
        put("availableRamSize", 4983533568L)
        put("availableRomSize", 48114719)
        put("availableSDSize", 48114717)
        put("basebandVer", "")
        put("batteryLevel", 100)
        put("batteryStatus", 3)
        put("brand", "Redmi")
        put("buildSerial", "unknown")
        put("device", "marble")
        put("imei", guid)
        put("imsi", "")
        put("manufacturer", "Xiaomi")
        put("uuid", guid)
        put("accelerometer", false)
        put("accelerometerValue", "")
        put("gravity", false)
        put("gravityValue", "")
        put("gyroscope", false)
        put("gyroscopeValue", "")
        put("light", false)
        put("lightValue", "")
        put("magnetic", false)
        put("magneticValue", "")
        put("orientation", false)
        put("orientationValue", "")
        put("pressure", false)
        put("pressureValue", "")
        put("step_counter", false)
        put("step_counterValue", "")
        put("temperature", false)
        put("temperatureValue", "")
    }.toString()

    private fun dfidKey(p: KugouPlatform) = "kugou.dfid.${p.code}"

    companion object {
        private const val KEY_GUID = "kugou.guid"
        private const val KEY_MID = "kugou.mid"

        private fun String.isAllDigits(): Boolean = isNotEmpty() && all { it.isDigit() }
    }
}
