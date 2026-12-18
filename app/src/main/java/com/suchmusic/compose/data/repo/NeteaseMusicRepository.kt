package com.suchmusic.compose.data.repo

import android.util.Log
import com.suchmusic.compose.data.api.GdStudioApi
import com.suchmusic.compose.data.api.NeteaseApi
import com.suchmusic.compose.data.model.Lyrics
import com.suchmusic.compose.data.model.PlaylistDetail
import com.suchmusic.compose.data.model.PlaylistSummary
import com.suchmusic.compose.data.model.SearchPage
import com.suchmusic.compose.data.model.Song
import com.suchmusic.compose.data.model.SongSource
import com.suchmusic.compose.lyrics.LrcParser
import kotlin.coroutines.cancellation.CancellationException

/**
 * 网易云仓储实现：主端点 → 降级链路，全部异常收敛成 `Result`。
 *
 * @param mirror 取链/歌词/搜索的镜像兜底
 * @param lyricsRepo 歌词仓储（与歌词搜索弹层共用同一份缓存）
 */
class NeteaseMusicRepository(
    private val api: NeteaseApi,
    private val mirror: GdStudioApi,
    val lyricsRepo: LyricsRepository = LyricsRepository(api, mirror),
) : MusicRepository {

    override suspend fun search(keyword: String, offset: Int, limit: Int): Result<SearchPage> {
        val key = keyword.trim()
        if (key.isEmpty()) return Result.success(SearchPage(emptyList(), 0, offset, limit))

        val primary = runCatchingCancellable { api.search(key, offset, limit) }
        primary.getOrNull()?.let { page ->
            return Result.success(backfillCovers(page))
        }

        // 主端点整个挂了（含 -462）：镜像搜索只支持首页
        if (offset == 0) {
            val fallback = runCatchingCancellable { mirror.search(key) }
            fallback.getOrNull()?.let { songs ->
                if (songs.isNotEmpty()) {
                    return Result.success(SearchPage(songs, songs.size, 0, limit))
                }
            }
        }
        Log.w(TAG, "search failed for '$key'", primary.exceptionOrNull())
        return Result.failure(primary.exceptionOrNull() ?: IllegalStateException("搜索失败"))
    }

    override suspend fun hotSearches(): Result<List<String>> = runCatchingCancellable {
        api.hotSearches()
    }

    override suspend fun topLists(limit: Int): Result<List<PlaylistSummary>> = runCatchingCancellable {
        api.topLists().take(limit)
    }

    override suspend fun hotSongs(limit: Int): Result<List<Song>> = runCatchingCancellable {
        api.playlistDetail(SOARING_LIST_ID).tracks.take(limit)
    }

    override suspend fun playlistDetail(id: String): Result<PlaylistDetail> = runCatchingCancellable {
        api.playlistDetail(id)
    }

    override suspend fun songDetail(id: String): Result<Song?> = runCatchingCancellable {
        api.songDetails(listOf(id)).firstOrNull()
    }

    override suspend fun resolvePlayUrl(song: Song): Result<String> {
        val id = song.id
        val attempts = mutableListOf<String>()

        // A: /song/media/outer/url 的 302 Location（最稳）
        outerAttempt(id)?.let { url ->
            if (isPlayable(url)) return Result.success(url)
            attempts += "outer 返回空/404"
        }

        // C: 镜像兜底
        runCatchingCancellable { mirror.url(id) }.getOrNull()?.let { url ->
            if (isPlayable(url)) return Result.success(url)
            attempts += "镜像返回不可播地址"
        }

        // B: enhance（需要登录态，放最后）
        val enhance = runCatchingCancellable { api.enhanceUrl(id) }
        enhance.getOrNull()?.let { url ->
            if (isPlayable(url)) return Result.success(url)
            attempts += "enhance 无权限"
        }
        enhance.exceptionOrNull()?.let { attempts += (it.message ?: "enhance 失败") }

        Log.w(TAG, "resolvePlayUrl failed for ${song.key}: ${attempts.joinToString("; ")}")
        return Result.failure(IllegalStateException("无法获取播放地址"))
    }

    override suspend fun lyrics(song: Song): Result<Lyrics> = lyricsRepo.fetch(song)

    /** outer 取链：任何异常都只当"这条路不通"。 */
    private suspend fun outerAttempt(id: String): String? =
        runCatchingCancellable { api.outerUrl(id) }.getOrNull()

    /**
     * 只接受音频地址：外链失败时网易云会 302 到 `music.163.com/404`。
     */
    private fun isPlayable(url: String): Boolean {
        if (!url.startsWith("http")) return false
        if (url.contains("/404")) return false
        return true
    }

    /** 搜索备选端点没有封面：批量补一次 song/detail。 */
    private suspend fun backfillCovers(page: SearchPage): SearchPage {
        val missing = page.items.filter { it.coverUrl == null }
        if (missing.isEmpty()) return page
        val details = runCatchingCancellable { api.songDetails(missing.map { it.id }) }.getOrNull()
            ?: return page
        val covers = details.associate { it.id to it.coverUrl }
        if (covers.isEmpty()) return page
        return page.copy(
            items = page.items.map { song ->
                val cover = song.coverUrl ?: covers[song.id]
                if (cover == null) song else song.copy(coverUrl = cover)
            },
        )
    }

    private suspend fun <T> runCatchingCancellable(block: suspend () -> T): Result<T> = try {
        Result.success(block())
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    companion object {
        private const val TAG = "SuchMusic"

        /** 飙升榜 id（实测 `/api/toplist` 含该榜单）。 */
        const val SOARING_LIST_ID = "19723756"

        /** P0 只有网易云有实现。 */
        val defaultSource: SongSource = SongSource.Netease
    }
}
