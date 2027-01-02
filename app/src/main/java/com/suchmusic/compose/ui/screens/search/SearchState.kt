package com.suchmusic.compose.ui.screens.search

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.suchmusic.compose.core.Loadable
import com.suchmusic.compose.data.repo.MusicRepository
import com.suchmusic.compose.data.store.LibraryStore
import com.suchmusic.compose.model.Song
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * 搜索页状态：历史 / 热搜 / 250ms 防抖实时搜索联想 / 分页结果（20 条一页，触底自动续页，按 key 去重）。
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
    var suggestions by mutableStateOf<List<String>>(emptyList())
        private set
    var defaultKeyword by mutableStateOf<String?>(null)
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
    private var suggestJob: Job? = null
    private var loadedSourceId: String? = null

    fun syncSource(sourceId: String) {
        if (loadedSourceId == sourceId) {
            loadHotIfNeeded()
            return
        }
        loadedSourceId = sourceId
        hot = Loadable.Idle
        suggestions = emptyList()
        loadHot()
        loadDefaultKeyword()
        if (searchedKeyword.isNotBlank()) {
            submit(searchedKeyword)
        } else if (query.isNotBlank()) {
            scheduleSuggest(query)
        }
    }

    fun loadHotIfNeeded() {
        if (hot is Loadable.Idle) loadHot()
        if (defaultKeyword == null) loadDefaultKeyword()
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

    private fun loadDefaultKeyword() {
        scope.launch {
            repo.defaultSearchKeyword().onSuccess { kw ->
                if (!kw.isNullOrBlank()) defaultKeyword = kw
            }
        }
    }

    fun onQueryChange(value: String) {
        query = value
        val trimmed = value.trim()
        if (trimmed.isEmpty()) {
            suggestJob?.cancel()
            suggestions = emptyList()
            if (searchedKeyword.isNotEmpty()) clearSearch()
            return
        }
        // 编辑关键词期间若与已搜索词不同，拉取实时搜索建议
        if (trimmed != searchedKeyword) {
            searchedKeyword = ""
            scheduleSuggest(trimmed)
        }
    }

    private fun scheduleSuggest(keyword: String) {
        suggestJob?.cancel()
        suggestJob = scope.launch {
            delay(220L)
            val result = repo.searchSuggest(keyword).getOrDefault(emptyList())
            if (query.trim() == keyword && searchedKeyword.isEmpty()) {
                suggestions = result.take(8)
            }
        }
    }

    fun submit(keyword: String = query) {
        val key = keyword.trim().ifEmpty { defaultKeyword.orEmpty().trim() }
        if (key.isEmpty()) return
        suggestJob?.cancel()
        suggestions = emptyList()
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
        suggestJob?.cancel()
        query = ""
        searchedKeyword = ""
        suggestions = emptyList()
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
