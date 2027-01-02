package com.suchmusic.compose.ui.screens.recommend

import android.widget.Toast
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.haooz.nexioui.basiccomponent.BasicComponent
import com.haooz.nexioui.button.Button
import com.haooz.nexioui.button.ButtonDefaults
import com.haooz.nexioui.button.FlatIconButton
import com.haooz.nexioui.icon.NexioIcons
import com.haooz.nexioui.icon.basic.Close
import com.haooz.nexioui.icon.extended.Download
import com.haooz.nexioui.icon.extended.Favorites
import com.haooz.nexioui.icon.extended.FavoritesFill
import com.haooz.nexioui.icon.extended.Play
import com.haooz.nexioui.icon.extended.Refresh
import com.haooz.nexioui.icon.extended.Update
import com.haooz.nexioui.iconbutton.IconButton
import com.haooz.nexioui.overscroll.overScrollHorizontal
import com.haooz.nexioui.overscroll.overScrollVertical
import com.haooz.nexioui.progressindicator.CircularProgressIndicator
import com.haooz.nexioui.progressindicator.LinearProgressIndicator
import com.haooz.nexioui.progressindicator.ProgressIndicatorDefaults
import com.haooz.nexioui.scrolledge.scrollEdge
import com.haooz.nexioui.scrollhaptic.scrollEndHaptic
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.softglass.shape.ContinuousRoundedRectangle
import com.haooz.softglass.shape.continuousBackground
import com.haooz.softglass.shape.continuousBorder
import com.suchmusic.compose.core.formatBytes
import com.suchmusic.compose.model.Recommendation
import com.suchmusic.compose.model.RecommendedSong
import com.suchmusic.compose.recommend.ModelManager
import com.suchmusic.compose.recommend.ModelStatus
import com.suchmusic.compose.recommend.RecommendProgress
import com.suchmusic.compose.recommend.RecommendStage
import com.suchmusic.compose.ui.components.AppIcon
import com.suchmusic.compose.ui.components.Artwork
import com.suchmusic.compose.ui.components.ErrorState
import com.suchmusic.compose.ui.components.LocalPageBackdrop
import com.suchmusic.compose.ui.components.PageRecordOnChange
import com.suchmusic.compose.ui.components.PageScaffold
import com.suchmusic.compose.ui.components.SectionHeader
import com.suchmusic.compose.ui.nav.AppRoute
import com.suchmusic.compose.ui.nav.NavController
import com.suchmusic.compose.ui.theme.LocalGraph
import com.suchmusic.compose.ui.theme.SuchDesign
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

private val QUICK_MOOD_CHIPS = listOf(
    null to "✦ 自动感知",
    "治愈" to "治愈",
    "夜晚" to "夜晚",
    "流行" to "流行",
    "民谣" to "民谣",
    "轻音乐" to "轻音乐",
    "粤语" to "粤语",
    "运动" to "运动",
    "电子" to "电子",
)

/**
 * 「猜你想听」Gemini Canvas 风格推荐页：
 * - 极光渐变主视觉卡片 + 对话式氛围标签 Chips + 独立通透推荐单曲卡
 * - 支持从首页心情芯片带 `initialTag` 直达对应氛围
 * - 免等模型秒出推荐，Qwen3-0.6B 作为底部极简可选加速卡，空闲 45s 自动卸载
 */
@Composable
fun GuessYouLikeScreen(
    nav: NavController,
    initialTag: String? = null,
) {
    val graph = LocalGraph.current
    val context = LocalContext.current
    val engine = graph.recommendationEngine
    val modelManager = graph.modelManager
    val library by graph.libraryStore.state.collectAsState()
    val playerState by graph.playerController.state.collectAsState()
    val likedKeys = remember(library.liked) { library.liked.mapTo(HashSet()) { it.key } }
    val currentKey = playerState.current?.key
    val modelStatus by modelManager.status.collectAsState()
    val cached by engine.cached.collectAsState()
    val scope = rememberCoroutineScope()

    var selectedTag by remember(initialTag) { mutableStateOf(initialTag) }
    var progress by remember { mutableStateOf<RecommendProgress?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var runJob by remember { mutableStateOf<Job?>(null) }

    fun triggerGenerate(force: Boolean, tag: String? = selectedTag) {
        if (!force && tag == null && cached != null) return
        if (runJob?.isActive == true) {
            engine.cancelCurrent()
            runJob?.cancel()
        }
        error = null
        progress = RecommendProgress(RecommendStage.Reading, "正在感知你的听歌品味…", 0)
        runJob = scope.launch {
            val res = engine.generate(preferredTag = tag) { step -> progress = step }
            progress = null
            res.onFailure { e ->
                if (e !is CancellationException) error = e.message ?: "推荐生成失败，请稍后重试"
            }
        }
    }

    LaunchedEffect(initialTag) {
        if (initialTag != null) {
            triggerGenerate(force = true, tag = initialTag)
        } else if (cached == null) {
            triggerGenerate(force = true, tag = null)
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            engine.cancelCurrent()
            runJob?.cancel()
        }
    }

    val isRunning = progress != null

    PageScaffold(
        title = "猜你想听",
        onBack = { nav.pop() },
        recordKey = "guess-${cached?.createdAt ?: 0L}-${selectedTag.orEmpty()}-$isRunning",
        endAction = { backdropAlpha, shadowAlpha ->
            IconButton(
                onClick = { triggerGenerate(force = true, tag = selectedTag) },
                enabled = !isRunning,
                backdrop = LocalPageBackdrop.current,
                icon = NexioIcons.Refresh,
                contentDescription = "换一批推荐",
                backdropAlpha = backdropAlpha,
                shadowAlpha = shadowAlpha,
            )
        },
    ) { behavior, pads ->
        PageRecordOnChange(cached?.songs?.size ?: 0, isRunning, error, modelStatus)
        val listState = rememberLazyListState()
        val rec = cached

        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .scrollEdge(listState, behavior)
                .overScrollVertical()
                .scrollEndHaptic(),
            contentPadding = pads,
        ) {
            // 1. Gemini 风格快捷氛围选择胶囊
            item(key = "mood-chips") {
                MoodChipBar(
                    selectedTag = selectedTag,
                    enabled = !isRunning,
                    onSelect = { tag ->
                        selectedTag = tag
                        triggerGenerate(force = true, tag = tag)
                    },
                )
            }

            // 2. 正在推理进度条
            if (isRunning) {
                item(key = "running-card") {
                    GeneratingBanner(step = progress!!)
                }
            }

            // 3. 错误态
            if (error != null && rec == null && !isRunning) {
                item(key = "error-card") {
                    ErrorState(
                        message = error.orEmpty(),
                        onRetry = { triggerGenerate(force = true, tag = selectedTag) },
                    )
                }
            }

            // 4. 极光主视觉情绪卡 + 推荐曲目
            if (rec != null) {
                item(key = "mood-hero") {
                    GeminiMoodHeroCard(
                        recommendation = rec,
                        refreshing = isRunning,
                        onPlayAll = {
                            val queue = rec.songs.map { it.song }
                            if (queue.isNotEmpty()) {
                                graph.playerController.playQueue(queue, 0)
                                nav.push(AppRoute.Player)
                            }
                        },
                        onRefresh = { triggerGenerate(force = true, tag = selectedTag) },
                    )
                }

                item(key = "songs-header") {
                    SectionHeader(
                        title = "为你挑选的 ${rec.songs.size} 首歌",
                        subtitle = "点 ❤ 记住口味 · 点 × 不再推荐",
                    )
                }

                itemsIndexed(
                    items = rec.songs,
                    key = { _, item -> "rec-song-${item.song.key}" },
                    contentType = { _, _ -> "recommended-song" },
                ) { index, item ->
                    val isLiked = item.song.key in likedKeys
                    val isPlaying = item.song.key == currentKey
                    RecommendedTrackCard(
                        item = item,
                        index = index + 1,
                        isLiked = isLiked,
                        isPlaying = isPlaying,
                        onClick = {
                            graph.playerController.playQueue(rec.songs.map { it.song }, index)
                            nav.push(AppRoute.Player)
                        },
                        onToggleLike = {
                            val nowLiked = graph.libraryStore.toggleLike(item.song)
                            if (nowLiked) engine.recordLike(item.song, rec.tags)
                        },
                        onDislike = {
                            engine.dislike(item.song, rec.tags)
                            Toast.makeText(context, "已减少类似推荐", Toast.LENGTH_SHORT).show()
                        },
                    )
                }
            }

            // 5. 极简底部可选本机小模型卡片
            if (modelStatus !is ModelStatus.Ready) {
                item(key = "model-upgrade") {
                    ModelUpgradeStrip(
                        status = modelStatus,
                        onDownload = { modelManager.download() },
                        onCancel = { modelManager.cancelDownload() },
                    )
                }
            }

            item(key = "bottom-pad") { Spacer(Modifier.height(16.dp)) }
        }
    }
}

@Composable
private fun MoodChipBar(
    selectedTag: String?,
    enabled: Boolean,
    onSelect: (String?) -> Unit,
) {
    val activeBrush = SuchDesign.accentGradientBrush()
    val chipShape = remember { ContinuousRoundedRectangle(18.dp) }
    LazyRow(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 6.dp, bottom = 8.dp)
            .overScrollHorizontal(),
        contentPadding = PaddingValues(horizontal = 20.dp),
        horizontalArrangement = Arrangement.spacedBy(9.dp),
    ) {
        items(QUICK_MOOD_CHIPS, key = { it.second }) { (tag, label) ->
            val selected = selectedTag == tag
            Box(
                modifier = Modifier
                    .clip(chipShape)
                    .then(
                        if (selected) {
                            Modifier.background(activeBrush)
                        } else {
                            Modifier
                                .continuousBackground(NexioTheme.colorScheme.surfaceContainer, 18.dp)
                                .continuousBorder(0.75.dp, SuchDesign.cardBorder(), 18.dp)
                        },
                    )
                    .clickable(
                        enabled = enabled,
                        role = Role.Button,
                        onClickLabel = "按 $label 氛围推荐",
                        onClick = { onSelect(tag) },
                    )
                    .padding(horizontal = 15.dp, vertical = 9.dp),
            ) {
                NexioText(
                    text = label,
                    style = NexioTheme.textStyles.footnote1.copy(
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                    ),
                    color = if (selected) Color.White else NexioTheme.colorScheme.onSurface,
                )
            }
        }
    }
}

@Composable
private fun GeneratingBanner(step: RecommendProgress) {
    val accent = NexioTheme.colorScheme.primary
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 8.dp)
            .continuousBackground(NexioTheme.colorScheme.surfaceContainer, 24.dp)
            .continuousBorder(1.dp, SuchDesign.bentoBorder(accent), 24.dp)
            .padding(18.dp),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(progress = null, size = 18.dp, strokeWidth = 2.2.dp)
                Spacer(Modifier.width(12.dp))
                NexioText(
                    text = step.message,
                    style = NexioTheme.textStyles.headline2.copy(fontWeight = FontWeight.SemiBold),
                    modifier = Modifier.weight(1f),
                )
            }
            Spacer(Modifier.height(12.dp))
            LinearProgressIndicator(
                progress = ((step.step + 1) / 7f).coerceIn(0.12f, 0.96f),
                height = 5.dp,
                colors = ProgressIndicatorDefaults.progressIndicatorColors(
                    foregroundColor = accent,
                    backgroundColor = accent.copy(alpha = 0.14f),
                ),
            )
        }
    }
}

@Composable
private fun GeminiMoodHeroCard(
    recommendation: Recommendation,
    refreshing: Boolean,
    onPlayAll: () -> Unit,
    onRefresh: () -> Unit,
) {
    val shape = remember { ContinuousRoundedRectangle(28.dp) }
    val brush = SuchDesign.spotlightAuroraBrush()
    val playPillShape = remember { ContinuousRoundedRectangle(18.dp) }
    val refreshPillShape = remember { ContinuousRoundedRectangle(18.dp) }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 8.dp)
            .clip(shape)
            .background(brush)
            .drawBehind {
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(Color.White.copy(alpha = 0.24f), Color.Transparent),
                        center = Offset(size.width * 0.90f, size.height * 0.12f),
                        radius = size.width * 0.56f,
                    ),
                    radius = size.width * 0.56f,
                    center = Offset(size.width * 0.90f, size.height * 0.12f),
                )
            }
            .padding(22.dp),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .continuousBackground(Color.White.copy(alpha = 0.18f), 11.dp)
                    .padding(horizontal = 10.dp, vertical = 4.dp),
            ) {
                NexioText(
                    text = "✦ ${recommendation.timeLabel} · ${recommendation.model}",
                    style = NexioTheme.textStyles.footnote2.copy(fontWeight = FontWeight.SemiBold),
                    color = Color.White,
                )
            }

            NexioText(
                text = recommendation.mood.ifBlank { "此刻想听" },
                style = NexioTheme.textStyles.title2.copy(
                    fontSize = 25.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-0.4).sp,
                ),
                color = Color.White,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 14.dp),
            )
            NexioText(
                text = recommendation.summary,
                style = NexioTheme.textStyles.body2,
                color = Color.White.copy(alpha = 0.88f),
                modifier = Modifier.padding(top = 6.dp),
            )

            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                recommendation.tags.take(4).forEach { tag ->
                    Box(
                        modifier = Modifier
                            .continuousBackground(Color.White.copy(alpha = 0.20f), 11.dp)
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                    ) {
                        NexioText(
                            text = "# $tag",
                            style = NexioTheme.textStyles.footnote2.copy(fontWeight = FontWeight.Medium),
                            color = Color.White,
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 18.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .clip(playPillShape)
                        .background(Color.White)
                        .clickable(role = Role.Button, onClickLabel = "播放全部", onClick = onPlayAll)
                        .padding(vertical = 12.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    AppIcon(NexioIcons.Play, null, tint = SuchDesign.BlueLight, size = 17.dp)
                    Spacer(Modifier.width(6.dp))
                    NexioText(
                        text = "播放全部",
                        style = NexioTheme.textStyles.headline2.copy(fontWeight = FontWeight.Bold),
                        color = SuchDesign.BlueLight,
                    )
                }

                Box(
                    modifier = Modifier
                        .size(46.dp)
                        .clip(refreshPillShape)
                        .background(Color.White.copy(alpha = 0.22f))
                        .clickable(
                            enabled = !refreshing,
                            role = Role.Button,
                            onClickLabel = "换一批",
                            onClick = onRefresh,
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    if (refreshing) {
                        CircularProgressIndicator(
                            progress = null,
                            size = 18.dp,
                            strokeWidth = 2.dp,
                            colors = ProgressIndicatorDefaults.progressIndicatorColors(
                                foregroundColor = Color.White,
                                backgroundColor = Color.White.copy(alpha = 0.25f),
                            ),
                        )
                    } else {
                        AppIcon(NexioIcons.Refresh, "换一批", tint = Color.White, size = 20.dp)
                    }
                }
            }
        }
    }
}

@Composable
private fun RecommendedTrackCard(
    item: RecommendedSong,
    index: Int,
    isLiked: Boolean,
    isPlaying: Boolean,
    onClick: () -> Unit,
    onToggleLike: () -> Unit,
    onDislike: () -> Unit,
) {
    val isDark = NexioTheme.isDark
    val heartTint = SuchDesign.heartColor()
    val accent = when (index) {
        1 -> if (isDark) SuchDesign.CoralHeartDark else SuchDesign.CoralHeart
        2 -> if (isDark) SuchDesign.BlueDark else SuchDesign.BlueLight
        3 -> if (isDark) SuchDesign.VioletDark else SuchDesign.VioletLight
        else -> NexioTheme.colorScheme.primary
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 5.dp)
            .continuousBackground(
                if (isPlaying) SuchDesign.bentoTint(NexioTheme.colorScheme.primary)
                else NexioTheme.colorScheme.surfaceContainer,
                22.dp,
            )
            .continuousBorder(
                width = if (isPlaying) 1.dp else 0.75.dp,
                color = if (isPlaying) SuchDesign.bentoBorder(NexioTheme.colorScheme.primary) else SuchDesign.cardBorder(),
                cornerRadius = 22.dp,
            ),
    ) {
        BasicComponent(
            onClick = onClick,
            onClickLabel = "播放 ${item.song.name}",
            role = Role.Button,
            insideMargin = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
            startAction = {
                Artwork(url = item.song.coverUrl, size = 56.dp, cornerRadius = 16.dp)
            },
            endActions = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    FlatIconButton(
                        onClick = onToggleLike,
                        backgroundColor = Color.Transparent,
                        cornerRadius = 12.dp,
                        minWidth = 36.dp,
                        minHeight = 36.dp,
                    ) {
                        AppIcon(
                            icon = if (isLiked) NexioIcons.FavoritesFill else NexioIcons.Favorites,
                            contentDescription = if (isLiked) "取消喜欢" else "喜欢",
                            tint = if (isLiked) heartTint else NexioTheme.colorScheme.onSurfaceVariantSummary.copy(alpha = 0.72f),
                            size = 19.dp,
                        )
                    }
                    FlatIconButton(
                        onClick = onDislike,
                        backgroundColor = Color.Transparent,
                        cornerRadius = 12.dp,
                        minWidth = 34.dp,
                        minHeight = 34.dp,
                    ) {
                        AppIcon(
                            icon = NexioIcons.Basic.Close,
                            contentDescription = "不感兴趣",
                            tint = NexioTheme.colorScheme.onSurfaceVariantSummary.copy(alpha = 0.65f),
                            size = 15.dp,
                        )
                    }
                }
            },
        ) {
            Column(modifier = Modifier.padding(start = 13.dp, end = 4.dp)) {
                NexioText(
                    text = item.song.name,
                    style = NexioTheme.textStyles.headline2.copy(fontWeight = FontWeight.SemiBold),
                    color = if (isPlaying) NexioTheme.colorScheme.primary else NexioTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                NexioText(
                    text = item.song.artist,
                    style = NexioTheme.textStyles.footnote1,
                    color = NexioTheme.colorScheme.onSurfaceVariantSummary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 2.dp),
                )
                Row(
                    modifier = Modifier.padding(top = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .continuousBackground(SuchDesign.bentoTint(accent), 7.dp)
                            .padding(horizontal = 7.dp, vertical = 2.dp),
                    ) {
                        NexioText(
                            text = item.origin,
                            style = NexioTheme.textStyles.footnote2.copy(fontWeight = FontWeight.SemiBold),
                            color = accent,
                        )
                    }
                    Spacer(Modifier.width(6.dp))
                    NexioText(
                        text = item.reason,
                        style = NexioTheme.textStyles.footnote2,
                        color = NexioTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

@Composable
private fun ModelUpgradeStrip(
    status: ModelStatus,
    onDownload: () -> Unit,
    onCancel: () -> Unit,
) {
    val violet = if (NexioTheme.isDark) SuchDesign.VioletDark else SuchDesign.VioletLight
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp)
            .padding(top = 18.dp)
            .continuousBackground(NexioTheme.colorScheme.surfaceContainer, 24.dp)
            .continuousBorder(0.75.dp, SuchDesign.cardBorder(), 24.dp)
            .padding(18.dp),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .continuousBackground(SuchDesign.bentoTint(violet), 14.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    AppIcon(NexioIcons.Update, null, tint = violet, size = 20.dp)
                }
                Column(modifier = Modifier.weight(1f).padding(start = 12.dp)) {
                    NexioText(
                        text = "本机 ${ModelManager.MODEL_DISPLAY_NAME} 语义增强（可选）",
                        style = NexioTheme.textStyles.headline2.copy(fontWeight = FontWeight.SemiBold),
                    )
                    NexioText(
                        text = "约 378 MB · 离线语义复排 · 空闲 45 秒自动释放内存",
                        style = NexioTheme.textStyles.footnote1,
                        color = NexioTheme.colorScheme.onSurfaceVariantSummary,
                        modifier = Modifier.padding(top = 2.dp),
                    )
                }
            }

            when (status) {
                is ModelStatus.Absent -> {
                    if (status.partialBytes > 0L) {
                        NexioText(
                            text = "已缓存 ${formatBytes(status.partialBytes)}，支持断点续传",
                            style = NexioTheme.textStyles.footnote1,
                            color = NexioTheme.colorScheme.onSurfaceVariantSummary,
                            modifier = Modifier.padding(top = 10.dp),
                        )
                    }
                    Button(
                        onClick = onDownload,
                        colors = ButtonDefaults.buttonColors(),
                        cornerRadius = 18.dp,
                        insideMargin = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                        modifier = Modifier.padding(top = 12.dp),
                    ) {
                        AppIcon(NexioIcons.Download, null, tint = NexioTheme.colorScheme.onSurface, size = 16.dp)
                        Spacer(Modifier.width(6.dp))
                        NexioText(
                            text = if (status.partialBytes > 0L) "继续下载模型" else "按需下载小模型",
                            style = NexioTheme.textStyles.body2.copy(fontWeight = FontWeight.SemiBold),
                        )
                    }
                }

                is ModelStatus.Downloading -> {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(top = 14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        NexioText(
                            text = "${formatBytes(status.downloaded)} / ${formatBytes(status.total)}",
                            style = NexioTheme.textStyles.footnote1,
                            color = NexioTheme.colorScheme.onSurfaceVariantSummary,
                        )
                        NexioText(
                            text = "${(status.fraction * 100).toInt()}%",
                            style = NexioTheme.textStyles.footnote1.copy(fontWeight = FontWeight.Bold),
                            color = violet,
                        )
                    }
                    LinearProgressIndicator(
                        progress = status.fraction.takeIf { status.total > 0L },
                        height = 6.dp,
                        colors = ProgressIndicatorDefaults.progressIndicatorColors(
                            foregroundColor = violet,
                            backgroundColor = violet.copy(alpha = 0.14f),
                        ),
                        modifier = Modifier.padding(top = 8.dp),
                    )
                    Button(
                        onClick = onCancel,
                        colors = ButtonDefaults.buttonColors(),
                        cornerRadius = 16.dp,
                        insideMargin = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                        modifier = Modifier.padding(top = 12.dp),
                    ) {
                        NexioText("暂停下载", style = NexioTheme.textStyles.footnote1)
                    }
                }

                is ModelStatus.Verifying -> Row(
                    modifier = Modifier.padding(top = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CircularProgressIndicator(progress = null, size = 16.dp, strokeWidth = 2.dp)
                    Spacer(Modifier.width(8.dp))
                    NexioText(
                        text = "正在校验 SHA-256…",
                        style = NexioTheme.textStyles.footnote1,
                        color = NexioTheme.colorScheme.onSurfaceVariantSummary,
                    )
                }

                is ModelStatus.Failed -> {
                    NexioText(
                        text = status.message,
                        style = NexioTheme.textStyles.footnote1,
                        color = NexioTheme.colorScheme.error,
                        modifier = Modifier.padding(top = 10.dp),
                    )
                    Button(
                        onClick = onDownload,
                        colors = ButtonDefaults.buttonColors(),
                        cornerRadius = 18.dp,
                        insideMargin = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                        modifier = Modifier.padding(top = 10.dp),
                    ) {
                        NexioText("重新下载", style = NexioTheme.textStyles.body2)
                    }
                }

                is ModelStatus.Ready -> Unit
            }
        }
    }
}
