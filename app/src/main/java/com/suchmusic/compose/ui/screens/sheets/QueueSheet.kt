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
import com.suchmusic.compose.LocalAppContainer
import com.suchmusic.compose.ui.components.SongRow
import com.suchmusic.compose.ui.components.formatDuration

/**
 * 播放队列弹层：查看 / 跳播 / 移除 / 清空。
 *
 * `liquidGlassBackdrop` 用页面层（`overlayDialogBackdrop(pageBackdrop)`），玻璃控件不放进滚动内容里，
 * 避免「糊上糊」（AGENT §9.3）。
 */
@Composable
fun QueueSheet(
    show: Boolean,
    backdrop: GlassBackdrop,
    onDismissRequest: () -> Unit,
) {
    val container = LocalAppContainer.current
    val controller = container.playerController
    val state by controller.state.collectAsState()

    BlurBottomSheet(
        show = show,
        title = "播放队列",
        onDismissRequest = onDismissRequest,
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
        liquidGlassBackdrop = backdrop,
        contentRecordKey = "queue-sheet",
    ) {
        Column(modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
            if (state.queue.isEmpty()) {
                Box(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 32.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    NexioText(
                        text = "队列是空的，去搜索里点一首",
                        style = NexioTheme.textStyles.body2,
                        color = NexioTheme.colorScheme.onSurfaceVariantSummary,
                    )
                }
            } else {
                state.queue.forEachIndexed { index, song ->
                    // 队列可能含同 id 重复项，key 里带下标保证唯一
                    key("${song.key}#$index") {
                        SongRow(
                            song = song,
                            onClick = { controller.playQueue(state.queue, index) },
                            trailingText = if (index == state.index) {
                                "播放中"
                            } else {
                                formatDuration(song.durationMs)
                            },
                            onRemoveClick = { controller.removeAt(index) },
                        )
                    }
                }
            }
        }
    }
}
