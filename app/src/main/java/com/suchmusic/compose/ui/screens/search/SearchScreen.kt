package com.suchmusic.compose.ui.screens.search

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.haooz.nexioui.button.Button
import com.haooz.nexioui.button.ButtonDefaults
import com.haooz.nexioui.button.FlatTextButton
import com.haooz.nexioui.progressindicator.CircularProgressIndicator
import com.haooz.nexioui.searchbar.InputField
import com.haooz.nexioui.searchbar.SearchBar
import com.haooz.nexioui.smalltitle.SmallTitle
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.theme.NexioTheme
import com.suchmusic.compose.LocalAppContainer
import com.suchmusic.compose.data.model.Song
import com.suchmusic.compose.ui.components.LoadState
import com.suchmusic.compose.ui.components.LoadStateHost
import com.suchmusic.compose.ui.components.LocalPageBackdrop
import com.suchmusic.compose.ui.components.SongRow
import com.suchmusic.compose.ui.components.formatDuration
import com.suchmusic.compose.ui.nav.AppRoute
import com.suchmusic.compose.ui.nav.NavController

/**
 * 搜索页：搜索栏 + 历史/热搜 + 结果列表（触底续页，ARCH §10.2）。
 */
@Composable
fun SearchScreen(
    nav: NavController,
    padding: PaddingValues,
    bottomInset: Dp,
) {
    val container = LocalAppContainer.current
    val settings by container.settingsStore.state.collectAsState()
    val scope = rememberCoroutineScope()
    val state = remember { SearchState(container.repository, scope) }
    val backdrop = LocalPageBackdrop.current

    LaunchedEffect(Unit) { state.loadHotIfNeeded() }

    val play: (List<Song>, Int) -> Unit = { songs, index ->
        container.playerController.playQueue(songs, index)
        nav.push(AppRoute.Player)
    }

    Column(modifier = Modifier.fillMaxSize().padding(padding)) {
        SearchBar(
            inputField = {
                InputField(
                    query = state.query,
                    onQueryChange = { state.onQueryChanged(it) },
                    onSearch = {
                        state.onSubmit(it)
                        container.settingsStore.addSearchHistory(it)
                    },
                    expanded = false,
                    onExpandedChange = { },
                    label = "搜索歌曲、歌手",
                    backdrop = backdrop,
                )
            },
            onExpandedChange = { },
            expanded = false,
            backdrop = backdrop,
            backdropAlpha = 1f,
        )

        Box(modifier = Modifier.fillMaxSize()) {
            when (val phase = state.phase) {
                SearchPhase.Idle -> IdleContent(
                    history = settings.searchHistory,
                    hot = state.hot,
                    bottomInset = bottomInset,
                    onKeywordClick = {
                        state.onSubmit(it)
                        container.settingsStore.addSearchHistory(it)
                    },
                    onClearHistory = { container.settingsStore.clearSearchHistory() },
                    onRetryHot = { state.retryHot() },
                )

                SearchPhase.Loading -> LoadStateHost(
                    state = LoadState.Loading,
                    onRetry = { state.retry() },
                    modifier = Modifier.padding(top = 32.dp),
                ) { }

                is SearchPhase.Error -> LoadStateHost(
                    state = LoadState.Failure(phase.message),
                    onRetry = { state.retry() },
                    modifier = Modifier.padding(top = 32.dp),
                ) { }

                SearchPhase.Done -> if (state.items.isEmpty()) {
                    LoadStateHost(
                        state = LoadState.Success(emptyList<Song>()),
                        onRetry = { state.retry() },
                        modifier = Modifier.padding(top = 32.dp),
                        isEmpty = { true },
                        emptyText = "没找到相关歌曲",
                    ) { }
                } else {
                    ResultList(
                        state = state,
                        bottomInset = bottomInset,
                        onPlay = play,
                    )
                }
            }
        }
    }
}

@Composable
private fun IdleContent(
    history: List<String>,
    hot: LoadState<List<String>>,
    bottomInset: Dp,
    onKeywordClick: (String) -> Unit,
    onClearHistory: () -> Unit,
    onRetryHot: () -> Unit,
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = bottomInset),
    ) {
        if (history.isNotEmpty()) {
            item(key = "history-title") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.weight(1f)) { SmallTitle("最近搜索") }
                    FlatTextButton(
                        text = "清空",
                        onClick = onClearHistory,
                        colors = ButtonDefaults.textButtonColors(),
                    )
                }
            }
            item(key = "history") {
                LazyRow(
                    modifier = Modifier.fillMaxWidth(),
                    contentPadding = PaddingValues(horizontal = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(history, key = { "history-$it" }) { keyword ->
                        KeywordChip(text = keyword, onClick = { onKeywordClick(keyword) })
                    }
                }
            }
        }

        item(key = "hot-title") { SmallTitle("热门搜索") }
        item(key = "hot") {
            LoadStateHost(
                state = hot,
                onRetry = onRetryHot,
                isEmpty = { it.isEmpty() },
                emptyText = "暂时没有热搜",
            ) { words ->
                LazyRow(
                    modifier = Modifier.fillMaxWidth(),
                    contentPadding = PaddingValues(horizontal = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(words, key = { "hot-$it" }) { keyword ->
                        KeywordChip(text = keyword, onClick = { onKeywordClick(keyword) })
                    }
                }
            }
        }
    }
}

@Composable
private fun KeywordChip(text: String, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        colors = ButtonDefaults.buttonColors(),
        insideMargin = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
    ) {
        NexioText(text = text, style = NexioTheme.textStyles.footnote1)
    }
}

@Composable
private fun ResultList(
    state: SearchState,
    bottomInset: Dp,
    onPlay: (List<Song>, Int) -> Unit,
) {
    val listState = rememberLazyListState()

    // 触底续页：看倒数第 4 条是否已进入可见区
    LaunchedEffect(listState, state) {
        snapshotFlow { listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: -1 }
            .collect { last ->
                if (last >= state.items.lastIndex - 3) state.loadMore()
            }
    }

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = bottomInset),
    ) {
        itemsIndexed(state.items, key = { _, song -> song.key }) { index, song ->
            SongRow(
                song = song,
                onClick = { onPlay(state.items, index) },
                trailingText = formatDuration(song.durationMs),
            )
        }
        item(key = "paging-footer") {
            Box(
                modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp),
                contentAlignment = Alignment.Center,
            ) {
                when {
                    state.loadingMore -> CircularProgressIndicator(
                        progress = null,
                        size = 20.dp,
                        strokeWidth = 2.dp,
                    )

                    state.hasMore -> NexioText(
                        text = "继续上滑，加载更多",
                        style = NexioTheme.textStyles.footnote1,
                        color = NexioTheme.colorScheme.onSurfaceVariantSummary,
                    )

                    else -> NexioText(
                        text = "已显示全部 ${state.items.size} 首",
                        style = NexioTheme.textStyles.footnote1,
                        color = NexioTheme.colorScheme.onSurfaceVariantSummary,
                    )
                }
            }
        }
    }
}
