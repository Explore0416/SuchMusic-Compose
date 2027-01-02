package com.suchmusic.compose.ui.screens.library

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.haooz.nexioui.arrowpreference.ArrowPreference
import com.haooz.nexioui.blurbottomsheet.BlurBottomSheet
import com.haooz.nexioui.button.Button
import com.haooz.nexioui.button.ButtonDefaults
import com.haooz.nexioui.button.FlatTextButton
import com.haooz.nexioui.divider.HorizontalDivider
import com.haooz.nexioui.icon.NexioIcons
import com.haooz.nexioui.icon.extended.Delete
import com.haooz.nexioui.icon.extended.More
import com.haooz.nexioui.icon.extended.Music
import com.haooz.nexioui.icon.extended.Play
import com.haooz.nexioui.icon.extended.Rename
import com.haooz.nexioui.iconbutton.IconButton
import com.haooz.nexioui.overlaydialog.OverlayDialog
import com.haooz.nexioui.overscroll.overScrollVertical
import com.haooz.nexioui.scrolledge.scrollEdge
import com.haooz.nexioui.scrollhaptic.scrollEndHaptic
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.softglass.shape.continuousBackground
import com.suchmusic.compose.model.UserPlaylist
import com.suchmusic.compose.ui.components.AppIcon
import com.suchmusic.compose.ui.components.Artwork
import com.suchmusic.compose.ui.components.EmptyState
import com.suchmusic.compose.ui.components.LocalPageBackdrop
import com.suchmusic.compose.ui.components.PageRecordOnChange
import com.suchmusic.compose.ui.components.PageScaffold
import com.suchmusic.compose.ui.components.SongRow
import com.suchmusic.compose.ui.components.currentDialogBackdrop
import com.suchmusic.compose.ui.nav.AppRoute
import com.suchmusic.compose.ui.nav.NavController
import com.suchmusic.compose.ui.screens.sheets.PlaylistNameDialog
import com.suchmusic.compose.ui.theme.LocalGraph

/**
 * 自建歌单详情：播放全部 / 移除歌曲 / 重命名 / 删除歌单。
 */
@Composable
fun UserPlaylistDetailScreen(route: AppRoute.UserPlaylistDetail, nav: NavController) {
    val graph = LocalGraph.current
    val libraryState by graph.libraryStore.state.collectAsState()
    val playerState by graph.playerController.state.collectAsState()
    val currentKey = playerState.current?.key
    val playlist: UserPlaylist? = libraryState.playlists.firstOrNull { it.id == route.id }
    val likedKeys = remember(libraryState.liked) { libraryState.liked.mapTo(HashSet()) { it.key } }

    var showMenu by remember { mutableStateOf(false) }
    var showRename by remember { mutableStateOf(false) }
    var showDelete by remember { mutableStateOf(false) }

    PageScaffold(
        title = playlist?.name ?: "歌单",
        onBack = { nav.pop() },
        recordKey = "user-playlist-${route.id}",
        endAction = { backdropAlpha, shadowAlpha ->
            if (playlist != null) {
                IconButton(
                    onClick = { showMenu = true },
                    backdrop = LocalPageBackdrop.current,
                    icon = NexioIcons.More,
                    contentDescription = "歌单操作",
                    backdropAlpha = backdropAlpha,
                    shadowAlpha = shadowAlpha,
                )
            }
        },
    ) { behavior, pads ->
        val dialogBackdrop = currentDialogBackdrop()
        PageRecordOnChange(playlist?.songs?.size ?: -1, playlist?.name, currentKey)
        val listState = rememberLazyListState()

        if (playlist == null) {
            Box(
                modifier = Modifier.fillMaxSize().padding(top = pads.calculateTopPadding()),
                contentAlignment = Alignment.Center,
            ) {
                EmptyState(
                    icon = NexioIcons.Music,
                    title = "歌单不存在",
                    subtitle = "它可能已经被删除",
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
                item(key = "user-playlist-header") {
                    UserPlaylistHeader(
                        playlist = playlist,
                        onPlayAll = {
                            if (playlist.songs.isNotEmpty()) {
                                graph.playerController.playQueue(playlist.songs, 0)
                                nav.push(AppRoute.Player)
                            }
                        },
                    )
                }
                if (playlist.songs.isEmpty()) {
                    item(key = "user-playlist-empty") {
                        EmptyState(
                            icon = NexioIcons.Music,
                            title = "歌单还是空的",
                            subtitle = "在歌曲菜单或播放页点「添加到歌单」就能把歌加进来",
                        )
                    }
                } else {
                    itemsIndexed(
                        items = playlist.songs,
                        key = { _, song -> song.key },
                        contentType = { _, _ -> "song" },
                    ) { index, song ->
                        SongRow(
                            song = song,
                            onClick = {
                                graph.playerController.playQueue(playlist.songs, index)
                                nav.push(AppRoute.Player)
                            },
                            isPlaying = song.key == currentKey,
                            isLiked = song.key in likedKeys,
                            onToggleLike = { graph.libraryStore.toggleLike(song) },
                            onRemove = { graph.libraryStore.removeFromPlaylist(playlist.id, song.key) },
                            removeDescription = "从歌单移除 ${song.name}",
                        )
                    }
                }
            }
        }

        BlurBottomSheet(
            show = showMenu && playlist != null,
            title = "歌单操作",
            dimBackground = true,
            onDismissRequest = { showMenu = false },
            liquidGlassBackdrop = dialogBackdrop,
            contentRecordKey = "user-playlist-menu",
        ) {
            Column(modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp)) {
                ArrowPreference(
                    title = "重命名歌单",
                    summary = playlist?.name,
                    startAction = {
                        MenuIconBadge(icon = NexioIcons.Rename)
                    },
                    onClick = {
                        showMenu = false
                        showRename = true
                    },
                )
                HorizontalDivider()
                ArrowPreference(
                    title = "删除歌单",
                    summary = "只删除歌单，不影响歌曲与收藏",
                    startAction = {
                        MenuIconBadge(icon = NexioIcons.Delete, tint = NexioTheme.colorScheme.error)
                    },
                    onClick = {
                        showMenu = false
                        showDelete = true
                    },
                )
            }
        }

        if (playlist != null) {
            PlaylistNameDialog(
                show = showRename,
                backdrop = dialogBackdrop,
                title = "重命名歌单",
                summary = "输入新的歌单名称",
                initialName = playlist.name,
                confirmText = "保存",
                onDismissRequest = { showRename = false },
                onConfirm = { name ->
                    graph.libraryStore.renamePlaylist(playlist.id, name)
                    showRename = false
                },
            )
            OverlayDialog(
                show = showDelete,
                title = "删除歌单？",
                summary = "「${playlist.name}」里的 ${playlist.songs.size} 首歌会从歌单移除，歌曲本身不受影响。",
                liquidGlassBackdrop = dialogBackdrop,
                enableWindowDim = true,
                onDismissRequest = { showDelete = false },
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp).padding(bottom = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    FlatTextButton(
                        text = "取消",
                        onClick = { showDelete = false },
                        colors = ButtonDefaults.textButtonColors(),
                        modifier = Modifier.weight(1f),
                    )
                    FlatTextButton(
                        text = "删除",
                        onClick = {
                            showDelete = false
                            graph.libraryStore.deletePlaylist(playlist.id)
                            nav.pop()
                        },
                        colors = ButtonDefaults.textButtonColors(),
                        textColor = NexioTheme.colorScheme.error,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

@Composable
private fun MenuIconBadge(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    tint: Color = NexioTheme.colorScheme.onSurfaceVariant,
) {
    Box(
        modifier = Modifier.size(36.dp).continuousBackground(NexioTheme.colorScheme.surfaceVariant, 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        AppIcon(icon = icon, contentDescription = null, tint = tint, size = 19.dp)
    }
}

@Composable
private fun UserPlaylistHeader(playlist: UserPlaylist, onPlayAll: () -> Unit) {
    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Artwork(
                url = playlist.songs.firstOrNull()?.coverUrl,
                size = 112.dp,
                cornerRadius = 24.dp,
            )
            Column(modifier = Modifier.weight(1f).padding(start = 16.dp)) {
                NexioText(
                    text = playlist.name,
                    style = NexioTheme.textStyles.title3.copy(fontWeight = FontWeight.SemiBold),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                NexioText(
                    text = "自建歌单 · ${playlist.songs.size} 首歌曲",
                    style = NexioTheme.textStyles.footnote1,
                    color = NexioTheme.colorScheme.onSurfaceVariantSummary,
                    modifier = Modifier.padding(top = 6.dp),
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 14.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Button(
                onClick = onPlayAll,
                enabled = playlist.songs.isNotEmpty(),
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
