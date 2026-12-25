package com.suchmusic.compose.model

import androidx.compose.runtime.Immutable

/** 猜你想听里的一首推荐歌 + 推荐理由。 */
@Immutable
data class RecommendedSong(
    val song: Song,
    val reason: String,
    /** 来源：常听歌手 / 氛围歌单 / 热门兜底，用于 UI 小标签与调试。 */
    val origin: String = "",
)

/** 一次「猜你想听」的完整结果。 */
@Immutable
data class Recommendation(
    val mood: String,
    val summary: String,
    val tags: List<String>,
    val songs: List<RecommendedSong>,
    val createdAt: Long,
    val model: String = "Qwen3-0.6B",
    val fromModel: Boolean = true,
    val timeLabel: String = "",
    val coldStart: Boolean = false,
)
