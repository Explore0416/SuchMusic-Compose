package com.suchmusic.compose.data.store

/** 极薄的键值存储抽象：正式实现走 SharedPreferences，单测用内存实现。 */
interface KeyValueStore {
    fun getString(key: String): String?
    fun putString(key: String, value: String)
    fun remove(key: String)
}

/** 内存实现（单测 / 预览用）。 */
class MemoryKeyValueStore : KeyValueStore {
    private val map = HashMap<String, String>()

    override fun getString(key: String): String? = map[key]

    override fun putString(key: String, value: String) {
        map[key] = value
    }

    override fun remove(key: String) {
        map.remove(key)
    }
}
