package com.suchmusic.compose.data.store

import com.suchmusic.compose.model.Recommendation
import com.suchmusic.compose.model.RecommendedSong
import org.json.JSONArray
import org.json.JSONObject

/** 「猜你想听」上次结果的本机缓存（JSON），重开应用也能秒开展示。 */
class RecommendationStore(
    private val store: KeyValueStore,
    private val library: LibraryStore,
) {
    fun load(): Recommendation? = runCatching {
        val raw = store.getString(KEY) ?: return null
        val root = JSONObject(raw)
        val tagsArray = root.optJSONArray("tags") ?: JSONArray()
        val tags = (0 until tagsArray.length()).mapNotNull { tagsArray.optString(it).takeIf { t -> t.isNotBlank() } }
        val songsArray = root.optJSONArray("songs") ?: JSONArray()
        val songs = (0 until songsArray.length()).mapNotNull { index ->
            val item = songsArray.optJSONObject(index) ?: return@mapNotNull null
            val songObj = item.optJSONObject("song") ?: return@mapNotNull null
            val song = LibraryCodec.songsFromJson(JSONArray().put(songObj)).firstOrNull() ?: return@mapNotNull null
            RecommendedSong(
                song = song,
                reason = item.optString("reason"),
                origin = item.optString("origin"),
            )
        }
        if (songs.isEmpty()) return null
        Recommendation(
            mood = root.optString("mood"),
            summary = root.optString("summary"),
            tags = tags,
            songs = songs,
            createdAt = root.optLong("createdAt", 0L),
            model = root.optString("model").ifBlank { "Qwen3-0.6B" },
            fromModel = root.optBoolean("fromModel", true),
            timeLabel = root.optString("timeLabel"),
            coldStart = root.optBoolean("coldStart", false),
        )
    }.getOrNull()

    fun save(recommendation: Recommendation) {
        runCatching {
            val root = JSONObject()
                .put("v", 1)
                .put("createdAt", recommendation.createdAt)
                .put("mood", recommendation.mood)
                .put("summary", recommendation.summary)
                .put("model", recommendation.model)
                .put("fromModel", recommendation.fromModel)
                .put("timeLabel", recommendation.timeLabel)
                .put("coldStart", recommendation.coldStart)
                .put("tags", JSONArray(recommendation.tags))
            val songs = JSONArray()
            recommendation.songs.forEach { item ->
                val songObj = LibraryCodec.songsToJson(listOf(item.song)).optJSONObject(0) ?: return@forEach
                songs.put(
                    JSONObject()
                        .put("song", songObj)
                        .put("reason", item.reason)
                        .put("origin", item.origin),
                )
            }
            root.put("songs", songs)
            store.putString(KEY, root.toString())
        }
    }

    fun clear() {
        store.remove(KEY)
    }

    private companion object {
        const val KEY = "recommend.last.v1"
    }
}
