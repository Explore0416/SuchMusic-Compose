package com.suchmusic.compose.ui.screens.search

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.haooz.nexioui.basiccomponent.BasicComponent
import com.haooz.nexioui.card.Card
import com.haooz.nexioui.card.PressFeedbackType
import com.haooz.nexioui.icon.NexioIcons
import com.haooz.nexioui.icon.extended.Search
import com.haooz.nexioui.searchbar.InputField
import com.haooz.nexioui.searchbar.SearchBar
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.theme.NexioTheme
import com.suchmusic.compose.core.Loadable
import com.suchmusic.compose.model.Song
import com.suchmusic.compose.ui.components.EmptyState
import com.suchmusic.compose.ui.components.ErrorState
import com.suchmusic.compose.ui.components.InlineError
import com.suchmusic.compose.ui.components.LoadingState
import com.suchmusic.compose.ui.components.SectionHeader
import com.suchmusic.compose.ui.components.SongRow
import com.suchmusic.compose.ui.theme.LocalGraph

/**
 * 搜索页：搜索栏 +（历史/热搜）空闲态 + 结果分页列表。
 */
@Composable
fun SearchScreen(
    state: SearchState,
    onOpenPlayer: () -> Unit,
    padding: PaddingValues,
    bottomInset: Dp,
) {
    val graph = LocalGraph.current
    val library by graph.libraryStore.state.collectAsState()
    val likedKeys = remember(library.liked) { library.liked.mapTo(HashSet()) { it.key } }

    val currentSource by graph.musicRouter.currentSource.collectAsState()
    LaunchedEffect(currentSource) { state.syncSource(currentSource.id) }

    Column(modifier = Modifier.fillMaxSize().padding(padding)) {
        SearchBar(
            inputField = {
                InputField(
                    query = state.query,
                    onQueryChange = { state.onQueryChange(it) },
                    onSearch = { state.submit(it) },
                    expanded = false,
                    onExpandedChange = {},
                    label = "搜索歌曲、歌手、歌单",
                    // 搜索页位于主壳录制层内：不能用会被采样的玻璃，避免自采样（用实色）
                    backdrop = null,
                )
            },
            onExpandedChange = {},
            expanded = false,
            backdrop = null,
            backdropAlpha = 1f,
        )

        Box(modifier = Modifier.fillMaxSize()) {
            when {
                state.searchedKeyword.isEmpty() -> IdleContent(
                    state = state,
                    history = library.searchHistory,
                    bottomInset = bottomInset,
                    onKeywordClick = { state.submit(it) },
                    onClearHistory = { graph.libraryStore.clearSearchHistory() },
                )

                state.loading -> LoadingState(
                    modifier = Modifier.padding(top = 24.dp),
                    text = "正在搜索…",
                )

                state.error != null -> ErrorState(
                    message = state.error.orEmpty(),
                    onRetry = { state.retry() },
                    modifier = Modifier.padding(top = 16.dp),
                )

                state.results.isEmpty() -> EmptyState(
                    icon = NexioIcons.Search,
                    title = "没有找到「${state.searchedKeyword}」",
                    subtitle = "换个关键词试试，或检查网络连接",
                    modifier = Modifier.padding(top = 16.dp),
                )

                else -> ResultList(
                    state = state,
                    likedKeys = likedKeys,
                    bottomInset = bottomInset,
                    onPlay = { songs, index ->
                        graph.playerController.playQueue(songs, index)
                        onOpenPlayer()
                    },
                    onToggleLike = { graph.libraryStore.toggleLike(it) },
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun IdleContent(
    state: SearchState,
    history: List<String>,
    bottomInset: Dp,
    onKeywordClick: (String) -> Unit,
    onClearHistory: () -> Unit,
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = bottomInset + 8.dp),
    ) {
        if (history.isNotEmpty()) {
            item(key = "history-title") {
                SectionHeader(
                    title = "搜索历史",
                    actionText = "清空",
                    onActionClick = onClearHistory,
                )
            }
            item(key = "history-chips") {
                FlowRow(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    history.forEach { keyword ->
                        Card(
                            onClick = { onKeywordClick(keyword) },
                            pressFeedbackType = PressFeedbackType.Sink,
                            cornerRadius = 18.dp,
                            insideMargin = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                            colors = com.haooz.nexioui.card.CardDefaults.defaultColors(
                                color = NexioTheme.colorScheme.surfaceContainerHigh,
                            ),
                        ) {
                            NexioText(
                                text = keyword,
                                style = NexioTheme.textStyles.body2,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
        }

        item(key = "hot-title") {
            SectionHeader(title = "热门搜索", subtitle = "大家都在听")
        }

        when (val hot = state.hot) {
            Loadable.Idle, Loadable.Loading -> item(key = "hot-loading") {
                LoadingState(compact = true, text = "正在获取热搜…")
            }

            is Loadable.Failed -> item(key = "hot-error") {
                InlineError(message = hot.message, onRetry = { state.loadHot() })
            }

            is Loadable.Ready -> itemsIndexed(
                items = hot.value.take(10),
                key = { index, word -> "hot-$index-$word" },
            ) { index, word ->
                BasicComponent(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                    onClick = { onKeywordClick(word) },
                    onClickLabel = "搜索 $word",
                    insideMargin = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(modifier = Modifier.width(30.dp)) {
                            NexioText(
                                text = (index + 1).toString(),
                                style = NexioTheme.textStyles.headline2.copy(fontWeight = FontWeight.Bold),
                                color = if (index < 3) {
                                    NexioTheme.colorScheme.primary
                                } else {
                                    NexioTheme.colorScheme.onSurfaceVariantSummary
                                },
                            )
                        }
                        NexioText(
                            text = word,
                            style = NexioTheme.textStyles.body1,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ResultList(
    state: SearchState,
    likedKeys: Set<String>,
    bottomInset: Dp,
    onPlay: (List<Song>, Int) -> Unit,
    onToggleLike: (Song) -> Unit,
) {
    val listState = rememberLazyListState()

    // 触底前 4 项自动续页
    val shouldLoadMore by remember(state) {
        derivedStateOf {
            val lastVisible = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            lastVisible >= state.results.size - 4
        }
    }
    LaunchedEffect(shouldLoadMore, state.hasMore, state.results.size) {
        if (shouldLoadMore && state.hasMore) state.loadMore()
    }

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = 4.dp, bottom = bottomInset + 8.dp),
    ) {
        item(key = "result-header") {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                NexioText(
                    text = "搜索结果",
                    style = NexioTheme.textStyles.title4.copy(fontWeight = FontWeight.SemiBold),
                    modifier = Modifier.weight(1f),
                )
                NexioText(
                    text = "约 ${maxOf(state.total, state.results.size)} 首",
                    style = NexioTheme.textStyles.footnote1,
                    color = NexioTheme.colorScheme.onSurfaceVariantSummary,
                )
            }
        }

        itemsIndexed(
            items = state.results,
            key = { _, song -> song.key },
            contentType = { _, _ -> "song" },
        ) { index, song ->
            SongRow(
                song = song,
                onClick = { onPlay(state.results, index) },
                isLiked = song.key in likedKeys,
                onToggleLike = { onToggleLike(song) },
            )
        }

        item(key = "result-footer") {
            val loadMoreError = state.loadMoreError
            when {
                state.loadingMore -> LoadingState(compact = true, text = "正在加载更多…")
                loadMoreError != null -> InlineError(
                    message = loadMoreError,
                    onRetry = { state.retryLoadMore() },
                )

                !state.hasMore -> {
                    NexioText(
                        text = "没有更多了 · 共 ${state.results.size} 首",
                        style = NexioTheme.textStyles.footnote1,
                        color = NexioTheme.colorScheme.onSurfaceVariantSummary,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().padding(vertical = 20.dp),
                    )
                }

                else -> Spacer(Modifier.padding(vertical = 12.dp))
            }
        }
    }
}
