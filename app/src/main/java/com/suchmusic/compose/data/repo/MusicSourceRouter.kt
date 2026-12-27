package com.suchmusic.compose.data.repo

import com.suchmusic.compose.core.runCatchingIo
import com.suchmusic.compose.data.store.SourceSettings
import com.suchmusic.compose.kugou.KugouApi
import com.suchmusic.compose.kugou.KugouPlatform
import com.suchmusic.compose.kugou.SongMatcher
import com.suchmusic.compose.lyrics.LrcParser
import com.suchmusic.compose.model.HomeData
import com.suchmusic.compose.model.Lyrics
import com.suchmusic.compose.model.PlaylistDetail
import com.suchmusic.compose.model.PlaylistSummary
import com.suchmusic.compose.model.SearchPage
import com.suchmusic.compose.model.Song
import com.suchmusic.compose.model.Source
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * 多音源路由仓储：
 * - 首页 / 搜索：跟随用户在设置中选择的「网易云 / 酷狗概念版 / 酷狗音乐」；
 * - 歌曲取链 / 歌词：按**歌曲自身**的 `source` 路由到对应音源实现（收藏/歌单里混放两种来源也不会错）；
 * - 酷狗取链失败且开启回退时，按「歌名 + 歌手」匹配网易云对端歌曲取完整地址（与旧版 Flutter 一致）。
 */
class MusicSourceRouter(
    private val netease: NeteaseRepository,
    private val kugouLite: KugouApi,
    private val kugouStd: KugouApi,
    private val settings: SourceSettings,
) : MusicRepository {

    val currentSource: StateFlow<Source> = settings.current
    val fallbackEnabled: StateFlow<Boolean> = settings.fallbackEnabled

    private val _fallbackHint = MutableSharedFlow<String>(extraBufferCapacity = 16)
    val fallbackHint: SharedFlow<String> = _fallbackHint

    fun switchSource(source: Source) = settings.setCurrent(source)

    fun setFallbackEnabled(enabled: Boolean) = settings.setFallbackEnabled(enabled)

    private fun apiFor(platform: KugouPlatform): KugouApi =
        if (platform == KugouPlatform.Lite) kugouLite else kugouStd

    private fun apiForSource(source: Source): KugouApi =
        if (source == Source.KugouStd) kugouStd else kugouLite

    override suspend fun home(): HomeData {
        val active = currentSource.value
        if (!active.isKugou) return netease.home()
        val api = apiForSource(active)
        val ranks = runCatchingIo { api.topRanks().take(10) }
        val firstChartId = ranks.getOrNull()?.firstOrNull()?.id
        val hotSongs = if (firstChartId != null) {
            runCatchingIo { api.rankSongs(firstChartId, 30).ifEmpty { api.dailyRecommend() }.take(30) }
        } else {
            runCatchingIo { api.dailyRecommend().take(20) }
        }
        return HomeData(
            charts = ranks,
            recommendPlaylists = runCatchingIo { api.topPlaylists(20) },
            newSongs = runCatchingIo { api.dailyRecommend().take(20) },
            hotSongs = hotSongs,
        )
    }

    override suspend fun search(keyword: String, offset: Int, limit: Int): Result<SearchPage> {
        val active = currentSource.value
        if (!active.isKugou) return netease.search(keyword, offset, limit)
        return runCatchingIo {
            val page = (offset / limit).coerceAtLeast(0) + 1
            val items = apiForSource(active).search(keyword, limit = limit, page = page)
            val nextTotal = if (items.size >= limit) offset + items.size + 1 else offset + items.size
            SearchPage(items, nextTotal, offset, limit)
        }
    }

    override suspend fun hotSearches(): Result<List<String>> {
        if (!currentSource.value.isKugou) return netease.hotSearches()
        // 酷狗公开热搜接口已失效（旧版同样如此处理），给一组通用热门词，搜索仍走酷狗
        return Result.success(DEFAULT_HOT_WORDS)
    }

    override suspend fun playlistDetail(id: String): Result<PlaylistDetail> =
        playlistDetail(currentSource.value, id)

    /** 指定音源的专辑/歌单/榜单详情（歌单详情页携带 source 参数时调用）。 */
    suspend fun playlistDetail(source: Source, id: String, fallbackName: String = ""): Result<PlaylistDetail> {
        if (!source.isKugou) return netease.playlistDetail(id)
        val api = apiForSource(source)
        return runCatchingIo {
            if (id.startsWith("collection_")) {
                val tracks = api.playlistSongs(id, 100)
                val info: PlaylistSummary? = runCatching { api.playlistInfo(id) }.getOrNull()
                if (tracks.isEmpty() && info == null) throw IllegalStateException("酷狗歌单加载失败，请稍后重试")
                PlaylistDetail(
                    id = id,
                    name = info?.name?.takeIf { it.isNotBlank() } ?: fallbackName.ifBlank { "酷狗歌单" },
                    coverUrl = info?.coverUrl ?: tracks.firstOrNull()?.coverUrl,
                    description = info?.description,
                    playCount = info?.playCount ?: 0L,
                    tracks = tracks,
                    source = source,
                )
            } else {
                val tracks = api.rankSongs(id, 100)
                val rankInfo: PlaylistSummary? = runCatching { api.topRanks().firstOrNull { it.id == id } }.getOrNull()
                if (tracks.isEmpty()) throw IllegalStateException("酷狗榜单加载失败，请稍后重试")
                PlaylistDetail(
                    id = id,
                    name = rankInfo?.name?.takeIf { it.isNotBlank() } ?: fallbackName.ifBlank { "酷狗榜单" },
                    coverUrl = rankInfo?.coverUrl ?: tracks.firstOrNull()?.coverUrl,
                    playCount = rankInfo?.playCount ?: 0L,
                    updateFrequency = rankInfo?.updateFrequency ?: "酷狗排行榜",
                    tracks = tracks,
                    source = source,
                )
            }
        }
    }

    override suspend fun resolveUrl(song: Song): Result<String> {
        if (song.source == Source.Local || !song.source.isKugou) {
            return netease.resolveUrl(song)
        }
        val api = apiForSource(song.source)
        val attempt = runCatching { api.songUrl(song) }.getOrNull()
        if (attempt?.url != null && !attempt.isPreview) {
            return Result.success(attempt.url)
        }

        // 只拿到片段（60 秒试听）或失败：若开启回退，去网易云匹配整首
        if (fallbackEnabled.value) {
            val counterpartUrl = resolveNeteaseCounterpart(song)
            if (counterpartUrl != null) {
                _fallbackHint.tryEmit("酷狗未取到完整音源，已回退网易云")
                return Result.success(counterpartUrl)
            }
        }

        // 未开启回退（或回退也失败）：有试听片段则给试听（与 MoeKoe 未登录行为一致），否则报错
        if (attempt?.url != null) {
            _fallbackHint.tryEmit("当前仅获取到酷狗试听片段")
            return Result.success(attempt.url)
        }
        return Result.failure(IllegalStateException("酷狗未获取到播放地址（可在设置中开启回退网易云）"))
    }

    private suspend fun resolveNeteaseCounterpart(song: Song): String? {
        val queries = listOf("${song.name} ${song.artist}".trim(), song.name).distinct()
        for (q in queries) {
            val candidates = netease.search(q, 0, 20).getOrNull()?.items ?: continue
            val best = SongMatcher.pickBestMatch(song.name, song.artist, candidates) ?: continue
            val url = netease.resolveUrl(best).getOrNull()
            if (!url.isNullOrBlank()) return url
        }
        return null
    }

    override suspend fun lyrics(song: Song): Result<Lyrics> {
        if (song.source == Source.Local) return Result.success(Lyrics.Empty)
        if (!song.source.isKugou) return netease.lyrics(song)
        val text = runCatching { apiForSource(song.source).lyricText(song) }.getOrNull()
        return Result.success(if (text.isNullOrBlank()) Lyrics.Empty else LrcParser.parse(text, null))
    }

    private companion object {
        val DEFAULT_HOT_WORDS = listOf(
            "晴天", "起风了", "小美满", "如愿", "孤勇者", "稻香", "后来", "海阔天空", "平凡之路", "夜曲",
        )
    }
}
