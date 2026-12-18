package com.suchmusic.compose.data.repo

import com.suchmusic.compose.data.model.Lyrics
import com.suchmusic.compose.data.model.PlaylistDetail
import com.suchmusic.compose.data.model.PlaylistSummary
import com.suchmusic.compose.data.model.SearchPage
import com.suchmusic.compose.data.model.Song

/**
 * 音乐数据总入口。所有方法都不抛异常，失败走 `Result.failure`。
 */
interface MusicRepository {
    suspend fun search(keyword: String, offset: Int, limit: Int = 20): Result<SearchPage>

    suspend fun hotSearches(): Result<List<String>>

    /** 首页"榜单"区块 */
    suspend fun topLists(limit: Int = 8): Result<List<PlaylistSummary>>

    /** 首页"热歌"区块：飙升榜前 N */
    suspend fun hotSongs(limit: Int = 20): Result<List<Song>>

    suspend fun playlistDetail(id: String): Result<PlaylistDetail>

    suspend fun songDetail(id: String): Result<Song?>

    /** 取可播放直链：outer → 镜像 → enhance，全失败返回 Result.failure */
    suspend fun resolvePlayUrl(song: Song): Result<String>

    suspend fun lyrics(song: Song): Result<Lyrics>
}
