package com.suchmusic.compose.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.haooz.nexioui.basiccomponent.BasicComponent
import com.haooz.nexioui.icon.NexioIcons
import com.haooz.nexioui.icon.basic.FastForward
import com.haooz.nexioui.icon.extended.Pause
import com.haooz.nexioui.icon.extended.Play
import com.haooz.nexioui.iconbutton.IconButton
import com.haooz.nexioui.progressindicator.CircularProgressIndicator
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.softglass.backdrop.GlassBackdrop
import com.haooz.softglass.shape.continuousBackground
import com.suchmusic.compose.ui.theme.LocalGraph

/**
 * 全局迷你播放条：悬浮在内容之上、底部导航之上（与录制层互为兄弟）。
 *
 * 进度细线由小节点单独订阅 `progress` Flow，不影响整条重组。
 */
@Composable
fun MiniPlayerBar(
    backdrop: GlassBackdrop,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val graph = LocalGraph.current
    val controller = graph.playerController
    val state by controller.state.collectAsState()
    val song = state.current ?: return

    GlassSurface(
        backdrop = backdrop,
        modifier = modifier.fillMaxWidth(),
        cornerRadius = 26.dp,
    ) {
        BasicComponent(
            onClick = onClick,
            onClickLabel = "打开播放页",
            role = Role.Button,
            insideMargin = PaddingValues(start = 12.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
            startAction = {
                Artwork(url = song.coverUrl, size = 46.dp, cornerRadius = 13.dp)
            },
            endActions = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = { controller.toggle() },
                        backdrop = backdrop,
                        contentDescription = if (state.isPlaying) "暂停" else "播放",
                        buttonHeight = 38.dp,
                        iconSize = 20.dp,
                        icon = if (state.isPlaying) NexioIcons.Pause else NexioIcons.Play,
                    )
                    Spacer(Modifier.width(2.dp))
                    IconButton(
                        onClick = { controller.playNext() },
                        backdrop = backdrop,
                        contentDescription = "下一首",
                        buttonHeight = 38.dp,
                    ) {
                        AppIcon(
                            icon = NexioIcons.Basic.FastForward,
                            contentDescription = null,
                            tint = NexioTheme.colorScheme.onSurface,
                            size = 20.dp,
                            modifier = Modifier.graphicsLayer { scaleX = 1f },
                        )
                    }
                }
            },
        ) {
            Column(modifier = Modifier.fillMaxWidth().padding(end = 4.dp)) {
                NexioText(
                    text = song.name,
                    style = NexioTheme.textStyles.headline2,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (state.isBuffering) {
                        CircularProgressIndicator(progress = null, size = 11.dp, strokeWidth = 1.5.dp)
                        Spacer(Modifier.width(5.dp))
                    }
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
                MiniProgressLine(
                    durationMs = state.durationMs,
                    modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                )
            }
        }
    }
}

/** 迷你条底部 2dp 进度线（独立订阅进度 Flow）。 */
@Composable
private fun MiniProgressLine(durationMs: Long, modifier: Modifier = Modifier) {
    val controller = LocalGraph.current.playerController
    val position by controller.progress.collectAsState()
    val ratio = if (durationMs > 0L) (position.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) else 0f
    val track = NexioTheme.colorScheme.surfaceVariant
    val fill = NexioTheme.colorScheme.primary
    Box(modifier = modifier.height(2.dp).continuousBackground(track, 1.dp)) {
        if (ratio > 0f) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(ratio)
                    .height(2.dp)
                    .continuousBackground(fill, 1.dp),
            )
        }
    }
}
