package com.suchmusic.compose.data.repo

import com.suchmusic.compose.model.AlbumSummary
import com.suchmusic.compose.model.ArtistSummary
import com.suchmusic.compose.model.PlaylistDetail
import com.suchmusic.compose.model.PlaylistSummary
import com.suchmusic.compose.model.Song

/**
 * 「猜你想听」额外需要的发现能力（网易云公开接口）。
 *
 * 与 [MusicRepository] 分开，避免首页 / 播放 / 单测的假仓储被迫实现一堆无关方法。
 */
interface RecommendationSource {
    suspend fun searchArtist(name: String): ArtistSummary?

    suspend fun artistAlbums(artistId: String): List<AlbumSummary>

    suspend fun albumSongs(albumId: String): List<Song>

    suspend fun categoryPlaylists(category: String, limit: Int): List<PlaylistSummary>

    suspend fun playlistDetail(id: String): Result<PlaylistDetail>

    suspend fun hotSongs(limit: Int): List<Song>
}
