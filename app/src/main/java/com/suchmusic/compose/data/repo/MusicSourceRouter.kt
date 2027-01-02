package com.suchmusic.compose.data.repo

import com.suchmusic.compose.core.runCatchingIo
import com.suchmusic.compose.data.net.TtlCache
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
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * 多音源路由仓储：
 * - 首页 / 搜索 / 搜索建议 / 热搜：跟随用户当前选择的「网易云 / 酷狗概念版 / 酷狗音乐」；
 * - 歌曲取链 / 歌词：按**歌曲自身**的 `source` 路由到对应音源实现；
 * - 双向跨源回退（`fallbackEnabled` 开启时）：
 *   1. 酷狗 VIP/试听片段 → 按「歌名 + 歌手」自动匹配网易云完整版；
 *   2. 网易云 VIP/版权受限取链失败 → 自动匹配酷狗完整非试听版（概念版优先）。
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

    private val kugouSuggestCache = TtlCache<String, List<String>>(maxEntries = 48)
    private val kugouHotCache = TtlCache<String, List<String>>(maxEntries = 4)

    fun switchSource(source: Source) = settings.setCurrent(source)

    fun setFallbackEnabled(enabled: Boolean) = settings.setFallbackEnabled(enabled)

    private fun apiForSource(source: Source): KugouApi =
        if (source == Source.KugouStd) kugouStd else kugouLite

    override suspend fun home(): HomeData {
        val active = currentSource.value
        if (!active.isKugou) return netease.home()
        val api = apiForSource(active)
        // 并行拉取酷狗首页四块，大幅缩短首屏加载时间
        return coroutineScope {
            val ranksDef = async { runCatchingIo { api.topRanks().take(10) } }
            val playlistsDef = async { runCatchingIo { api.topPlaylists(20) } }
            val dailyDef = async { runCatchingIo { api.dailyRecommend().take(20) } }

            val ranks = ranksDef.await()
            val firstChartId = ranks.getOrNull()?.firstOrNull()?.id
            val daily = dailyDef.await()
            val hotSongs = if (firstChartId != null) {
                runCatchingIo {
                    api.rankSongs(firstChartId, 30).ifEmpty { daily.getOrDefault(emptyList()) }.take(30)
                }
            } else {
                daily
            }
            HomeData(
                charts = ranks,
                recommendPlaylists = playlistsDef.await(),
                newSongs = daily,
                hotSongs = hotSongs,
            )
        }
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

    override suspend fun searchSuggest(keyword: String): Result<List<String>> {
        val key = keyword.trim()
        if (key.isEmpty()) return Result.success(emptyList())
        val active = currentSource.value
        if (!active.isKugou) return netease.searchSuggest(key)
        val cacheKey = "${active.id}:$key"
        kugouSuggestCache.get(cacheKey)?.let { return Result.success(it) }
        return runCatchingIo {
            apiForSource(active).searchSuggest(key).also {
                if (it.isNotEmpty()) kugouSuggestCache.put(cacheKey, it, 3 * 60 * 1000L)
            }
        }
    }

    override suspend fun defaultSearchKeyword(): Result<String?> {
        if (currentSource.value.isKugou) return Result.success(null)
        return netease.defaultSearchKeyword()
    }

    override suspend fun hotSearches(): Result<List<String>> {
        val active = currentSource.value
        if (!active.isKugou) return netease.hotSearches()
        kugouHotCache.get(active.id)?.let { return Result.success(it) }
        val live = runCatchingIo { apiForSource(active).hotSearches(15) }.getOrNull().orEmpty()
        val resolved = if (live.isNotEmpty()) live else DEFAULT_HOT_WORDS
        if (live.isNotEmpty()) kugouHotCache.put(active.id, live, 10 * 60 * 1000L)
        return Result.success(resolved)
    }

    override suspend fun playlistDetail(id: String): Result<PlaylistDetail> =
        playlistDetail(currentSource.value, id)

    /** 指定音源的专辑/歌单/榜单详情（歌单详情页携带 source 参数时调用）。 */
    suspend fun playlistDetail(source: Source, id: String, fallbackName: String = ""): Result<PlaylistDetail> {
        if (!source.isKugou) return netease.playlistDetail(id)
        val api = apiForSource(source)
        return runCatchingIo {
            if (id.startsWith("collection_")) {
                coroutineScope {
                    val tracksDef = async { api.playlistSongs(id, 100) }
                    val infoDef = async { runCatching { api.playlistInfo(id) }.getOrNull() }
                    val tracks = tracksDef.await()
                    val info = infoDef.await()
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
                }
            } else {
                coroutineScope {
                    val tracksDef = async { api.rankSongs(id, 100) }
                    val rankInfoDef = async { runCatching { api.topRanks().firstOrNull { it.id == id } }.getOrNull() }
                    val tracks = tracksDef.await()
                    val rankInfo = rankInfoDef.await()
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
    }

    override suspend fun resolveUrl(song: Song): Result<String> {
        if (song.source == Source.Local) return netease.resolveUrl(song)

        if (!song.source.isKugou) {
            val primary = netease.resolveUrl(song)
            if (primary.isSuccess) return primary
            // 网易云取链失败（VIP / 版权 / 镜像不可用）：若开启回退，尝试用酷狗概念版取完整版
            if (fallbackEnabled.value) {
                val kugouUrl = resolveKugouCounterpart(song)
                if (kugouUrl != null) {
                    _fallbackHint.tryEmit("网易云暂不可播，已自动切换酷狗完整音源")
                    return Result.success(kugouUrl)
                }
            }
            return primary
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

        // 未开启回退（或回退也失败）：有试听片段则给试听，否则报错
        if (attempt?.url != null) {
            _fallbackHint.tryEmit("当前仅获取到酷狗试听片段")
            return Result.success(attempt.url)
        }
        return Result.failure(IllegalStateException("酷狗未获取到播放地址（可在设置中开启自动回退）"))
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

    private suspend fun resolveKugouCounterpart(song: Song): String? {
        val query = "${song.name} ${song.artist}".trim()
        val candidates = runCatchingIo { kugouLite.search(query, limit = 10, page = 1) }.getOrNull() ?: return null
        val best = SongMatcher.pickBestMatch(song.name, song.artist, candidates) ?: return null
        val result = runCatching { kugouLite.songUrl(best) }.getOrNull() ?: return null
        return if (!result.isPreview && !result.url.isNullOrBlank()) result.url else null
    }

    override suspend fun lyrics(song: Song): Result<Lyrics> {
        if (song.source == Source.Local) return Result.success(Lyrics.Empty)
        if (!song.source.isKugou) return netease.lyrics(song)
        val text = runCatching { apiForSource(song.source).lyricText(song) }.getOrNull()
        return Result.success(if (text.isNullOrBlank()) Lyrics.Empty else LrcParser.parse(text, null))
    }

    fun clearMemoryCaches() {
        netease.clearMemoryCaches()
        kugouSuggestCache.clear()
        kugouHotCache.clear()
    }

    private companion object {
        val DEFAULT_HOT_WORDS = listOf(
            "晴天", "起风了", "小美满", "如愿", "孤勇者", "稻香", "后来", "海阔天空", "平凡之路", "夜曲",
        )
    }
}
