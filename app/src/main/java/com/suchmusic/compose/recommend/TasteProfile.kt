package com.suchmusic.compose.recommend

import com.suchmusic.compose.data.store.LibrarySnapshot
import com.suchmusic.compose.data.store.PlayHistorySnapshot
import com.suchmusic.compose.model.Song
import java.util.Calendar
import java.util.Locale

data class ArtistTaste(
    val name: String,
    val plays: Int,
    val weight: Double,
    val completionRate: Double,
)

/**
 * 本机听歌画像（只读快照，不上传）。
 *
 * 来源：PlayHistoryStore（次数 / 时段 / 完成度 / 跳过）+ LibraryStore（喜欢 / 最近播放）。
 */
data class TasteProfile(
    val hour: Int,
    val minute: Int,
    val timeSlot: String,
    val timeLabel: String,
    val totalPlays: Int,
    val topArtists: List<ArtistTaste>,
    val recentSongs: List<Song>,
    val likedSongs: List<Song>,
    val skippedSongs: List<Song>,
    val coldStart: Boolean,
    val promptText: String,
) {
    val favoriteArtistNames: List<String> get() = topArtists.map { it.name }
}

object TasteProfileBuilder {

    private val ARTIST_SPLIT = Regex("""\s*(?:/|、|&|,|，|\bfeat\b\.?|\bft\b\.?|\bx\b)\s*""", RegexOption.IGNORE_CASE)
    private val WEEK = arrayOf("周日", "周一", "周二", "周三", "周四", "周五", "周六")
    private const val DAY = 24 * 60 * 60 * 1000L

    fun splitArtists(artist: String): List<String> =
        artist.split(ARTIST_SPLIT)
            .map { it.trim() }
            .filter { it.isNotEmpty() && it != "未知歌手" }
            .distinct()

    fun primaryArtist(artist: String): String = splitArtists(artist).firstOrNull() ?: artist.trim().ifEmpty { "未知歌手" }

    fun timeSlot(hour: Int): String = when (hour) {
        in 5..8 -> "清晨"
        in 9..11 -> "上午"
        in 12..13 -> "午后"
        in 14..17 -> "下午"
        in 18..21 -> "傍晚"
        in 22..23 -> "夜晚"
        else -> "深夜"
    }

    fun build(
        history: PlayHistorySnapshot,
        library: LibrarySnapshot,
        calendar: Calendar = Calendar.getInstance(),
    ): TasteProfile = build(
        history = history,
        library = library,
        hour = calendar.get(Calendar.HOUR_OF_DAY),
        minute = calendar.get(Calendar.MINUTE),
        weekday = calendar.get(Calendar.DAY_OF_WEEK),
        nowMillis = calendar.timeInMillis,
    )

    fun build(
        history: PlayHistorySnapshot,
        library: LibrarySnapshot,
        hour: Int,
        minute: Int,
        weekday: Int,
        nowMillis: Long,
    ): TasteProfile {
        val entries = history.entries
        val totalPlays = entries.sumOf { it.count }

        data class Acc(
            var plays: Int = 0,
            var weight: Double = 0.0,
            var completionWeighted: Double = 0.0,
            var completionPlays: Int = 0,
        )

        val acc = LinkedHashMap<String, Acc>()

        entries.forEach { entry ->
            val artists = splitArtists(entry.song.artist)
            val primary = artists.firstOrNull()
            if (primary != null) {
                val completion = ((entry.completionSum + 0.5) / (entry.count + 1.0)).coerceIn(0.0, 1.0)
                val age = (nowMillis - entry.lastPlayedAt).coerceAtLeast(0L)
                val recency = when {
                    age < DAY -> 1.5
                    age < 7 * DAY -> 0.8
                    age < 30 * DAY -> 0.35
                    else -> 0.1
                }
                val base = entry.count * (0.35 + completion) + recency
                artists.take(2).forEachIndexed { index, name ->
                    val a = acc.getOrPut(name) { Acc() }
                    val share = if (index == 0) 1.0 else 0.4
                    a.plays += entry.count
                    a.weight += base * share
                    a.completionWeighted += completion * entry.count
                    a.completionPlays += entry.count
                }
            }
        }

        // 喜欢的歌给对应歌手加权：喜欢是明确的正反馈
        val likedArtists = HashMap<String, Int>()
        library.liked.forEach { song ->
            splitArtists(song.artist).take(2).forEach { name ->
                val a = acc.getOrPut(name) { Acc() }
                if (a.plays == 0) {
                    a.plays = 1
                    a.completionWeighted = 0.85
                    a.completionPlays = 1
                }
                a.weight += 1.6
                likedArtists[name] = (likedArtists[name] ?: 0) + 1
            }
        }

        val topArtists = acc.entries
            .map { (name, a) ->
                ArtistTaste(
                    name = name,
                    plays = a.plays,
                    weight = a.weight,
                    completionRate = if (a.completionPlays == 0) 0.7 else (a.completionWeighted / a.completionPlays).coerceIn(0.0, 1.0),
                )
            }
            .filter { it.weight > 0.0 }
            .sortedWith(compareByDescending<ArtistTaste> { it.weight }.thenBy { it.name })
            .take(5)

        val recentSongs = buildList {
            entries.sortedByDescending { it.lastPlayedAt }.take(6).forEach { add(it.song) }
            library.recent.forEach { song -> if (none { it.key == song.key }) add(song) }
        }.take(6)

        val skippedSongs = entries
            .filter { it.count > 0 && (it.skipCount > 0 || it.averageCompletion < 0.35) }
            .sortedByDescending { (it.skipCount + 1) * (1.0 - it.averageCompletion.coerceIn(0.0, 1.0)) }
            .map { it.song }
            .take(5)

        val coldStart = totalPlays == 0 && library.liked.isEmpty() && library.recent.isEmpty()
        val slot = timeSlot(hour)
        val weekdayLabel = WEEK[(weekday.coerceIn(1, 7) - 1).coerceIn(0, 6)]
        val timeLabel = "${weekdayLabel} ${String.format(Locale.ROOT, "%02d:%02d", hour.coerceIn(0, 23), minute.coerceIn(0, 59))}"

        val prompt = buildPrompt(
            coldStart = coldStart,
            topArtists = topArtists.map { it.name },
            recentSongs = recentSongs,
            likedSongs = library.liked,
            skippedSongs = skippedSongs,
            timeLabel = timeLabel,
            timeSlot = slot,
        )

        return TasteProfile(
            hour = hour.coerceIn(0, 23),
            minute = minute.coerceIn(0, 59),
            timeSlot = slot,
            timeLabel = timeLabel,
            totalPlays = totalPlays,
            topArtists = topArtists,
            recentSongs = recentSongs,
            likedSongs = library.liked.take(6),
            skippedSongs = skippedSongs,
            coldStart = coldStart,
            promptText = prompt,
        )
    }

    /** 给 0.6B 分类器的画像描述：短、具体、只放最有信息量的事实。 */
    private fun buildPrompt(
        coldStart: Boolean,
        topArtists: List<String>,
        recentSongs: List<Song>,
        likedSongs: List<Song>,
        skippedSongs: List<Song>,
        timeLabel: String,
        timeSlot: String,
    ): String {
        if (coldStart) {
            return "新用户还没有播放记录。现在是$timeLabel（$timeSlot）。"
        }
        val sb = StringBuilder()
        if (topArtists.isNotEmpty()) {
            sb.append("用户常听：").append(topArtists.take(4).joinToString("、")).append("。")
        }
        if (recentSongs.isNotEmpty()) {
            sb.append("最近常听：")
            sb.append(recentSongs.take(3).joinToString("、") { "${it.name}-${primaryArtist(it.artist)}" })
            sb.append("。")
        }
        if (likedSongs.isNotEmpty()) {
            sb.append("喜欢的歌：")
            sb.append(likedSongs.take(3).joinToString("、") { "${it.name}-${primaryArtist(it.artist)}" })
            sb.append("。")
        }
        if (skippedSongs.isNotEmpty()) {
            sb.append("最近跳过：")
            sb.append(skippedSongs.take(2).joinToString("、") { it.name })
            sb.append("。")
        }
        sb.append("现在是").append(timeLabel).append("（").append(timeSlot).append("）。")
        return sb.toString()
    }
}
