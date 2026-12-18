package com.suchmusic.compose.ui.screens.player

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.theme.NexioTheme
import com.suchmusic.compose.data.model.Lyrics
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged

/**
 * 歌词区：按 250ms 的播放位置高亮当前行并自动滚动。
 *
 * 用户手滑期间停止跟随，停手 3 秒后恢复（ARCH T08 验收 ④）。
 * 自动滚动期间用 `autoScrolling` 屏蔽「滚动中 → 停跟随」的判断，否则自己把自己停掉。
 */
@Composable
fun LyricList(
    lyrics: Lyrics,
    positionMs: Long,
    modifier: Modifier = Modifier,
) {
    if (lyrics.isEmpty) {
        Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            NexioText(
                text = "暂无歌词",
                style = NexioTheme.textStyles.body2,
                color = NexioTheme.colorScheme.onSurfaceVariantSummary,
            )
        }
        return
    }

    val listState = rememberLazyListState()
    val currentIndex = lyrics.indexAt(positionMs)
    var following by remember { mutableStateOf(true) }
    var autoScrolling by remember { mutableStateOf(false) }

    LaunchedEffect(listState) {
        snapshotFlow { listState.isScrollInProgress }
            .distinctUntilChanged()
            .collect { scrolling ->
                if (scrolling && !autoScrolling) following = false
            }
    }
    LaunchedEffect(following) {
        if (following) return@LaunchedEffect
        delay(RESUME_FOLLOW_MS)
        following = true
    }
    LaunchedEffect(currentIndex, following) {
        if (!following || currentIndex < 0) return@LaunchedEffect
        autoScrolling = true
        try {
            // 当前行摆到中间偏上：往上留两行
            listState.animateScrollToItem((currentIndex - 2).coerceAtLeast(0))
        } finally {
            autoScrolling = false
        }
    }

    LazyColumn(
        state = listState,
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(vertical = 12.dp, horizontal = 16.dp),
    ) {
        itemsIndexed(
            items = lyrics.lines,
            key = { index, line -> "$index:${line.timeMs}" },
        ) { index, line ->
            val active = index == currentIndex
            Column(
                modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                NexioText(
                    text = line.text,
                    style = if (active) NexioTheme.textStyles.headline2 else NexioTheme.textStyles.body2,
                    color = if (active) {
                        NexioTheme.colorScheme.primary
                    } else {
                        NexioTheme.colorScheme.onSurfaceVariant
                    },
                    textAlign = TextAlign.Center,
                )
                val translation = lyrics.translated[line.timeMs]
                if (!translation.isNullOrBlank()) {
                    NexioText(
                        text = translation,
                        style = NexioTheme.textStyles.footnote1,
                        color = if (active) {
                            NexioTheme.colorScheme.onSurfaceVariant
                        } else {
                            NexioTheme.colorScheme.onSurfaceVariantSummary
                        },
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
    }
}

private const val RESUME_FOLLOW_MS = 3_000L
