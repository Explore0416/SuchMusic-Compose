package com.suchmusic.compose.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.haooz.nexioui.basiccomponent.BasicComponent
import com.haooz.nexioui.icon.NexioIcons
import com.haooz.nexioui.icon.basic.FastForward
import com.haooz.nexioui.icon.extended.Pause
import com.haooz.nexioui.icon.extended.Play
import com.haooz.nexioui.iconbutton.IconButton
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.softglass.backdrop.GlassBackdrop
import com.suchmusic.compose.LocalAppContainer

/**
 * 迷你播放条：悬浮在底部导航之上，玻璃档（ARCH §9.2 第 2 条）。
 *
 * 没有当前曲目时整条不出现（不占位），有曲目后点整条进播放页。
 */
@Composable
fun MiniPlayerBar(
    backdrop: GlassBackdrop,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val container = LocalAppContainer.current
    val controller = container.playerController
    val state by controller.state.collectAsState()
    val song = state.current ?: return

    GlassBar(
        backdrop = backdrop,
        modifier = modifier.fillMaxWidth(),
        cornerRadius = 22.dp,
    ) {
        BasicComponent(
            onClick = onClick,
            onClickLabel = "打开播放页",
            role = Role.Button,
            insideMargin = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp, vertical = 8.dp),
            startAction = { CoverArt(url = song.coverUrl, size = 44.dp, cornerRadius = 10.dp) },
            endActions = {
                IconButton(
                    onClick = { controller.toggle() },
                    backdrop = backdrop,
                    icon = if (state.isPlaying) NexioIcons.Pause else NexioIcons.Play,
                    contentDescription = if (state.isPlaying) "暂停" else "播放",
                    buttonHeight = 36.dp,
                    iconSize = 20.dp,
                )
                IconButton(
                    onClick = { controller.playNext() },
                    backdrop = backdrop,
                    contentDescription = "下一首",
                    buttonHeight = 36.dp,
                ) {
                    AppIcon(
                        icon = NexioIcons.Basic.FastForward,
                        contentDescription = null,
                        tint = NexioTheme.colorScheme.onSurface,
                        modifier = Modifier.graphicsLayer { scaleX = 1f },
                    )
                }
            },
        ) {
            // 高度写死一个整数值：与封面 44dp 对齐，保证行高稳定
            Row(
                modifier = Modifier.fillMaxWidth().height(44.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.fillMaxWidth()) {
                    NexioText(
                        text = song.name,
                        style = NexioTheme.textStyles.headline2,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    NexioText(
                        text = state.error ?: song.artist,
                        style = NexioTheme.textStyles.footnote1,
                        color = if (state.error != null) {
                            NexioTheme.colorScheme.error
                        } else {
                            NexioTheme.colorScheme.onSurfaceVariant
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}
