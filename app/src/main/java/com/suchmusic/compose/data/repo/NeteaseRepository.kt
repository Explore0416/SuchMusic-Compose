package com.suchmusic.compose.data.repo

import com.suchmusic.compose.core.runCatchingIo
import com.suchmusic.compose.data.net.GdStudioApi
import com.suchmusic.compose.data.net.NeteaseApi
import com.suchmusic.compose.data.net.TtlCache
import com.suchmusic.compose.lyrics.LrcParser
import com.suchmusic.compose.model.AlbumSummary
import com.suchmusic.compose.model.ArtistSummary
import com.suchmusic.compose.model.HomeData
import com.suchmusic.compose.model.Lyrics
import com.suchmusic.compose.model.PlaylistDetail
import com.suchmusic.compose.model.PlaylistSummary
import com.suchmusic.compose.model.SearchPage
import com.suchmusic.compose.model.Song
import com.suchmusic.compose.model.Source
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay

/**
 * 网易云仓储：EAPI 加密主接口 + 短时内存 TTL 缓存 + 镜像兜底，全部异常收敛为 `Result`。
 */
class NeteaseRepository(
    private val api: NeteaseApi,
    private val mirror: GdStudioApi,
) : MusicRepository, RecommendationSource {

    private val searchCache = TtlCache<String, SearchPage>(maxEntries = 48)
    private val suggestCache = TtlCache<String, List<String>>(maxEntries = 64)
    private val playlistCache = TtlCache<String, PlaylistDetail>(maxEntries = 32)
    private val similarCache = TtlCache<String, List<Song>>(maxEntries = 48)
    private val artistTopCache = TtlCache<String, List<Song>>(maxEntries = 32)
    private val hotCache = TtlCache<String, List<String>>(maxEntries = 4)
    private val defaultKeywordCache = TtlCache<String, String>(maxEntries = 2)

    override suspend fun home(): HomeData = coroutineScope {
        val charts = async { runCatchingIo { api.charts().take(MAX_CHARTS) } }
        val playlists = async { runCatchingIo { api.recommendPlaylists(MAX_RECOMMEND) } }
        val newSongs = async { runCatchingIo { api.newSongs().take(MAX_NEW_SONGS) } }
        val hotSongs = async {
            runCatchingIo { api.playlistDetail(SOARING_CHART_ID).tracks.take(MAX_HOT_SONGS) }
        }
        HomeData(
            charts = charts.await(),
            recommendPlaylists = playlists.await(),
            newSongs = newSongs.await(),
            hotSongs = hotSongs.await(),
        )
    }

    override suspend fun search(keyword: String, offset: Int, limit: Int): Result<SearchPage> {
        val key = keyword.trim()
        if (key.isEmpty()) return Result.success(SearchPage(emptyList(), 0, offset, limit))

        val cacheKey = "$key|$offset|$limit"
        searchCache.get(cacheKey)?.let { return Result.success(it) }

        val primary = runCatchingIo { api.search(key, offset, limit) }
        primary.getOrNull()?.let { page ->
            val hydrated = backfillCovers(page)
            if (hydrated.items.isNotEmpty()) searchCache.put(cacheKey, hydrated, TTL_SEARCH_MS)
            return Result.success(hydrated)
        }
        // 主接口整体不可用：镜像只支持第一页
        if (offset == 0) {
            val mirrorSongs = mirror.search(key)
            if (mirrorSongs.isNotEmpty()) {
                val page = SearchPage(mirrorSongs, mirrorSongs.size, 0, limit)
                searchCache.put(cacheKey, page, TTL_SEARCH_MS)
                return Result.success(page)
            }
        }
        return Result.failure(primary.exceptionOrNull() ?: IllegalStateException("搜索失败"))
    }

    override suspend fun searchSuggest(keyword: String): Result<List<String>> {
        val key = keyword.trim()
        if (key.isEmpty()) return Result.success(emptyList())
        suggestCache.get(key)?.let { return Result.success(it) }
        return runCatchingIo {
            val list = api.searchSuggest(key)
            if (list.isNotEmpty()) suggestCache.put(key, list, TTL_SUGGEST_MS)
            list
        }
    }

    override suspend fun defaultSearchKeyword(): Result<String?> {
        defaultKeywordCache.get("default")?.let { return Result.success(it) }
        return runCatchingIo {
            api.defaultSearchKeyword()?.also { defaultKeywordCache.put("default", it, TTL_HOT_MS) }
        }
    }

    override suspend fun hotSearches(): Result<List<String>> {
        hotCache.get("hot")?.let { return Result.success(it) }
        return runCatchingIo {
            api.hotSearches().also { if (it.isNotEmpty()) hotCache.put("hot", it, TTL_HOT_MS) }
        }
    }

    override suspend fun playlistDetail(id: String): Result<PlaylistDetail> {
        playlistCache.get(id)?.let { return Result.success(it) }
        return runCatchingIo {
            api.playlistDetail(id).also { if (it.tracks.isNotEmpty()) playlistCache.put(id, it, TTL_PLAYLIST_MS) }
        }
    }

    override suspend fun resolveUrl(song: Song): Result<String> {
        if (song.source == Source.Local) {
            val uri = song.localUri
            return if (uri.isNullOrBlank()) Result.failure(IllegalStateException("本地文件地址无效"))
            else Result.success(uri)
        }
        val id = song.id

        // 1. 外链 302（最稳，免登录）
        runCatchingIo { api.outerUrl(id) }.getOrNull()?.let { return Result.success(it) }

        // 2. EAPI enhance/player/url/v1（带匿名会话，比旧第三方镜像稳）
        runCatchingIo { api.enhanceUrl(id) }.getOrNull()?.let { return Result.success(it) }

        // 3. 第三方镜像兜底
        mirror.url(id)?.let { return Result.success(it) }

        return Result.failure(IllegalStateException("无法获取播放地址，可能受版权或风控限制"))
    }

    override suspend fun lyrics(song: Song): Result<Lyrics> {
        if (song.source == Source.Local) return Result.success(Lyrics.Empty)
        val result = runCatchingIo {
            val (lrc, translation) = api.lyrics(song.id)
            val text = lrc.ifBlank { mirror.lyric(song.id).orEmpty() }
            LrcParser.parse(text, translation)
        }
        return result.fold(
            onSuccess = { Result.success(it) },
            onFailure = { Result.success(Lyrics.Empty) },
        )
    }

    // ── RecommendationSource ──

    override suspend fun searchArtist(name: String): ArtistSummary? {
        val key = name.trim()
        if (key.isEmpty()) return null
        return retryOrNull { api.searchArtists(key, 1).firstOrNull() }
    }

    override suspend fun artistAlbums(artistId: String): List<AlbumSummary> =
        retryOrEmpty { api.artistAlbums(artistId, 10) }

    override suspend fun albumSongs(albumId: String): List<Song> =
        retryOrEmpty { api.albumSongs(albumId) }

    override suspend fun artistTopSongs(artistId: String): List<Song> {
        artistTopCache.get(artistId)?.let { return it }
        return retryOrEmpty { api.artistTopSongs(artistId) }.also {
            if (it.isNotEmpty()) artistTopCache.put(artistId, it, TTL_RECOMMEND_MS)
        }
    }

    override suspend fun similarSongs(songId: String, limit: Int): List<Song> {
        val cacheKey = "$songId|$limit"
        similarCache.get(cacheKey)?.let { return it }
        return retryOrEmpty { api.similarSongs(songId, limit) }.also {
            if (it.isNotEmpty()) similarCache.put(cacheKey, it, TTL_RECOMMEND_MS)
        }
    }

    override suspend fun categoryPlaylists(category: String, limit: Int): List<PlaylistSummary> =
        retryOrEmpty { api.playlistList(category, limit) }

    override suspend fun hotSongs(limit: Int): List<Song> =
        retryOrEmpty { api.playlistDetail(SOARING_CHART_ID).tracks.take(limit) }

    fun clearMemoryCaches() {
        searchCache.clear()
        suggestCache.clear()
        playlistCache.clear()
        similarCache.clear()
        artistTopCache.clear()
        hotCache.clear()
        defaultKeywordCache.clear()
    }

    /** 网易云对高频请求偶发 -462 / 460：小退避重试一次，其余异常返回空。 */
    private suspend fun <T> retryOrEmpty(block: suspend () -> List<T>): List<T> {
        repeat(2) { attempt ->
            try {
                return block()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                if (attempt == 0) delay(240L)
            }
        }
        return emptyList()
    }

    private suspend fun <T> retryOrNull(block: suspend () -> T?): T? {
        repeat(2) { attempt ->
            try {
                return block()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                if (attempt == 0) delay(240L)
            }
        }
        return null
    }

    /** 搜索备选端点可能没有封面：批量补一次 song/detail。 */
    private suspend fun backfillCovers(page: SearchPage): SearchPage {
        val missing = page.items.filter { it.coverUrl == null }
        if (missing.isEmpty()) return page
        val details = runCatchingIo { api.songDetails(missing.map { it.id }) }.getOrNull() ?: return page
        val covers = details.associate { it.id to it.coverUrl }
        if (covers.isEmpty()) return page
        return page.copy(
            items = page.items.map { song ->
                val cover = song.coverUrl ?: covers[song.id]
                if (cover == null) song else song.copy(coverUrl = cover)
            },
        )
    }

    private companion object {
        const val SOARING_CHART_ID = "19723756"
        const val MAX_CHARTS = 8
        const val MAX_RECOMMEND = 8
        const val MAX_NEW_SONGS = 12
        const val MAX_HOT_SONGS = 20

        const val TTL_SEARCH_MS = 2 * 60 * 1000L
        const val TTL_SUGGEST_MS = 3 * 60 * 1000L
        const val TTL_PLAYLIST_MS = 5 * 60 * 1000L
        const val TTL_HOT_MS = 10 * 60 * 1000L
        const val TTL_RECOMMEND_MS = 10 * 60 * 1000L
    }
}
