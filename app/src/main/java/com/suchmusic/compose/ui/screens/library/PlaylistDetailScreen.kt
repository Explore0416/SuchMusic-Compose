package com.suchmusic.compose.ui.screens.library

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.haooz.nexioui.button.Button
import com.haooz.nexioui.button.ButtonDefaults
import com.haooz.nexioui.scrolledge.scrollEdge
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.theme.NexioTheme
import com.suchmusic.compose.LocalAppContainer
import com.suchmusic.compose.data.model.PlaylistDetail
import com.suchmusic.compose.ui.components.CoverArt
import com.suchmusic.compose.ui.components.LoadState
import com.suchmusic.compose.ui.components.LoadStateHost
import com.suchmusic.compose.ui.components.PageScaffold
import com.suchmusic.compose.ui.components.SongRow
import com.suchmusic.compose.ui.components.formatDuration
import com.suchmusic.compose.ui.nav.AppRoute
import com.suchmusic.compose.ui.nav.NavController

/**
 * 歌单/榜单详情：头图 + 「播放全部」 + 曲目列表（真实数据）。
 */
@Composable
fun PlaylistDetailScreen(
    route: AppRoute.PlaylistDetail,
    nav: NavController,
) {
    val container = LocalAppContainer.current
    var reload by remember { mutableStateOf(0) }
    var state by remember(route.id) { mutableStateOf<LoadState<PlaylistDetail>>(LoadState.Loading) }

    LaunchedEffect(route.id, reload) {
        state = LoadState.Loading
        container.repository.playlistDetail(route.id).fold(
            onSuccess = { state = LoadState.Success(it) },
            onFailure = { state = LoadState.Failure(it.message ?: "歌单加载失败") },
        )
    }

    PageScaffold(
        title = route.name.ifBlank { "歌单" },
        onBack = { nav.pop() },
    ) { behavior, pads ->
        Box(modifier = Modifier.fillMaxSize()) {
            LoadStateHost(
                state = state,
                onRetry = { reload++ },
                modifier = Modifier.fillMaxSize().padding(top = 96.dp),
                isEmpty = { it.tracks.isEmpty() },
                emptyText = "这个歌单里没有曲目",
            ) { detail ->
                val listState = rememberLazyListState()
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize().scrollEdge(listState, behavior),
                    contentPadding = pads,
                ) {
                    item(key = "header") {
                        PlaylistHeader(
                            detail = detail,
                            coverUrl = detail.coverUrl ?: route.coverUrl,
                            onPlayAll = {
                                detail.tracks.firstOrNull()?.let {
                                    container.playerController.playQueue(detail.tracks, 0)
                                    nav.push(AppRoute.Player)
                                }
                            },
                        )
                    }
                    itemsIndexed(detail.tracks, key = { index, song -> "${song.key}#$index" }) { index, song ->
                        SongRow(
                            song = song,
                            onClick = {
                                container.playerController.playQueue(detail.tracks, index)
                                nav.push(AppRoute.Player)
                            },
                            trailingText = formatDuration(song.durationMs),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PlaylistHeader(
    detail: PlaylistDetail,
    coverUrl: String?,
    onPlayAll: () -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            CoverArt(url = coverUrl, size = 96.dp, cornerRadius = 18.dp)
            Column(
                modifier = Modifier.weight(1f).padding(start = 14.dp),
                verticalArrangement = Arrangement.Center,
            ) {
                NexioText(
                    text = detail.name,
                    style = NexioTheme.textStyles.title4,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                NexioText(
                    text = "共 ${detail.tracks.size} 首",
                    style = NexioTheme.textStyles.footnote1,
                    color = NexioTheme.colorScheme.onSurfaceVariantSummary,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
        }
        Button(
            onClick = onPlayAll,
            modifier = Modifier.padding(top = 14.dp),
            colors = ButtonDefaults.buttonColorsPrimary(),
        ) {
            NexioText("播放全部", style = NexioTheme.textStyles.button)
        }
    }
}
