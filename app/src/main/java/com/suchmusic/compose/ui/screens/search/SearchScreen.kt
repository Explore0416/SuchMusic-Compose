package com.suchmusic.compose.ui.screens.search

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.haooz.nexioui.basiccomponent.BasicComponent
import com.haooz.nexioui.divider.HorizontalDivider
import com.haooz.nexioui.icon.NexioIcons
import com.haooz.nexioui.icon.extended.Play
import com.haooz.nexioui.icon.extended.Search
import com.haooz.nexioui.overscroll.overScrollVertical
import com.haooz.nexioui.progressindicator.CircularProgressIndicator
import com.haooz.nexioui.scrolledge.scrollEdge
import com.haooz.nexioui.scrollhaptic.scrollEndHaptic
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.nexioui.topappbar.SharedScrollBehavior
import com.haooz.softglass.shape.ContinuousRoundedRectangle
import com.haooz.softglass.shape.continuousBackground
import com.haooz.softglass.shape.continuousBorder
import com.suchmusic.compose.core.Loadable
import com.suchmusic.compose.model.Song
import com.suchmusic.compose.ui.components.AppIcon
import com.suchmusic.compose.ui.components.EmptyState
import com.suchmusic.compose.ui.components.ErrorState
import com.suchmusic.compose.ui.components.LoadingState
import com.suchmusic.compose.ui.components.PageRecordOnChange
import com.suchmusic.compose.ui.components.SectionHeader
import com.suchmusic.compose.ui.components.SongRow
import com.suchmusic.compose.ui.theme.LocalGraph
import com.suchmusic.compose.ui.theme.SuchDesign

/**
 * 极净搜索发现画布（ChatGPT / Gemini 风格）：
 * - 顶栏由 MainShell 承载液态玻璃 SearchBar + 三音源 SegmentedControl
 * - 空态采用轻盈的流式胶囊云（最近搜索 + 鲜艳 Top 3 点亮的热搜标签云），摒弃厚重灰表格
 * - 实时输入联想浮层 + 通透瓷白/星夜结果列表 + 极光渐变「播放全部」胶囊
 */
@Composable
fun SearchScreen(
    state: SearchState,
    scrollBehavior: SharedScrollBehavior,
    onOpenPlayer: () -> Unit,
    onSongMore: (Song) -> Unit,
    topInset: Dp,
    bottomInset: Dp,
) {
    val graph = LocalGraph.current
    val library by graph.libraryStore.state.collectAsState()
    val currentSource by graph.musicRouter.currentSource.collectAsState()
    val playerState by graph.playerController.state.collectAsState()
    val likedKeys = remember(library.liked) { library.liked.mapTo(HashSet()) { it.key } }
    val playingKey = playerState.current?.key

    LaunchedEffect(currentSource) { state.syncSource(currentSource.id) }
    PageRecordOnChange(state.searchedKeyword, state.results.size, state.suggestions.size, state.loading)

    Box(modifier = Modifier.fillMaxSize()) {
        when {
            state.searchedKeyword.isEmpty() && state.suggestions.isNotEmpty() -> SuggestionList(
                suggestions = state.suggestions,
                scrollBehavior = scrollBehavior,
                topInset = topInset,
                bottomInset = bottomInset,
                onPick = { state.submit(it) },
            )

            state.searchedKeyword.isEmpty() -> IdleContent(
                state = state,
                history = library.searchHistory,
                scrollBehavior = scrollBehavior,
                topInset = topInset,
                bottomInset = bottomInset,
                onKeywordClick = { state.submit(it) },
                onClearHistory = { graph.libraryStore.clearSearchHistory() },
            )

            state.loading -> Box(
                modifier = Modifier.fillMaxSize().padding(top = topInset + 32.dp),
                contentAlignment = Alignment.TopCenter,
            ) {
                LoadingState(text = "正在 ${currentSource.label} 中检索…")
            }

            state.error != null -> Box(
                modifier = Modifier.fillMaxSize().padding(top = topInset + 20.dp),
                contentAlignment = Alignment.TopCenter,
            ) {
                ErrorState(message = state.error.orEmpty(), onRetry = { state.retry() })
            }

            state.results.isEmpty() -> Box(
                modifier = Modifier.fillMaxSize().padding(top = topInset + 20.dp),
                contentAlignment = Alignment.TopCenter,
            ) {
                EmptyState(
                    icon = NexioIcons.Search,
                    title = "没有找到「${state.searchedKeyword}」",
                    subtitle = "可以点上方切换其他音源，或换个关键词试试",
                )
            }

            else -> ResultList(
                state = state,
                likedKeys = likedKeys,
                playingKey = playingKey,
                scrollBehavior = scrollBehavior,
                topInset = topInset,
                bottomInset = bottomInset,
                onPlay = { songs, index ->
                    graph.playerController.playQueue(songs, index)
                },
                onPlayAllAndOpen = { songs ->
                    if (songs.isNotEmpty()) {
                        graph.playerController.playQueue(songs, 0)
                        onOpenPlayer()
                    }
                },
                onToggleLike = {
                    val liked = graph.libraryStore.toggleLike(it)
                    if (liked) graph.recommendationEngine.recordLike(it)
                },
                onSongMore = onSongMore,
            )
        }
    }
}

@Composable
private fun SuggestionList(
    suggestions: List<String>,
    scrollBehavior: SharedScrollBehavior,
    topInset: Dp,
    bottomInset: Dp,
    onPick: (String) -> Unit,
) {
    val listState = rememberLazyListState()
    val accent = NexioTheme.colorScheme.primary
    LazyColumn(
        state = listState,
        modifier = Modifier
            .fillMaxSize()
            .scrollEdge(listState, scrollBehavior)
            .overScrollVertical()
            .scrollEndHaptic(),
        contentPadding = PaddingValues(top = topInset + 10.dp, bottom = bottomInset),
    ) {
        item(key = "suggest-card") {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .continuousBackground(NexioTheme.colorScheme.surfaceContainer, 24.dp)
                    .continuousBorder(0.75.dp, SuchDesign.cardBorder(), 24.dp)
                    .padding(vertical = 6.dp),
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    suggestions.forEachIndexed { idx, word ->
                        BasicComponent(
                            onClick = { onPick(word) },
                            onClickLabel = "搜索 $word",
                            insideMargin = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                            startAction = {
                                Box(
                                    modifier = Modifier
                                        .size(30.dp)
                                        .continuousBackground(SuchDesign.bentoTint(accent), 11.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    AppIcon(
                                        icon = NexioIcons.Search,
                                        contentDescription = null,
                                        tint = accent,
                                        size = 15.dp,
                                    )
                                }
                            },
                        ) {
                            NexioText(
                                text = word,
                                style = NexioTheme.textStyles.body1.copy(fontWeight = FontWeight.Medium),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(start = 12.dp),
                            )
                        }
                        if (idx != suggestions.lastIndex) {
                            HorizontalDivider(modifier = Modifier.padding(horizontal = 18.dp))
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun IdleContent(
    state: SearchState,
    history: List<String>,
    scrollBehavior: SharedScrollBehavior,
    topInset: Dp,
    bottomInset: Dp,
    onKeywordClick: (String) -> Unit,
    onClearHistory: () -> Unit,
) {
    val listState = rememberLazyListState()
    val isDark = NexioTheme.isDark
    LazyColumn(
        state = listState,
        modifier = Modifier
            .fillMaxSize()
            .scrollEdge(listState, scrollBehavior)
            .overScrollVertical()
            .scrollEndHaptic(),
        contentPadding = PaddingValues(top = topInset + 6.dp, bottom = bottomInset),
    ) {
        if (history.isNotEmpty()) {
            item(key = "history-header") {
                SectionHeader(
                    title = "最近搜索",
                    actionText = "清空",
                    onActionClick = onClearHistory,
                )
            }
            item(key = "history-chips") {
                FlowRow(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
                    horizontalArrangement = Arrangement.spacedBy(9.dp),
                    verticalArrangement = Arrangement.spacedBy(9.dp),
                ) {
                    history.forEach { keyword ->
                        Box(
                            modifier = Modifier
                                .continuousBackground(NexioTheme.colorScheme.surfaceContainer, 18.dp)
                                .continuousBorder(0.75.dp, SuchDesign.cardBorder(), 18.dp)
                                .clickable(
                                    role = Role.Button,
                                    onClickLabel = "搜索 $keyword",
                                    onClick = { onKeywordClick(keyword) },
                                )
                                .padding(horizontal = 15.dp, vertical = 9.dp),
                        ) {
                            NexioText(
                                text = keyword,
                                style = NexioTheme.textStyles.body2.copy(fontWeight = FontWeight.Medium),
                                color = NexioTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }

        item(key = "hot-header") {
            SectionHeader(title = "大家都在搜", subtitle = "轻点胶囊立刻开听")
        }

        val hotList: List<String> = (state.hot as? Loadable.Ready)?.value.orEmpty()
        val hotLoading = state.hot is Loadable.Loading
        if (hotLoading && hotList.isEmpty()) {
            item(key = "hot-loading") { LoadingState(text = "正在加载热搜…", compact = true) }
        } else if (hotList.isEmpty()) {
            item(key = "hot-empty") {
                NexioText(
                    text = "输入歌名、歌手或专辑名即可搜索",
                    style = NexioTheme.textStyles.footnote1,
                    color = NexioTheme.colorScheme.onSurfaceVariantSummary,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
                )
            }
        } else {
            item(key = "hot-cloud") {
                FlowRow(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    hotList.forEachIndexed { idx, word ->
                        val topAccent = when (idx) {
                            0 -> if (isDark) SuchDesign.CoralHeartDark else SuchDesign.CoralHeart
                            1 -> if (isDark) SuchDesign.BlueDark else SuchDesign.BlueLight
                            2 -> if (isDark) SuchDesign.VioletDark else SuchDesign.VioletLight
                            else -> null
                        }
                        val bg = if (topAccent != null) {
                            SuchDesign.bentoTint(topAccent)
                        } else {
                            NexioTheme.colorScheme.surfaceContainer
                        }
                        val border = if (topAccent != null) {
                            SuchDesign.bentoBorder(topAccent)
                        } else {
                            SuchDesign.cardBorder()
                        }

                        Row(
                            modifier = Modifier
                                .continuousBackground(bg, 18.dp)
                                .continuousBorder(0.75.dp, border, 18.dp)
                                .clickable(
                                    role = Role.Button,
                                    onClickLabel = "搜索 $word",
                                    onClick = { onKeywordClick(word) },
                                )
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (topAccent != null) {
                                Box(
                                    modifier = Modifier
                                        .size(18.dp)
                                        .continuousBackground(topAccent, 7.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    NexioText(
                                        text = "${idx + 1}",
                                        style = NexioTheme.textStyles.footnote2.copy(fontWeight = FontWeight.Bold),
                                        color = Color.White,
                                    )
                                }
                                Spacer(Modifier.width(7.dp))
                            }
                            NexioText(
                                text = word,
                                style = NexioTheme.textStyles.body2.copy(
                                    fontWeight = if (topAccent != null) FontWeight.SemiBold else FontWeight.Medium,
                                ),
                                color = topAccent ?: NexioTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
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
    playingKey: String?,
    scrollBehavior: SharedScrollBehavior,
    topInset: Dp,
    bottomInset: Dp,
    onPlay: (List<Song>, Int) -> Unit,
    onPlayAllAndOpen: (List<Song>) -> Unit,
    onToggleLike: (Song) -> Unit,
    onSongMore: (Song) -> Unit,
) {
    val listState = rememberLazyListState()
    val shouldLoadMore by remember(state.results.size, state.hasMore, state.loadingMore) {
        derivedStateOf {
            val total = listState.layoutInfo.totalItemsCount
            val lastVisible = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            total > 0 && lastVisible >= total - 5
        }
    }
    LaunchedEffect(shouldLoadMore, state.hasMore, state.loadingMore) {
        if (shouldLoadMore && state.hasMore && !state.loadingMore) state.loadMore()
    }

    val playBrush = SuchDesign.accentGradientBrush()
    val pillShape = remember { ContinuousRoundedRectangle(18.dp) }

    LazyColumn(
        state = listState,
        modifier = Modifier
            .fillMaxSize()
            .scrollEdge(listState, scrollBehavior)
            .overScrollVertical()
            .scrollEndHaptic(),
        contentPadding = PaddingValues(top = topInset + 8.dp, bottom = bottomInset),
    ) {
        item(key = "result-header") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                NexioText(
                    text = if (state.total > 0) "共 ${state.total} 首结果" else "已加载 ${state.results.size} 首",
                    style = NexioTheme.textStyles.footnote1.copy(fontWeight = FontWeight.Medium),
                    color = NexioTheme.colorScheme.onSurfaceVariantSummary,
                )
                Row(
                    modifier = Modifier
                        .clip(pillShape)
                        .background(playBrush)
                        .clickable(
                            role = Role.Button,
                            onClickLabel = "播放全部搜索结果",
                            onClick = { onPlayAllAndOpen(state.results) },
                        )
                        .padding(horizontal = 14.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    AppIcon(
                        icon = NexioIcons.Play,
                        contentDescription = null,
                        tint = Color.White,
                        size = 14.dp,
                    )
                    Spacer(Modifier.width(5.dp))
                    NexioText(
                        text = "播放全部",
                        style = NexioTheme.textStyles.footnote1.copy(fontWeight = FontWeight.SemiBold),
                        color = Color.White,
                    )
                }
            }
        }

        itemsIndexed(
            items = state.results,
            key = { _, song -> song.key },
            contentType = { _, _ -> "song" },
        ) { index, song ->
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 2.dp),
            ) {
                SongRow(
                    song = song,
                    onClick = { onPlay(state.results, index) },
                    isLiked = song.key in likedKeys,
                    isPlaying = song.key == playingKey,
                    showSourceBadge = true,
                    onToggleLike = { onToggleLike(song) },
                    onMore = { onSongMore(song) },
                )
            }
        }

        item(key = "result-footer") {
            Box(
                modifier = Modifier.fillMaxWidth().padding(vertical = 22.dp),
                contentAlignment = Alignment.Center,
            ) {
                when {
                    state.loadingMore -> Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(progress = null, size = 16.dp, strokeWidth = 2.dp)
                        Spacer(Modifier.width(8.dp))
                        NexioText(
                            text = "正在加载更多…",
                            style = NexioTheme.textStyles.footnote1,
                            color = NexioTheme.colorScheme.onSurfaceVariantSummary,
                        )
                    }

                    !state.hasMore -> NexioText(
                        text = "已经到底了",
                        style = NexioTheme.textStyles.footnote1,
                        color = NexioTheme.colorScheme.onSurfaceVariantSummary,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
    }
}
