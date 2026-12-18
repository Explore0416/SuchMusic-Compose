package com.suchmusic.compose.ui.components

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.haooz.nexioui.basiccomponent.BasicComponent
import com.haooz.nexioui.button.FlatIconButton
import com.haooz.nexioui.icon.NexioIcons
import com.haooz.nexioui.icon.extended.Delete
import com.haooz.nexioui.theme.NexioTheme
import com.suchmusic.compose.data.model.Song
import com.haooz.nexioui.text.NexioText

/**
 * 歌曲列表行：封面 + 歌名 + 歌手 + 时长（+ 可选的删除按钮）。
 *
 * 用 [BasicComponent] 而不是 `Card`：列表行本来就是「左图标 + 主副标题 + 右侧动作」的偏好项结构，
 * 用它自带的光照按压，不用自己拼 `clickable`。
 */
@Composable
fun SongRow(
    song: Song,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    trailingText: String? = null,
    onClickLabel: String = "播放 ${song.name}",
    onRemoveClick: (() -> Unit)? = null,
    removeContentDescription: String = "从队列移除 ${song.name}",
) {
    BasicComponent(
        modifier = modifier,
        onClick = onClick,
        onClickLabel = onClickLabel,
        role = Role.Button,
        startAction = {
            Row {
                CoverArt(url = song.coverUrl, size = 44.dp, cornerRadius = 10.dp)
            }
        },
        endActions = {
            if (trailingText != null) {
                NexioText(
                    text = trailingText,
                    style = NexioTheme.textStyles.footnote1,
                    color = NexioTheme.colorScheme.onSurfaceVariantSummary,
                    modifier = Modifier.padding(end = 8.dp),
                )
            }
            if (onRemoveClick != null) {
                FlatIconButton(
                    onClick = onRemoveClick,
                    backgroundColor = NexioTheme.colorScheme.surfaceVariant,
                ) {
                    AppIcon(
                        icon = NexioIcons.Delete,
                        contentDescription = removeContentDescription,
                        tint = NexioTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        },
    ) {
        NexioText(
            text = song.name,
            style = NexioTheme.textStyles.headline1,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        NexioText(
            text = if (song.album.isBlank()) song.artist else "${song.artist} · ${song.album}",
            style = NexioTheme.textStyles.body2,
            color = NexioTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
