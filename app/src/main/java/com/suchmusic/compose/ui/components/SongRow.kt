package com.suchmusic.compose.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.haooz.nexioui.basiccomponent.BasicComponent
import com.haooz.nexioui.button.FlatIconButton
import com.haooz.nexioui.icon.NexioIcons
import com.haooz.nexioui.icon.extended.Delete
import com.haooz.nexioui.icon.extended.Favorites
import com.haooz.nexioui.icon.extended.FavoritesFill
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.theme.NexioTheme
import com.suchmusic.compose.core.formatDuration
import com.suchmusic.compose.model.Song

/**
 * 歌曲行：封面 + 歌名 + 歌手/专辑 + 时长 / 喜欢 / 移除。
 *
 * 用 `BasicComponent` 的行骨架（自带按压反馈与右侧动作槽），不在页面里自拼 clickable。
 */
@Composable
fun SongRow(
    song: Song,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    isLiked: Boolean = false,
    onToggleLike: (() -> Unit)? = null,
    trailingText: String? = formatDuration(song.durationMs).takeIf { song.durationMs > 0L },
    onRemove: (() -> Unit)? = null,
    removeDescription: String = "移除 ${song.name}",
) {
    BasicComponent(
        modifier = modifier,
        onClick = onClick,
        onClickLabel = "播放 ${song.name}",
        role = Role.Button,
        insideMargin = androidx.compose.foundation.layout.PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        startAction = {
            Artwork(
                url = song.coverUrl,
                size = 46.dp,
                cornerRadius = 12.dp,
            )
        },
        endActions = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (!trailingText.isNullOrBlank()) {
                    NexioText(
                        text = trailingText,
                        style = NexioTheme.textStyles.footnote1,
                        color = NexioTheme.colorScheme.onSurfaceVariantSummary,
                        modifier = Modifier.padding(end = 2.dp),
                    )
                }
                if (onToggleLike != null) {
                    FlatIconButton(
                        onClick = onToggleLike,
                        backgroundColor = Color.Transparent,
                        cornerRadius = 12.dp,
                    ) {
                        AppIcon(
                            icon = if (isLiked) NexioIcons.FavoritesFill else NexioIcons.Favorites,
                            contentDescription = if (isLiked) "取消喜欢 ${song.name}" else "喜欢 ${song.name}",
                            tint = if (isLiked) NexioTheme.colorScheme.primary else NexioTheme.colorScheme.onSurfaceVariantSummary,
                            size = 20.dp,
                        )
                    }
                }
                if (onRemove != null) {
                    FlatIconButton(
                        onClick = onRemove,
                        backgroundColor = Color.Transparent,
                        cornerRadius = 12.dp,
                    ) {
                        AppIcon(
                            icon = NexioIcons.Delete,
                            contentDescription = removeDescription,
                            tint = NexioTheme.colorScheme.onSurfaceVariantSummary,
                            size = 20.dp,
                        )
                    }
                }
            }
        },
    ) {
        Column(modifier = Modifier.padding(end = 8.dp)) {
            NexioText(
                text = song.name,
                style = NexioTheme.textStyles.headline1,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.width(2.dp))
            NexioText(
                text = buildString {
                    append(song.artist)
                    if (song.album.isNotBlank() && song.album != song.name) {
                        append(" · ")
                        append(song.album)
                    }
                },
                style = NexioTheme.textStyles.body2,
                color = NexioTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
