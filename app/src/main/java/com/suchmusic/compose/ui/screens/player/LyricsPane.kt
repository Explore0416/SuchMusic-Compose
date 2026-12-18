package com.suchmusic.compose.ui.screens.player

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.haooz.nexioui.basiccomponent.BasicComponent
import com.haooz.nexioui.icon.NexioIcons
import com.haooz.nexioui.icon.extended.Translate
import com.haooz.nexioui.progressindicator.CircularProgressIndicator
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.theme.NexioTheme
import com.suchmusic.compose.media.PlayerController
import com.suchmusic.compose.model.LyricLine
import com.suchmusic.compose.model.Lyrics
import com.suchmusic.compose.ui.components.AppIcon

/**
 * 歌词 / 翻译 / 进度高亮 / 自动居中滚动。
 *
 * 性能要点：这里只把 `progress` 当作 `State` 对象读进 `derivedStateOf`，
 * 每 200ms 的进度变化只在「跨过一行歌词」时才会触发重组，歌词列表不会随进度刷新。
 */
@Composable
fun LyricsPane(
    lyrics: Lyrics,
    loading: Boolean,
    controller: PlayerController,
    modifier: Modifier = Modifier,
    compact: Boolean = true,
) {
    val progressState = controller.progress.collectAsState()
    val currentIndex by remember(lyrics) {
        derivedStateOf { lyrics.indexAt(progressState.value) }
    }

    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        when {
            loading && lyrics.isEmpty -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                CircularProgressIndicator(progress = null, size = 20.dp, strokeWidth = 2.dp)
                NexioText(
                    text = "歌词加载中…",
                    style = NexioTheme.textStyles.footnote1,
                    color = NexioTheme.colorScheme.onSurfaceVariantSummary,
                    modifier = Modifier.padding(top = 10.dp),
                )
            }

            lyrics.isEmpty -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                AppIcon(
                    icon = NexioIcons.Translate,
                    contentDescription = null,
                    tint = NexioTheme.colorScheme.onSurfaceVariantSummary,
                    size = 28.dp,
                )
                NexioText(
                    text = "暂无歌词",
                    style = NexioTheme.textStyles.headline2,
                    color = NexioTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 10.dp),
                )
                NexioText(
                    text = "纯音乐或暂未收录歌词",
                    style = NexioTheme.textStyles.footnote1,
                    color = NexioTheme.colorScheme.onSurfaceVariantSummary,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }

            else -> LyricsList(
                lyrics = lyrics,
                currentIndex = currentIndex,
                compact = compact,
                onLineClick = { controller.seekTo(it) },
            )
        }
    }
}

@Composable
private fun LyricsList(
    lyrics: Lyrics,
    currentIndex: Int,
    compact: Boolean,
    onLineClick: (Long) -> Unit,
) {
    val listState = rememberLazyListState()
    val density = LocalDensity.current
    val userDragging by listState.interactionSource.collectIsDraggedAsState()

    LaunchedEffect(currentIndex, lyrics, userDragging) {
        if (userDragging || listState.isScrollInProgress) return@LaunchedEffect
        val target = currentIndex.coerceIn(0, lyrics.lines.lastIndex)
        val viewport = listState.layoutInfo.viewportSize.height
        if (viewport > 0) {
            val centerOffset = with(density) { 28.dp.roundToPx() } - viewport / 2
            listState.animateScrollToItem(index = target, scrollOffset = centerOffset)
        } else {
            listState.scrollToItem(target)
        }
    }

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(vertical = if (compact) 72.dp else 140.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        itemsIndexed(
            items = lyrics.lines,
            key = { index, _ -> "lyric-$index" },
        ) { index, line ->
            LyricLineItem(
                line = line,
                active = index == currentIndex,
                onClick = { onLineClick(line.timeMs) },
            )
        }
    }
}

@Composable
private fun LyricLineItem(
    line: LyricLine,
    active: Boolean,
    onClick: () -> Unit,
) {
    val color by animateColorAsState(
        targetValue = if (active) NexioTheme.colorScheme.primary else NexioTheme.colorScheme.onSurfaceVariantSummary,
        animationSpec = tween(durationMillis = 240),
        label = "lyricColor",
    )
    val translationColor by animateColorAsState(
        targetValue = if (active) NexioTheme.colorScheme.onSurfaceVariant else NexioTheme.colorScheme.onSurfaceVariantSummary,
        animationSpec = tween(durationMillis = 240),
        label = "lyricTranslationColor",
    )
    val scale by animateFloatAsState(
        targetValue = if (active) 1.02f else 0.96f,
        animationSpec = tween(durationMillis = 240),
        label = "lyricScale",
    )

    BasicComponent(
        modifier = Modifier.fillMaxWidth(),
        onClick = onClick,
        onClickLabel = "跳到这一句歌词",
        insideMargin = PaddingValues(horizontal = 20.dp, vertical = 4.dp),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().graphicsLayer {
                scaleX = scale
                scaleY = scale
            },
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            NexioText(
                text = line.text,
                style = NexioTheme.textStyles.body1.copy(
                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                    lineHeight = 23.sp,
                ),
                color = color,
                textAlign = TextAlign.Center,
            )
            line.translation?.let { translation ->
                NexioText(
                    text = translation,
                    style = NexioTheme.textStyles.footnote1,
                    color = translationColor,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
        }
    }
}
