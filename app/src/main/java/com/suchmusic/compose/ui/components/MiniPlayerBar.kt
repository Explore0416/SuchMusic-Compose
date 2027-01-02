package com.suchmusic.compose.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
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
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.haooz.nexioui.basiccomponent.BasicComponent
import com.haooz.nexioui.button.FlatIconButton
import com.haooz.nexioui.icon.NexioIcons
import com.haooz.nexioui.icon.extended.Pause
import com.haooz.nexioui.icon.extended.Play
import com.haooz.nexioui.icon.extended.Playlist
import com.haooz.nexioui.progressindicator.CircularProgressIndicator
import com.haooz.nexioui.progressindicator.ProgressIndicatorDefaults
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.softglass.backdrop.GlassBackdrop
import com.haooz.softglass.shape.ContinuousRoundedRectangle
import com.haooz.softglass.shape.continuousBackground
import com.suchmusic.compose.ui.theme.LocalGraph
import com.suchmusic.compose.ui.theme.SuchDesign
import kotlinx.coroutines.launch

/**
 * 悬浮液态玻璃迷你播放条（NexioUI SoftGlass × Gemini 极光微光）：
 * - 极净高颜值胶囊，播放时副标题自动同步当前实时歌词（无歌词则优雅展示歌手）
 * - 支持左右轻滑切歌（跟手弹簧阻尼回弹）
 * - 右侧极光渐变主播放键 + 队列入口（内部零玻璃嵌套）
 * - 底部 2.5dp 极光渐变进度细线独立订阅 `progress` Flow，零多余重组
 */
@Composable
fun MiniPlayerBar(
    backdrop: GlassBackdrop,
    onClick: () -> Unit,
    onOpenQueue: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val graph = LocalGraph.current
    val controller = graph.playerController
    val state by controller.state.collectAsState()
    val song = state.current ?: return

    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val skipThresholdPx = with(density) { 56.dp.toPx() }
    val dragOffsetX = remember { Animatable(0f) }

    val playButtonShape = remember { ContinuousRoundedRectangle(19.dp) }
    val playBrush = SuchDesign.accentGradientBrush()

    GlassSurface(
        backdrop = backdrop,
        modifier = modifier
            .fillMaxWidth()
            .graphicsLayer { translationX = dragOffsetX.value * 0.28f }
            .pointerInput(song.key) {
                var totalDrag = 0f
                detectHorizontalDragGestures(
                    onDragStart = { totalDrag = 0f },
                    onHorizontalDrag = { _, dragAmount ->
                        totalDrag = (totalDrag + dragAmount).coerceIn(-skipThresholdPx * 1.6f, skipThresholdPx * 1.6f)
                        scope.launch { dragOffsetX.snapTo(totalDrag) }
                    },
                    onDragEnd = {
                        when {
                            totalDrag <= -skipThresholdPx -> {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                controller.playNext()
                            }

                            totalDrag >= skipThresholdPx -> {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                controller.playPrevious()
                            }
                        }
                        scope.launch {
                            dragOffsetX.animateTo(0f, spring(dampingRatio = 0.72f, stiffness = 420f))
                        }
                    },
                    onDragCancel = {
                        scope.launch {
                            dragOffsetX.animateTo(0f, spring(dampingRatio = 0.72f, stiffness = 420f))
                        }
                    },
                )
            },
        cornerRadius = 28.dp,
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            BasicComponent(
                onClick = onClick,
                onClickLabel = "打开播放页",
                role = Role.Button,
                insideMargin = PaddingValues(start = 10.dp, end = 10.dp, top = 8.dp, bottom = 7.dp),
                startAction = {
                    Artwork(url = song.coverUrl, size = 44.dp, cornerRadius = 15.dp)
                },
                endActions = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(playButtonShape)
                                .background(playBrush)
                                .clickable(
                                    role = Role.Button,
                                    onClickLabel = if (state.isPlaying) "暂停" else "播放",
                                    onClick = { controller.toggle() },
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            when {
                                state.isBuffering -> CircularProgressIndicator(
                                    progress = null,
                                    size = 16.dp,
                                    strokeWidth = 2.dp,
                                    colors = ProgressIndicatorDefaults.progressIndicatorColors(
                                        foregroundColor = Color.White,
                                        backgroundColor = Color.White.copy(alpha = 0.25f),
                                    ),
                                )

                                state.isPlaying -> AppIcon(
                                    icon = NexioIcons.Pause,
                                    contentDescription = "暂停",
                                    tint = Color.White,
                                    size = 18.dp,
                                )

                                else -> AppIcon(
                                    icon = NexioIcons.Play,
                                    contentDescription = "播放",
                                    tint = Color.White,
                                    size = 18.dp,
                                )
                            }
                        }
                        if (onOpenQueue != null) {
                            Spacer(Modifier.width(4.dp))
                            FlatIconButton(
                                onClick = onOpenQueue,
                                backgroundColor = Color.Transparent,
                                cornerRadius = 16.dp,
                                minWidth = 36.dp,
                                minHeight = 36.dp,
                            ) {
                                AppIcon(
                                    icon = NexioIcons.Playlist,
                                    contentDescription = "播放队列",
                                    tint = NexioTheme.colorScheme.onSurface.copy(alpha = 0.80f),
                                    size = 20.dp,
                                )
                            }
                        }
                    }
                },
            ) {
                Column(modifier = Modifier.fillMaxWidth().padding(start = 11.dp, end = 6.dp)) {
                    NexioText(
                        text = song.name,
                        style = NexioTheme.textStyles.headline2.copy(fontWeight = FontWeight.SemiBold),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(2.dp))
                    MiniPlayerSubtitle(
                        artist = song.artist,
                        error = state.error,
                        isPlaying = state.isPlaying,
                        lyrics = state.lyrics,
                    )
                }
            }
            MiniProgressLine(
                durationMs = state.durationMs,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 20.dp, end = 20.dp, bottom = 4.dp),
            )
        }
    }
}

/** 迷你条副标题：播放且有歌词时自动显示实时当前句，否则优雅显示歌手名。 */
@Composable
private fun MiniPlayerSubtitle(
    artist: String,
    error: String?,
    isPlaying: Boolean,
    lyrics: com.suchmusic.compose.model.Lyrics,
) {
    if (error != null) {
        NexioText(
            text = error,
            style = NexioTheme.textStyles.footnote2,
            color = NexioTheme.colorScheme.error,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        return
    }
    if (!isPlaying || lyrics.isEmpty) {
        NexioText(
            text = artist,
            style = NexioTheme.textStyles.footnote2,
            color = NexioTheme.colorScheme.onSurfaceVariantSummary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        return
    }
    val progressState = LocalGraph.current.playerController.progress.collectAsState()
    val activeLine by remember(lyrics) {
        derivedStateOf {
            val idx = lyrics.indexAt(progressState.value)
            if (idx >= 0) lyrics.lines[idx].text.trim().takeIf { it.isNotEmpty() } else null
        }
    }
    NexioText(
        text = activeLine ?: artist,
        style = NexioTheme.textStyles.footnote2,
        color = if (activeLine != null) NexioTheme.colorScheme.primary else NexioTheme.colorScheme.onSurfaceVariantSummary,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}

/** 迷你条底部 2.5dp 极光进度细线（独立订阅进度 Flow，不触发父级重组）。 */
@Composable
private fun MiniProgressLine(durationMs: Long, modifier: Modifier = Modifier) {
    val controller = LocalGraph.current.playerController
    val position by controller.progress.collectAsState()
    val ratio = if (durationMs > 0L) (position.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) else 0f
    val track = NexioTheme.colorScheme.onSurface.copy(alpha = 0.08f)
    val fillBrush = SuchDesign.accentGradientBrush()
    val fillShape = remember { ContinuousRoundedRectangle(2.dp) }
    Box(modifier = modifier.height(2.5.dp).continuousBackground(track, 2.dp)) {
        if (ratio > 0f) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(ratio)
                    .height(2.5.dp)
                    .clip(fillShape)
                    .background(fillBrush),
            )
        }
    }
}
