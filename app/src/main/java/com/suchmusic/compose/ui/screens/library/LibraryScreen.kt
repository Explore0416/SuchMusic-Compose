package com.suchmusic.compose.ui.screens.library

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.haooz.nexioui.button.Button
import com.haooz.nexioui.button.ButtonDefaults
import com.haooz.nexioui.button.FlatIconButton
import com.haooz.nexioui.card.Card
import com.haooz.nexioui.card.CardDefaults
import com.haooz.nexioui.card.PressFeedbackType
import com.haooz.nexioui.icon.NexioIcons
import com.haooz.nexioui.icon.extended.Add
import com.haooz.nexioui.icon.extended.ChevronForward
import com.haooz.nexioui.icon.extended.FavoritesFill
import com.haooz.nexioui.icon.extended.Folder
import com.haooz.nexioui.icon.extended.Recent
import com.haooz.nexioui.overlaydialog.overlayDialogBackdrop
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.softglass.shape.continuousBackground
import com.suchmusic.compose.model.CollectionKind
import com.suchmusic.compose.model.UserPlaylist
import com.suchmusic.compose.ui.components.AppIcon
import com.suchmusic.compose.ui.components.Artwork
import com.suchmusic.compose.ui.components.LocalPageBackdrop
import com.suchmusic.compose.ui.components.SectionHeader
import com.suchmusic.compose.ui.screens.sheets.PlaylistNameDialog
import com.suchmusic.compose.ui.theme.LocalGraph

/**
 * 音乐库：我喜欢 / 最近播放 / 本地音乐 入口 + 自建歌单列表。
 */
@Composable
fun LibraryScreen(
    onOpenCollection: (CollectionKind) -> Unit,
    onOpenUserPlaylist: (String) -> Unit,
    onOpenLocalMusic: () -> Unit,
    padding: PaddingValues,
    bottomInset: Dp,
) {
    val graph = LocalGraph.current
    val library by graph.libraryStore.state.collectAsState()
    val dialogBackdrop = overlayDialogBackdrop(LocalPageBackdrop.current)
    var showCreate by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(padding),
        contentPadding = PaddingValues(top = 8.dp, bottom = bottomInset + 8.dp),
    ) {
        item(key = "library-header") {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    NexioText(
                        text = "音乐库",
                        style = NexioTheme.textStyles.title2.copy(fontWeight = FontWeight.SemiBold),
                    )
                    NexioText(
                        text = "收藏、歌单与本地音乐",
                        style = NexioTheme.textStyles.footnote1,
                        color = NexioTheme.colorScheme.onSurfaceVariantSummary,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }
                FlatIconButton(
                    onClick = { showCreate = true },
                    backgroundColor = NexioTheme.colorScheme.surfaceContainerHigh,
                    cornerRadius = 18.dp,
                ) {
                    AppIcon(
                        icon = NexioIcons.Add,
                        contentDescription = "新建歌单",
                        tint = NexioTheme.colorScheme.onSurface,
                        size = 20.dp,
                    )
                }
            }
        }

        item(key = "library-quick") {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                QuickEntryCard(
                    title = "我喜欢",
                    subtitle = "${library.liked.size} 首",
                    icon = NexioIcons.FavoritesFill,
                    iconTint = NexioTheme.colorScheme.primary,
                    onClick = { onOpenCollection(CollectionKind.Liked) },
                    modifier = Modifier.weight(1f),
                )
                QuickEntryCard(
                    title = "最近播放",
                    subtitle = "${library.recent.size} 首",
                    icon = NexioIcons.Recent,
                    iconTint = NexioTheme.colorScheme.onPrimaryContainer,
                    onClick = { onOpenCollection(CollectionKind.Recent) },
                    modifier = Modifier.weight(1f),
                )
                QuickEntryCard(
                    title = "本地音乐",
                    subtitle = "扫描本机",
                    icon = NexioIcons.Folder,
                    iconTint = NexioTheme.colorScheme.onSurfaceVariant,
                    onClick = onOpenLocalMusic,
                    modifier = Modifier.weight(1f),
                )
            }
        }

        item(key = "playlist-title") {
            SectionHeader(
                title = "我的歌单",
                subtitle = if (library.playlists.isEmpty()) "还没有歌单" else "共 ${library.playlists.size} 个歌单",
                actionText = "新建",
                onActionClick = { showCreate = true },
            )
        }

        if (library.playlists.isEmpty()) {
            item(key = "playlist-empty") {
                Card(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
                    cornerRadius = CardDefaults.CornerRadius,
                    insideMargin = PaddingValues(20.dp),
                    colors = CardDefaults.defaultColors(color = NexioTheme.colorScheme.surfaceContainer),
                ) {
                    NexioText(
                        text = "把喜欢的歌收进自己的歌单",
                        style = NexioTheme.textStyles.headline2,
                    )
                    NexioText(
                        text = "新建一个歌单，在播放页「更多 → 添加到歌单」里就能随时收藏",
                        style = NexioTheme.textStyles.footnote1,
                        color = NexioTheme.colorScheme.onSurfaceVariantSummary,
                        modifier = Modifier.padding(top = 6.dp, bottom = 14.dp),
                    )
                    Button(
                        onClick = { showCreate = true },
                        colors = ButtonDefaults.buttonColorsPrimary(),
                    ) {
                        NexioText("新建歌单", style = NexioTheme.textStyles.button)
                    }
                }
            }
        } else {
            items(library.playlists, key = { it.id }) { playlist ->
                UserPlaylistRow(playlist = playlist, onClick = { onOpenUserPlaylist(playlist.id) })
            }
        }
    }

    PlaylistNameDialog(
        show = showCreate,
        backdrop = dialogBackdrop,
        title = "新建歌单",
        confirmText = "创建",
        onDismissRequest = { showCreate = false },
        onConfirm = { name ->
            graph.libraryStore.createPlaylist(name)
            showCreate = false
        },
    )
}

@Composable
private fun QuickEntryCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    iconTint: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Card(
        onClick = onClick,
        modifier = modifier,
        pressFeedbackType = PressFeedbackType.Sink,
        cornerRadius = 20.dp,
        insideMargin = PaddingValues(12.dp),
        colors = CardDefaults.defaultColors(color = NexioTheme.colorScheme.surfaceContainer),
    ) {
        Box(
            modifier = Modifier.size(38.dp).continuousBackground(NexioTheme.colorScheme.surfaceVariant, 13.dp),
            contentAlignment = Alignment.Center,
        ) {
            AppIcon(icon = icon, contentDescription = null, tint = iconTint, size = 20.dp)
        }
        Spacer(Modifier.height(10.dp))
        NexioText(
            text = title,
            style = NexioTheme.textStyles.body2.copy(fontWeight = FontWeight.Medium),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        NexioText(
            text = subtitle,
            style = NexioTheme.textStyles.footnote2,
            color = NexioTheme.colorScheme.onSurfaceVariantSummary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 2.dp),
        )
    }
}

@Composable
private fun UserPlaylistRow(playlist: UserPlaylist, onClick: () -> Unit) {
    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 5.dp),
        pressFeedbackType = PressFeedbackType.Sink,
        cornerRadius = 20.dp,
        insideMargin = PaddingValues(10.dp),
        colors = CardDefaults.defaultColors(color = NexioTheme.colorScheme.surfaceContainer),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Artwork(
                url = playlist.songs.firstOrNull()?.coverUrl,
                size = 56.dp,
                cornerRadius = 16.dp,
            )
            Column(modifier = Modifier.weight(1f).padding(start = 12.dp)) {
                NexioText(
                    text = playlist.name,
                    style = NexioTheme.textStyles.headline1,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                NexioText(
                    text = "${playlist.songs.size} 首歌曲",
                    style = NexioTheme.textStyles.footnote1,
                    color = NexioTheme.colorScheme.onSurfaceVariantSummary,
                    modifier = Modifier.padding(top = 3.dp),
                )
            }
            AppIcon(
                icon = NexioIcons.ChevronForward,
                contentDescription = null,
                tint = NexioTheme.colorScheme.onSurfaceVariantSummary,
                size = 18.dp,
            )
        }
    }
}
