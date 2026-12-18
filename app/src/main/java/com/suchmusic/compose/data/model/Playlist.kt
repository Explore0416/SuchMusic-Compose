package com.suchmusic.compose.data.model

/** 一页搜索结果。分页约定：offset / limit（网易云原生）。 */
data class SearchPage(
    val items: List<Song>,
    val total: Int,
    val offset: Int,
    val limit: Int,
) {
    val nextOffset: Int get() = offset + items.size

    /** 只有「还有后续」且本页非空才算有下一页；网易云 total 有时不准，靠 items 兜底 */
    val hasMore: Boolean get() = items.isNotEmpty() && nextOffset < total
}

/** 榜单 / 歌单摘要（首页与音乐库用）。 */
data class PlaylistSummary(
    val id: String,
    val name: String,
    val coverUrl: String?,
    val trackCount: Int = 0,
    val updateFrequency: String? = null,
)

/** 歌单 / 榜单详情。 */
data class PlaylistDetail(
    val id: String,
    val name: String,
    val coverUrl: String?,
    val tracks: List<Song>,
)
