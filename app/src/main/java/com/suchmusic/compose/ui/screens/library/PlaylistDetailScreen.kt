package com.suchmusic.compose.ui.screens.library

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.haooz.nexioui.button.Button
import com.haooz.nexioui.button.ButtonDefaults
import com.haooz.nexioui.icon.NexioIcons
import com.haooz.nexioui.icon.extended.Music
import com.haooz.nexioui.icon.extended.Play
import com.haooz.nexioui.overscroll.overScrollVertical
import com.haooz.nexioui.scrolledge.scrollEdge
import com.haooz.nexioui.scrollhaptic.scrollEndHaptic
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.theme.NexioTheme
import com.suchmusic.compose.core.formatCount
import com.suchmusic.compose.data.repo.MusicSourceRouter
import com.suchmusic.compose.model.PlaylistDetail
import com.suchmusic.compose.model.Song
import com.suchmusic.compose.model.Source
import com.suchmusic.compose.ui.components.AppIcon
import com.suchmusic.compose.ui.components.Artwork
import com.suchmusic.compose.ui.components.EmptyState
import com.suchmusic.compose.ui.components.ErrorState
import com.suchmusic.compose.ui.components.LoadingState
import com.suchmusic.compose.ui.components.PageRecordOnChange
import com.suchmusic.compose.ui.components.PageScaffold
import com.suchmusic.compose.ui.components.SongRow
import com.suchmusic.compose.ui.components.currentDialogBackdrop
import com.suchmusic.compose.ui.nav.AppRoute
import com.suchmusic.compose.ui.nav.NavController
import com.suchmusic.compose.ui.screens.sheets.SongActionOverlayHost
import com.suchmusic.compose.ui.theme.LocalGraph
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

private class PlaylistDetailState(
    private val repo: MusicSourceRouter,
    private val source: Source,
    private val fallbackName: String,
    private val scope: CoroutineScope,
) {
    var loading by mutableStateOf(false)
        private set
    var detail by mutableStateOf<PlaylistDetail?>(null)
        private set
    var error by mutableStateOf<String?>(null)
        private set
    private var startedFor: String? = null

    fun loadIfNeeded(id: String) {
        if (startedFor == id) return
        startedFor = id
        load(id)
    }

    fun retry(id: String) = load(id)

    private fun load(id: String) {
        loading = true
        error = null
        scope.launch {
            repo.playlistDetail(source, id, fallbackName).fold(
                onSuccess = {
                    detail = it
                    error = null
                    loading = false
                },
                onFailure = {
                    error = it.message ?: "歌单加载失败"
                    loading = false
                },
            )
        }
    }
}

/**
 * 在线歌单 / 榜单详情页。
 */
@Composable
fun PlaylistDetailScreen(route: AppRoute.PlaylistDetail, nav: NavController) {
    val graph = LocalGraph.current
    val scope = rememberCoroutineScope()
    val state = remember(route.source, route.id) { PlaylistDetailState(graph.musicRouter, route.source, route.name, scope) }
    val library by graph.libraryStore.state.collectAsState()
    val playerState by graph.playerController.state.collectAsState()
    val currentKey = playerState.current?.key
    val likedKeys = remember(library.liked) { library.liked.mapTo(HashSet()) { it.key } }
    var actionSong by remember { mutableStateOf<Song?>(null) }

    LaunchedEffect(route.source, route.id) { state.loadIfNeeded(route.id) }

    val detail = state.detail
    PageScaffold(
        title = detail?.name?.ifBlank { route.name } ?: route.name.ifBlank { "歌单详情" },
        onBack = { nav.pop() },
        recordKey = "playlist-${route.source.name}-${route.id}",
    ) { behavior, pads ->
        val dialogBackdrop = currentDialogBackdrop()
        PageRecordOnChange(state.loading, detail?.tracks?.size ?: 0, state.error, currentKey)
        val listState = rememberLazyListState()
        when {
            state.loading && detail == null -> Box(
                modifier = Modifier.fillMaxSize().padding(top = pads.calculateTopPadding()),
                contentAlignment = Alignment.Center,
            ) {
                LoadingState(text = "正在加载歌单…")
            }

            state.error != null && detail == null -> Box(
                modifier = Modifier.fillMaxSize().padding(top = pads.calculateTopPadding()),
                contentAlignment = Alignment.Center,
            ) {
                ErrorState(
                    message = state.error.orEmpty(),
                    onRetry = { state.retry(route.id) },
                )
            }

            detail != null -> LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxSize()
                    .overScrollVertical()
                    .scrollEndHaptic()
                    .scrollEdge(listState, behavior),
                contentPadding = pads,
            ) {
                item(key = "playlist-header") {
                    PlaylistHeader(
                        detail = detail,
                        fallbackCover = route.coverUrl,
                        onPlayAll = {
                            if (detail.tracks.isNotEmpty()) {
                                graph.playerController.playQueue(detail.tracks, 0)
                                nav.push(AppRoute.Player)
                            }
                        },
                    )
                }
                if (detail.tracks.isEmpty()) {
                    item(key = "playlist-empty") {
                        EmptyState(
                            icon = NexioIcons.Music,
                            title = "这个歌单里还没有歌曲",
                            subtitle = "换一个歌单看看吧",
                        )
                    }
                } else {
                    itemsIndexed(
                        items = detail.tracks,
                        key = { index, song -> "${song.key}#$index" },
                        contentType = { _, _ -> "song" },
                    ) { index, song ->
                        SongRow(
                            song = song,
                            onClick = {
                                graph.playerController.playQueue(detail.tracks, index)
                                nav.push(AppRoute.Player)
                            },
                            isPlaying = song.key == currentKey,
                            isLiked = song.key in likedKeys,
                            onToggleLike = { graph.libraryStore.toggleLike(song) },
                            onMore = { actionSong = song },
                        )
                    }
                }
            }

            else -> Unit
        }

        SongActionOverlayHost(
            song = actionSong,
            isLiked = actionSong?.let { it.key in likedKeys } == true,
            backdrop = dialogBackdrop,
            onDismiss = { actionSong = null },
        )
    }
}

@Composable
private fun PlaylistHeader(
    detail: PlaylistDetail,
    fallbackCover: String?,
    onPlayAll: () -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Artwork(
                url = detail.coverUrl ?: fallbackCover,
                size = 112.dp,
                cornerRadius = 24.dp,
            )
            Column(modifier = Modifier.weight(1f).padding(start = 16.dp)) {
                NexioText(
                    text = detail.name.ifBlank { "歌单" },
                    style = NexioTheme.textStyles.title3.copy(fontWeight = FontWeight.SemiBold),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                NexioText(
                    text = buildString {
                        append("${detail.tracks.size} 首 · ${detail.source.label}")
                        detail.updateFrequency?.let { append(" · $it") }
                        if (detail.playCount > 0L) append(" · ${formatCount(detail.playCount)} 播放")
                    },
                    style = NexioTheme.textStyles.footnote1,
                    color = NexioTheme.colorScheme.onSurfaceVariantSummary,
                    modifier = Modifier.padding(top = 6.dp),
                )
                if (!detail.description.isNullOrBlank()) {
                    NexioText(
                        text = detail.description,
                        style = NexioTheme.textStyles.footnote1,
                        color = NexioTheme.colorScheme.onSurfaceVariant,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 6.dp),
                    )
                }
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 14.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Button(
                onClick = onPlayAll,
                enabled = detail.tracks.isNotEmpty(),
                colors = ButtonDefaults.buttonColorsPrimary(),
            ) {
                AppIcon(
                    icon = NexioIcons.Play,
                    contentDescription = null,
                    tint = NexioTheme.colorScheme.onPrimary,
                    size = 18.dp,
                )
                Spacer(Modifier.width(6.dp))
                NexioText("播放全部", style = NexioTheme.textStyles.button)
            }
        }
        Spacer(Modifier.padding(bottom = 4.dp))
    }
}
