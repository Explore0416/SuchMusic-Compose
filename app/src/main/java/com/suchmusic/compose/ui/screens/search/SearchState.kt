package com.suchmusic.compose.ui.screens.search

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.suchmusic.compose.data.model.Song
import com.suchmusic.compose.data.repo.MusicRepository
import com.suchmusic.compose.ui.components.LoadState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** 搜索页阶段：Idle 显示历史与热搜，其余显示结果区。 */
sealed interface SearchPhase {
    data object Idle : SearchPhase
    data object Loading : SearchPhase
    data class Error(val message: String) : SearchPhase
    data object Done : SearchPhase
}

/**
 * 搜索状态 holder：350ms 防抖 → 首屏 20 条 → 触底续 20（ARCH §10.2）。
 *
 * 去重靠 `seen`（`song.key`）；分页 offset 直接用 `items.size` —— 去重后条数变了也不会跳页。
 */
class SearchState(
    private val repo: MusicRepository,
    private val scope: CoroutineScope,
) {
    var query: String by mutableStateOf("")
        private set

    var items: List<Song> by mutableStateOf(emptyList())
        private set

    var phase: SearchPhase by mutableStateOf(SearchPhase.Idle)
        private set

    var hasMore: Boolean by mutableStateOf(false)
        private set

    var loadingMore: Boolean by mutableStateOf(false)
        private set

    var hot: LoadState<List<String>> by mutableStateOf(LoadState.Loading)
        private set

    private var keyword: String = ""
    private val seen = mutableSetOf<String>()
    private var debounceJob: Job? = null
    private var pageJob: Job? = null
    private var hotStarted: Boolean = false

    fun onQueryChanged(value: String) {
        if (query == value) return
        query = value
        debounceJob?.cancel()
        val trimmed = value.trim()
        if (trimmed.isEmpty()) {
            reset()
            return
        }
        debounceJob = scope.launch {
            delay(DEBOUNCE_MS)
            start(trimmed)
        }
    }

    /** 回车 / 点搜索词：立刻查，不等防抖。 */
    fun onSubmit(value: String) {
        query = value
        debounceJob?.cancel()
        val trimmed = value.trim()
        if (trimmed.isEmpty()) {
            reset()
            return
        }
        start(trimmed)
    }

    fun retry() {
        if (keyword.isNotEmpty()) start(keyword)
    }

    /** 触底追加。自身做幂等：正在加载 / 没有更多 / 还没成功首屏都不会发请求。 */
    fun loadMore() {
        if (loadingMore || !hasMore || phase != SearchPhase.Done) return
        loadingMore = true
        request(keyword, offset = items.size, first = false)
    }

    fun loadHotIfNeeded() {
        if (hotStarted) return
        hotStarted = true
        scope.launch {
            repo.hotSearches().fold(
                onSuccess = { hot = LoadState.Success(it) },
                onFailure = { hot = LoadState.Failure(it.message ?: "热搜加载失败") },
            )
        }
    }

    fun retryHot() {
        hot = LoadState.Loading
        scope.launch {
            repo.hotSearches().fold(
                onSuccess = { hot = LoadState.Success(it) },
                onFailure = { hot = LoadState.Failure(it.message ?: "热搜加载失败") },
            )
        }
    }

    private fun reset() {
        debounceJob?.cancel()
        pageJob?.cancel()
        keyword = ""
        items = emptyList()
        seen.clear()
        hasMore = false
        loadingMore = false
        phase = SearchPhase.Idle
    }

    private fun start(newKeyword: String) {
        pageJob?.cancel()
        keyword = newKeyword
        items = emptyList()
        seen.clear()
        hasMore = false
        loadingMore = false
        phase = SearchPhase.Loading
        request(newKeyword, offset = 0, first = true)
    }

    private fun request(q: String, offset: Int, first: Boolean) {
        pageJob = scope.launch {
            repo.search(q, offset, PAGE_SIZE).fold(
                onSuccess = { page ->
                    if (q != keyword) return@launch
                    val fresh = page.items.filter { seen.add(it.key) }
                    items = if (first) fresh else items + fresh
                    // 一页全是重复项时也停手，避免无限续页
                    hasMore = page.hasMore && fresh.isNotEmpty()
                    loadingMore = false
                    phase = SearchPhase.Done
                },
                onFailure = { error ->
                    if (q != keyword) return@launch
                    loadingMore = false
                    if (first) {
                        phase = SearchPhase.Error(error.message ?: "搜索失败")
                    } else {
                        // 追加失败：已拿到的结果照常显示，只是不再续页
                        hasMore = false
                        phase = SearchPhase.Done
                    }
                },
            )
        }
    }

    companion object {
        const val PAGE_SIZE = 20
        const val DEBOUNCE_MS = 350L
    }
}
