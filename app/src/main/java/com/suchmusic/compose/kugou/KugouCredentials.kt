package com.suchmusic.compose.kugou

import com.suchmusic.compose.data.store.KeyValueStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class KugouAccount(
    val platform: KugouPlatform,
    val token: String? = null,
    val userId: String? = null,
) {
    val isLoggedIn: Boolean get() = !token.isNullOrBlank() && !userId.isNullOrBlank()

    val maskedToken: String? get() = token?.let { KugouSign.maskToken(it) }
}

/** 酷狗凭证存储：概念版 / 标准版分区持久化（两个平台 token 不通用）。 */
class KugouCredentials(private val store: KeyValueStore) {

    private val _accounts = MutableStateFlow(loadAll())
    val accounts: StateFlow<Map<KugouPlatform, KugouAccount>> = _accounts.asStateFlow()

    fun account(platform: KugouPlatform): KugouAccount =
        _accounts.value[platform] ?: KugouAccount(platform)

    fun hasCredentials(platform: KugouPlatform): Boolean = account(platform).isLoggedIn

    /** 保存 token + userid（自动去 `token=` 前缀与空白）。 */
    fun save(platform: KugouPlatform, rawToken: String, rawUserId: String): Boolean {
        val t = clean(rawToken, "token")
        val u = clean(rawUserId, "userid")
        if (t.isEmpty() || u.isEmpty()) return false
        store.putString(tokenKey(platform), t)
        store.putString(userIdKey(platform), u)
        _accounts.value = _accounts.value + (platform to KugouAccount(platform, t, u))
        return true
    }

    fun clear(platform: KugouPlatform) {
        store.remove(tokenKey(platform))
        store.remove(userIdKey(platform))
        _accounts.value = _accounts.value + (platform to KugouAccount(platform))
    }

    private fun loadAll(): Map<KugouPlatform, KugouAccount> =
        KugouPlatform.entries.associateWith { p ->
            KugouAccount(p, store.getString(tokenKey(p)), store.getString(userIdKey(p)))
        }

    private fun tokenKey(p: KugouPlatform) = "kugou.token.${p.code}"
    private fun userIdKey(p: KugouPlatform) = "kugou.userid.${p.code}"

    private fun clean(raw: String, prefix: String): String {
        var v = raw.trim()
        if (v.startsWith("$prefix=", ignoreCase = true)) v = v.substring(prefix.length + 1).trim()
        return v.replace(Regex("\\s+"), "")
    }

    companion object {
        /**
         * 从粘贴的整段文本（Cookie 串 / JSON）里提取 token 与 userid。
         * 提取不到返回对应 null。
         */
        fun parsePastedText(raw: String): Pair<String?, String?> {
            if (raw.isBlank()) return null to null
            return extract(raw, "token") to extract(raw, "userid|user_id|uid")
        }

        private fun extract(raw: String, keyPattern: String): String? {
            val regex = Regex(
                "(?:^|[^A-Za-z0-9_])(?:$keyPattern)[\"']?\\s*[:=]\\s*[\"']?([A-Za-z0-9._\\-+/=%]+)",
                RegexOption.IGNORE_CASE,
            )
            return regex.find(raw)?.groupValues?.get(1)
        }
    }
}
