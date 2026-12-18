package com.suchmusic.compose.data.model

/** 可用音源。P0 只有网易云真实可用，酷狗为 P1 入口，本地为 P2 壳。 */
enum class SongSource(val code: String, val label: String) {
    Netease("netease", "网易云"),
    Kugou("kugou", "酷狗概念版"),
    Local("local", "本地音乐"),
}

/**
 * 歌曲。
 *
 * @param id 网易云 int64 id 以字符串保存（超 Int 范围）
 * @param durationMs 时长（毫秒），网易云 `dt` / `duration` 本身就是 ms
 * @param fee 0 免费 / 1 VIP / 4 购买专辑 / 8 低音质免费 / null 未知
 */
data class Song(
    val id: String,
    val name: String,
    val artist: String,
    val album: String = "",
    val coverUrl: String? = null,
    val durationMs: Long = 0L,
    val source: SongSource = SongSource.Netease,
    val fee: Int? = null,
) {
    /** 列表 key：跨音源唯一 */
    val key: String get() = "${source.code}:$id"

    val isVip: Boolean get() = fee == 1 || fee == 4

    companion object {
        val Empty = Song(id = "", name = "", artist = "")
    }
}
