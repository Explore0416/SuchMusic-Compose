package com.suchmusic.compose.recommend

import com.suchmusic.compose.data.store.LibrarySnapshot
import com.suchmusic.compose.data.store.PlayHistorySnapshot
import com.suchmusic.compose.model.Song
import com.suchmusic.compose.model.Source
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
 * 来源：PlayHistoryStore（次数 / 24h 时段分布 / 完成度 / 跳过）+ LibraryStore（喜欢 / 最近播放）+ 此刻正在播放的曲目。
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
    /** 用户本人在当前时段（±2 小时）最常听的歌手，体现个人化时段品味。 */
    val hourArtists: List<String> = emptyList(),
    /** 用于协同过滤相似歌曲扩展的高置信度种子曲（正在播放 / 高完播 / 喜欢）。 */
    val seedSongs: List<Song> = emptyList(),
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
        nowPlaying: Song? = null,
    ): TasteProfile = build(
        history = history,
        library = library,
        hour = calendar.get(Calendar.HOUR_OF_DAY),
        minute = calendar.get(Calendar.MINUTE),
        weekday = calendar.get(Calendar.DAY_OF_WEEK),
        nowMillis = calendar.timeInMillis,
        nowPlaying = nowPlaying,
    )

    fun build(
        history: PlayHistorySnapshot,
        library: LibrarySnapshot,
        hour: Int,
        minute: Int,
        weekday: Int,
        nowMillis: Long,
        nowPlaying: Song? = null,
    ): TasteProfile {
        val entries = history.entries
        val totalPlays = entries.sumOf { it.count }
        val safeHour = hour.coerceIn(0, 23)

        data class Acc(
            var plays: Int = 0,
            var weight: Double = 0.0,
            var completionWeighted: Double = 0.0,
            var completionPlays: Int = 0,
            var hourAffinity: Double = 0.0,
        )

        val acc = LinkedHashMap<String, Acc>()

        // 统计用户自己在当前 ±2 小时窗口内听过哪些歌手
        fun hourWindowHits(hourCounts: List<Int>): Int {
            if (hourCounts.size < 24) return 0
            var sum = 0
            for (d in -2..2) {
                val h = (safeHour + d + 24) % 24
                sum += hourCounts[h]
            }
            return sum
        }

        entries.forEach { entry ->
            val artists = splitArtists(entry.song.artist)
            val primary = artists.firstOrNull()
            if (primary != null) {
                val completion = ((entry.completionSum + 0.5) / (entry.count + 1.0)).coerceIn(0.0, 1.0)
                val age = (nowMillis - entry.lastPlayedAt).coerceAtLeast(0L)
                val recency = when {
                    age < DAY -> 1.6
                    age < 7 * DAY -> 0.85
                    age < 30 * DAY -> 0.35
                    else -> 0.1
                }
                val hourHits = hourWindowHits(entry.hourCounts)
                val hourBonus = (hourHits.coerceAtMost(6) * 0.28) * (0.4 + 0.6 * completion)
                val skipPenalty = (entry.skipCount * 0.35).coerceAtMost(1.8)
                val base = (entry.count * (0.35 + completion) + recency + hourBonus - skipPenalty).coerceAtLeast(0.05)
                artists.take(2).forEachIndexed { index, name ->
                    val a = acc.getOrPut(name) { Acc() }
                    val share = if (index == 0) 1.0 else 0.4
                    a.plays += entry.count
                    a.weight += base * share
                    a.completionWeighted += completion * entry.count
                    a.completionPlays += entry.count
                    a.hourAffinity += hourHits * share * (0.4 + 0.6 * completion)
                }
            }
        }

        // 喜欢的歌给对应歌手加权：喜欢是明确的正反馈
        library.liked.forEach { song ->
            splitArtists(song.artist).take(2).forEach { name ->
                val a = acc.getOrPut(name) { Acc() }
                if (a.plays == 0) {
                    a.plays = 1
                    a.completionWeighted = 0.85
                    a.completionPlays = 1
                }
                a.weight += 1.6
            }
        }

        // 会话连续性：此刻正在听的歌给予轻量实时加权
        if (nowPlaying != null && nowPlaying.name.isNotBlank()) {
            splitArtists(nowPlaying.artist).take(1).forEach { name ->
                val a = acc.getOrPut(name) { Acc() }
                if (a.plays == 0) {
                    a.plays = 1
                    a.completionWeighted = 0.8
                    a.completionPlays = 1
                }
                a.weight += 1.15
                a.hourAffinity += 1.0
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

        val hourArtists = acc.entries
            .filter { it.value.hourAffinity >= 0.8 }
            .sortedByDescending { it.value.hourAffinity }
            .map { it.key }
            .take(3)

        val recentSongs = buildList {
            if (nowPlaying != null && nowPlaying.name.isNotBlank()) add(nowPlaying)
            entries.sortedByDescending { it.lastPlayedAt }.take(6).forEach { e ->
                if (none { it.key == e.song.key }) add(e.song)
            }
            library.recent.forEach { song -> if (none { it.key == song.key }) add(song) }
        }.take(6)

        val skippedSongs = entries
            .filter { it.count > 0 && (it.skipCount > 0 || it.averageCompletion < 0.35) }
            .sortedByDescending { (it.skipCount + 1) * (1.0 - it.averageCompletion.coerceIn(0.0, 1.0)) }
            .map { it.song }
            .take(5)

        // 高置信度协同过滤种子曲：正在播放 + 最近高完播 + 我喜欢（优先网易云 ID）
        val seedSongs = buildList<Song> {
            fun offer(song: Song?) {
                if (song == null || song.source != Source.Netease || song.id.toLongOrNull() == null) return
                if (none { it.id == song.id }) add(song)
            }
            offer(nowPlaying)
            entries
                .filter { it.count > 0 && it.averageCompletion >= 0.65 && it.skipCount == 0 }
                .sortedByDescending { it.lastPlayedAt }
                .take(4)
                .forEach { offer(it.song) }
            library.liked.take(4).forEach { offer(it) }
            recentSongs.forEach { offer(it) }
        }.take(4)

        val coldStart = totalPlays == 0 && library.liked.isEmpty() && library.recent.isEmpty() && nowPlaying == null
        val slot = timeSlot(safeHour)
        val weekdayLabel = WEEK[(weekday.coerceIn(1, 7) - 1).coerceIn(0, 6)]
        val timeLabel = "$weekdayLabel ${String.format(Locale.ROOT, "%02d:%02d", safeHour, minute.coerceIn(0, 59))}"

        val prompt = buildPrompt(
            coldStart = coldStart,
            topArtists = topArtists.map { it.name },
            hourArtists = hourArtists,
            recentSongs = recentSongs,
            likedSongs = library.liked,
            skippedSongs = skippedSongs,
            timeLabel = timeLabel,
            timeSlot = slot,
        )

        return TasteProfile(
            hour = safeHour,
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
            hourArtists = hourArtists,
            seedSongs = seedSongs,
        )
    }

    /** 给 0.6B 分类器的画像描述：短、具体、只放最有信息量的事实。 */
    private fun buildPrompt(
        coldStart: Boolean,
        topArtists: List<String>,
        hourArtists: List<String>,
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
        if (hourArtists.isNotEmpty()) {
            sb.append("这个时段常听：").append(hourArtists.take(3).joinToString("、")).append("。")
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
