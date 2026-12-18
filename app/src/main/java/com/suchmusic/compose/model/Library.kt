package com.suchmusic.compose.model

import androidx.compose.runtime.Immutable

/** 播放模式（顺序 → 列表循环 → 单曲循环 → 随机，循环切换）。 */
enum class PlayMode(val label: String) {
    Sequential("顺序播放"),
    RepeatAll("列表循环"),
    RepeatOne("单曲循环"),
    Shuffle("随机播放");

    fun next(): PlayMode = entries[(ordinal + 1) % entries.size]
}

/** 一行歌词：时间戳（毫秒）+ 原文（翻译按同一时间戳/最近时间配对）。 */
@Immutable
data class LyricLine(
    val timeMs: Long,
    val text: String,
    val translation: String? = null,
)

/** 解析后的歌词。空歌词用 [Empty]；[lines] 按时间升序。 */
@Immutable
data class Lyrics(
    val lines: List<LyricLine> = emptyList(),
    val hasTranslation: Boolean = false,
) {
    val isEmpty: Boolean get() = lines.isEmpty()

    /**
     * 当前进度对应的歌词行下标；没开始时返回 -1。
     * 二分查找，供每帧/每 200ms 的进度回调调用也不心疼。
     */
    fun indexAt(positionMs: Long): Int {
        if (lines.isEmpty()) return -1
        var low = 0
        var high = lines.lastIndex
        var answer = -1
        while (low <= high) {
            val mid = (low + high) ushr 1
            if (lines[mid].timeMs <= positionMs) {
                answer = mid
                low = mid + 1
            } else {
                high = mid - 1
            }
        }
        return answer
    }

    companion object {
        val Empty = Lyrics()
    }
}

/** 用户自建歌单（完整保存歌曲，本地歌曲也能收进来）。 */
@Immutable
data class UserPlaylist(
    val id: String,
    val name: String,
    val songs: List<Song> = emptyList(),
    val createdAt: Long = 0L,
)

/** 音乐库里的集合类型：我喜欢 / 最近播放。 */
enum class CollectionKind(val title: String) {
    Liked("我喜欢"),
    Recent("最近播放"),
}
