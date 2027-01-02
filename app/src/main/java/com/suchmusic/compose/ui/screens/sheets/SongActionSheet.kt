package com.suchmusic.compose.ui.screens.sheets

import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.haooz.nexioui.arrowpreference.ArrowPreference
import com.haooz.nexioui.blurbottomsheet.BlurBottomSheet
import com.haooz.nexioui.divider.HorizontalDivider
import com.haooz.nexioui.icon.NexioIcons
import com.haooz.nexioui.icon.extended.Add
import com.haooz.nexioui.icon.extended.Favorites
import com.haooz.nexioui.icon.extended.FavoritesFill
import com.haooz.nexioui.icon.extended.Play
import com.haooz.nexioui.icon.extended.Playlist
import com.haooz.nexioui.icon.extended.Share
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.softglass.backdrop.GlassBackdrop
import com.haooz.softglass.shape.continuousBackground
import com.suchmusic.compose.model.Song
import com.suchmusic.compose.ui.components.AppIcon
import com.suchmusic.compose.ui.components.Artwork
import com.suchmusic.compose.ui.theme.LocalGraph

/**
 * 统一歌曲快捷操作弹层：下一首播放 / 收藏喜欢 / 加入歌单 / 追加到队列 / 分享。
 * 让用户在首页、搜索、歌单里点「…」即可流畅完成所有高频动作。
 */
@Composable
fun SongActionSheet(
    song: Song?,
    backdrop: GlassBackdrop,
    isLiked: Boolean,
    onDismissRequest: () -> Unit,
    onAddToPlaylist: (Song) -> Unit,
) {
    val graph = LocalGraph.current
    val context = LocalContext.current

    BlurBottomSheet(
        show = song != null,
        title = "歌曲操作",
        dimBackground = true,
        onDismissRequest = onDismissRequest,
        liquidGlassBackdrop = backdrop,
        contentRecordKey = "song-action-sheet",
    ) {
        val target = song ?: return@BlurBottomSheet
        Column(modifier = Modifier.fillMaxWidth().padding(bottom = 18.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Artwork(url = target.coverUrl, size = 48.dp, cornerRadius = 13.dp)
                Column(modifier = Modifier.weight(1f).padding(start = 12.dp)) {
                    NexioText(
                        text = target.name,
                        style = NexioTheme.textStyles.headline2.copy(fontWeight = FontWeight.SemiBold),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    NexioText(
                        text = "${target.artist} · ${target.source.label}",
                        style = NexioTheme.textStyles.footnote1,
                        color = NexioTheme.colorScheme.onSurfaceVariantSummary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 2.dp),
                    )
                }
            }
            HorizontalDivider()

            ActionRow(
                icon = NexioIcons.Play,
                title = "下一首播放",
                summary = "插到当前播放歌曲之后",
                onClick = {
                    graph.playerController.enqueueNext(target)
                    onDismissRequest()
                    Toast.makeText(context, "已安排下一首播放「${target.name}」", Toast.LENGTH_SHORT).show()
                },
            )
            HorizontalDivider()
            ActionRow(
                icon = if (isLiked) NexioIcons.FavoritesFill else NexioIcons.Favorites,
                title = if (isLiked) "取消喜欢" else "添加到我喜欢",
                summary = if (isLiked) "从我喜欢的音乐移除" else "收藏并同步给「猜你想听」",
                onClick = {
                    val nowLiked = graph.libraryStore.toggleLike(target)
                    if (nowLiked) graph.recommendationEngine.recordLike(target)
                    onDismissRequest()
                    Toast.makeText(context, if (nowLiked) "已添加到我喜欢" else "已取消喜欢", Toast.LENGTH_SHORT).show()
                },
            )
            HorizontalDivider()
            ActionRow(
                icon = NexioIcons.Add,
                title = "添加到歌单",
                summary = "收进你的自建歌单",
                onClick = {
                    onDismissRequest()
                    onAddToPlaylist(target)
                },
            )
            HorizontalDivider()
            ActionRow(
                icon = NexioIcons.Playlist,
                title = "加入播放队列末尾",
                summary = "不打断当前播放顺序",
                onClick = {
                    graph.playerController.addToQueueEnd(target)
                    onDismissRequest()
                    Toast.makeText(context, "已加入播放队列", Toast.LENGTH_SHORT).show()
                },
            )
            HorizontalDivider()
            ActionRow(
                icon = NexioIcons.Share,
                title = "分享歌曲",
                summary = "把歌名与歌手发给朋友",
                onClick = {
                    onDismissRequest()
                    shareSongText(context, target)
                },
            )
        }
    }
}

@Composable
private fun ActionRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    summary: String,
    onClick: () -> Unit,
) {
    ArrowPreference(
        title = title,
        summary = summary,
        startAction = {
            Box(
                modifier = Modifier
                    .padding(end = 12.dp)
                    .size(36.dp)
                    .continuousBackground(NexioTheme.colorScheme.surfaceVariant, 12.dp),
                contentAlignment = Alignment.Center,
            ) {
                AppIcon(
                    icon = icon,
                    contentDescription = null,
                    tint = NexioTheme.colorScheme.onSurfaceVariant,
                    size = 19.dp,
                )
            }
        },
        onClick = onClick,
    )
}

/**
 * 完整歌曲操作弹层宿主：串联 SongActionSheet → AddToPlaylistSheet → PlaylistNameDialog，
 * 供任意二级页一行接入。
 */
@Composable
fun SongActionOverlayHost(
    song: Song?,
    isLiked: Boolean,
    backdrop: GlassBackdrop,
    onDismiss: () -> Unit,
) {
    val graph = LocalGraph.current
    val context = LocalContext.current
    var addToPlaylistTarget by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf<Song?>(null) }
    var showCreatePlaylist by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }

    SongActionSheet(
        song = song,
        backdrop = backdrop,
        isLiked = isLiked,
        onDismissRequest = onDismiss,
        onAddToPlaylist = { addToPlaylistTarget = it },
    )
    AddToPlaylistSheet(
        show = addToPlaylistTarget != null,
        song = addToPlaylistTarget,
        backdrop = backdrop,
        onDismissRequest = { addToPlaylistTarget = null },
        onRequestCreate = { showCreatePlaylist = true },
        onAdded = { msg ->
            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
            addToPlaylistTarget = null
        },
    )
    PlaylistNameDialog(
        show = showCreatePlaylist,
        backdrop = backdrop,
        title = "新建歌单",
        confirmText = "创建",
        onDismissRequest = { showCreatePlaylist = false },
        onConfirm = { name ->
            val id = graph.libraryStore.createPlaylist(name)
            addToPlaylistTarget?.let { graph.libraryStore.addToPlaylist(id, it) }
            showCreatePlaylist = false
            addToPlaylistTarget = null
            Toast.makeText(context, "已创建歌单「$name」", Toast.LENGTH_SHORT).show()
        },
    )
}

private fun shareSongText(context: Context, song: Song) {
    val text = buildString {
        append("正在用 SuchMusic 听「").append(song.name).append("」 - ").append(song.artist)
        if (song.source == com.suchmusic.compose.model.Source.Netease && song.id.isNotBlank()) {
            append("\nhttps://music.163.com/song?id=").append(song.id)
        }
    }
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, text)
    }
    try {
        context.startActivity(Intent.createChooser(intent, "分享歌曲"))
    } catch (_: Throwable) {
    }
}
