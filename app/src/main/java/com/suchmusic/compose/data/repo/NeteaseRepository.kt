package com.suchmusic.compose.data.repo

import com.suchmusic.compose.core.runCatchingIo
import com.suchmusic.compose.data.net.GdStudioApi
import com.suchmusic.compose.data.net.NeteaseApi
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
 * 网易云仓储：主接口 + 镜像兜底，全部异常收敛为 `Result`。
 */
class NeteaseRepository(
    private val api: NeteaseApi,
    private val mirror: GdStudioApi,
) : MusicRepository, RecommendationSource {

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

        val primary = runCatchingIo { api.search(key, offset, limit) }
        primary.getOrNull()?.let { page ->
            return Result.success(backfillCovers(page))
        }
        // 主接口整体不可用：镜像只支持第一页
        if (offset == 0) {
            val mirrorSongs = mirror.search(key)
            if (mirrorSongs.isNotEmpty()) {
                return Result.success(SearchPage(mirrorSongs, mirrorSongs.size, 0, limit))
            }
        }
        return Result.failure(primary.exceptionOrNull() ?: IllegalStateException("搜索失败"))
    }

    override suspend fun hotSearches(): Result<List<String>> = runCatchingIo { api.hotSearches() }

    override suspend fun playlistDetail(id: String): Result<PlaylistDetail> = runCatchingIo {
        api.playlistDetail(id)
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

        // 2. 镜像
        mirror.url(id)?.let { return Result.success(it) }

        // 3. enhance（多数情况需要登录态，放最后）
        val enhance = runCatchingIo { api.enhanceUrl(id) }
        enhance.getOrNull()?.let { return Result.success(it) }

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

    override suspend fun categoryPlaylists(category: String, limit: Int): List<PlaylistSummary> =
        retryOrEmpty { api.playlistList(category, limit) }

    override suspend fun hotSongs(limit: Int): List<Song> =
        retryOrEmpty { api.playlistDetail(SOARING_CHART_ID).tracks.take(limit) }

    /** 网易云对高频请求偶发 -462 / 460：小退避重试一次，其余异常返回空。 */
    private suspend fun <T> retryOrEmpty(block: suspend () -> List<T>): List<T> {
        repeat(2) { attempt ->
            try {
                return block()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (attempt == 0) delay(280L)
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
            } catch (e: Exception) {
                if (attempt == 0) delay(280L)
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
        const val MAX_RECOMMEND = 6
        const val MAX_NEW_SONGS = 12
        const val MAX_HOT_SONGS = 20
    }
}
