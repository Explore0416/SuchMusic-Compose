package com.suchmusic.compose.ui.screens.recommend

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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.haooz.nexioui.basiccomponent.BasicComponent
import com.haooz.nexioui.button.Button
import com.haooz.nexioui.button.ButtonDefaults
import com.haooz.nexioui.button.FlatIconButton
import com.haooz.nexioui.button.FlatTextButton
import com.haooz.nexioui.card.Card
import com.haooz.nexioui.card.CardDefaults
import com.haooz.nexioui.icon.NexioIcons
import com.haooz.nexioui.icon.extended.Download
import com.haooz.nexioui.icon.extended.Music
import com.haooz.nexioui.icon.extended.Play
import com.haooz.nexioui.icon.extended.Refresh
import com.haooz.nexioui.icon.extended.Update
import com.haooz.nexioui.progressindicator.CircularProgressIndicator
import com.haooz.nexioui.progressindicator.LinearProgressIndicator
import com.haooz.nexioui.progressindicator.ProgressIndicatorDefaults
import com.haooz.nexioui.scrolledge.scrollEdge
import com.haooz.nexioui.smalltitle.SmallTitle
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.softglass.shape.continuousBackground
import com.suchmusic.compose.core.formatBytes
import com.suchmusic.compose.model.Recommendation
import com.suchmusic.compose.model.RecommendedSong
import com.suchmusic.compose.recommend.LocalLlm
import com.suchmusic.compose.recommend.ModelManager
import com.suchmusic.compose.recommend.ModelStatus
import com.suchmusic.compose.recommend.RecommendProgress
import com.suchmusic.compose.ui.components.AppIcon
import com.suchmusic.compose.ui.components.Artwork
import com.suchmusic.compose.ui.components.EmptyState
import com.suchmusic.compose.ui.components.ErrorState
import com.suchmusic.compose.ui.components.PageScaffold
import com.suchmusic.compose.ui.nav.AppRoute
import com.suchmusic.compose.ui.nav.NavController
import com.suchmusic.compose.ui.theme.LocalGraph
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * 猜你想听：
 * - 本机播放画像 + 本机 Qwen3-0.6B（标签分类 / 候选复排）+ 网易云真实曲库
 * - 结果缓存在本机，重开秒展示；「换一批」重新预测
 * - 模型未下载时展示下载卡片（断点续传 + 校验），下载完成自动开始
 */
@Composable
fun GuessYouLikeScreen(nav: NavController) {
    val graph = LocalGraph.current
    val engine = graph.recommendationEngine
    val models = graph.modelManager
    val scope = rememberCoroutineScope()

    val cached by engine.cached.collectAsState()
    val modelStatus by models.status.collectAsState()
    val localLlmAvailable = remember { LocalLlm.isAvailable }

    var generating by remember { mutableStateOf(false) }
    var progress by remember { mutableStateOf<RecommendProgress?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var job by remember { mutableStateOf<Job?>(null) }

    fun startGenerate() {
        if (generating) return
        if (!localLlmAvailable) return
        if (modelStatus !is ModelStatus.Ready) return
        generating = true
        error = null
        progress = null
        job = scope.launch {
            val result = engine.generate { progress = it }
            result.onSuccess { progress = null }
                .onFailure {
                    if (it !is CancellationException) {
                        error = it.message ?: "预测失败，请稍后重试"
                    }
                }
            generating = false
        }
    }

    fun startFallback() {
        if (generating) return
        generating = true
        error = null
        progress = null
        job = scope.launch {
            val result = engine.generate { progress = it }
            result.onSuccess { progress = null }
                .onFailure {
                    if (it !is CancellationException) error = it.message ?: "推荐失败，请稍后重试"
                }
            generating = false
        }
    }

    // 进入页面：模型就绪且无缓存、或缓存已超过 3 小时 → 自动重新预测一次
    LaunchedEffect(Unit) {
        val existing = cached
        val stale = existing != null && System.currentTimeMillis() - existing.createdAt > 3 * 60 * 60 * 1000L
        if (localLlmAvailable && modelStatus is ModelStatus.Ready && (existing == null || stale)) {
            startGenerate()
        }
    }
    // 模型刚下载完成 → 自动给出第一份结果
    LaunchedEffect(modelStatus) {
        if (modelStatus is ModelStatus.Ready && cached == null && !generating && error == null) {
            startGenerate()
        }
    }
    DisposableEffect(Unit) {
        onDispose {
            job?.cancel()
            engine.cancelCurrent()
        }
    }

    PageScaffold(
        title = "猜你想听",
        onBack = { nav.pop() },
        endAction = { _, _ ->
            val readyToRefresh = localLlmAvailable && modelStatus is ModelStatus.Ready
            val canAct = !generating && (readyToRefresh || !localLlmAvailable)
            FlatIconButton(
                onClick = { if (readyToRefresh) startGenerate() else if (!localLlmAvailable) startFallback() },
                backgroundColor = NexioTheme.colorScheme.surfaceContainerHigh,
                cornerRadius = 18.dp,
                enabled = canAct,
            ) {
                if (generating) {
                    CircularProgressIndicator(progress = null, size = 18.dp, strokeWidth = 2.dp)
                } else {
                    AppIcon(
                        icon = NexioIcons.Refresh,
                        contentDescription = null,
                        tint = NexioTheme.colorScheme.onSurface,
                        size = 20.dp,
                    )
                }
            }
        },
    ) { behavior, pads ->
        val listState = rememberLazyListState()
        val result = cached
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize().scrollEdge(listState, behavior),
            contentPadding = pads,
            verticalArrangement = Arrangement.spacedBy(0.dp),
        ) {
            if (!localLlmAvailable && result == null) {
                item(key = "no-llm") {
                    Card(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                        cornerRadius = CardDefaults.CornerRadius,
                        insideMargin = PaddingValues(18.dp),
                        colors = CardDefaults.defaultColors(color = NexioTheme.colorScheme.surfaceContainer),
                    ) {
                        NexioText(
                            text = "当前设备无法运行本机小模型",
                            style = NexioTheme.textStyles.headline2.copy(fontWeight = FontWeight.SemiBold),
                        )
                        NexioText(
                            text = "可以先用本地轻量策略，按此刻时段和你的播放记录挑几首歌；播放记录仍只保存在本机。",
                            style = NexioTheme.textStyles.footnote1,
                            color = NexioTheme.colorScheme.onSurfaceVariantSummary,
                            modifier = Modifier.padding(top = 8.dp),
                        )
                        Button(
                            onClick = { startFallback() },
                            colors = ButtonDefaults.buttonColorsPrimary(),
                            cornerRadius = 20.dp,
                            insideMargin = PaddingValues(horizontal = 20.dp, vertical = 10.dp),
                            modifier = Modifier.padding(top = 14.dp),
                        ) {
                            NexioText(
                                text = "直接为我预测",
                                style = NexioTheme.textStyles.headline2,
                                color = NexioTheme.colorScheme.onPrimary,
                            )
                        }
                    }
                }
            }

            if (localLlmAvailable && modelStatus !is ModelStatus.Ready) {
                item(key = "model-card") {
                    ModelSetupCard(
                        status = modelStatus,
                        onDownload = { models.download() },
                        onCancel = { models.cancelDownload() },
                    )
                }
            }

            if (generating) {
                item(key = "progress") {
                    GenerationPanel(progress = progress, hasResult = result != null, modelName = ModelManager.MODEL_DISPLAY_NAME)
                }
            }

            if (error != null && !generating) {
                item(key = "error") {
                    ErrorState(
                        message = error ?: "预测失败",
                        onRetry = {
                            if (localLlmAvailable && modelStatus is ModelStatus.Ready) startGenerate()
                            else if (!localLlmAvailable) startFallback()
                        },
                    )
                }
            }

            if (result != null) {
                item(key = "hero") {
                    RecommendHero(
                        recommendation = result,
                        refreshing = generating,
                        onRefresh = {
                            if (localLlmAvailable && modelStatus is ModelStatus.Ready) startGenerate()
                            else if (!localLlmAvailable) startFallback()
                        },
                        onPlayAll = {
                            val songs = result.songs.map { it.song }
                            if (songs.isNotEmpty()) {
                                graph.playerController.playQueue(songs, 0)
                                nav.push(AppRoute.Player)
                            }
                        },
                    )
                }
                item(key = "list-title") {
                    SmallTitle(
                        text = "为你挑的 ${result.songs.size} 首",
                        modifier = Modifier.padding(start = 20.dp, top = 6.dp),
                    )
                }
                itemsIndexed(
                    items = result.songs,
                    key = { index, item -> "${item.song.key}#$index" },
                    contentType = { _, _ -> "recommended-song" },
                ) { index, item ->
                    RecommendedSongRow(
                        item = item,
                        index = index,
                        onClick = {
                            graph.playerController.playQueue(result.songs.map { it.song }, index)
                            nav.push(AppRoute.Player)
                        },
                    )
                }
                item(key = "footer-note") {
                    NexioText(
                        text = if (result.fromModel) {
                            "由本机 ${result.model} 预测 · 画像与结果都不会上传"
                        } else {
                            "由本地轻量策略生成 · 播放记录只保存在本机"
                        },
                        style = NexioTheme.textStyles.footnote2,
                        color = NexioTheme.colorScheme.onSurfaceVariantSummary,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 18.dp),
                    )
                }
            } else if (!generating && error == null && localLlmAvailable && modelStatus is ModelStatus.Ready) {
                item(key = "idle") {
                    EmptyState(
                        icon = NexioIcons.Music,
                        title = "让本机小模型猜猜你想听什么",
                        subtitle = "结合你的播放记录与此刻时段，只挑你还没听过的好歌",
                    )
                }
            }
        }
    }
}

@Composable
private fun ModelSetupCard(
    status: ModelStatus,
    onDownload: () -> Unit,
    onCancel: () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        cornerRadius = CardDefaults.CornerRadius,
        insideMargin = PaddingValues(18.dp),
        colors = CardDefaults.defaultColors(color = NexioTheme.colorScheme.surfaceContainer),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .continuousBackground(NexioTheme.colorScheme.primaryContainer, 14.dp),
                contentAlignment = Alignment.Center,
            ) {
                AppIcon(
                    icon = NexioIcons.Update,
                    contentDescription = null,
                    tint = NexioTheme.colorScheme.onPrimaryContainer,
                    size = 22.dp,
                )
            }
            Column(modifier = Modifier.weight(1f).padding(start = 12.dp)) {
                NexioText(
                    text = "本机小模型 · ${ModelManager.MODEL_DISPLAY_NAME}",
                    style = NexioTheme.textStyles.headline2.copy(fontWeight = FontWeight.SemiBold),
                )
                NexioText(
                    text = "下载一次（约 378 MB），之后离线推理；只从公开镜像获取，不上传任何听歌数据",
                    style = NexioTheme.textStyles.footnote1,
                    color = NexioTheme.colorScheme.onSurfaceVariantSummary,
                    modifier = Modifier.padding(top = 3.dp),
                )
            }
        }

        when (status) {
            is ModelStatus.Absent -> {
                if (status.partialBytes > 0L) {
                    NexioText(
                        text = "已下载 ${formatBytes(status.partialBytes)}，可继续下载",
                        style = NexioTheme.textStyles.footnote1,
                        color = NexioTheme.colorScheme.onSurfaceVariantSummary,
                        modifier = Modifier.padding(top = 12.dp),
                    )
                }
                Button(
                    onClick = onDownload,
                    colors = ButtonDefaults.buttonColorsPrimary(),
                    cornerRadius = 20.dp,
                    insideMargin = PaddingValues(horizontal = 18.dp, vertical = 10.dp),
                    modifier = Modifier.padding(top = 14.dp),
                ) {
                    AppIcon(
                        icon = NexioIcons.Download,
                        contentDescription = null,
                        tint = NexioTheme.colorScheme.onPrimary,
                        size = 18.dp,
                    )
                    Spacer(Modifier.width(6.dp))
                    NexioText(
                        text = if (status.partialBytes > 0L) "继续下载模型" else "下载小模型",
                        style = NexioTheme.textStyles.headline2,
                        color = NexioTheme.colorScheme.onPrimary,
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
                        text = "${(status.fraction * 100).toInt()}% · ${formatBytes(status.speedBytesPerSec)}/s",
                        style = NexioTheme.textStyles.footnote1,
                        color = NexioTheme.colorScheme.primary,
                    )
                }
                LinearProgressIndicator(
                    progress = status.fraction,
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                    colors = ProgressIndicatorDefaults.progressIndicatorColors(
                        foregroundColor = NexioTheme.colorScheme.primary,
                        backgroundColor = NexioTheme.colorScheme.secondaryContainer,
                    ),
                )
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    NexioText(
                        text = "来源：${status.sourceLabel}",
                        style = NexioTheme.textStyles.footnote2,
                        color = NexioTheme.colorScheme.onSurfaceVariantSummary,
                    )
                    FlatTextButton(
                        text = "取消下载",
                        onClick = onCancel,
                        colors = ButtonDefaults.textButtonColors(),
                        textColor = NexioTheme.colorScheme.primary,
                    )
                }
            }

            is ModelStatus.Verifying -> {
                NexioText(
                    text = "正在校验模型完整性（第一次下载需要几秒）…",
                    style = NexioTheme.textStyles.footnote1,
                    color = NexioTheme.colorScheme.onSurfaceVariantSummary,
                    modifier = Modifier.padding(top = 14.dp),
                )
                LinearProgressIndicator(
                    progress = null,
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                    colors = ProgressIndicatorDefaults.progressIndicatorColors(
                        foregroundColor = NexioTheme.colorScheme.primary,
                        backgroundColor = NexioTheme.colorScheme.secondaryContainer,
                    ),
                )
            }

            is ModelStatus.Failed -> {
                NexioText(
                    text = status.message,
                    style = NexioTheme.textStyles.footnote1,
                    color = NexioTheme.colorScheme.error,
                    modifier = Modifier.padding(top = 12.dp),
                )
                Button(
                    onClick = onDownload,
                    colors = ButtonDefaults.buttonColorsPrimary(),
                    cornerRadius = 20.dp,
                    insideMargin = PaddingValues(horizontal = 18.dp, vertical = 10.dp),
                    modifier = Modifier.padding(top = 10.dp),
                ) {
                    NexioText(
                        text = "重试下载",
                        style = NexioTheme.textStyles.headline2,
                        color = NexioTheme.colorScheme.onPrimary,
                    )
                }
            }

            is ModelStatus.Ready -> Unit
        }
    }
}

@Composable
private fun GenerationPanel(progress: RecommendProgress?, hasResult: Boolean, modelName: String) {
    Card(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        cornerRadius = CardDefaults.CornerRadius,
        insideMargin = PaddingValues(18.dp),
        colors = CardDefaults.defaultColors(color = NexioTheme.colorScheme.surfaceContainer),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            CircularProgressIndicator(progress = null, size = 20.dp, strokeWidth = 2.dp)
            Column(modifier = Modifier.weight(1f).padding(start = 12.dp)) {
                NexioText(
                    text = if (hasResult) "正在重新预测…" else "正在为你预测…",
                    style = NexioTheme.textStyles.headline2.copy(fontWeight = FontWeight.SemiBold),
                )
                NexioText(
                    text = progress?.message ?: "正在准备…",
                    style = NexioTheme.textStyles.footnote1,
                    color = NexioTheme.colorScheme.onSurfaceVariantSummary,
                    modifier = Modifier.padding(top = 3.dp),
                )
            }
        }
        LinearProgressIndicator(
            progress = null,
            modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
            colors = ProgressIndicatorDefaults.progressIndicatorColors(
                foregroundColor = NexioTheme.colorScheme.primary,
                backgroundColor = NexioTheme.colorScheme.secondaryContainer,
            ),
        )
        NexioText(
            text = "本机 $modelName 推理中，首次加载模型约需几秒",
            style = NexioTheme.textStyles.footnote2,
            color = NexioTheme.colorScheme.onSurfaceVariantSummary,
            modifier = Modifier.padding(top = 8.dp),
        )
    }
}

@Composable
private fun RecommendHero(
    recommendation: Recommendation,
    refreshing: Boolean,
    onRefresh: () -> Unit,
    onPlayAll: () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        cornerRadius = 28.dp,
        insideMargin = PaddingValues(20.dp),
        colors = CardDefaults.defaultColors(color = NexioTheme.colorScheme.surfaceContainerHigh),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .continuousBackground(NexioTheme.colorScheme.primaryContainer, 10.dp),
                contentAlignment = Alignment.Center,
            ) {
                AppIcon(
                    icon = NexioIcons.Music,
                    contentDescription = null,
                    tint = NexioTheme.colorScheme.onPrimaryContainer,
                    size = 15.dp,
                )
            }
            NexioText(
                text = "${recommendation.timeLabel} · ${if (recommendation.fromModel) recommendation.model else "本地轻量策略"} 预测",
                style = NexioTheme.textStyles.footnote1,
                color = NexioTheme.colorScheme.onSurfaceVariantSummary,
                modifier = Modifier.padding(start = 8.dp),
            )
        }

        NexioText(
            text = recommendation.mood.ifBlank { "此刻想听" },
            style = NexioTheme.textStyles.title2.copy(fontWeight = FontWeight.SemiBold),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 14.dp),
        )
        NexioText(
            text = recommendation.summary,
            style = NexioTheme.textStyles.body2,
            color = NexioTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 8.dp),
        )

        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            recommendation.tags.take(4).forEach { tag ->
                Box(
                    modifier = Modifier
                        .continuousBackground(NexioTheme.colorScheme.primary.copy(alpha = 0.14f), 10.dp)
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                ) {
                    NexioText(
                        text = tag,
                        style = NexioTheme.textStyles.footnote1,
                        color = NexioTheme.colorScheme.primary,
                    )
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 18.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Button(
                onClick = onPlayAll,
                colors = ButtonDefaults.buttonColorsPrimary(),
                cornerRadius = 22.dp,
                insideMargin = PaddingValues(horizontal = 20.dp, vertical = 11.dp),
                modifier = Modifier.weight(1f),
            ) {
                AppIcon(
                    icon = NexioIcons.Play,
                    contentDescription = null,
                    tint = NexioTheme.colorScheme.onPrimary,
                    size = 18.dp,
                )
                Spacer(Modifier.width(6.dp))
                NexioText(
                    text = "播放全部",
                    style = NexioTheme.textStyles.headline2.copy(fontWeight = FontWeight.SemiBold),
                    color = NexioTheme.colorScheme.onPrimary,
                )
            }
            Spacer(Modifier.width(10.dp))
            FlatIconButton(
                onClick = onRefresh,
                backgroundColor = NexioTheme.colorScheme.surfaceContainer,
                cornerRadius = 20.dp,
                enabled = !refreshing,
            ) {
                if (refreshing) {
                    CircularProgressIndicator(progress = null, size = 18.dp, strokeWidth = 2.dp)
                } else {
                    AppIcon(
                        icon = NexioIcons.Refresh,
                        contentDescription = null,
                        tint = NexioTheme.colorScheme.onSurface,
                        size = 20.dp,
                    )
                }
            }
        }
    }
}

@Composable
private fun RecommendedSongRow(
    item: RecommendedSong,
    index: Int,
    onClick: () -> Unit,
) {
    BasicComponent(
        modifier = Modifier.fillMaxWidth(),
        onClick = onClick,
        onClickLabel = "播放 ${item.song.name}",
        role = Role.Button,
        insideMargin = PaddingValues(horizontal = 16.dp, vertical = 9.dp),
        startAction = {
            Box {
                Artwork(url = item.song.coverUrl, size = 52.dp, cornerRadius = 14.dp)
                Box(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(4.dp)
                        .size(18.dp)
                        .continuousBackground(NexioTheme.colorScheme.primary, 9.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    NexioText(
                        text = "${index + 1}",
                        style = NexioTheme.textStyles.footnote2,
                        color = NexioTheme.colorScheme.onPrimary,
                    )
                }
            }
        },
        endActions = {
            if (item.origin.isNotBlank()) {
                Box(
                    modifier = Modifier
                        .continuousBackground(NexioTheme.colorScheme.surfaceContainerHigh, 9.dp)
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                ) {
                    NexioText(
                        text = item.origin,
                        style = NexioTheme.textStyles.footnote2,
                        color = NexioTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                    )
                }
            }
        },
    ) {
        Column(modifier = Modifier.padding(end = 8.dp)) {
            NexioText(
                text = item.song.name,
                style = NexioTheme.textStyles.headline2.copy(fontWeight = FontWeight.Medium),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            NexioText(
                text = buildString {
                    append(item.song.artist)
                    if (item.song.album.isNotBlank()) append(" · ").append(item.song.album)
                },
                style = NexioTheme.textStyles.footnote1,
                color = NexioTheme.colorScheme.onSurfaceVariantSummary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 2.dp),
            )
            if (item.reason.isNotBlank()) {
                NexioText(
                    text = item.reason,
                    style = NexioTheme.textStyles.footnote1,
                    color = NexioTheme.colorScheme.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
        }
    }
}
