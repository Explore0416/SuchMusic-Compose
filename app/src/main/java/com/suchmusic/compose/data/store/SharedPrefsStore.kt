package com.suchmusic.compose.data.store

import android.content.Context
import android.content.SharedPreferences

/** SharedPreferences 版本的 [KeyValueStore]。 */
class SharedPrefsStore(context: Context) : KeyValueStore {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences("suchmusic", Context.MODE_PRIVATE)

    override fun getString(key: String): String? = prefs.getString(key, null)

    override fun putString(key: String, value: String) {
        prefs.edit().putString(key, value).apply()
    }

    override fun remove(key: String) {
        prefs.edit().remove(key).apply()
    }
}
