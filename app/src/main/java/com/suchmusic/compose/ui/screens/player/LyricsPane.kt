package com.suchmusic.compose.ui.screens.player

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.haooz.nexioui.basiccomponent.BasicComponent
import com.haooz.nexioui.icon.NexioIcons
import com.haooz.nexioui.icon.extended.ChevronForward
import com.haooz.nexioui.icon.extended.Translate
import com.haooz.nexioui.overscroll.overScrollVertical
import com.haooz.nexioui.progressindicator.CircularProgressIndicator
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.softglass.shape.continuousBackground
import com.haooz.softglass.shape.continuousBorder
import com.suchmusic.compose.media.PlayerController
import com.suchmusic.compose.model.LyricLine
import com.suchmusic.compose.model.Lyrics
import com.suchmusic.compose.ui.components.AppIcon
import com.suchmusic.compose.ui.theme.SuchDesign

/**
 * 封面视图下的 2 行同步歌词轻预览（只订阅 derivedStateOf 行下标，跨句才重组；点击切入全屏沉浸歌词）。
 */
@Composable
fun LyricsPreviewStrip(
    lyrics: Lyrics,
    loading: Boolean,
    controller: PlayerController,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val progressState = controller.progress.collectAsState()
    val currentIndex by remember(lyrics) {
        derivedStateOf { lyrics.indexAt(progressState.value) }
    }
    val activeLine = if (currentIndex in lyrics.lines.indices) lyrics.lines[currentIndex] else null
    val nextLine = if (currentIndex + 1 in lyrics.lines.indices) lyrics.lines[currentIndex + 1] else null
    val isDark = NexioTheme.isDark
    val stripBg = if (isDark) {
        NexioTheme.colorScheme.surfaceContainer.copy(alpha = 0.50f)
    } else {
        Color.White.copy(alpha = 0.66f)
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .continuousBackground(stripBg, 18.dp)
            .continuousBorder(0.75.dp, SuchDesign.cardBorder(), 18.dp)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.Button,
                onClickLabel = "展开全屏歌词",
                onClick = onClick,
            )
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
            when {
                loading && lyrics.isEmpty -> NexioText(
                    text = "歌词加载中…",
                    style = NexioTheme.textStyles.footnote1,
                    color = NexioTheme.colorScheme.onSurfaceVariantSummary,
                )

                lyrics.isEmpty -> NexioText(
                    text = "暂无歌词 · 点击查看",
                    style = NexioTheme.textStyles.footnote1,
                    color = NexioTheme.colorScheme.onSurfaceVariantSummary,
                )

                else -> AnimatedContent(
                    targetState = currentIndex,
                    transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(180)) },
                    label = "previewLyric",
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        NexioText(
                            text = activeLine?.text ?: lyrics.lines.first().text,
                            style = NexioTheme.textStyles.body1.copy(
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold,
                            ),
                            color = NexioTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        val sub = activeLine?.translation ?: nextLine?.text
                        if (!sub.isNullOrBlank()) {
                            NexioText(
                                text = sub,
                                style = NexioTheme.textStyles.footnote1,
                                color = NexioTheme.colorScheme.onSurfaceVariantSummary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(top = 2.dp),
                            )
                        }
                    }
                }
            }
        }
        AppIcon(
            icon = NexioIcons.ChevronForward,
            contentDescription = null,
            tint = NexioTheme.colorScheme.onSurfaceVariantSummary.copy(alpha = 0.72f),
            size = 15.dp,
            modifier = Modifier.padding(start = 8.dp),
        )
    }
}

/**
 * 沉浸式歌词面板：上下柔雾渐隐边缘 + 居中高亮滚动 + 弹簧字号缩放 + 翻译配对 + 点句跳转。
 *
 * 性能要点：`progress` 只在 `derivedStateOf` 里折算为行号，每 200ms 刷新只在跨句时触发重组。
 */
@Composable
fun LyricsPane(
    lyrics: Lyrics,
    loading: Boolean,
    controller: PlayerController,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
) {
    val progressState = controller.progress.collectAsState()
    val currentIndex by remember(lyrics) {
        derivedStateOf { lyrics.indexAt(progressState.value) }
    }
    val accent = if (NexioTheme.isDark) SuchDesign.BlueDark else SuchDesign.BlueLight

    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        when {
            loading && lyrics.isEmpty -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                CircularProgressIndicator(progress = null, size = 24.dp, strokeWidth = 2.2.dp)
                NexioText(
                    text = "歌词加载中…",
                    style = NexioTheme.textStyles.footnote1,
                    color = NexioTheme.colorScheme.onSurfaceVariantSummary,
                    modifier = Modifier.padding(top = 12.dp),
                )
            }

            lyrics.isEmpty -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Box(
                    modifier = Modifier
                        .size(56.dp)
                        .continuousBackground(SuchDesign.bentoTint(accent), 18.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    AppIcon(
                        icon = NexioIcons.Translate,
                        contentDescription = null,
                        tint = accent,
                        size = 26.dp,
                    )
                }
                NexioText(
                    text = "暂无歌词",
                    style = NexioTheme.textStyles.headline2.copy(fontWeight = FontWeight.SemiBold),
                    color = NexioTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(top = 12.dp),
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
            val centerOffset = with(density) { 36.dp.roundToPx() } - viewport / 2
            listState.animateScrollToItem(index = target, scrollOffset = centerOffset)
        } else {
            listState.scrollToItem(target)
        }
    }

    LazyColumn(
        state = listState,
        modifier = Modifier
            .fillMaxSize()
            .overScrollVertical()
            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
            .drawWithContent {
                drawContent()
                drawRect(
                    brush = Brush.verticalGradient(
                        0.0f to Color.Transparent,
                        0.12f to Color.Black,
                        0.86f to Color.Black,
                        1.0f to Color.Transparent,
                    ),
                    blendMode = BlendMode.DstIn,
                )
            },
        contentPadding = PaddingValues(vertical = if (compact) 84.dp else 156.dp),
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
        targetValue = if (active) {
            NexioTheme.colorScheme.onSurface
        } else {
            NexioTheme.colorScheme.onSurfaceVariantSummary.copy(alpha = 0.46f)
        },
        animationSpec = tween(durationMillis = 260),
        label = "lyricColor",
    )
    val translationColor by animateColorAsState(
        targetValue = if (active) {
            NexioTheme.colorScheme.primary
        } else {
            NexioTheme.colorScheme.onSurfaceVariantSummary.copy(alpha = 0.36f)
        },
        animationSpec = tween(durationMillis = 260),
        label = "lyricTranslationColor",
    )
    val scale by animateFloatAsState(
        targetValue = if (active) 1.06f else 0.94f,
        animationSpec = spring(dampingRatio = 0.80f, stiffness = 360f),
        label = "lyricScale",
    )

    BasicComponent(
        modifier = Modifier.fillMaxWidth(),
        onClick = onClick,
        onClickLabel = "跳到这一句歌词",
        insideMargin = PaddingValues(horizontal = 24.dp, vertical = 10.dp),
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
                style = NexioTheme.textStyles.title4.copy(
                    fontSize = 20.sp,
                    fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                    lineHeight = 29.sp,
                    letterSpacing = if (active) (-0.2).sp else 0.sp,
                ),
                color = color,
                textAlign = TextAlign.Center,
            )
            line.translation?.let { translation ->
                NexioText(
                    text = translation,
                    style = NexioTheme.textStyles.body2.copy(
                        lineHeight = 21.sp,
                        fontWeight = if (active) FontWeight.Medium else FontWeight.Normal,
                    ),
                    color = translationColor,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
        }
    }
}
