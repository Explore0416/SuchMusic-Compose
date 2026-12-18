package com.suchmusic.compose.ui.screens.player

import android.content.Context
import android.content.Intent
import android.os.Build
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.haooz.nexioui.arrowpreference.ArrowPreference
import com.haooz.nexioui.blurbottomsheet.BlurBottomSheet
import com.haooz.nexioui.button.Button
import com.haooz.nexioui.button.ButtonDefaults
import com.haooz.nexioui.button.FlatIconButton
import com.haooz.nexioui.button.FlatTextButton
import com.haooz.nexioui.divider.HorizontalDivider
import com.haooz.nexioui.icon.NexioIcons
import com.haooz.nexioui.icon.basic.FastForward
import com.haooz.nexioui.icon.extended.Add
import com.haooz.nexioui.icon.extended.ChevronBackward
import com.haooz.nexioui.icon.extended.Favorites
import com.haooz.nexioui.icon.extended.FavoritesFill
import com.haooz.nexioui.icon.extended.Info
import com.haooz.nexioui.icon.extended.More
import com.haooz.nexioui.icon.extended.Music
import com.haooz.nexioui.icon.extended.Pause
import com.haooz.nexioui.icon.extended.Play
import com.haooz.nexioui.icon.extended.Playlist
import com.haooz.nexioui.icon.extended.Share
import com.haooz.nexioui.icon.extended.Tune
import com.haooz.nexioui.iconbutton.IconButton
import com.haooz.nexioui.overlaydialog.OverlayDialog
import com.haooz.nexioui.overlaydialog.overlayDialogBackdrop
import com.haooz.nexioui.progressindicator.CircularProgressIndicator
import com.haooz.nexioui.progressindicator.ProgressIndicatorDefaults
import com.haooz.nexioui.scaffold.Scaffold
import com.haooz.nexioui.slider.Slider
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.textbutton.TextButton
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.softglass.backdrop.backdrops.layerBackdrop
import com.haooz.softglass.backdrop.backdrops.rememberLayerBackdrop
import com.haooz.softglass.shape.continuousBackground
import com.suchmusic.compose.core.formatDuration
import com.suchmusic.compose.media.PlayerController
import com.suchmusic.compose.media.PlayerState
import com.suchmusic.compose.model.Song
import com.suchmusic.compose.ui.components.AmbientBackground
import com.suchmusic.compose.ui.components.AppIcon
import com.suchmusic.compose.ui.components.Artwork
import com.suchmusic.compose.ui.components.GlassSurface
import com.suchmusic.compose.ui.components.LocalPageBackdrop
import com.suchmusic.compose.ui.nav.NavController
import com.suchmusic.compose.ui.screens.sheets.AddToPlaylistSheet
import com.suchmusic.compose.ui.screens.sheets.PlaylistNameDialog
import com.suchmusic.compose.ui.screens.sheets.QueueSheet
import com.suchmusic.compose.ui.screens.sheets.SoundEffectSheet
import com.suchmusic.compose.ui.theme.LocalGraph

/**
 * 全屏播放页：
 * - 竖屏（宽 < 600dp）：封面 → 歌名 → 进度 → 控制行 → 歌词
 * - 宽屏（≥ 600dp）：左播放器 ｜ 右歌词
 * - 背景随封面虚化 + 主题光晕；返回按钮与底部玻璃操作条是录制层的兄弟
 */
@Composable
fun PlayerScreen(nav: NavController) {
    val graph = LocalGraph.current
    val controller = graph.playerController
    val state by controller.state.collectAsState()
    val library by graph.libraryStore.state.collectAsState()
    val song = state.current
    val liked = song != null && library.liked.any { it.key == song.key }
    val context = LocalContext.current

    val pageBackdrop = rememberLayerBackdrop()
    val dialogBackdrop = overlayDialogBackdrop(pageBackdrop)
    val wide = LocalConfiguration.current.screenWidthDp >= 600

    var showQueue by remember { mutableStateOf(false) }
    var showEffects by remember { mutableStateOf(false) }
    var showMore by remember { mutableStateOf(false) }
    var showInfo by remember { mutableStateOf(false) }
    var addTarget by remember { mutableStateOf<Song?>(null) }
    var showCreatePlaylist by remember { mutableStateOf(false) }

    CompositionLocalProvider(LocalPageBackdrop provides pageBackdrop) {
        // 最外层 Scaffold 只做两件事：提供系统栏内边距 + 把弹层宿主画在所有内容（含玻璃操作条）之上
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = Color.Transparent,
        ) { outerPadding ->
            Box(modifier = Modifier.fillMaxSize()) {
                // 录制层：背景 + 播放器主体（被玻璃采样）
                Box(modifier = Modifier.fillMaxSize().layerBackdrop(pageBackdrop)) {
                    PlayerBackground(coverUrl = song?.coverUrl)
                    if (song == null) {
                        EmptyPlayer(
                            onBack = { nav.pop() },
                            modifier = Modifier.fillMaxSize().padding(outerPadding),
                        )
                    } else {
                        val contentModifier = Modifier
                            .fillMaxSize()
                            .padding(outerPadding)
                            .padding(bottom = 92.dp)
                        if (wide) {
                            WidePlayer(
                                state = state,
                                song = song,
                                controller = controller,
                                liked = liked,
                                onToggleLike = { graph.libraryStore.toggleLike(song) },
                                modifier = contentModifier,
                            )
                        } else {
                            CompactPlayer(
                                state = state,
                                song = song,
                                controller = controller,
                                liked = liked,
                                onToggleLike = { graph.libraryStore.toggleLike(song) },
                                modifier = contentModifier,
                            )
                        }
                    }
                }

                // 顶层玻璃控件（与录制层互为兄弟，避免自采样）
                IconButton(
                    onClick = { nav.pop() },
                    backdrop = pageBackdrop,
                    icon = NexioIcons.ChevronBackward,
                    contentDescription = "返回",
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .statusBarsPadding()
                        .padding(start = 8.dp, top = 4.dp),
                )

                if (song != null) {
                    PlayerDock(
                        backdrop = pageBackdrop,
                        onQueue = { showQueue = true },
                        onEffects = { showEffects = true },
                        onMore = { showMore = true },
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .navigationBarsPadding()
                            .padding(bottom = 10.dp),
                    )
                }
            }

            QueueSheet(show = showQueue, backdrop = dialogBackdrop, onDismissRequest = { showQueue = false })
            SoundEffectSheet(show = showEffects, backdrop = dialogBackdrop, onDismissRequest = { showEffects = false })
            MoreSheet(
                show = showMore,
                backdrop = dialogBackdrop,
                onDismissRequest = { showMore = false },
                onAddToPlaylist = {
                    showMore = false
                    addTarget = song
                },
                onShare = {
                    showMore = false
                    song?.let { shareSong(context, it) }
                },
                onShowInfo = {
                    showMore = false
                    showInfo = true
                },
            )
            AddToPlaylistSheet(
                show = addTarget != null,
                song = addTarget,
                backdrop = dialogBackdrop,
                onDismissRequest = { addTarget = null },
                onRequestCreate = { showCreatePlaylist = true },
                onAdded = { message ->
                    Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
                    addTarget = null
                },
            )
            PlaylistNameDialog(
                show = showCreatePlaylist,
                backdrop = dialogBackdrop,
                title = "新建歌单",
                confirmText = "创建",
                onDismissRequest = { showCreatePlaylist = false },
                onConfirm = { name ->
                    val id = graph.libraryStore.createPlaylist(name)
                    addTarget?.let { graph.libraryStore.addToPlaylist(id, it) }
                    showCreatePlaylist = false
                    addTarget = null
                    Toast.makeText(context, "已创建并添加到「$name」", Toast.LENGTH_SHORT).show()
                },
            )
            if (song != null) {
                SongInfoDialog(
                    show = showInfo,
                    song = song,
                    backdrop = dialogBackdrop,
                    onDismissRequest = { showInfo = false },
                )
            }
        }
    }
}

/** 背景：封面降采样虚化 + 主题光晕 + 语义色渐变蒙层，保证文字可读。 */
@Composable
private fun PlayerBackground(coverUrl: String?) {
    val loader = LocalGraph.current.artworkLoader
    var bitmap by remember(coverUrl) { mutableStateOf(loader.peek(coverUrl)) }
    LaunchedEffect(coverUrl) {
        if (!coverUrl.isNullOrBlank()) {
            loader.load(coverUrl, 256)?.let { bitmap = it }
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        AmbientBackground(modifier = Modifier.fillMaxSize())
        val image = bitmap
        if (image != null) {
            val blurModifier = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) Modifier.blur(64.dp) else Modifier
            Image(
                bitmap = image.asImageBitmap(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        alpha = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) 0.42f else 0.20f
                        scaleX = 1.3f
                        scaleY = 1.3f
                    }
                    .then(blurModifier),
            )
        }
        val base = NexioTheme.colorScheme.background
        Box(
            modifier = Modifier.fillMaxSize().background(
                Brush.verticalGradient(
                    listOf(base.copy(alpha = 0.46f), base.copy(alpha = 0.86f)),
                ),
            ),
        )
    }
}

@Composable
private fun CompactPlayer(
    state: PlayerState,
    song: Song,
    controller: PlayerController,
    liked: Boolean,
    onToggleLike: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BoxWithConstraints(modifier = modifier) {
        val artSize = minOf(maxWidth * 0.72f, maxHeight * 0.40f).coerceIn(168.dp, 320.dp)
        Column(
            modifier = Modifier.fillMaxSize().padding(horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(Modifier.height(40.dp))
            Artwork(url = song.coverUrl, size = artSize, cornerRadius = 28.dp)
            Spacer(Modifier.height(14.dp))
            TrackTitle(song = song, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(8.dp))
            key(song.key) {
                ProgressSection(controller = controller, durationMs = state.durationMs)
                Spacer(Modifier.height(2.dp))
                ControlsRow(
                    state = state,
                    controller = controller,
                    liked = liked,
                    onToggleLike = onToggleLike,
                )
            }
            Spacer(Modifier.height(8.dp))
            LyricsPane(
                lyrics = state.lyrics,
                loading = state.lyricsLoading,
                controller = controller,
                modifier = Modifier.fillMaxWidth().weight(1f),
                compact = true,
            )
        }
    }
}

@Composable
private fun WidePlayer(
    state: PlayerState,
    song: Song,
    controller: PlayerController,
    liked: Boolean,
    onToggleLike: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BoxWithConstraints(modifier = modifier) {
        val artSize = minOf(maxWidth * 0.28f, maxHeight * 0.40f).coerceIn(200.dp, 340.dp)
        Row(
            modifier = Modifier.fillMaxSize().padding(horizontal = 32.dp, vertical = 28.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(
                modifier = Modifier.weight(1f).fillMaxHeight(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Artwork(url = song.coverUrl, size = artSize, cornerRadius = 30.dp)
                Spacer(Modifier.height(18.dp))
                TrackTitle(song = song, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(12.dp))
                key(song.key) {
                    ProgressSection(controller = controller, durationMs = state.durationMs)
                    Spacer(Modifier.height(2.dp))
                    ControlsRow(
                        state = state,
                        controller = controller,
                        liked = liked,
                        onToggleLike = onToggleLike,
                    )
                }
            }
            LyricsPane(
                lyrics = state.lyrics,
                loading = state.lyricsLoading,
                controller = controller,
                modifier = Modifier.weight(1f).fillMaxHeight().padding(start = 24.dp),
                compact = false,
            )
        }
    }
}

@Composable
private fun TrackTitle(song: Song, modifier: Modifier = Modifier) {
    Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        NexioText(
            text = song.name,
            style = NexioTheme.textStyles.title3.copy(fontWeight = FontWeight.SemiBold),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
        )
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (song.isVip) {
                Box(
                    modifier = Modifier
                        .padding(end = 6.dp)
                        .continuousBackground(NexioTheme.colorScheme.primaryContainer, 6.dp)
                        .padding(horizontal = 5.dp, vertical = 1.dp),
                ) {
                    NexioText(
                        text = "VIP",
                        style = NexioTheme.textStyles.footnote2.copy(fontWeight = FontWeight.Bold),
                        color = NexioTheme.colorScheme.onPrimaryContainer,
                    )
                }
            }
            NexioText(
                text = if (song.album.isBlank()) song.artist else "${song.artist} · ${song.album}",
                style = NexioTheme.textStyles.body2,
                color = NexioTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/**
 * 进度条 + 时间：只订阅 `progress` Flow 的最小节点。
 * 拖动期间用本地值，松手才真正 seek，避免 200ms 回写把手指顶回去。
 */
@Composable
private fun ProgressSection(
    controller: PlayerController,
    durationMs: Long,
    modifier: Modifier = Modifier,
) {
    val progressState = controller.progress.collectAsState()
    var dragging by remember { mutableStateOf(false) }
    var dragValue by remember { mutableStateOf(0f) }
    val duration = durationMs.coerceAtLeast(0L)
    val position = progressState.value
    val ratio = when {
        dragging -> dragValue
        duration > 0L -> (position.toFloat() / duration.toFloat()).coerceIn(0f, 1f)
        else -> 0f
    }
    val shownMs = if (dragging && duration > 0L) (dragValue * duration).toLong() else position

    Column(modifier = modifier.fillMaxWidth()) {
        Slider(
            value = ratio,
            onValueChange = {
                if (!dragging) dragging = true
                dragValue = it
            },
            onValueChangeFinished = {
                controller.seekToFraction(dragValue)
                dragging = false
            },
            modifier = Modifier.fillMaxWidth(),
        )
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            NexioText(
                text = formatDuration(shownMs),
                style = NexioTheme.textStyles.footnote1,
                color = NexioTheme.colorScheme.onSurfaceVariantSummary,
            )
            NexioText(
                text = formatDuration(duration),
                style = NexioTheme.textStyles.footnote1,
                color = NexioTheme.colorScheme.onSurfaceVariantSummary,
            )
        }
    }
}

/** 控制行：模式 · 上一首 · 播放/暂停 · 下一首 · 喜欢（等距排布，窄屏不重叠）。 */
@Composable
private fun ControlsRow(
    state: PlayerState,
    controller: PlayerController,
    liked: Boolean,
    onToggleLike: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        FlatTextButton(
            text = state.mode.label,
            onClick = { controller.cycleMode() },
            colors = ButtonDefaults.textButtonColors(),
            textColor = NexioTheme.colorScheme.primary,
            textStyle = NexioTheme.textStyles.footnote1,
            minWidth = 0.dp,
            minHeight = 36.dp,
            insideMargin = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
        )

        FlatIconButton(
            onClick = { controller.playPrevious() },
            backgroundColor = NexioTheme.colorScheme.surfaceContainerHigh,
            cornerRadius = 22.dp,
            minWidth = 44.dp,
            minHeight = 44.dp,
        ) {
            AppIcon(
                icon = NexioIcons.Basic.FastForward,
                contentDescription = "上一首",
                tint = NexioTheme.colorScheme.onSurface,
                size = 20.dp,
                modifier = Modifier.graphicsLayer { scaleX = -1f },
            )
        }

        Button(
            onClick = { controller.toggle() },
            colors = ButtonDefaults.buttonColorsPrimary(),
            cornerRadius = 30.dp,
            minWidth = 60.dp,
            minHeight = 60.dp,
            insideMargin = PaddingValues(12.dp),
        ) {
            when {
                state.isBuffering -> CircularProgressIndicator(
                    progress = null,
                    size = 22.dp,
                    strokeWidth = 2.5.dp,
                    colors = ProgressIndicatorDefaults.progressIndicatorColors(
                        foregroundColor = NexioTheme.colorScheme.onPrimary,
                        backgroundColor = NexioTheme.colorScheme.onPrimary.copy(alpha = 0.2f),
                    ),
                )

                state.isPlaying -> AppIcon(
                    icon = NexioIcons.Pause,
                    contentDescription = "暂停",
                    tint = NexioTheme.colorScheme.onPrimary,
                    size = 26.dp,
                )

                else -> AppIcon(
                    icon = NexioIcons.Play,
                    contentDescription = "播放",
                    tint = NexioTheme.colorScheme.onPrimary,
                    size = 26.dp,
                )
            }
        }

        FlatIconButton(
            onClick = { controller.playNext() },
            backgroundColor = NexioTheme.colorScheme.surfaceContainerHigh,
            cornerRadius = 22.dp,
            minWidth = 44.dp,
            minHeight = 44.dp,
        ) {
            AppIcon(
                icon = NexioIcons.Basic.FastForward,
                contentDescription = "下一首",
                tint = NexioTheme.colorScheme.onSurface,
                size = 20.dp,
            )
        }

        FlatIconButton(
            onClick = onToggleLike,
            backgroundColor = NexioTheme.colorScheme.surfaceContainerHigh,
            cornerRadius = 18.dp,
            minWidth = 38.dp,
            minHeight = 38.dp,
        ) {
            AppIcon(
                icon = if (liked) NexioIcons.FavoritesFill else NexioIcons.Favorites,
                contentDescription = if (liked) "取消喜欢" else "喜欢",
                tint = if (liked) NexioTheme.colorScheme.primary else NexioTheme.colorScheme.onSurfaceVariant,
                size = 19.dp,
            )
        }
    }
}

/** 底部玻璃操作条：队列 / 音效 / 更多（与录制层互为兄弟）。 */
@Composable
private fun PlayerDock(
    backdrop: com.haooz.softglass.backdrop.GlassBackdrop,
    onQueue: () -> Unit,
    onEffects: () -> Unit,
    onMore: () -> Unit,
    modifier: Modifier = Modifier,
) {
    GlassSurface(backdrop = backdrop, modifier = modifier, cornerRadius = 32.dp) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(
                onClick = onQueue,
                backdrop = backdrop,
                contentDescription = "播放队列",
                buttonHeight = 46.dp,
            ) {
                AppIcon(
                    icon = NexioIcons.Playlist,
                    contentDescription = null,
                    tint = NexioTheme.colorScheme.onSurface,
                    size = 21.dp,
                )
            }
            Spacer(Modifier.width(4.dp))
            IconButton(
                onClick = onEffects,
                backdrop = backdrop,
                contentDescription = "音效与均衡器",
                buttonHeight = 46.dp,
            ) {
                AppIcon(
                    icon = NexioIcons.Tune,
                    contentDescription = null,
                    tint = NexioTheme.colorScheme.onSurface,
                    size = 21.dp,
                )
            }
            Spacer(Modifier.width(4.dp))
            IconButton(
                onClick = onMore,
                backdrop = backdrop,
                contentDescription = "更多",
                buttonHeight = 46.dp,
            ) {
                AppIcon(
                    icon = NexioIcons.More,
                    contentDescription = null,
                    tint = NexioTheme.colorScheme.onSurface,
                    size = 21.dp,
                )
            }
        }
    }
}

@Composable
private fun MoreSheet(
    show: Boolean,
    backdrop: com.haooz.softglass.backdrop.GlassBackdrop,
    onDismissRequest: () -> Unit,
    onAddToPlaylist: () -> Unit,
    onShare: () -> Unit,
    onShowInfo: () -> Unit,
) {
    BlurBottomSheet(
        show = show,
        title = "更多",
        onDismissRequest = onDismissRequest,
        liquidGlassBackdrop = backdrop,
        contentRecordKey = "player-more",
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp)) {
            ArrowPreference(
                title = "添加到歌单",
                summary = "加入你自建的歌单",
                startAction = {
                    Box(
                        modifier = Modifier.size(36.dp).continuousBackground(NexioTheme.colorScheme.surfaceVariant, 12.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        AppIcon(
                            icon = NexioIcons.Add,
                            contentDescription = null,
                            tint = NexioTheme.colorScheme.onSurfaceVariant,
                            size = 19.dp,
                        )
                    }
                },
                onClick = onAddToPlaylist,
            )
            HorizontalDivider()
            ArrowPreference(
                title = "分享歌曲",
                summary = "把正在听的歌发给朋友",
                startAction = {
                    Box(
                        modifier = Modifier.size(36.dp).continuousBackground(NexioTheme.colorScheme.surfaceVariant, 12.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        AppIcon(
                            icon = NexioIcons.Share,
                            contentDescription = null,
                            tint = NexioTheme.colorScheme.onSurfaceVariant,
                            size = 19.dp,
                        )
                    }
                },
                onClick = onShare,
            )
            HorizontalDivider()
            ArrowPreference(
                title = "歌曲信息",
                summary = "查看歌名、歌手、专辑与来源",
                startAction = {
                    Box(
                        modifier = Modifier.size(36.dp).continuousBackground(NexioTheme.colorScheme.surfaceVariant, 12.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        AppIcon(
                            icon = NexioIcons.Info,
                            contentDescription = null,
                            tint = NexioTheme.colorScheme.onSurfaceVariant,
                            size = 19.dp,
                        )
                    }
                },
                onClick = onShowInfo,
            )
        }
    }
}

@Composable
private fun SongInfoDialog(
    show: Boolean,
    song: Song,
    backdrop: com.haooz.softglass.backdrop.GlassBackdrop,
    onDismissRequest: () -> Unit,
) {
    val rows = listOf(
        "歌名" to song.name,
        "歌手" to song.artist,
        "专辑" to song.album.ifBlank { "—" },
        "时长" to if (song.durationMs > 0L) formatDuration(song.durationMs) else "—",
        "来源" to if (song.source == com.suchmusic.compose.model.Source.Local) "本地音乐" else "网易云音乐",
    )
    OverlayDialog(
        show = show,
        title = "歌曲信息",
        liquidGlassBackdrop = backdrop,
        onDismissRequest = onDismissRequest,
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp)) {
            rows.forEach { (label, value) ->
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    NexioText(
                        text = label,
                        style = NexioTheme.textStyles.body2,
                        color = NexioTheme.colorScheme.onSurfaceVariantSummary,
                        modifier = Modifier.width(56.dp),
                    )
                    NexioText(
                        text = value,
                        style = NexioTheme.textStyles.body2,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 4.dp),
                horizontalArrangement = Arrangement.End,
            ) {
                TextButton(
                    text = "关闭",
                    onClick = onDismissRequest,
                    backdrop = backdrop,
                    primary = true,
                )
            }
        }
    }
}

@Composable
private fun EmptyPlayer(onBack: () -> Unit, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.padding(horizontal = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(
            modifier = Modifier.size(72.dp).continuousBackground(NexioTheme.colorScheme.surfaceVariant, 24.dp),
            contentAlignment = Alignment.Center,
        ) {
            AppIcon(
                icon = NexioIcons.Music,
                contentDescription = null,
                tint = NexioTheme.colorScheme.onSurfaceVariantSummary,
                size = 32.dp,
            )
        }
        NexioText(
            text = "还没有正在播放的歌曲",
            style = NexioTheme.textStyles.headline1,
            modifier = Modifier.padding(top = 16.dp),
        )
        NexioText(
            text = "去首页或搜索里挑一首开始听",
            style = NexioTheme.textStyles.footnote1,
            color = NexioTheme.colorScheme.onSurfaceVariantSummary,
            modifier = Modifier.padding(top = 6.dp, bottom = 18.dp),
        )
        Button(onClick = onBack, colors = ButtonDefaults.buttonColorsPrimary()) {
            NexioText("返回", style = NexioTheme.textStyles.button)
        }
    }
}

private fun shareSong(context: Context, song: Song) {
    val text = "我在 SuchMusic 听《${song.name}》- ${song.artist}"
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, text)
    }
    runCatching { context.startActivity(Intent.createChooser(intent, "分享歌曲")) }
}
