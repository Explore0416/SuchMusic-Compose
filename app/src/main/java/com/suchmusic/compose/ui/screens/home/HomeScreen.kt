package com.suchmusic.compose.ui.screens.home

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.haooz.nexioui.card.Card
import com.haooz.nexioui.card.CardDefaults
import com.haooz.nexioui.card.PressFeedbackType
import com.haooz.nexioui.divider.HorizontalDivider
import com.haooz.nexioui.icon.NexioIcons
import com.haooz.nexioui.icon.basic.Close
import com.haooz.nexioui.icon.extended.Music
import com.haooz.nexioui.icon.extended.Play
import com.haooz.nexioui.icon.extended.Search
import com.haooz.nexioui.overscroll.overScrollHorizontal
import com.haooz.nexioui.overscroll.overScrollVertical
import com.haooz.nexioui.scrolledge.scrollEdge
import com.haooz.nexioui.scrollhaptic.scrollEndHaptic
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.nexioui.topappbar.SharedScrollBehavior
import com.haooz.softglass.shape.ContinuousRoundedRectangle
import com.haooz.softglass.shape.continuousBackground
import com.haooz.softglass.shape.continuousBorder
import com.suchmusic.compose.core.formatCount
import com.suchmusic.compose.data.repo.MusicRepository
import com.suchmusic.compose.model.HomeData
import com.suchmusic.compose.model.PlaylistSummary
import com.suchmusic.compose.model.Recommendation
import com.suchmusic.compose.model.Song
import com.suchmusic.compose.ui.components.AppIcon
import com.suchmusic.compose.ui.components.Artwork
import com.suchmusic.compose.ui.components.CardSkeleton
import com.suchmusic.compose.ui.components.ErrorState
import com.suchmusic.compose.ui.components.PageRecordOnChange
import com.suchmusic.compose.ui.components.SectionHeader
import com.suchmusic.compose.ui.components.SkeletonBox
import com.suchmusic.compose.ui.components.SongRow
import com.suchmusic.compose.ui.theme.LocalGraph
import com.suchmusic.compose.ui.theme.SuchDesign
import com.suchmusic.compose.update.UpdateInfo
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

@Stable
class HomeState(
    private val repo: MusicRepository,
    private val scope: CoroutineScope,
) {
    var data by mutableStateOf<HomeData?>(null)
        private set
    var loading by mutableStateOf(false)
        private set
    var refreshing by mutableStateOf(false)
        private set
    var error by mutableStateOf<String?>(null)
        private set

    private var loadedSourceId: String? = null

    fun loadIfNeeded(sourceId: String) {
        if (loadedSourceId == sourceId && data != null) return
        if (loadedSourceId != null && loadedSourceId != sourceId) {
            data = null
            error = null
        }
        loadedSourceId = sourceId
        fetch(isRefresh = false)
    }

    fun refresh() {
        if (refreshing) return
        fetch(isRefresh = data != null)
    }

    private fun fetch(isRefresh: Boolean) {
        if (isRefresh) refreshing = true else loading = true
        error = null
        scope.launch {
            runCatching { repo.home() }.fold(
                onSuccess = {
                    data = it
                    error = null
                    loading = false
                    refreshing = false
                },
                onFailure = {
                    if (data == null) error = it.message ?: "首页加载失败"
                    loading = false
                    refreshing = false
                },
            )
        }
    }
}

private data class HomeMoodShortcut(
    val label: String,
    val tag: String?,
    val dotLight: Color,
    val dotDark: Color,
)

private val HomeMoodShortcuts = listOf(
    HomeMoodShortcut("为我精选", null, SuchDesign.BlueLight, SuchDesign.BlueDark),
    HomeMoodShortcut("治愈系", "治愈", SuchDesign.PinkLight, SuchDesign.PinkDark),
    HomeMoodShortcut("深夜氛围", "夜晚", SuchDesign.VioletLight, SuchDesign.VioletDark),
    HomeMoodShortcut("轻快流行", "流行", SuchDesign.CyanLight, SuchDesign.CyanDark),
    HomeMoodShortcut("专注纯音", "轻音乐", SuchDesign.EmeraldLight, SuchDesign.EmeraldDark),
    HomeMoodShortcut("粤语经典", "粤语", SuchDesign.CoralHeart, SuchDesign.CoralHeartDark),
    HomeMoodShortcut("元气运动", "运动", SuchDesign.AmberLight, SuchDesign.AmberDark),
)

/**
 * 旗舰级首页（Gemini 鲜艳极光 × ChatGPT 极净留白 × NexioUI G2 连续圆角）：
 * - 极光渐变大问候语 + 炫彩微光命令搜索胶囊 + 一键心情提示胶囊
 * - 鲜艳极光主视觉「猜你想听」Spotlight 卡片（叠放封面 + 纯白雕塑播放按钮）
 * - 无框大封面歌单画廊 & 新歌速递（封面做视觉主角，零冗杂灰框）
 * - 极净瓷白/星夜排行热歌卡片 + 鲜艳多彩官方榜单画廊卡
 */
@Composable
fun HomeScreen(
    state: HomeState,
    greeting: String,
    defaultSearchHint: String?,
    scrollBehavior: SharedScrollBehavior,
    onOpenSearch: () -> Unit,
    onOpenGuess: (String?) -> Unit,
    onOpenUpdate: () -> Unit,
    onOpenPlaylist: (PlaylistSummary) -> Unit,
    onPlaySong: (List<Song>, Int) -> Unit,
    onSongMore: (Song) -> Unit,
    topInset: Dp,
    bottomInset: Dp,
) {
    val graph = LocalGraph.current
    val update by graph.updateManager.state.collectAsState()
    val guessPreview by graph.recommendationEngine.cached.collectAsState()
    val currentSource by graph.musicRouter.currentSource.collectAsState()
    val playerState by graph.playerController.state.collectAsState()
    val library by graph.libraryStore.state.collectAsState()
    val likedKeys = remember(library.liked) { library.liked.mapTo(HashSet()) { it.key } }
    val playingKey = playerState.current?.key
    val isDark = NexioTheme.isDark

    LaunchedEffect(currentSource) { state.loadIfNeeded(currentSource.id) }
    PageRecordOnChange(state.data != null, guessPreview?.createdAt, update.available?.versionCode, currentSource)

    val listState = rememberLazyListState()

    LazyColumn(
        state = listState,
        modifier = Modifier
            .fillMaxSize()
            .scrollEdge(listState, scrollBehavior)
            .overScrollVertical()
            .scrollEndHaptic(),
        contentPadding = PaddingValues(top = topInset, bottom = bottomInset),
    ) {
        // 1. Gemini 风格极光渐变大问候
        item(key = "gemini-greeting") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 22.dp)
                    .padding(top = 14.dp, bottom = 6.dp),
            ) {
                NexioText(
                    text = "$greeting，",
                    style = TextStyle(
                        brush = SuchDesign.auroraTextBrush(),
                        fontSize = 32.sp,
                        lineHeight = 38.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = (-0.8).sp,
                    ),
                )
                NexioText(
                    text = "此刻想听点什么？",
                    style = NexioTheme.textStyles.title2.copy(
                        fontSize = 24.sp,
                        lineHeight = 30.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = (-0.4).sp,
                    ),
                    color = NexioTheme.colorScheme.onSurface.copy(alpha = 0.86f),
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
        }

        // 可忽略的新版本轻提示
        val updateInfo = update.available
        if (updateInfo != null && !update.dismissed) {
            item(key = "update-banner") {
                UpdateBanner(
                    info = updateInfo,
                    onOpen = onOpenUpdate,
                    onDismiss = { graph.updateManager.dismissBanner() },
                )
            }
        }

        // 2. ChatGPT / Gemini 标志性炫彩微光搜索命令胶囊
        item(key = "command-pill") {
            GeminiCommandPill(
                hint = defaultSearchHint?.let { "搜索「$it」或发现新歌…" } ?: "搜索歌曲、歌手或歌单…",
                onOpenSearch = onOpenSearch,
                onOpenGuess = { onOpenGuess(null) },
            )
        }

        // 3. Gemini 快捷心情提示胶囊
        item(key = "mood-chips") {
            LazyRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 14.dp)
                    .overScrollHorizontal(),
                contentPadding = PaddingValues(horizontal = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(9.dp),
            ) {
                items(HomeMoodShortcuts, key = { it.label }) { item ->
                    val dotColor = if (isDark) item.dotDark else item.dotLight
                    Row(
                        modifier = Modifier
                            .continuousBackground(NexioTheme.colorScheme.surfaceContainer, 18.dp)
                            .continuousBorder(0.75.dp, SuchDesign.cardBorder(), 18.dp)
                            .clickable(
                                role = Role.Button,
                                onClickLabel = item.label,
                                onClick = { onOpenGuess(item.tag) },
                            )
                            .padding(horizontal = 14.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .continuousBackground(dotColor, 4.dp),
                        )
                        Spacer(Modifier.width(7.dp))
                        NexioText(
                            text = item.label,
                            style = NexioTheme.textStyles.footnote1.copy(fontWeight = FontWeight.Medium),
                            color = NexioTheme.colorScheme.onSurface,
                        )
                    }
                }
            }
        }

        // 4. 鲜艳极光主视觉「猜你想听」Spotlight 卡片
        item(key = "guess-spotlight") {
            GuessSpotlightCard(
                preview = guessPreview,
                modelReady = graph.recommendationEngine.modelReady,
                onOpen = { onOpenGuess(null) },
                onQuickPlay = {
                    val songs = guessPreview?.songs?.map { it.song }.orEmpty()
                    if (songs.isNotEmpty()) {
                        onPlaySong(songs, 0)
                    } else {
                        onOpenGuess(null)
                    }
                },
            )
        }

        val data = state.data
        when {
            data == null && state.loading -> {
                item(key = "home-skeleton") { HomeSkeleton() }
            }

            data == null && state.error != null -> {
                item(key = "home-error") {
                    ErrorState(message = state.error.orEmpty(), onRetry = { state.refresh() })
                }
            }

            data != null -> {
                // 5. 无框大封面「精选歌单」画廊
                item(key = "rec-title") {
                    SectionHeader(title = "精选歌单", subtitle = "封面即氛围，点开即听")
                }
                item(key = "rec-row") {
                    PlaylistSectionContent(result = data.recommendPlaylists, onRetry = { state.refresh() }) { playlists ->
                        LazyRow(
                            modifier = Modifier.overScrollHorizontal(),
                            contentPadding = PaddingValues(horizontal = 20.dp),
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            items(playlists, key = { "rec-${it.id}" }) { playlist ->
                                GalleryPlaylistCard(playlist = playlist, onClick = { onOpenPlaylist(playlist) })
                            }
                        }
                    }
                }

                // 6. 无框「新歌速递」
                item(key = "new-title") {
                    SectionHeader(title = "新歌速递", subtitle = "新鲜上线的值得单曲")
                }
                item(key = "new-row") {
                    SongSectionContent(result = data.newSongs, onRetry = { state.refresh() }) { songs ->
                        LazyRow(
                            modifier = Modifier.overScrollHorizontal(),
                            contentPadding = PaddingValues(horizontal = 20.dp),
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            itemsIndexed(songs, key = { _, song -> "new-${song.key}" }) { index, song ->
                                GallerySongCard(
                                    song = song,
                                    isPlaying = song.key == playingKey,
                                    onClick = { onPlaySong(songs, index) },
                                )
                            }
                        }
                    }
                }

                // 7. 极净瓷白/星夜浮层「热歌速听」
                item(key = "hot-title") {
                    val hotList = data.hotSongs.getOrNull().orEmpty()
                    SectionHeader(
                        title = "热歌速听",
                        subtitle = "当下循环最多的旋律",
                        actionText = if (hotList.isNotEmpty()) "播放全部" else null,
                        onActionClick = if (hotList.isNotEmpty()) ({ onPlaySong(hotList.take(20), 0) }) else null,
                    )
                }
                item(key = "hot-card") {
                    SongSectionContent(result = data.hotSongs, onRetry = { state.refresh() }) { songs ->
                        val top = songs.take(6)
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp)
                                .continuousBackground(NexioTheme.colorScheme.surfaceContainer, 26.dp)
                                .continuousBorder(0.75.dp, SuchDesign.cardBorder(), 26.dp)
                                .padding(vertical = 6.dp),
                        ) {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                top.forEachIndexed { index, song ->
                                    SongRow(
                                        song = song,
                                        rank = index + 1,
                                        onClick = { onPlaySong(songs.take(20), index) },
                                        isLiked = song.key in likedKeys,
                                        isPlaying = song.key == playingKey,
                                        onToggleLike = {
                                            val liked = graph.libraryStore.toggleLike(song)
                                            if (liked) graph.recommendationEngine.recordLike(song)
                                        },
                                        onMore = { onSongMore(song) },
                                        trailingText = null,
                                    )
                                    if (index != top.lastIndex) {
                                        HorizontalDivider(modifier = Modifier.padding(horizontal = 20.dp))
                                    }
                                }
                            }
                        }
                    }
                }

                // 8. 鲜艳多彩横向「官方榜单」画廊卡
                item(key = "charts-title") {
                    SectionHeader(title = "热门榜单", subtitle = "实时更新的流行风向")
                }
                val charts = data.charts
                val chartList = charts.getOrNull().orEmpty()
                if (charts.isFailure || chartList.isEmpty()) {
                    item(key = "charts-error") {
                        InlineError("榜单加载失败，请检查网络", onRetry = { state.refresh() })
                    }
                } else {
                    item(key = "charts-row") {
                        LazyRow(
                            modifier = Modifier.overScrollHorizontal(),
                            contentPadding = PaddingValues(horizontal = 20.dp),
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            itemsIndexed(chartList, key = { _, chart -> "chart-${chart.id}" }) { idx, chart ->
                                VividChartCard(
                                    chart = chart,
                                    gradientColors = SuchDesign.chartGradient(idx, isDark),
                                    onClick = { onOpenPlaylist(chart) },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun GeminiCommandPill(
    hint: String,
    onOpenSearch: () -> Unit,
    onOpenGuess: () -> Unit,
) {
    val pillShape = remember { ContinuousRoundedRectangle(26.dp) }
    val borderBrush = SuchDesign.auroraBorderBrush()
    val accentBrush = SuchDesign.accentGradientBrush()
    val chipShape = remember { ContinuousRoundedRectangle(15.dp) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp)
            .padding(top = 12.dp)
            .clip(pillShape)
            .background(NexioTheme.colorScheme.surfaceContainer)
            .border(1.25.dp, borderBrush, pillShape)
            .clickable(
                role = Role.Button,
                onClickLabel = "搜索音乐",
                onClick = onOpenSearch,
            )
            .padding(start = 14.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .continuousBackground(
                    NexioTheme.colorScheme.primary.copy(alpha = if (NexioTheme.isDark) 0.20f else 0.10f),
                    13.dp,
                ),
            contentAlignment = Alignment.Center,
        ) {
            AppIcon(
                icon = NexioIcons.Search,
                contentDescription = null,
                tint = NexioTheme.colorScheme.primary,
                size = 18.dp,
            )
        }
        Spacer(Modifier.width(11.dp))
        NexioText(
            text = hint,
            style = NexioTheme.textStyles.body2,
            color = NexioTheme.colorScheme.onSurfaceVariantSummary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Spacer(Modifier.width(8.dp))
        Box(
            modifier = Modifier
                .clip(chipShape)
                .background(accentBrush)
                .clickable(
                    role = Role.Button,
                    onClickLabel = "打开猜你想听",
                    onClick = onOpenGuess,
                )
                .padding(horizontal = 12.dp, vertical = 7.dp),
            contentAlignment = Alignment.Center,
        ) {
            NexioText(
                text = "✦ 猜你喜欢",
                style = NexioTheme.textStyles.footnote2.copy(fontWeight = FontWeight.SemiBold),
                color = Color.White,
            )
        }
    }
}

@Composable
private fun GuessSpotlightCard(
    preview: Recommendation?,
    modelReady: Boolean,
    onOpen: () -> Unit,
    onQuickPlay: () -> Unit,
) {
    val cardShape = remember { ContinuousRoundedRectangle(28.dp) }
    val auroraBrush = SuchDesign.spotlightAuroraBrush()
    val playPillShape = remember { ContinuousRoundedRectangle(18.dp) }
    val covers = preview?.songs?.mapNotNull { it.song.coverUrl }?.take(3).orEmpty()

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp)
            .padding(top = 18.dp)
            .clip(cardShape)
            .background(auroraBrush)
            .drawBehind {
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(Color.White.copy(alpha = 0.24f), Color.Transparent),
                        center = Offset(size.width * 0.88f, size.height * 0.14f),
                        radius = size.width * 0.55f,
                    ),
                    radius = size.width * 0.55f,
                    center = Offset(size.width * 0.88f, size.height * 0.14f),
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(Color(0xFF38BDF8).copy(alpha = 0.28f), Color.Transparent),
                        center = Offset(size.width * 0.10f, size.height * 0.95f),
                        radius = size.width * 0.48f,
                    ),
                    radius = size.width * 0.48f,
                    center = Offset(size.width * 0.10f, size.height * 0.95f),
                )
            }
            .clickable(
                role = Role.Button,
                onClickLabel = "打开猜你想听",
                onClick = onOpen,
            )
            .padding(20.dp),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // 顶部极光标签
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Box(
                    modifier = Modifier
                        .continuousBackground(Color.White.copy(alpha = 0.18f), 11.dp)
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                ) {
                    NexioText(
                        text = if (modelReady) "✦ 猜你想听 · 0.6B 语义增强" else "✦ 猜你想听 · 实时口味引擎",
                        style = NexioTheme.textStyles.footnote2.copy(fontWeight = FontWeight.SemiBold),
                        color = Color.White,
                    )
                }
                if (preview != null && preview.tags.isNotEmpty()) {
                    NexioText(
                        text = preview.tags.take(2).joinToString(" · "),
                        style = NexioTheme.textStyles.footnote2,
                        color = Color.White.copy(alpha = 0.84f),
                    )
                }
            }

            Spacer(Modifier.height(14.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                    NexioText(
                        text = preview?.mood?.ifBlank { "懂你的私人精选" } ?: "懂你的私人精选",
                        style = NexioTheme.textStyles.title2.copy(
                            fontSize = 22.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = (-0.3).sp,
                        ),
                        color = Color.White,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    NexioText(
                        text = preview?.let {
                            val names = it.songs.take(3).joinToString(" · ") { s -> s.song.name }
                            names.ifBlank { it.summary }
                        } ?: "融合听歌习惯、个人时段与协同相似歌，即刻为你挑好 8 首对味新曲",
                        style = NexioTheme.textStyles.footnote1,
                        color = Color.White.copy(alpha = 0.86f),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 6.dp),
                    )
                }

                if (covers.isNotEmpty()) {
                    Box(modifier = Modifier.width(82.dp).height(62.dp)) {
                        covers.asReversed().forEachIndexed { revIdx, coverUrl ->
                            val idx = covers.lastIndex - revIdx
                            Box(
                                modifier = Modifier
                                    .align(Alignment.CenterStart)
                                    .offset(x = (idx * 12).dp)
                                    .continuousBorder(1.5.dp, Color.White.copy(alpha = 0.55f), 16.dp),
                            ) {
                                Artwork(url = coverUrl, size = 56.dp, cornerRadius = 15.dp)
                            }
                        }
                    }
                } else {
                    Box(
                        modifier = Modifier
                            .size(58.dp)
                            .continuousBackground(Color.White.copy(alpha = 0.20f), 20.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        AppIcon(
                            icon = NexioIcons.Music,
                            contentDescription = null,
                            tint = Color.White,
                            size = 28.dp,
                        )
                    }
                }
            }

            Spacer(Modifier.height(16.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    modifier = Modifier
                        .clip(playPillShape)
                        .background(Color.White)
                        .clickable(
                            role = Role.Button,
                            onClickLabel = "播放猜你想听",
                            onClick = onQuickPlay,
                        )
                        .padding(horizontal = 16.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    AppIcon(
                        icon = NexioIcons.Play,
                        contentDescription = null,
                        tint = SuchDesign.BlueLight,
                        size = 16.dp,
                    )
                    Spacer(Modifier.width(6.dp))
                    NexioText(
                        text = if (covers.isNotEmpty()) "立即播放" else "开启推荐",
                        style = NexioTheme.textStyles.body2.copy(fontWeight = FontWeight.Bold),
                        color = SuchDesign.BlueLight,
                    )
                }

                NexioText(
                    text = "探索更多 →",
                    style = NexioTheme.textStyles.footnote1.copy(fontWeight = FontWeight.Medium),
                    color = Color.White.copy(alpha = 0.90f),
                )
            }
        }
    }
}

/** 无框大封面歌单画廊卡：让封面本身成为主角，干净透气。 */
@Composable
private fun GalleryPlaylistCard(playlist: PlaylistSummary, onClick: () -> Unit) {
    Column(
        modifier = Modifier
            .width(164.dp)
            .clickable(
                role = Role.Button,
                onClickLabel = playlist.name,
                onClick = onClick,
            ),
    ) {
        Box(
            modifier = Modifier
                .size(164.dp)
                .continuousBorder(0.75.dp, SuchDesign.cardBorder(), 24.dp),
        ) {
            Artwork(url = playlist.coverUrl, size = 164.dp, cornerRadius = 24.dp)
            if (playlist.playCount > 0L) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(10.dp)
                        .continuousBackground(Color.Black.copy(alpha = 0.48f), 10.dp)
                        .padding(horizontal = 8.dp, vertical = 3.dp),
                ) {
                    NexioText(
                        text = "▶ ${formatCount(playlist.playCount)}",
                        style = NexioTheme.textStyles.footnote2.copy(fontWeight = FontWeight.Medium),
                        color = Color.White,
                    )
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        NexioText(
            text = playlist.name,
            style = NexioTheme.textStyles.body2.copy(fontWeight = FontWeight.SemiBold, lineHeight = 19.sp),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 2.dp),
        )
    }
}

/** 无框新歌画廊卡：封面 + 简洁歌名歌手 + 正在播放灵动圆点。 */
@Composable
private fun GallerySongCard(song: Song, isPlaying: Boolean, onClick: () -> Unit) {
    Column(
        modifier = Modifier
            .width(142.dp)
            .clickable(
                role = Role.Button,
                onClickLabel = "播放 ${song.name}",
                onClick = onClick,
            ),
    ) {
        Box(
            modifier = Modifier
                .size(142.dp)
                .continuousBorder(
                    width = if (isPlaying) 2.dp else 0.75.dp,
                    color = if (isPlaying) NexioTheme.colorScheme.primary else SuchDesign.cardBorder(),
                    cornerRadius = 22.dp,
                ),
        ) {
            Artwork(url = song.coverUrl, size = 142.dp, cornerRadius = 22.dp)
            if (isPlaying) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(10.dp)
                        .size(28.dp)
                        .continuousBackground(NexioTheme.colorScheme.primary, 14.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    AppIcon(
                        icon = NexioIcons.Play,
                        contentDescription = null,
                        tint = Color.White,
                        size = 14.dp,
                    )
                }
            }
        }
        Spacer(Modifier.height(9.dp))
        NexioText(
            text = song.name,
            style = NexioTheme.textStyles.body2.copy(fontWeight = FontWeight.SemiBold),
            color = if (isPlaying) NexioTheme.colorScheme.primary else NexioTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 2.dp),
        )
        NexioText(
            text = song.artist,
            style = NexioTheme.textStyles.footnote2,
            color = NexioTheme.colorScheme.onSurfaceVariantSummary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 2.dp, vertical = 2.dp),
        )
    }
}

/** 鲜艳渐变官方榜单展示卡：每张榜单拥有独立的高辨识度配色。 */
@Composable
private fun VividChartCard(
    chart: PlaylistSummary,
    gradientColors: List<Color>,
    onClick: () -> Unit,
) {
    val shape = remember { ContinuousRoundedRectangle(26.dp) }
    val brush = remember(gradientColors) { Brush.linearGradient(gradientColors) }
    Box(
        modifier = Modifier
            .width(256.dp)
            .height(126.dp)
            .clip(shape)
            .background(brush)
            .drawBehind {
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(Color.White.copy(alpha = 0.20f), Color.Transparent),
                        center = Offset(size.width * 0.15f, size.height * 0.10f),
                        radius = size.width * 0.50f,
                    ),
                    radius = size.width * 0.50f,
                    center = Offset(size.width * 0.15f, size.height * 0.10f),
                )
            }
            .clickable(
                role = Role.Button,
                onClickLabel = chart.name,
                onClick = onClick,
            )
            .padding(16.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxSize(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(
                modifier = Modifier.weight(1f).padding(end = 12.dp),
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                chart.updateFrequency?.let { freq ->
                    Box(
                        modifier = Modifier
                            .continuousBackground(Color.White.copy(alpha = 0.20f), 9.dp)
                            .padding(horizontal = 8.dp, vertical = 3.dp),
                    ) {
                        NexioText(
                            text = freq,
                            style = NexioTheme.textStyles.footnote2.copy(fontWeight = FontWeight.Medium),
                            color = Color.White,
                            maxLines = 1,
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                NexioText(
                    text = chart.name,
                    style = NexioTheme.textStyles.title4.copy(fontWeight = FontWeight.Bold),
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                val sub = when {
                    chart.playCount > 0L -> "${formatCount(chart.playCount)} 播放"
                    chart.trackCount > 0 -> "${chart.trackCount} 首热歌"
                    else -> "官方精选"
                }
                NexioText(
                    text = sub,
                    style = NexioTheme.textStyles.footnote2,
                    color = Color.White.copy(alpha = 0.85f),
                    maxLines = 1,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
            Box(
                modifier = Modifier.continuousBorder(1.5.dp, Color.White.copy(alpha = 0.40f), 18.dp),
            ) {
                Artwork(url = chart.coverUrl, size = 86.dp, cornerRadius = 18.dp)
            }
        }
    }
}

@Composable
private fun SongSectionContent(
    result: Result<List<Song>>,
    onRetry: () -> Unit,
    content: @Composable (List<Song>) -> Unit,
) {
    result.fold(
        onSuccess = { list ->
            if (list.isEmpty()) InlineError("这个区块暂时没有内容", onRetry = onRetry) else content(list)
        },
        onFailure = { InlineError(it.message ?: "加载失败", onRetry = onRetry) },
    )
}

@Composable
private fun PlaylistSectionContent(
    result: Result<List<PlaylistSummary>>,
    onRetry: () -> Unit,
    content: @Composable (List<PlaylistSummary>) -> Unit,
) {
    result.fold(
        onSuccess = { list ->
            if (list.isEmpty()) InlineError("这个区块暂时没有内容", onRetry = onRetry) else content(list)
        },
        onFailure = { InlineError(it.message ?: "加载失败", onRetry = onRetry) },
    )
}

@Composable
private fun InlineError(message: String, onRetry: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 4.dp),
        cornerRadius = 22.dp,
        insideMargin = PaddingValues(16.dp),
        colors = CardDefaults.defaultColors(color = NexioTheme.colorScheme.surfaceContainer),
    ) {
        ErrorState(message = message, onRetry = onRetry, compact = true)
    }
}

@Composable
private fun UpdateBanner(
    info: UpdateInfo,
    onOpen: () -> Unit,
    onDismiss: () -> Unit,
) {
    Card(
        onClick = onOpen,
        showIndication = true,
        pressFeedbackType = PressFeedbackType.Sink,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 6.dp)
            .continuousBorder(0.75.dp, SuchDesign.bentoBorder(NexioTheme.colorScheme.primary), 20.dp),
        cornerRadius = 20.dp,
        insideMargin = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        colors = CardDefaults.defaultColors(color = SuchDesign.bentoTint(NexioTheme.colorScheme.primary)),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                NexioText(
                    text = "发现新版本 v${info.versionName}",
                    style = NexioTheme.textStyles.headline2.copy(fontWeight = FontWeight.SemiBold),
                    color = NexioTheme.colorScheme.primary,
                )
                NexioText(
                    text = info.changelog.lineSequence().firstOrNull { it.isNotBlank() }?.trim()
                        ?: "点击查看更新并直接升级",
                    style = NexioTheme.textStyles.footnote1,
                    color = NexioTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
            Box(
                modifier = Modifier
                    .padding(start = 8.dp)
                    .size(30.dp)
                    .continuousBackground(NexioTheme.colorScheme.onSurface.copy(alpha = 0.08f), 11.dp)
                    .clickable(role = Role.Button, onClickLabel = "忽略更新提示", onClick = onDismiss),
                contentAlignment = Alignment.Center,
            ) {
                AppIcon(
                    icon = NexioIcons.Basic.Close,
                    contentDescription = "关闭",
                    tint = NexioTheme.colorScheme.onSurfaceVariant,
                    size = 14.dp,
                )
            }
        }
    }
}

@Composable
private fun HomeSkeleton() {
    Column(modifier = Modifier.fillMaxWidth().padding(top = 24.dp)) {
        SkeletonBox(modifier = Modifier.padding(horizontal = 20.dp).width(120.dp).height(20.dp), cornerRadius = 8.dp)
        Spacer(Modifier.height(14.dp))
        Row(
            modifier = Modifier.padding(horizontal = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            repeat(3) { CardSkeleton(size = 160.dp) }
        }
        Spacer(Modifier.height(26.dp))
        SkeletonBox(modifier = Modifier.padding(horizontal = 20.dp).width(110.dp).height(20.dp), cornerRadius = 8.dp)
        Spacer(Modifier.height(14.dp))
        repeat(4) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SkeletonBox(modifier = Modifier.size(52.dp), cornerRadius = 15.dp)
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    SkeletonBox(modifier = Modifier.fillMaxWidth(0.55f).height(15.dp), cornerRadius = 7.dp)
                    Spacer(Modifier.height(6.dp))
                    SkeletonBox(modifier = Modifier.fillMaxWidth(0.35f).height(12.dp), cornerRadius = 6.dp)
                }
            }
        }
    }
}
