package com.suchmusic.compose.ui.screens.library

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.haooz.nexioui.arrowpreference.ArrowPreference
import com.haooz.nexioui.card.Card
import com.haooz.nexioui.card.CardDefaults
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.theme.NexioTheme
import com.suchmusic.compose.LocalAppContainer
import com.suchmusic.compose.data.model.PlaylistSummary
import com.suchmusic.compose.data.repo.MusicRepository
import com.suchmusic.compose.ui.components.CoverArt
import com.suchmusic.compose.ui.components.LoadState
import com.suchmusic.compose.ui.components.LoadStateHost
import com.suchmusic.compose.ui.components.SectionHeader
import com.suchmusic.compose.ui.nav.AppRoute
import com.suchmusic.compose.ui.nav.NavController
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** 音乐库状态：P0 只拉榜单列表（收藏要登录态，ARCH A5）。 */
private class LibraryState(
    private val repo: MusicRepository,
    private val scope: CoroutineScope,
) {
    var lists: LoadState<List<PlaylistSummary>> by mutableStateOf(LoadState.Loading)
        private set

    private var started: Boolean = false

    fun loadIfNeeded() {
        if (started) return
        started = true
        refresh()
    }

    fun refresh() {
        lists = LoadState.Loading
        scope.launch {
            repo.topLists(LIST_LIMIT).fold(
                onSuccess = { lists = LoadState.Success(it) },
                onFailure = { lists = LoadState.Failure(it.message ?: "榜单加载失败") },
            )
        }
    }

    private companion object {
        const val LIST_LIMIT = 20
    }
}

/**
 * 音乐库：收藏位（P0 未接登录）+ 榜单/歌单入口 → 歌单详情。
 */
@Composable
fun LibraryScreen(
    nav: NavController,
    padding: PaddingValues,
    bottomInset: Dp,
) {
    val container = LocalAppContainer.current
    val scope = rememberCoroutineScope()
    val state = remember { LibraryState(container.repository, scope) }

    LaunchedEffect(Unit) { state.loadIfNeeded() }

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(padding),
        contentPadding = PaddingValues(bottom = bottomInset),
    ) {
        item(key = "favorites-title") { SectionHeader(title = "我的收藏") }
        item(key = "favorites-empty") {
            Card(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                cornerRadius = CardDefaults.CornerRadius,
                insideMargin = PaddingValues(16.dp),
                colors = CardDefaults.defaultColors(color = NexioTheme.colorScheme.surfaceContainer),
            ) {
                NexioText(
                    text = "收藏需要登录态，P1 接入后这里会列出你收藏的歌单。",
                    style = NexioTheme.textStyles.body2,
                    color = NexioTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        item(key = "lists-title") {
            SectionHeader(
                title = "榜单",
                actionText = "刷新",
                onActionClick = { state.refresh() },
            )
        }
        item(key = "lists") {
            LoadStateHost(
                state = state.lists,
                onRetry = { state.refresh() },
                isEmpty = { it.isEmpty() },
                emptyText = "暂时拿不到榜单",
            ) { lists ->
                Column(modifier = Modifier.fillMaxWidth()) {
                    lists.forEach { summary ->
                        LibraryListRow(
                            summary = summary,
                            onClick = {
                                nav.push(
                                    AppRoute.PlaylistDetail(
                                        id = summary.id,
                                        name = summary.name,
                                        coverUrl = summary.coverUrl,
                                    ),
                                )
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun LibraryListRow(summary: PlaylistSummary, onClick: () -> Unit) {
    ArrowPreference(
        title = summary.name,
        summary = summary.updateFrequency ?: "共 ${summary.trackCount} 首",
        onClick = onClick,
        startAction = { Box(modifier = Modifier.padding(end = 12.dp)) { CoverArt(summary.coverUrl, 48.dp, 12.dp) } },
    )
}
