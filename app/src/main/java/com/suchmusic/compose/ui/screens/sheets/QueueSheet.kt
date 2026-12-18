package com.suchmusic.compose.ui.screens.sheets

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.haooz.nexioui.blurbottomsheet.BlurBottomSheet
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.textbutton.TextButton
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.softglass.backdrop.GlassBackdrop
import com.haooz.softglass.shape.continuousBackground
import com.suchmusic.compose.core.formatDuration
import com.suchmusic.compose.ui.components.SongRow
import com.suchmusic.compose.ui.theme.LocalGraph

/**
 * 播放队列弹层：跳播 / 移除 / 清空；当前曲目高亮。
 */
@Composable
fun QueueSheet(
    show: Boolean,
    backdrop: GlassBackdrop,
    onDismissRequest: () -> Unit,
) {
    val graph = LocalGraph.current
    val controller = graph.playerController
    val state by controller.state.collectAsState()

    BlurBottomSheet(
        show = show,
        title = "播放队列 · ${state.queue.size} 首",
        onDismissRequest = onDismissRequest,
        liquidGlassBackdrop = backdrop,
        contentRecordKey = "queue-sheet",
        endAction = {
            if (state.queue.isNotEmpty()) {
                TextButton(
                    text = "清空",
                    onClick = { controller.clearQueue() },
                    backdrop = backdrop,
                    primary = false,
                )
            }
        },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(bottom = 16.dp),
        ) {
            if (state.queue.isEmpty()) {
                Box(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 36.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    NexioText(
                        text = "队列是空的，去搜索里点一首吧",
                        style = NexioTheme.textStyles.body2,
                        color = NexioTheme.colorScheme.onSurfaceVariantSummary,
                    )
                }
            } else {
                state.queue.forEachIndexed { index, song ->
                    key("${song.key}#$index") {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 8.dp)
                                .continuousBackground(
                                    color = if (index == state.index) {
                                        NexioTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                                    } else {
                                        androidx.compose.ui.graphics.Color.Transparent
                                    },
                                    cornerRadius = 16.dp,
                                ),
                        ) {
                            SongRow(
                                song = song,
                                onClick = { controller.playAt(index) },
                                trailingText = if (index == state.index) "播放中" else formatDuration(song.durationMs),
                                onRemove = { controller.removeAt(index) },
                                removeDescription = "从队列移除 ${song.name}",
                            )
                        }
                    }
                }
            }
        }
    }
}
