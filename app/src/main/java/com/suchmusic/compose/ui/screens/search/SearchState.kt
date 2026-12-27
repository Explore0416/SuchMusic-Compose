package com.suchmusic.compose.ui.screens.search

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.suchmusic.compose.core.Loadable
import com.suchmusic.compose.data.repo.MusicRepository
import com.suchmusic.compose.data.store.LibraryStore
import com.suchmusic.compose.model.Song
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * 搜索页状态：历史/热搜空闲态 + 结果分页（20 条一页，触底自动续页，按 key 去重）。
 */
class SearchState(
    private val repo: MusicRepository,
    private val scope: CoroutineScope,
    private val library: LibraryStore,
) {
    var query by mutableStateOf("")
        private set
    var searchedKeyword by mutableStateOf("")
        private set
    var results by mutableStateOf<List<Song>>(emptyList())
        private set
    var total by mutableStateOf(0)
        private set
    var loading by mutableStateOf(false)
        private set
    var loadingMore by mutableStateOf(false)
        private set
    var loadMoreError by mutableStateOf<String?>(null)
        private set
    var error by mutableStateOf<String?>(null)
        private set
    var hot by mutableStateOf<Loadable<List<String>>>(Loadable.Idle)
        private set

    var hasMore by mutableStateOf(false)
        private set

    private var nextOffset = 0
    private var token = 0

    private var loadedSourceId: String? = null

    fun syncSource(sourceId: String) {
        if (loadedSourceId == sourceId) {
            loadHotIfNeeded()
            return
        }
        loadedSourceId = sourceId
        hot = Loadable.Idle
        loadHot()
        if (query.isNotBlank()) submit(query)
    }

    fun loadHotIfNeeded() {
        if (hot is Loadable.Idle) loadHot()
    }

    fun loadHot() {
        hot = Loadable.Loading
        scope.launch {
            repo.hotSearches().fold(
                onSuccess = { hot = Loadable.Ready(it) },
                onFailure = { hot = Loadable.Failed(it.message ?: "热搜加载失败") },
            )
        }
    }

    fun onQueryChange(value: String) {
        query = value
        if (value.isBlank() && searchedKeyword.isNotEmpty()) {
            clearSearch()
        }
    }

    fun submit(keyword: String = query) {
        val key = keyword.trim()
        if (key.isEmpty()) return
        query = key
        library.addSearchHistory(key)

        val currentToken = ++token
        searchedKeyword = key
        results = emptyList()
        total = 0
        nextOffset = 0
        hasMore = false
        error = null
        loadMoreError = null
        loadingMore = false
        loading = true

        scope.launch {
            val response = repo.search(key, 0, PAGE_SIZE)
            if (currentToken != token) return@launch
            loading = false
            response.fold(
                onSuccess = { page ->
                    val distinct = page.items.distinctBy { it.key }
                    results = distinct
                    total = maxOf(page.total, distinct.size)
                    nextOffset = page.offset + page.items.size
                    hasMore = page.hasMore && page.items.isNotEmpty()
                },
                onFailure = { error = it.message ?: "搜索失败，请检查网络" },
            )
        }
    }

    fun loadMore() {
        if (loading || loadingMore || !hasMore || searchedKeyword.isEmpty()) return
        val currentToken = token
        val key = searchedKeyword
        loadingMore = true
        loadMoreError = null
        scope.launch {
            val response = repo.search(key, nextOffset, PAGE_SIZE)
            if (currentToken != token) return@launch
            loadingMore = false
            response.fold(
                onSuccess = { page ->
                    val seen = results.mapTo(HashSet()) { it.key }
                    val fresh = page.items.filter { seen.add(it.key) }
                    if (fresh.isNotEmpty()) results = results + fresh
                    nextOffset = page.offset + page.items.size
                    hasMore = page.hasMore && page.items.isNotEmpty() && fresh.isNotEmpty()
                    total = maxOf(total, results.size)
                },
                onFailure = { loadMoreError = it.message ?: "加载更多失败" },
            )
        }
    }

    fun retryLoadMore() {
        loadMoreError = null
        loadingMore = false
        loadMore()
    }

    fun retry() {
        if (searchedKeyword.isNotEmpty()) submit(searchedKeyword)
    }

    fun clearSearch() {
        token++
        query = ""
        searchedKeyword = ""
        results = emptyList()
        total = 0
        nextOffset = 0
        hasMore = false
        loading = false
        loadingMore = false
        loadMoreError = null
        error = null
    }

    companion object {
        const val PAGE_SIZE = 20
    }
}
