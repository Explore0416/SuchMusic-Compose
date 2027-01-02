package com.suchmusic.compose.ui.screens.player

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.widget.Toast
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.haooz.nexioui.arrowpreference.ArrowPreference
import com.haooz.nexioui.blurbottomsheet.BlurBottomSheet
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
import com.haooz.nexioui.icon.extended.ListView
import com.haooz.nexioui.icon.extended.More
import com.haooz.nexioui.icon.extended.Music
import com.haooz.nexioui.icon.extended.Pause
import com.haooz.nexioui.icon.extended.Play
import com.haooz.nexioui.icon.extended.Playlist
import com.haooz.nexioui.icon.extended.Refresh
import com.haooz.nexioui.icon.extended.Share
import com.haooz.nexioui.icon.extended.Sort
import com.haooz.nexioui.icon.extended.Translate
import com.haooz.nexioui.icon.extended.Tune
import com.haooz.nexioui.iconbutton.IconButton
import com.haooz.nexioui.material.NexioMaterial
import com.haooz.nexioui.material.NexioMaterialLevel
import com.haooz.nexioui.overlaydialog.OverlayDialog
import com.haooz.nexioui.overlaydialog.overlayDialogBackdrop
import com.haooz.nexioui.progressindicator.CircularProgressIndicator
import com.haooz.nexioui.progressindicator.ProgressIndicatorDefaults
import com.haooz.nexioui.scaffold.Scaffold
import com.haooz.nexioui.slider.Slider
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.softglass.backdrop.GlassBackdrop
import com.haooz.softglass.backdrop.backdrops.layerBackdrop
import com.haooz.softglass.backdrop.backdrops.rememberLayerBackdrop
import com.haooz.softglass.backdrop.shadow.glassShadow
import com.haooz.softglass.shape.ContinuousRoundedRectangle
import com.haooz.softglass.shape.continuousBackground
import com.haooz.softglass.shape.continuousBorder
import com.suchmusic.compose.core.formatDuration
import com.suchmusic.compose.media.PlayerController
import com.suchmusic.compose.media.PlayerState
import com.suchmusic.compose.model.PlayMode
import com.suchmusic.compose.model.Song
import com.suchmusic.compose.model.Source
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
import com.suchmusic.compose.ui.theme.LocalDynamicBackground
import com.suchmusic.compose.ui.theme.LocalGraph
import com.suchmusic.compose.ui.theme.SuchDesign

/**
 * 旗舰光感全屏播放页（Gemini 鲜艳光晕 × ChatGPT 极净排版 × NexioUI 0.2.5 液态玻璃）：
 * - 浅色模式采用高明度日光柔雾底 + 封面彩色极光弥散，告别发闷灰蒙版；深色模式呈现黑曜宝石光晕
 * - 雕塑感大封面配备封面主色弥散投影 + 呼吸弹簧缩放 + 细高光内描边
 * - 23sp 大气曲目标题、珊瑚红爱心、2 行轻盈歌词实时预览与全屏沉浸歌词一键切换
 * - 70dp 极光渐变圆角方主播放键 + 悬浮液态玻璃底部控制胶囊（严格杜绝玻璃叠玻璃）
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
    val isDark = NexioTheme.isDark
    val materialLevel = NexioMaterial.level

    var showFullLyrics by remember { mutableStateOf(false) }
    var showQueue by remember { mutableStateOf(false) }
    var showEffects by remember { mutableStateOf(false) }
    var showMore by remember { mutableStateOf(false) }
    var showInfo by remember { mutableStateOf(false) }
    var addTarget by remember { mutableStateOf<Song?>(null) }
    var showCreatePlaylist by remember { mutableStateOf(false) }

    val loader = graph.artworkLoader
    var coverAccentArgb by remember(song?.coverUrl) { mutableStateOf(loader.peekAccent(song?.coverUrl)) }
    var blurredCover by remember(song?.coverUrl) { mutableStateOf(loader.peekBlurred(song?.coverUrl)) }
    LaunchedEffect(song?.coverUrl) {
        val url = song?.coverUrl
        if (url.isNullOrBlank()) {
            coverAccentArgb = null
            blurredCover = null
        } else {
            val (accent, blur) = loader.loadAtmosphere(url)
            coverAccentArgb = accent
            blurredCover = blur
        }
    }

    val coverAccent by animateColorAsState(
        targetValue = coverAccentArgb?.let { Color(it) }
            ?: if (isDark) SuchDesign.BlueDark else SuchDesign.BlueLight,
        animationSpec = tween(durationMillis = 480),
        label = "playerCoverAccent",
    )

    val recordKey = remember(
        song?.key,
        showFullLyrics,
        state.isPlaying,
        state.lyrics.lines.size,
        coverAccentArgb,
        blurredCover != null,
        isDark,
        materialLevel,
    ) {
        listOf(
            song?.key,
            showFullLyrics,
            state.isPlaying,
            state.lyrics.lines.size,
            coverAccentArgb,
            blurredCover != null,
            isDark,
            materialLevel,
        )
    }

    CompositionLocalProvider(LocalPageBackdrop provides pageBackdrop) {
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = NexioTheme.colorScheme.background,
            topBar = {},
        ) { outerPadding ->
            Box(modifier = Modifier.fillMaxSize()) {
                val backdropMod = if (materialLevel == NexioMaterialLevel.None) {
                    Modifier.fillMaxSize()
                } else {
                    Modifier.fillMaxSize().layerBackdrop(backdrop = pageBackdrop, recordKey = recordKey)
                }

                Box(modifier = backdropMod) {
                    PlayerBackground(
                        accentColor = coverAccentArgb?.let { Color(it) },
                        blurredBitmap = blurredCover,
                    )
                    if (song == null) {
                        EmptyPlayer(
                            onBack = { nav.pop() },
                            modifier = Modifier.fillMaxSize().padding(outerPadding),
                        )
                    } else {
                        val contentModifier = Modifier
                            .fillMaxSize()
                            .padding(outerPadding)
                            .padding(top = 58.dp, bottom = 92.dp)
                        if (wide) {
                            WidePlayer(
                                state = state,
                                song = song,
                                controller = controller,
                                liked = liked,
                                coverAccent = coverAccent,
                                onToggleLike = {
                                    val nowLiked = graph.libraryStore.toggleLike(song)
                                    if (nowLiked) graph.recommendationEngine.recordLike(song)
                                },
                                onOpenQueue = { showQueue = true },
                                modifier = contentModifier,
                            )
                        } else {
                            PortraitPlayer(
                                state = state,
                                song = song,
                                controller = controller,
                                liked = liked,
                                coverAccent = coverAccent,
                                showFullLyrics = showFullLyrics,
                                onToggleLyrics = { showFullLyrics = !showFullLyrics },
                                onToggleLike = {
                                    val nowLiked = graph.libraryStore.toggleLike(song)
                                    if (nowLiked) graph.recommendationEngine.recordLike(song)
                                },
                                onOpenQueue = { showQueue = true },
                                modifier = contentModifier,
                            )
                        }
                    }
                }

                // ── 顶部悬浮玻璃导航栏（录制层兄弟） ──
                Row(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    IconButton(
                        onClick = { nav.pop() },
                        backdrop = pageBackdrop,
                        icon = NexioIcons.ChevronBackward,
                        contentDescription = "返回",
                        performHapticFeedback = false,
                        iconSize = 24.dp,
                        iconOffset = DpOffset(x = (-2).dp, y = 0.dp),
                    )

                    if (song != null) {
                        SourceBadgePill(
                            source = song.source,
                            isVip = song.isVip,
                            onClick = if (!wide) ({ showFullLyrics = !showFullLyrics }) else null,
                        )

                        IconButton(
                            onClick = { showMore = true },
                            backdrop = pageBackdrop,
                            icon = NexioIcons.More,
                            contentDescription = "更多操作",
                        )
                    } else {
                        Spacer(Modifier.width(42.dp))
                    }
                }

                // ── 底部液态玻璃功能胶囊（录制层兄弟，内部全用 FlatIconButton） ──
                if (song != null) {
                    PlayerDock(
                        backdrop = pageBackdrop,
                        showLyricsToggle = !wide,
                        lyricsActive = showFullLyrics,
                        onToggleLyrics = { showFullLyrics = !showFullLyrics },
                        onEffects = { showEffects = true },
                        onAddToPlaylist = { addTarget = song },
                        onQueue = { showQueue = true },
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .navigationBarsPadding()
                            .padding(bottom = 14.dp),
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

/** 顶部来源轻胶囊：彩色状态圆点 + 音源名（+ VIP 徽标），清透高级不喧宾夺主。 */
@Composable
private fun SourceBadgePill(
    source: Source,
    isVip: Boolean,
    onClick: (() -> Unit)?,
) {
    val isDark = NexioTheme.isDark
    val dotColor = when (source) {
        Source.Netease -> if (isDark) SuchDesign.BlueDark else SuchDesign.BlueLight
        Source.Kugou -> if (isDark) SuchDesign.EmeraldDark else SuchDesign.EmeraldLight
        Source.KugouStd -> if (isDark) SuchDesign.VioletDark else SuchDesign.VioletLight
        Source.Local -> if (isDark) SuchDesign.AmberDark else SuchDesign.AmberLight
    }
    val pillBg = if (isDark) {
        NexioTheme.colorScheme.surfaceContainer.copy(alpha = 0.72f)
    } else {
        Color.White.copy(alpha = 0.78f)
    }
    val baseMod = Modifier
        .continuousBackground(pillBg, 16.dp)
        .continuousBorder(0.75.dp, SuchDesign.cardBorder(), 16.dp)
    val clickMod = if (onClick != null) {
        baseMod.clickable(
            interactionSource = remember { MutableInteractionSource() },
            indication = null,
            role = Role.Button,
            onClickLabel = "切换歌词",
            onClick = onClick,
        )
    } else {
        baseMod
    }
    Row(
        modifier = clickMod.padding(horizontal = 13.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(modifier = Modifier.size(7.dp).continuousBackground(dotColor, 4.dp))
        NexioText(
            text = source.label,
            style = NexioTheme.textStyles.footnote1.copy(fontWeight = FontWeight.SemiBold),
            color = NexioTheme.colorScheme.onSurface.copy(alpha = 0.85f),
        )
        if (isVip) {
            val vipColor = if (isDark) SuchDesign.AmberDark else SuchDesign.AmberLight
            Box(
                modifier = Modifier
                    .continuousBackground(vipColor.copy(alpha = if (isDark) 0.22f else 0.14f), 6.dp)
                    .padding(horizontal = 5.dp, vertical = 1.dp),
            ) {
                NexioText(
                    text = "VIP",
                    style = NexioTheme.textStyles.footnote2.copy(
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                    ),
                    color = vipColor,
                )
            }
        }
    }
}

/**
 * 高明度日光 / 星夜黑曜极光背景：
 * 浅色模式下用清透瓷白柔光纱叠合 48×48 预模糊封面与封面主色光晕，明亮鲜艳绝不发灰。
 */
@Composable
private fun PlayerBackground(
    accentColor: Color?,
    blurredBitmap: Bitmap?,
) {
    val isDark = NexioTheme.isDark
    val dynamicEnabled = LocalDynamicBackground.current
    val base = NexioTheme.colorScheme.background
    val luminousVeil = if (isDark) Color(0xFF090C14) else Color(0xFFF8FAFF)

    Box(modifier = Modifier.fillMaxSize()) {
        AmbientBackground(
            modifier = Modifier.fillMaxSize(),
            accent = accentColor,
            intensity = if (isDark) 1.40f else 1.50f,
        )
        if (dynamicEnabled && blurredBitmap != null) {
            Image(
                bitmap = blurredBitmap.asImageBitmap(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        alpha = if (isDark) 0.38f else 0.28f
                        scaleX = 1.30f
                        scaleY = 1.30f
                    },
            )
        }
        Box(
            modifier = Modifier.fillMaxSize().background(
                Brush.verticalGradient(
                    0.0f to luminousVeil.copy(alpha = if (isDark) 0.34f else 0.44f),
                    0.46f to luminousVeil.copy(alpha = if (isDark) 0.62f else 0.66f),
                    1.0f to base.copy(alpha = if (isDark) 0.88f else 0.90f),
                ),
            ),
        )
    }
}

@Composable
private fun PortraitPlayer(
    state: PlayerState,
    song: Song,
    controller: PlayerController,
    liked: Boolean,
    coverAccent: Color,
    showFullLyrics: Boolean,
    onToggleLyrics: () -> Unit,
    onToggleLike: () -> Unit,
    onOpenQueue: () -> Unit,
    modifier: Modifier = Modifier,
) {
    AnimatedContent(
        targetState = showFullLyrics,
        transitionSpec = { fadeIn(tween(240)) togetherWith fadeOut(tween(180)) },
        modifier = modifier,
        label = "playerViewMode",
    ) { lyricsMode ->
        if (lyricsMode) {
            Column(
                modifier = Modifier.fillMaxSize().padding(horizontal = 22.dp),
            ) {
                // 顶部紧凑曲目条：点击丝滑回到大封面视图
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .continuousBackground(
                            NexioTheme.colorScheme.surfaceContainer.copy(alpha = if (NexioTheme.isDark) 0.62f else 0.72f),
                            20.dp,
                        )
                        .continuousBorder(0.75.dp, SuchDesign.cardBorder(), 20.dp)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            role = Role.Button,
                            onClickLabel = "返回封面视图",
                            onClick = onToggleLyrics,
                        )
                        .padding(horizontal = 12.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Artwork(url = song.coverUrl, size = 46.dp, cornerRadius = 13.dp)
                    Column(modifier = Modifier.weight(1f).padding(start = 12.dp, end = 8.dp)) {
                        NexioText(
                            text = song.name,
                            style = NexioTheme.textStyles.headline2.copy(fontWeight = FontWeight.SemiBold),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        NexioText(
                            text = song.artist,
                            style = NexioTheme.textStyles.footnote1,
                            color = NexioTheme.colorScheme.onSurfaceVariantSummary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(top = 2.dp),
                        )
                    }
                    LikeHeartButton(liked = liked, onClick = onToggleLike, size = 38.dp)
                }

                LyricsPane(
                    lyrics = state.lyrics,
                    loading = state.lyricsLoading,
                    controller = controller,
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    compact = false,
                )

                key(song.key) {
                    ProgressSection(controller = controller, durationMs = state.durationMs)
                    Spacer(Modifier.height(6.dp))
                    ControlsRow(
                        state = state,
                        controller = controller,
                        coverAccent = coverAccent,
                        onOpenQueue = onOpenQueue,
                    )
                }
            }
        } else {
            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val artSize = minOf(maxWidth - 56.dp, maxHeight * 0.43f).coerceIn(214.dp, 344.dp)
                val artScale by animateFloatAsState(
                    targetValue = if (state.isPlaying) 1f else 0.90f,
                    animationSpec = spring(dampingRatio = 0.76f, stiffness = 280f),
                    label = "artworkScale",
                )
                val haloAlpha by animateFloatAsState(
                    targetValue = if (state.isPlaying) (if (NexioTheme.isDark) 0.34f else 0.24f) else 0.10f,
                    animationSpec = tween(420),
                    label = "artworkHaloAlpha",
                )
                val artShape = remember { { ContinuousRoundedRectangle(28.dp) } }
                val isDark = NexioTheme.isDark
                val shadowColor = if (isDark) {
                    Color.Black.copy(alpha = 0.50f)
                } else {
                    coverAccent.copy(alpha = 0.24f)
                }

                Column(
                    modifier = Modifier.fillMaxSize().padding(horizontal = 28.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Spacer(Modifier.weight(0.55f))
                    Box(
                        modifier = Modifier
                            .drawBehind {
                                drawCircle(
                                    brush = Brush.radialGradient(
                                        colors = listOf(coverAccent.copy(alpha = haloAlpha), Color.Transparent),
                                        center = Offset(size.width * 0.5f, size.height * 0.54f),
                                        radius = size.maxDimension * 0.78f,
                                    ),
                                    radius = size.maxDimension * 0.78f,
                                    center = Offset(size.width * 0.5f, size.height * 0.54f),
                                )
                            }
                            .graphicsLayer {
                                scaleX = artScale
                                scaleY = artScale
                            }
                            .glassShadow(
                                binding = null,
                                glassShape = artShape,
                                radius = 24.dp,
                                color = shadowColor,
                                offset = DpOffset(0.dp, 14.dp),
                                padding = 30.dp,
                            )
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                role = Role.Button,
                                onClickLabel = "切换歌词",
                                onClick = onToggleLyrics,
                            ),
                    ) {
                        Artwork(
                            url = song.coverUrl,
                            size = artSize,
                            cornerRadius = 28.dp,
                            modifier = Modifier.continuousBorder(
                                width = 0.85.dp,
                                color = Color.White.copy(alpha = if (isDark) 0.14f else 0.72f),
                                cornerRadius = 28.dp,
                            ),
                        )
                    }
                    Spacer(Modifier.weight(0.55f))

                    // ── 标题行：23sp 粗体杂志排版 + 珊瑚红爱心 ──
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                            NexioText(
                                text = song.name,
                                style = NexioTheme.textStyles.title2.copy(
                                    fontSize = 23.sp,
                                    lineHeight = 29.sp,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = (-0.4).sp,
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            NexioText(
                                text = if (song.album.isBlank()) song.artist else "${song.artist} · ${song.album}",
                                style = NexioTheme.textStyles.body2.copy(fontSize = 14.sp),
                                color = NexioTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(top = 4.dp),
                            )
                        }
                        LikeHeartButton(liked = liked, onClick = onToggleLike, size = 44.dp)
                    }

                    Spacer(Modifier.height(12.dp))
                    LyricsPreviewStrip(
                        lyrics = state.lyrics,
                        loading = state.lyricsLoading,
                        controller = controller,
                        onClick = onToggleLyrics,
                    )
                    Spacer(Modifier.height(14.dp))

                    key(song.key) {
                        ProgressSection(controller = controller, durationMs = state.durationMs)
                        Spacer(Modifier.height(10.dp))
                        ControlsRow(
                            state = state,
                            controller = controller,
                            coverAccent = coverAccent,
                            onOpenQueue = onOpenQueue,
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                }
            }
        }
    }
}

@Composable
private fun WidePlayer(
    state: PlayerState,
    song: Song,
    controller: PlayerController,
    liked: Boolean,
    coverAccent: Color,
    onToggleLike: () -> Unit,
    onOpenQueue: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BoxWithConstraints(modifier = modifier) {
        val artSize = minOf(maxWidth * 0.28f, maxHeight * 0.44f).coerceIn(210.dp, 340.dp)
        val artScale by animateFloatAsState(
            targetValue = if (state.isPlaying) 1f else 0.92f,
            animationSpec = spring(dampingRatio = 0.78f, stiffness = 280f),
            label = "wideArtworkScale",
        )
        val isDark = NexioTheme.isDark
        val artShape = remember { { ContinuousRoundedRectangle(30.dp) } }
        val shadowColor = if (isDark) Color.Black.copy(alpha = 0.48f) else coverAccent.copy(alpha = 0.22f)

        Row(
            modifier = Modifier.fillMaxSize().padding(horizontal = 36.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(
                modifier = Modifier.weight(1f).fillMaxHeight(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Box(
                    modifier = Modifier
                        .graphicsLayer { scaleX = artScale; scaleY = artScale }
                        .glassShadow(
                            binding = null,
                            glassShape = artShape,
                            radius = 22.dp,
                            color = shadowColor,
                            offset = DpOffset(0.dp, 12.dp),
                            padding = 26.dp,
                        ),
                ) {
                    Artwork(
                        url = song.coverUrl,
                        size = artSize,
                        cornerRadius = 30.dp,
                        modifier = Modifier.continuousBorder(
                            0.85.dp,
                            Color.White.copy(alpha = if (isDark) 0.14f else 0.72f),
                            30.dp,
                        ),
                    )
                }
                Spacer(Modifier.height(22.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                        NexioText(
                            text = song.name,
                            style = NexioTheme.textStyles.title3.copy(
                                fontSize = 22.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = (-0.3).sp,
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        NexioText(
                            text = if (song.album.isBlank()) song.artist else "${song.artist} · ${song.album}",
                            style = NexioTheme.textStyles.body2,
                            color = NexioTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(top = 3.dp),
                        )
                    }
                    LikeHeartButton(liked = liked, onClick = onToggleLike, size = 42.dp)
                }
                Spacer(Modifier.height(14.dp))
                key(song.key) {
                    ProgressSection(controller = controller, durationMs = state.durationMs)
                    Spacer(Modifier.height(8.dp))
                    ControlsRow(
                        state = state,
                        controller = controller,
                        coverAccent = coverAccent,
                        onOpenQueue = onOpenQueue,
                    )
                }
            }
            LyricsPane(
                lyrics = state.lyrics,
                loading = state.lyricsLoading,
                controller = controller,
                modifier = Modifier.weight(1f).fillMaxHeight().padding(start = 28.dp),
                compact = false,
            )
        }
    }
}

@Composable
private fun LikeHeartButton(
    liked: Boolean,
    onClick: () -> Unit,
    size: androidx.compose.ui.unit.Dp,
) {
    val heart = SuchDesign.heartColor()
    val isDark = NexioTheme.isDark
    val bg = if (liked) {
        heart.copy(alpha = if (isDark) 0.22f else 0.12f)
    } else if (isDark) {
        NexioTheme.colorScheme.surfaceContainer.copy(alpha = 0.72f)
    } else {
        Color.White.copy(alpha = 0.80f)
    }
    val border = if (liked) heart.copy(alpha = 0.28f) else SuchDesign.cardBorder()
    Box(
        modifier = Modifier
            .size(size)
            .continuousBackground(bg, size / 2f)
            .continuousBorder(0.75.dp, border, size / 2f)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.Button,
                onClickLabel = if (liked) "取消喜欢" else "喜欢",
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        AppIcon(
            icon = if (liked) NexioIcons.FavoritesFill else NexioIcons.Favorites,
            contentDescription = if (liked) "取消喜欢" else "喜欢",
            tint = if (liked) heart else NexioTheme.colorScheme.onSurfaceVariant,
            size = 21.dp,
        )
    }
}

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
                style = NexioTheme.textStyles.footnote2.copy(
                    fontWeight = FontWeight.Medium,
                    fontFeatureSettings = "tnum",
                ),
                color = NexioTheme.colorScheme.onSurfaceVariantSummary,
            )
            NexioText(
                text = formatDuration(duration),
                style = NexioTheme.textStyles.footnote2.copy(
                    fontWeight = FontWeight.Medium,
                    fontFeatureSettings = "tnum",
                ),
                color = NexioTheme.colorScheme.onSurfaceVariantSummary,
            )
        }
    }
}

/** 均衡 5 键控制行：播放模式 · 上一首 · 70dp 极光渐变圆角方主播放键 · 下一首 · 播放队列。 */
@Composable
private fun ControlsRow(
    state: PlayerState,
    controller: PlayerController,
    coverAccent: Color,
    onOpenQueue: () -> Unit,
) {
    val isDark = NexioTheme.isDark
    val modeIcon = when (state.mode) {
        PlayMode.RepeatAll -> NexioIcons.Refresh
        PlayMode.RepeatOne -> NexioIcons.Refresh
        PlayMode.Shuffle -> NexioIcons.Sort
        PlayMode.Sequential -> NexioIcons.ListView
    }
    val modeActive = state.mode == PlayMode.RepeatOne || state.mode == PlayMode.Shuffle
    val modeTint = if (modeActive) NexioTheme.colorScheme.primary else NexioTheme.colorScheme.onSurfaceVariant
    val secondaryBg = if (isDark) {
        NexioTheme.colorScheme.surfaceContainer.copy(alpha = 0.78f)
    } else {
        Color.White.copy(alpha = 0.84f)
    }
    val playShape = remember { ContinuousRoundedRectangle(25.dp) }
    val playShadowShape = remember { { ContinuousRoundedRectangle(25.dp) } }
    val playBrush = SuchDesign.accentGradientBrush()
    val playShadowColor = coverAccent.copy(alpha = if (isDark) 0.42f else 0.34f)

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        FlatIconButton(
            onClick = { controller.cycleMode() },
            backgroundColor = if (modeActive) NexioTheme.colorScheme.primary.copy(alpha = 0.12f) else Color.Transparent,
            cornerRadius = 18.dp,
            minWidth = 42.dp,
            minHeight = 42.dp,
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                AppIcon(
                    icon = modeIcon,
                    contentDescription = "播放模式：${state.mode.label}",
                    tint = modeTint,
                    size = 20.dp,
                )
                if (state.mode == PlayMode.RepeatOne) {
                    NexioText(
                        text = "单曲",
                        style = NexioTheme.textStyles.footnote2.copy(fontSize = 9.sp, fontWeight = FontWeight.Bold),
                        color = NexioTheme.colorScheme.primary,
                    )
                }
            }
        }

        Box(
            modifier = Modifier
                .size(50.dp)
                .continuousBackground(secondaryBg, 20.dp)
                .continuousBorder(0.75.dp, SuchDesign.cardBorder(), 20.dp)
                .clickable(
                    role = Role.Button,
                    onClickLabel = "上一首",
                    onClick = { controller.playPrevious() },
                ),
            contentAlignment = Alignment.Center,
        ) {
            AppIcon(
                icon = NexioIcons.Basic.FastForward,
                contentDescription = "上一首",
                tint = NexioTheme.colorScheme.onSurface,
                size = 22.dp,
                modifier = Modifier.graphicsLayer { scaleX = -1f },
            )
        }

        // 70dp 雕塑感极光渐变主播放键
        Box(
            modifier = Modifier
                .size(70.dp)
                .glassShadow(
                    binding = null,
                    glassShape = playShadowShape,
                    radius = 18.dp,
                    color = playShadowColor,
                    offset = DpOffset(0.dp, 8.dp),
                    padding = 22.dp,
                )
                .clip(playShape)
                .background(playBrush)
                .continuousBorder(1.dp, Color.White.copy(alpha = 0.28f), 25.dp)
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
                    size = 26.dp,
                    strokeWidth = 2.6.dp,
                    colors = ProgressIndicatorDefaults.progressIndicatorColors(
                        foregroundColor = Color.White,
                        backgroundColor = Color.White.copy(alpha = 0.25f),
                    ),
                )

                state.isPlaying -> AppIcon(
                    icon = NexioIcons.Pause,
                    contentDescription = "暂停",
                    tint = Color.White,
                    size = 30.dp,
                )

                else -> AppIcon(
                    icon = NexioIcons.Play,
                    contentDescription = "播放",
                    tint = Color.White,
                    size = 30.dp,
                )
            }
        }

        Box(
            modifier = Modifier
                .size(50.dp)
                .continuousBackground(secondaryBg, 20.dp)
                .continuousBorder(0.75.dp, SuchDesign.cardBorder(), 20.dp)
                .clickable(
                    role = Role.Button,
                    onClickLabel = "下一首",
                    onClick = { controller.playNext() },
                ),
            contentAlignment = Alignment.Center,
        ) {
            AppIcon(
                icon = NexioIcons.Basic.FastForward,
                contentDescription = "下一首",
                tint = NexioTheme.colorScheme.onSurface,
                size = 22.dp,
            )
        }

        FlatIconButton(
            onClick = onOpenQueue,
            backgroundColor = Color.Transparent,
            cornerRadius = 18.dp,
            minWidth = 42.dp,
            minHeight = 42.dp,
        ) {
            AppIcon(
                icon = NexioIcons.Playlist,
                contentDescription = "播放队列",
                tint = NexioTheme.colorScheme.onSurfaceVariant,
                size = 21.dp,
            )
        }
    }
}

/** 底部液态玻璃操作胶囊（内部全部使用 FlatIconButton，杜绝玻璃叠玻璃）。 */
@Composable
private fun PlayerDock(
    backdrop: GlassBackdrop,
    showLyricsToggle: Boolean,
    lyricsActive: Boolean,
    onToggleLyrics: () -> Unit,
    onEffects: () -> Unit,
    onAddToPlaylist: () -> Unit,
    onQueue: () -> Unit,
    modifier: Modifier = Modifier,
) {
    GlassSurface(backdrop = backdrop, modifier = modifier, cornerRadius = 28.dp) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (showLyricsToggle) {
                FlatIconButton(
                    onClick = onToggleLyrics,
                    backgroundColor = if (lyricsActive) NexioTheme.colorScheme.primary.copy(alpha = 0.16f) else Color.Transparent,
                    cornerRadius = 20.dp,
                    minWidth = 44.dp,
                    minHeight = 44.dp,
                ) {
                    AppIcon(
                        icon = NexioIcons.Translate,
                        contentDescription = if (lyricsActive) "返回封面" else "查看歌词",
                        tint = if (lyricsActive) NexioTheme.colorScheme.primary else NexioTheme.colorScheme.onSurface,
                        size = 20.dp,
                    )
                }
            }
            FlatIconButton(
                onClick = onEffects,
                backgroundColor = Color.Transparent,
                cornerRadius = 20.dp,
                minWidth = 44.dp,
                minHeight = 44.dp,
            ) {
                AppIcon(
                    icon = NexioIcons.Tune,
                    contentDescription = "音效与均衡器",
                    tint = NexioTheme.colorScheme.onSurface,
                    size = 20.dp,
                )
            }
            FlatIconButton(
                onClick = onAddToPlaylist,
                backgroundColor = Color.Transparent,
                cornerRadius = 20.dp,
                minWidth = 44.dp,
                minHeight = 44.dp,
            ) {
                AppIcon(
                    icon = NexioIcons.Add,
                    contentDescription = "添加到歌单",
                    tint = NexioTheme.colorScheme.onSurface,
                    size = 20.dp,
                )
            }
            FlatIconButton(
                onClick = onQueue,
                backgroundColor = Color.Transparent,
                cornerRadius = 20.dp,
                minWidth = 44.dp,
                minHeight = 44.dp,
            ) {
                AppIcon(
                    icon = NexioIcons.Playlist,
                    contentDescription = "播放队列",
                    tint = NexioTheme.colorScheme.onSurface,
                    size = 20.dp,
                )
            }
        }
    }
}

@Composable
private fun MoreSheet(
    show: Boolean,
    backdrop: GlassBackdrop,
    onDismissRequest: () -> Unit,
    onAddToPlaylist: () -> Unit,
    onShare: () -> Unit,
    onShowInfo: () -> Unit,
) {
    val isDark = NexioTheme.isDark
    val blue = if (isDark) SuchDesign.BlueDark else SuchDesign.BlueLight
    val violet = if (isDark) SuchDesign.VioletDark else SuchDesign.VioletLight
    val cyan = if (isDark) SuchDesign.CyanDark else SuchDesign.CyanLight

    BlurBottomSheet(
        show = show,
        title = "更多",
        dimBackground = true,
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
                        modifier = Modifier.padding(end = 12.dp).size(38.dp)
                            .continuousBackground(SuchDesign.bentoTint(blue), 13.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        AppIcon(NexioIcons.Add, null, tint = blue, size = 19.dp)
                    }
                },
                onClick = onAddToPlaylist,
            )
            HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
            ArrowPreference(
                title = "分享歌曲",
                summary = "把正在听的歌发给朋友",
                startAction = {
                    Box(
                        modifier = Modifier.padding(end = 12.dp).size(38.dp)
                            .continuousBackground(SuchDesign.bentoTint(violet), 13.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        AppIcon(NexioIcons.Share, null, tint = violet, size = 19.dp)
                    }
                },
                onClick = onShare,
            )
            HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
            ArrowPreference(
                title = "歌曲信息",
                summary = "查看歌名、歌手、专辑与音源",
                startAction = {
                    Box(
                        modifier = Modifier.padding(end = 12.dp).size(38.dp)
                            .continuousBackground(SuchDesign.bentoTint(cyan), 13.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        AppIcon(NexioIcons.Info, null, tint = cyan, size = 19.dp)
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
    backdrop: GlassBackdrop,
    onDismissRequest: () -> Unit,
) {
    val rows = listOf(
        "歌名" to song.name,
        "歌手" to song.artist,
        "专辑" to song.album.ifBlank { "—" },
        "时长" to if (song.durationMs > 0L) formatDuration(song.durationMs) else "—",
        "来源" to song.source.label,
    )
    OverlayDialog(
        show = show,
        title = "歌曲信息",
        liquidGlassBackdrop = backdrop,
        enableWindowDim = true,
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
                        style = NexioTheme.textStyles.body2.copy(fontWeight = FontWeight.Medium),
                        modifier = Modifier.weight(1f),
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 14.dp, bottom = 6.dp),
            ) {
                FlatTextButton(
                    text = "关闭",
                    onClick = onDismissRequest,
                    colors = ButtonDefaults.textButtonColorsPrimary(),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

@Composable
private fun EmptyPlayer(onBack: () -> Unit, modifier: Modifier = Modifier) {
    val isDark = NexioTheme.isDark
    val accent = if (isDark) SuchDesign.BlueDark else SuchDesign.BlueLight
    val pillShape = remember { ContinuousRoundedRectangle(20.dp) }
    val brush = SuchDesign.accentGradientBrush()
    Column(
        modifier = modifier.padding(horizontal = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(
            modifier = Modifier
                .size(76.dp)
                .continuousBackground(SuchDesign.bentoTint(accent), 26.dp)
                .continuousBorder(0.75.dp, SuchDesign.bentoBorder(accent), 26.dp),
            contentAlignment = Alignment.Center,
        ) {
            AppIcon(NexioIcons.Music, null, tint = accent, size = 34.dp)
        }
        NexioText(
            text = "还没有正在播放的歌曲",
            style = NexioTheme.textStyles.headline1.copy(fontWeight = FontWeight.Bold),
            modifier = Modifier.padding(top = 18.dp),
        )
        NexioText(
            text = "去首页、搜索或猜你想听里挑一首开始吧",
            style = NexioTheme.textStyles.footnote1,
            color = NexioTheme.colorScheme.onSurfaceVariantSummary,
            modifier = Modifier.padding(top = 6.dp, bottom = 22.dp),
        )
        Box(
            modifier = Modifier
                .clip(pillShape)
                .background(brush)
                .clickable(role = Role.Button, onClick = onBack)
                .padding(horizontal = 28.dp, vertical = 12.dp),
        ) {
            NexioText(
                text = "返回发现",
                style = NexioTheme.textStyles.button.copy(fontWeight = FontWeight.SemiBold),
                color = Color.White,
            )
        }
    }
}

private fun shareSong(context: Context, song: Song) {
    val text = buildString {
        append("正在用 SuchMusic 听「").append(song.name).append("」 - ").append(song.artist)
        if (song.source == Source.Netease && song.id.isNotBlank()) {
            append("\nhttps://music.163.com/song?id=").append(song.id)
        }
    }
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, text)
    }
    try {
        context.startActivity(Intent.createChooser(intent, "分享歌曲"))
    } catch (_: Throwable) {
    }
}
