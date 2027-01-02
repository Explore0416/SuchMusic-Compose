package com.suchmusic.compose.ui.screens.library

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.haooz.nexioui.button.Button
import com.haooz.nexioui.button.ButtonDefaults
import com.haooz.nexioui.button.FlatTextButton
import com.haooz.nexioui.icon.NexioIcons
import com.haooz.nexioui.icon.extended.FavoritesFill
import com.haooz.nexioui.icon.extended.Play
import com.haooz.nexioui.icon.extended.Recent
import com.haooz.nexioui.overlaydialog.OverlayDialog
import com.haooz.nexioui.overscroll.overScrollVertical
import com.haooz.nexioui.scrolledge.scrollEdge
import com.haooz.nexioui.scrollhaptic.scrollEndHaptic
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.softglass.shape.continuousBackground
import com.suchmusic.compose.model.CollectionKind
import com.suchmusic.compose.model.Song
import com.suchmusic.compose.ui.components.AppIcon
import com.suchmusic.compose.ui.components.EmptyState
import com.suchmusic.compose.ui.components.PageRecordOnChange
import com.suchmusic.compose.ui.components.PageScaffold
import com.suchmusic.compose.ui.components.SongRow
import com.suchmusic.compose.ui.components.currentDialogBackdrop
import com.suchmusic.compose.ui.nav.AppRoute
import com.suchmusic.compose.ui.nav.NavController
import com.suchmusic.compose.ui.screens.sheets.SongActionOverlayHost
import com.suchmusic.compose.ui.theme.LocalGraph

/**
 * 音乐库集合页：我喜欢 / 最近播放。
 */
@Composable
fun CollectionScreen(kind: CollectionKind, nav: NavController) {
    val graph = LocalGraph.current
    val snapshot by graph.libraryStore.state.collectAsState()
    val playerState by graph.playerController.state.collectAsState()
    val currentKey = playerState.current?.key
    val songs: List<Song> = if (kind == CollectionKind.Liked) snapshot.liked else snapshot.recent
    val likedKeys = remember(snapshot.liked) { snapshot.liked.mapTo(HashSet()) { it.key } }
    var showClearConfirm by remember { mutableStateOf(false) }
    var actionSong by remember { mutableStateOf<Song?>(null) }

    PageScaffold(
        title = kind.title,
        onBack = { nav.pop() },
        recordKey = "collection-${kind.name}",
    ) { behavior, pads ->
        val dialogBackdrop = currentDialogBackdrop()
        PageRecordOnChange(songs.size, currentKey)
        val listState = rememberLazyListState()

        if (songs.isEmpty()) {
            Box(
                modifier = Modifier.fillMaxSize().padding(top = pads.calculateTopPadding()),
                contentAlignment = Alignment.Center,
            ) {
                EmptyState(
                    icon = if (kind == CollectionKind.Liked) NexioIcons.FavoritesFill else NexioIcons.Recent,
                    title = if (kind == CollectionKind.Liked) "还没有喜欢的歌曲" else "还没有播放记录",
                    subtitle = if (kind == CollectionKind.Liked) {
                        "在歌曲行右侧点一下爱心，就会收进这里"
                    } else {
                        "播放过的歌曲会自动出现在这里"
                    },
                )
            }
        } else {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxSize()
                    .overScrollVertical()
                    .scrollEndHaptic()
                    .scrollEdge(listState, behavior),
                contentPadding = pads,
            ) {
                item(key = "collection-header") {
                    CollectionHeader(
                        kind = kind,
                        count = songs.size,
                        onPlayAll = {
                            graph.playerController.playQueue(songs, 0)
                            nav.push(AppRoute.Player)
                        },
                        onClear = if (kind == CollectionKind.Recent) {
                            { showClearConfirm = true }
                        } else {
                            null
                        },
                    )
                }
                itemsIndexed(
                    items = songs,
                    key = { _, song -> song.key },
                    contentType = { _, _ -> "song" },
                ) { index, song ->
                    SongRow(
                        song = song,
                        onClick = {
                            graph.playerController.playQueue(songs, index)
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

        SongActionOverlayHost(
            song = actionSong,
            isLiked = actionSong?.let { it.key in likedKeys } == true,
            backdrop = dialogBackdrop,
            onDismiss = { actionSong = null },
        )

        OverlayDialog(
            show = showClearConfirm,
            title = "清空最近播放？",
            summary = "只会清空播放记录，不会删除收藏和歌单。",
            liquidGlassBackdrop = dialogBackdrop,
            enableWindowDim = true,
            onDismissRequest = { showClearConfirm = false },
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp).padding(bottom = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                FlatTextButton(
                    text = "取消",
                    onClick = { showClearConfirm = false },
                    colors = ButtonDefaults.textButtonColors(),
                    modifier = Modifier.weight(1f),
                )
                FlatTextButton(
                    text = "清空",
                    onClick = {
                        graph.libraryStore.clearRecent()
                        showClearConfirm = false
                    },
                    colors = ButtonDefaults.textButtonColors(),
                    textColor = NexioTheme.colorScheme.error,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun CollectionHeader(
    kind: CollectionKind,
    count: Int,
    onPlayAll: () -> Unit,
    onClear: (() -> Unit)?,
) {
    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(76.dp)
                    .continuousBackground(NexioTheme.colorScheme.primaryContainer, 24.dp),
                contentAlignment = Alignment.Center,
            ) {
                AppIcon(
                    icon = if (kind == CollectionKind.Liked) NexioIcons.FavoritesFill else NexioIcons.Recent,
                    contentDescription = null,
                    tint = NexioTheme.colorScheme.onPrimaryContainer,
                    size = 34.dp,
                )
            }
            Column(modifier = Modifier.weight(1f).padding(start = 16.dp)) {
                NexioText(
                    text = kind.title,
                    style = NexioTheme.textStyles.title3.copy(fontWeight = FontWeight.SemiBold),
                )
                NexioText(
                    text = "共 $count 首歌曲",
                    style = NexioTheme.textStyles.footnote1,
                    color = NexioTheme.colorScheme.onSurfaceVariantSummary,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 14.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Button(
                onClick = onPlayAll,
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
            if (onClear != null) {
                Spacer(Modifier.width(8.dp))
                FlatTextButton(
                    text = "清空记录",
                    onClick = onClear,
                    colors = ButtonDefaults.textButtonColors(),
                )
            }
        }
    }
}
