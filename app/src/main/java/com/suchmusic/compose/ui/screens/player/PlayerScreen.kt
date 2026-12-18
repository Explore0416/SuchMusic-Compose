package com.suchmusic.compose.ui.screens.player

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.haooz.nexioui.arrowpreference.ArrowPreference
import com.haooz.nexioui.blurbottomsheet.BlurBottomSheet
import com.haooz.nexioui.button.ButtonDefaults
import com.haooz.nexioui.button.FlatTextButton
import com.haooz.nexioui.divider.HorizontalDivider
import com.haooz.nexioui.icon.NexioIcons
import com.haooz.nexioui.icon.basic.FastForward
import com.haooz.nexioui.icon.extended.ChevronBackward
import com.haooz.nexioui.icon.extended.Pause
import com.haooz.nexioui.icon.extended.Play
import com.haooz.nexioui.iconbutton.IconButton
import com.haooz.nexioui.overlaydialog.overlayDialogBackdrop
import com.haooz.nexioui.progressindicator.CircularProgressIndicator
import com.haooz.nexioui.scaffold.Scaffold
import com.haooz.nexioui.slider.Slider
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.softglass.backdrop.GlassBackdrop
import com.haooz.softglass.backdrop.backdrops.layerBackdrop
import com.haooz.softglass.backdrop.backdrops.rememberLayerBackdrop
import com.suchmusic.compose.LocalAppContainer
import com.suchmusic.compose.player.PlayMode
import com.suchmusic.compose.player.PlayerController
import com.suchmusic.compose.player.PlayerState
import com.suchmusic.compose.ui.components.AppIcon
import com.suchmusic.compose.ui.components.CoverArt
import com.suchmusic.compose.ui.components.LocalPageBackdrop
import com.suchmusic.compose.ui.components.formatDuration
import com.suchmusic.compose.ui.nav.NavController
import com.suchmusic.compose.ui.screens.sheets.LyricPickerSheet
import com.suchmusic.compose.ui.screens.sheets.QueueSheet
import com.suchmusic.compose.ui.screens.sheets.SoundEffectSheet
import com.suchmusic.compose.ui.theme.WidthClass
import com.suchmusic.compose.ui.theme.rememberWidthClass

/** 底部四入口（玻璃横条）自身高度 + 留白的预估值，内容统一让出这么多。 */
private val BottomBarReserved = 96.dp

/**
 * 播放页（ARCH §9.4）：
 * - 竖屏单列：封面 → 歌名/歌手 → 进度 → 控制行 → 歌词 → 底部四入口
 * - 宽 ≥ 600dp：左播放器 ｜ 右歌词，底部四入口仍居中横排
 *
 * 底部四入口是玻璃横条，与带 `layerBackdrop` 的 `Scaffold` **同级**（ARCH §9.2 第 2 条）。
 */
@Composable
fun PlayerScreen(nav: NavController) {
    val container = LocalAppContainer.current
    val controller = container.playerController
    val state by controller.state.collectAsState()
    val pageBackdrop = rememberLayerBackdrop()
    val compact = rememberWidthClass() == WidthClass.Compact

    var showQueue by remember { mutableStateOf(false) }
    var showLyricPicker by remember { mutableStateOf(false) }
    var showSoundEffect by remember { mutableStateOf(false) }
    var showMore by remember { mutableStateOf(false) }

    CompositionLocalProvider(LocalPageBackdrop provides pageBackdrop) {
        val dialogBackdrop = overlayDialogBackdrop(pageBackdrop)

        Box(Modifier.fillMaxSize()) {
            Scaffold(
                modifier = Modifier.fillMaxSize().layerBackdrop(pageBackdrop),
                containerColor = NexioTheme.colorScheme.background,
            ) { padding ->
                if (compact) {
                    Column(
                        modifier = Modifier.fillMaxSize().padding(padding).padding(bottom = BottomBarReserved),
                    ) {
                        NowPlayingPane(
                            state = state,
                            controller = controller,
                            backdrop = pageBackdrop,
                            compact = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        LyricList(
                            lyrics = state.lyrics,
                            positionMs = state.positionMs,
                            modifier = Modifier.fillMaxWidth().weight(1f),
                        )
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxSize().padding(padding).padding(bottom = BottomBarReserved),
                    ) {
                        NowPlayingPane(
                            state = state,
                            controller = controller,
                            backdrop = pageBackdrop,
                            compact = false,
                            modifier = Modifier.weight(1f).fillMaxHeight(),
                        )
                        LyricList(
                            lyrics = state.lyrics,
                            positionMs = state.positionMs,
                            modifier = Modifier.weight(1f).fillMaxHeight(),
                        )
                    }
                }
            }

            IconButton(
                onClick = { nav.pop() },
                backdrop = pageBackdrop,
                icon = NexioIcons.ChevronBackward,
                contentDescription = "返回",
                modifier = Modifier.align(Alignment.TopStart).statusBarsPadding().padding(start = 8.dp, top = 8.dp),
            )

            PlayerBottomActions(
                backdrop = pageBackdrop,
                onOpenQueue = { showQueue = true },
                onOpenLyrics = { showLyricPicker = true },
                onOpenSoundEffect = { showSoundEffect = true },
                onOpenMore = { showMore = true },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(bottom = 12.dp),
            )
        }

        QueueSheet(
            show = showQueue,
            backdrop = dialogBackdrop,
            onDismissRequest = { showQueue = false },
        )
        LyricPickerSheet(
            show = showLyricPicker,
            backdrop = dialogBackdrop,
            onDismissRequest = { showLyricPicker = false },
        )
        SoundEffectSheet(
            show = showSoundEffect,
            backdrop = dialogBackdrop,
            onDismissRequest = { showSoundEffect = false },
        )
        MoreSheet(
            show = showMore,
            backdrop = dialogBackdrop,
            onDismissRequest = { showMore = false },
            onOpenQueue = { showMore = false; showQueue = true },
            onOpenLyrics = { showMore = false; showLyricPicker = true },
            onOpenSoundEffect = { showMore = false; showSoundEffect = true },
        )
    }
}

/** 播放器主体（封面 + 歌名 + 进度 + 控制行），竖/横两种形态共用。 */
@Composable
private fun NowPlayingPane(
    state: PlayerState,
    controller: PlayerController,
    backdrop: GlassBackdrop,
    compact: Boolean,
    modifier: Modifier = Modifier,
) {
    // 拖动期用本地值，松手才 seek —— 否则每 250ms 的进度回写会把手指顶回去
    var dragging by remember { mutableStateOf(false) }
    var dragValue by remember { mutableStateOf(0f) }

    val durationMs = state.durationMs
    val progress = if (dragging) dragValue else state.progress
    val positionMs = if (dragging) (dragValue * durationMs).toLong() else state.positionMs

    Column(
        modifier = modifier.fillMaxWidth().padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // 让开顶部悬浮的返回按钮
        Spacer(Modifier.height(if (compact) 52.dp else 68.dp))

        CoverArt(
            url = state.current?.coverUrl,
            size = if (compact) 220.dp else 300.dp,
            cornerRadius = 26.dp,
        )
        Spacer(Modifier.height(18.dp))
        NexioText(
            text = state.current?.name ?: "还没有在播放的歌曲",
            style = NexioTheme.textStyles.title3,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        NexioText(
            text = state.current?.artist ?: "去首页或搜索挑一首",
            style = NexioTheme.textStyles.body2,
            color = NexioTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 4.dp),
        )

        // 状态行：缓冲转圈 / 错误 + 重试
        Box(
            modifier = Modifier.fillMaxWidth().height(28.dp).padding(top = 8.dp),
            contentAlignment = Alignment.Center,
        ) {
            when {
                state.error != null -> Row(verticalAlignment = Alignment.CenterVertically) {
                    NexioText(
                        text = state.error.orEmpty(),
                        style = NexioTheme.textStyles.footnote1,
                        color = NexioTheme.colorScheme.error,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    FlatTextButton(
                        text = "重试",
                        onClick = { controller.toggle() },
                        colors = ButtonDefaults.textButtonColors(),
                    )
                }

                state.isBuffering -> CircularProgressIndicator(
                    progress = null,
                    size = 18.dp,
                    strokeWidth = 2.dp,
                )

                else -> Unit
            }
        }

        Slider(
            value = progress,
            onValueChange = {
                dragging = true
                dragValue = it
            },
            onValueChangeFinished = {
                controller.seekTo((dragValue * durationMs).toLong())
                dragging = false
            },
            modifier = Modifier.fillMaxWidth(),
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            NexioText(
                text = formatDuration(positionMs),
                style = NexioTheme.textStyles.footnote1,
                color = NexioTheme.colorScheme.onSurfaceVariantSummary,
            )
            NexioText(
                text = formatDuration(durationMs),
                style = NexioTheme.textStyles.footnote1,
                color = NexioTheme.colorScheme.onSurfaceVariantSummary,
            )
        }

        Spacer(Modifier.height(6.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FlatTextButton(
                text = state.mode.label,
                onClick = { controller.setMode(state.mode.next()) },
                colors = ButtonDefaults.textButtonColors(),
            )
            IconButton(
                onClick = { controller.playPrevious() },
                backdrop = backdrop,
                contentDescription = "上一首",
                buttonHeight = 42.dp,
            ) {
                AppIcon(
                    icon = NexioIcons.Basic.FastForward,
                    contentDescription = null,
                    tint = NexioTheme.colorScheme.onSurface,
                    // 库里没有 FastBackward，镜像 FastForward 当上一首
                    modifier = Modifier.graphicsLayer { scaleX = -1f },
                )
            }
            IconButton(
                onClick = { controller.toggle() },
                backdrop = backdrop,
                icon = if (state.isPlaying) NexioIcons.Pause else NexioIcons.Play,
                contentDescription = if (state.isPlaying) "暂停" else "播放",
                buttonHeight = 56.dp,
                iconSize = 28.dp,
            )
            IconButton(
                onClick = { controller.playNext() },
                backdrop = backdrop,
                contentDescription = "下一首",
                buttonHeight = 42.dp,
            ) {
                AppIcon(
                    icon = NexioIcons.Basic.FastForward,
                    contentDescription = null,
                    tint = NexioTheme.colorScheme.onSurface,
                )
            }
        }
    }
}

/** 「更多」弹层：队列 / 歌词 / 音效的入口（ARCH §9.4 的 more）。 */
@Composable
private fun MoreSheet(
    show: Boolean,
    backdrop: GlassBackdrop,
    onDismissRequest: () -> Unit,
    onOpenQueue: () -> Unit,
    onOpenLyrics: () -> Unit,
    onOpenSoundEffect: () -> Unit,
) {
    BlurBottomSheet(
        show = show,
        title = "更多",
        onDismissRequest = onDismissRequest,
        liquidGlassBackdrop = backdrop,
        contentRecordKey = "player-more",
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
            ArrowPreference(title = "播放队列", summary = "查看、跳播、移除队列曲目", onClick = onOpenQueue)
            HorizontalDivider()
            ArrowPreference(title = "歌词搜索", summary = "在本地歌词库里找一版可用的歌词", onClick = onOpenLyrics)
            HorizontalDivider()
            ArrowPreference(title = "音效", summary = "均衡器预设与音量增益", onClick = onOpenSoundEffect)
        }
    }
}

/** 播放模式轮转：顺序 → 列表循环 → 单曲循环 → 随机。 */
private fun PlayMode.next(): PlayMode = when (this) {
    PlayMode.Sequential -> PlayMode.RepeatAll
    PlayMode.RepeatAll -> PlayMode.RepeatOne
    PlayMode.RepeatOne -> PlayMode.Shuffle
    PlayMode.Shuffle -> PlayMode.Sequential
}
