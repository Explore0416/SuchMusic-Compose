package com.suchmusic.compose.ui.screens.home

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.suchmusic.compose.data.model.PlaylistSummary
import com.suchmusic.compose.data.model.Song
import com.suchmusic.compose.data.repo.MusicRepository
import com.suchmusic.compose.ui.components.LoadState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * 首页状态 holder（ARCH §13.7：页面状态用 `remember { XxxState(scope, repo) }` 持有）。
 *
 * 两个区块各自独立成败：一个失败不该把另一个拖成空页面。
 */
class HomeState(
    private val repo: MusicRepository,
    private val scope: CoroutineScope,
) {
    var hotSongs: LoadState<List<Song>> by mutableStateOf(LoadState.Loading)
        private set

    var topLists: LoadState<List<PlaylistSummary>> by mutableStateOf(LoadState.Loading)
        private set

    private var started: Boolean = false

    /** 首帧拉一次；从别的 tab 切回来不重复请求。 */
    fun loadIfNeeded() {
        if (started) return
        started = true
        refresh()
    }

    /** 重新拉两个区块（失败重试 / 用户主动刷新）。 */
    fun refresh() {
        hotSongs = LoadState.Loading
        topLists = LoadState.Loading

        scope.launch {
            repo.hotSongs(HOT_SONG_LIMIT).fold(
                onSuccess = { hotSongs = LoadState.Success(it) },
                onFailure = { hotSongs = LoadState.Failure(it.message ?: "热歌加载失败") },
            )
        }
        scope.launch {
            repo.topLists(TOP_LIST_LIMIT).fold(
                onSuccess = { topLists = LoadState.Success(it) },
                onFailure = { topLists = LoadState.Failure(it.message ?: "榜单加载失败") },
            )
        }
    }

    private companion object {
        const val HOT_SONG_LIMIT = 20
        const val TOP_LIST_LIMIT = 8
    }
}
