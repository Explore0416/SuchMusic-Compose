package com.suchmusic.compose.data.net

/**
 * 轻量的线程安全短时内存缓存（LRU + TTL）。
 *
 * 用于热搜、搜索建议、搜索分页、歌单详情与相似曲召回，避免切页或重复查询打爆网络与耗电。
 */
class TtlCache<K, V>(
    private val maxEntries: Int = 64,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private data class Entry<V>(val value: V, val expiresAt: Long)

    private val lock = Any()
    private val map = object : LinkedHashMap<K, Entry<V>>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<K, Entry<V>>?): Boolean =
            size > maxEntries
    }

    fun get(key: K): V? = synchronized(lock) {
        val entry = map[key] ?: return null
        if (clock() > entry.expiresAt) {
            map.remove(key)
            return null
        }
        entry.value
    }

    fun put(key: K, value: V, ttlMs: Long) {
        if (ttlMs <= 0L) return
        synchronized(lock) {
            map[key] = Entry(value, clock() + ttlMs)
        }
    }

    fun clear() = synchronized(lock) { map.clear() }
}
