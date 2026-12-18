package com.suchmusic.compose.data.repo

import com.suchmusic.compose.model.HomeData
import com.suchmusic.compose.model.Lyrics
import com.suchmusic.compose.model.PlaylistDetail
import com.suchmusic.compose.model.SearchPage
import com.suchmusic.compose.model.Song

/**
 * 音乐数据总入口：所有方法都不抛异常，失败走 `Result.failure`。
 */
interface MusicRepository {
    /** 首页四个区块并行拉取；单块失败只影响该区块。 */
    suspend fun home(): HomeData

    suspend fun search(keyword: String, offset: Int, limit: Int = 20): Result<SearchPage>

    suspend fun hotSearches(): Result<List<String>>

    suspend fun playlistDetail(id: String): Result<PlaylistDetail>

    /** 解析可播放地址：在线走 外链 → 镜像 → enhance；本地直接返回 content URI。 */
    suspend fun resolveUrl(song: Song): Result<String>

    /** 歌词：在线取接口 + 翻译；本地 / 纯音乐返回 [Lyrics.Empty]。 */
    suspend fun lyrics(song: Song): Result<Lyrics>
}
