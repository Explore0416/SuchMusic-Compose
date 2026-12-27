package com.suchmusic.compose.model

import androidx.compose.runtime.Immutable

/** 音源类型：网易云公开接口、酷狗概念版、酷狗音乐（标准版）与本机音频。 */
enum class Source(val id: String, val label: String) {
    Netease("ne", "网易云"),
    Kugou("kugou", "酷狗概念版"),
    KugouStd("kugou_std", "酷狗音乐"),
    Local("local", "本地音乐");

    val isKugou: Boolean get() = this == Kugou || this == KugouStd

    companion object {
        fun fromId(raw: String?): Source = entries.firstOrNull { it.id == raw } ?: Netease
    }
}

/**
 * 歌曲模型（播放队列 / 收藏 / 搜索共用的唯一结构）。
 *
 * @param id 网易云为 int64 字符串；本地为 MediaStore `_ID`
 * @param coverUrl 封面地址；本地为 `content://media/external/audio/albumart/<albumId>`
 * @param fee 网易云付费标记：0 免费 / 1 VIP / 4 购买专辑 / 8 低质免费 / null 未知
 * @param localUri 本地音频的 `content://` 地址，播放引擎据此走 `setDataSource(Context, Uri)`
 */
@Immutable
data class Song(
    val id: String,
    val name: String,
    val artist: String,
    val album: String = "",
    val coverUrl: String? = null,
    val durationMs: Long = 0L,
    val fee: Int? = null,
    val source: Source = Source.Netease,
    val localUri: String? = null,
    /** 酷狗音频 hash（取链 / 歌词检索必需）。 */
    val hash: String? = null,
    /** 酷狗 album_id。 */
    val albumId: String? = null,
    /** 酷狗 album_audio_id（MixSongID）。 */
    val albumAudioId: String? = null,
) {
    /** 跨音源唯一的稳定 key（列表 key / 收藏去重 / 队列匹配）。 */
    val key: String
        get() = if (source == Source.Local) "local:${localUri ?: id}" else "${source.id}:$id"

    val isVip: Boolean get() = fee == 1 || fee == 4

    /** 交给播放引擎的地址：本地用 content URI，在线用 id 现取直链。 */
    val playTarget: String? get() = if (source == Source.Local) (localUri ?: id) else null

    companion object {
        val Empty = Song(id = "", name = "", artist = "")
    }
}

/** 一页搜索结果。分页按 offset / limit（网易云原生口径）。 */
@Immutable
data class SearchPage(
    val items: List<Song>,
    val total: Int,
    val offset: Int,
    val limit: Int,
) {
    /** 只有「本页非空 + 还没到 total」才算有下一页；total 缺失时按 items 兜底。 */
    val hasMore: Boolean get() = items.isNotEmpty() && offset + items.size < total
}

/** 榜单 / 推荐歌单摘要。 */
@Immutable
data class PlaylistSummary(
    val id: String,
    val name: String,
    val coverUrl: String?,
    val trackCount: Int = 0,
    val playCount: Long = 0L,
    val updateFrequency: String? = null,
    val description: String? = null,
    /** 是否来自榜单（决定详情页副标题显示「更新频率」还是「播放量」）。 */
    val isChart: Boolean = false,
    /** 歌单所属音源（酷狗歌单 id 为 `collection_...`，榜单 id 为数字 rankid）。 */
    val source: Source = Source.Netease,
)

/** 歌单 / 榜单详情。 */
@Immutable
data class PlaylistDetail(
    val id: String,
    val name: String,
    val coverUrl: String?,
    val description: String? = null,
    val playCount: Long = 0L,
    val updateFrequency: String? = null,
    val tags: List<String> = emptyList(),
    val tracks: List<Song> = emptyList(),
    val source: Source = Source.Netease,
)

/** 歌手摘要（推荐引擎用）。 */
@Immutable
data class ArtistSummary(
    val id: String,
    val name: String,
    val avatarUrl: String? = null,
)

/** 歌手专辑摘要（推荐引擎用）。 */
@Immutable
data class AlbumSummary(
    val id: String,
    val name: String,
    val size: Int = 0,
    val coverUrl: String? = null,
)

/** 首页一次加载的四个区块；任何一块失败都不影响其余区块展示。 */
data class HomeData(
    val charts: Result<List<PlaylistSummary>>,
    val recommendPlaylists: Result<List<PlaylistSummary>>,
    val newSongs: Result<List<Song>>,
    val hotSongs: Result<List<Song>>,
)
