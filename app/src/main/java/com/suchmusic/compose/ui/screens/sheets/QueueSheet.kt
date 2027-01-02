package com.suchmusic.compose.ui.screens.sheets

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.haooz.nexioui.blurbottomsheet.BlurBottomSheet
import com.haooz.nexioui.blurbottomsheet.LocalSheetContentBackdrop
import com.haooz.nexioui.blurbottomsheet.LocalSheetTopBarMaterial
import com.haooz.nexioui.icon.NexioIcons
import com.haooz.nexioui.icon.extended.Delete
import com.haooz.nexioui.iconbutton.IconButton
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.softglass.backdrop.GlassBackdrop
import com.suchmusic.compose.core.formatDuration
import com.suchmusic.compose.ui.components.SongRow
import com.suchmusic.compose.ui.theme.LocalGraph

/**
 * 播放队列弹层：LazyColumn 按需渲染长队列 + 打开自动定位到当前播放曲目 + 顶部一键清空。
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
    val listState = rememberLazyListState()

    LaunchedEffect(show, state.index) {
        if (show && state.index in state.queue.indices) {
            listState.scrollToItem((state.index - 2).coerceAtLeast(0))
        }
    }

    BlurBottomSheet(
        show = show,
        title = "播放队列 · ${state.queue.size} 首",
        dimBackground = true,
        onDismissRequest = onDismissRequest,
        liquidGlassBackdrop = backdrop,
        contentRecordKey = "queue-sheet",
        endAction = {
            if (state.queue.isNotEmpty()) {
                val material = LocalSheetTopBarMaterial.current
                IconButton(
                    onClick = { controller.clearQueue() },
                    backdrop = LocalSheetContentBackdrop.current ?: backdrop,
                    icon = NexioIcons.Delete,
                    contentDescription = "清空队列",
                    modifier = Modifier.padding(end = 16.dp),
                    iconSize = 21.dp,
                    backdropAlpha = material.backdropAlpha,
                    shadowAlpha = material.shadowAlpha,
                )
            }
        },
    ) {
        if (state.queue.isEmpty()) {
            Box(
                modifier = Modifier.fillMaxWidth().padding(vertical = 44.dp),
                contentAlignment = Alignment.Center,
            ) {
                NexioText(
                    text = "队列是空的，去发现或搜索里点一首吧",
                    style = NexioTheme.textStyles.body2,
                    color = NexioTheme.colorScheme.onSurfaceVariantSummary,
                )
            }
        } else {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxWidth().heightIn(max = 460.dp),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
            ) {
                itemsIndexed(
                    items = state.queue,
                    key = { index, song -> "${song.key}#$index" },
                    contentType = { _, _ -> "queue-song" },
                ) { index, song ->
                    val current = index == state.index
                    SongRow(
                        song = song,
                        onClick = { controller.playAt(index) },
                        isPlaying = current,
                        showSourceBadge = true,
                        trailingText = if (current) "播放中" else formatDuration(song.durationMs),
                        onRemove = { controller.removeAt(index) },
                        removeDescription = "从队列移除 ${song.name}",
                    )
                }
            }
        }
    }
}
