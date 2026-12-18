package com.suchmusic.compose.ui.screens.home

import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.haooz.nexioui.card.Card
import com.haooz.nexioui.card.CardDefaults
import com.haooz.nexioui.card.PressFeedbackType
import com.haooz.nexioui.icon.NexioIcons
import com.haooz.nexioui.icon.extended.ChevronForward
import com.haooz.nexioui.icon.extended.Play
import com.haooz.nexioui.icon.extended.Refresh
import com.haooz.nexioui.icon.extended.Search
import com.haooz.nexioui.progressindicator.CircularProgressIndicator
import com.haooz.nexioui.button.FlatIconButton
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.softglass.shape.continuousBackground
import com.suchmusic.compose.core.Loadable
import com.suchmusic.compose.core.formatCount
import com.suchmusic.compose.core.greetingByHour
import com.suchmusic.compose.core.runCatchingIo
import com.suchmusic.compose.data.repo.MusicRepository
import com.suchmusic.compose.model.HomeData
import com.suchmusic.compose.model.PlaylistSummary
import com.suchmusic.compose.model.Song
import com.suchmusic.compose.ui.components.AppIcon
import com.suchmusic.compose.ui.components.Artwork
import com.suchmusic.compose.ui.components.ErrorState
import com.suchmusic.compose.ui.components.InlineError
import com.suchmusic.compose.ui.components.SectionHeader
import com.suchmusic.compose.ui.components.SkeletonBox
import com.suchmusic.compose.ui.theme.LocalGraph
import java.util.Calendar
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** 首页状态：一次并行拉四个区块；刷新失败保留旧数据。 */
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

    fun loadIfNeeded() {
        if (data == null && !loading) load()
    }

    fun refresh() = load(force = true)

    private fun load(force: Boolean = false) {
        if (loading || refreshing) return
        if (!force && data != null) return
        if (data == null) loading = true else refreshing = true
        error = null
        scope.launch {
            val result = runCatchingIo { repo.home() }
            result.onSuccess {
                data = it
                error = null
            }.onFailure {
                if (data == null) error = it.message ?: "加载失败"
            }
            loading = false
            refreshing = false
        }
    }
}

/**
 * 首页：问候 + 搜索入口 + 推荐歌单 / 新歌速递 / 热歌速听 / 热门榜单。
 */
@Composable
fun HomeScreen(
    state: HomeState,
    onOpenSearch: () -> Unit,
    onOpenPlaylist: (PlaylistSummary) -> Unit,
    onPlaySong: (List<Song>, Int) -> Unit,
    padding: PaddingValues,
    bottomInset: Dp,
) {
    LaunchedEffect(Unit) { state.loadIfNeeded() }

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(padding),
        contentPadding = PaddingValues(top = 8.dp, bottom = bottomInset + 8.dp),
    ) {
        item(key = "header") {
            HomeHeader(
                refreshing = state.refreshing,
                onRefresh = { state.refresh() },
                onOpenSearch = onOpenSearch,
            )
        }

        val data = state.data
        when {
            data == null && state.loading -> {
                item(key = "skeleton-1") { HomeSkeleton() }
            }

            data == null && state.error != null -> {
                item(key = "error") {
                    ErrorState(message = state.error.orEmpty(), onRetry = { state.refresh() })
                }
            }

            data != null -> {
                // 为你推荐
                item(key = "rec-title") { SectionHeader(title = "为你推荐", subtitle = "按热度精选的歌单") }
                item(key = "rec-row") {
                    PlaylistSectionContent(
                        result = data.recommendPlaylists,
                        onRetry = { state.refresh() },
                    ) { playlists ->
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            items(playlists, key = { "rec-${it.id}" }) { playlist ->
                                PlaylistCard(playlist = playlist, onClick = { onOpenPlaylist(playlist) })
                            }
                        }
                    }
                }

                // 新歌速递
                item(key = "new-title") { SectionHeader(title = "新歌速递", subtitle = "刚刚发布的新鲜声音") }
                item(key = "new-row") {
                    SongSectionContent(result = data.newSongs, onRetry = { state.refresh() }) { songs ->
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            itemsIndexed(songs, key = { _, song -> "new-${song.key}" }) { index, song ->
                                SongCard(
                                    song = song,
                                    badge = null,
                                    onClick = { onPlaySong(songs, index) },
                                )
                            }
                        }
                    }
                }

                // 热歌速听
                item(key = "hot-title") { SectionHeader(title = "热歌速听", subtitle = "飙升榜前 10 首") }
                item(key = "hot-row") {
                    SongSectionContent(result = data.hotSongs, onRetry = { state.refresh() }) { songs ->
                        val top = songs.take(10)
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            itemsIndexed(top, key = { _, song -> "hot-${song.key}" }) { index, song ->
                                SongCard(
                                    song = song,
                                    badge = (index + 1).toString(),
                                    onClick = { onPlaySong(top, index) },
                                )
                            }
                        }
                    }
                }

                // 热门榜单
                item(key = "charts-title") { SectionHeader(title = "热门榜单", subtitle = "每日更新的官方榜单") }
                val charts = data.charts
                val chartList = charts.getOrNull().orEmpty()
                if (charts.isFailure || chartList.isEmpty()) {
                    item(key = "charts-error") {
                        InlineError("榜单加载失败，请检查网络", onRetry = { state.refresh() })
                    }
                } else {
                    items(chartList, key = { "chart-${it.id}" }) { chart ->
                        ChartRow(chart = chart, onClick = { onOpenPlaylist(chart) })
                    }
                }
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
private fun HomeHeader(
    refreshing: Boolean,
    onRefresh: () -> Unit,
    onOpenSearch: () -> Unit,
) {
    val now = remember {
        val cal = Calendar.getInstance()
        val weekdays = arrayOf("周日", "周一", "周二", "周三", "周四", "周五", "周六")
        Triple(
            greetingByHour(cal.get(Calendar.HOUR_OF_DAY)),
            "${cal.get(Calendar.MONTH) + 1}月${cal.get(Calendar.DAY_OF_MONTH)}日 · ${weekdays[cal.get(Calendar.DAY_OF_WEEK) - 1]}",
            cal.get(Calendar.HOUR_OF_DAY),
        )
    }
    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                NexioText(
                    text = now.first,
                    style = NexioTheme.textStyles.title2.copy(fontWeight = FontWeight.SemiBold),
                    maxLines = 1,
                )
                NexioText(
                    text = now.second,
                    style = NexioTheme.textStyles.footnote1,
                    color = NexioTheme.colorScheme.onSurfaceVariantSummary,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
            FlatIconButton(
                onClick = onRefresh,
                backgroundColor = NexioTheme.colorScheme.surfaceContainerHigh,
                cornerRadius = 18.dp,
                enabled = !refreshing,
            ) {
                if (refreshing) {
                    CircularProgressIndicator(progress = null, size = 18.dp, strokeWidth = 2.dp)
                } else {
                    AppIcon(
                        icon = NexioIcons.Refresh,
                        contentDescription = "刷新首页",
                        tint = NexioTheme.colorScheme.onSurface,
                        size = 20.dp,
                    )
                }
            }
        }

        // 搜索入口（可点击卡片，不是玻璃，避免在录制层内自采样）
        Card(
            onClick = onOpenSearch,
            modifier = Modifier.fillMaxWidth().padding(top = 16.dp),
            pressFeedbackType = PressFeedbackType.Sink,
            cornerRadius = CardDefaults.CornerRadius,
            insideMargin = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            colors = CardDefaults.defaultColors(color = NexioTheme.colorScheme.surfaceContainerHigh),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                AppIcon(
                    icon = NexioIcons.Search,
                    contentDescription = null,
                    tint = NexioTheme.colorScheme.onSurfaceVariant,
                    size = 20.dp,
                )
                Spacer(Modifier.width(10.dp))
                NexioText(
                    text = "搜索歌曲、歌手、歌单",
                    style = NexioTheme.textStyles.body1,
                    color = NexioTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/** 推荐歌单卡片。 */
@Composable
private fun PlaylistCard(playlist: PlaylistSummary, onClick: () -> Unit) {
    Card(
        onClick = onClick,
        modifier = Modifier.width(156.dp),
        pressFeedbackType = PressFeedbackType.Sink,
        cornerRadius = CardDefaults.CornerRadius,
        insideMargin = PaddingValues(8.dp),
        colors = CardDefaults.defaultColors(color = NexioTheme.colorScheme.surfaceContainer),
    ) {
        Artwork(url = playlist.coverUrl, size = 140.dp, cornerRadius = 16.dp)
        NexioText(
            text = playlist.name,
            style = NexioTheme.textStyles.headline2,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 8.dp, start = 2.dp, end = 2.dp),
        )
        NexioText(
            text = if (playlist.playCount > 0) "播放 ${formatCount(playlist.playCount)}" else "共 ${playlist.trackCount} 首",
            style = NexioTheme.textStyles.footnote1,
            color = NexioTheme.colorScheme.onSurfaceVariantSummary,
            maxLines = 1,
            modifier = Modifier.padding(top = 2.dp, start = 2.dp, end = 2.dp, bottom = 2.dp),
        )
    }
}

/** 新歌 / 热歌横滑卡片：封面 + 歌名 + 歌手，热歌左上角带排名角标。 */
@Composable
private fun SongCard(song: Song, badge: String?, onClick: () -> Unit) {
    Card(
        onClick = onClick,
        modifier = Modifier.width(128.dp),
        pressFeedbackType = PressFeedbackType.Sink,
        cornerRadius = 20.dp,
        insideMargin = PaddingValues(6.dp),
        colors = CardDefaults.defaultColors(color = NexioTheme.colorScheme.surfaceContainer),
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            Artwork(url = song.coverUrl, size = 116.dp, cornerRadius = 14.dp)
            if (badge != null) {
                Box(
                    modifier = Modifier
                        .padding(6.dp)
                        .size(22.dp)
                        .continuousBackground(NexioTheme.colorScheme.primary, 9.dp)
                        .align(Alignment.TopStart),
                    contentAlignment = Alignment.Center,
                ) {
                    NexioText(
                        text = badge,
                        style = NexioTheme.textStyles.footnote2.copy(fontWeight = FontWeight.Bold),
                        color = NexioTheme.colorScheme.onPrimary,
                    )
                }
            }
            Box(
                modifier = Modifier
                    .padding(6.dp)
                    .size(28.dp)
                    .continuousBackground(NexioTheme.colorScheme.primary, 14.dp)
                    .align(Alignment.BottomEnd),
                contentAlignment = Alignment.Center,
            ) {
                AppIcon(
                    icon = NexioIcons.Play,
                    contentDescription = null,
                    tint = NexioTheme.colorScheme.onPrimary,
                    size = 15.dp,
                )
            }
        }
        NexioText(
            text = song.name,
            style = NexioTheme.textStyles.footnote1.copy(fontWeight = FontWeight.Medium),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 8.dp, start = 4.dp, end = 4.dp),
        )
        NexioText(
            text = song.artist,
            style = NexioTheme.textStyles.footnote2,
            color = NexioTheme.colorScheme.onSurfaceVariantSummary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 2.dp, start = 4.dp, end = 4.dp, bottom = 4.dp),
        )
    }
}

/** 榜单行卡片。 */
@Composable
private fun ChartRow(chart: PlaylistSummary, onClick: () -> Unit) {
    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 5.dp),
        pressFeedbackType = PressFeedbackType.Sink,
        cornerRadius = CardDefaults.CornerRadius,
        insideMargin = PaddingValues(10.dp),
        colors = CardDefaults.defaultColors(color = NexioTheme.colorScheme.surfaceContainer),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Artwork(url = chart.coverUrl, size = 64.dp, cornerRadius = 16.dp)
            Column(modifier = Modifier.weight(1f).padding(start = 12.dp)) {
                NexioText(
                    text = chart.name,
                    style = NexioTheme.textStyles.headline1,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                NexioText(
                    text = buildString {
                        chart.updateFrequency?.let { append(it).append(" · ") }
                        append("${chart.trackCount} 首")
                        if (chart.playCount > 0) append(" · ${formatCount(chart.playCount)} 播放")
                    },
                    style = NexioTheme.textStyles.footnote1,
                    color = NexioTheme.colorScheme.onSurfaceVariantSummary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 3.dp),
                )
            }
            AppIcon(
                icon = NexioIcons.ChevronForward,
                contentDescription = null,
                tint = NexioTheme.colorScheme.onSurfaceVariantSummary,
                size = 18.dp,
            )
        }
    }
}

/** 首页加载骨架：标题 + 横排卡片 + 榜单行。 */
@Composable
private fun HomeSkeleton() {
    Column(modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) {
        Box(Modifier.padding(start = 20.dp, top = 12.dp).width(96.dp).height(20.dp)) {
            SkeletonBox(Modifier.fillMaxSize(), 8.dp)
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(start = 16.dp, top = 14.dp, end = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            repeat(3) {
                Column(modifier = Modifier.width(140.dp)) {
                    SkeletonBox(Modifier.size(140.dp), 20.dp)
                    Spacer(Modifier.height(8.dp))
                    SkeletonBox(Modifier.fillMaxWidth(0.8f).height(14.dp), 6.dp)
                    Spacer(Modifier.height(6.dp))
                    SkeletonBox(Modifier.fillMaxWidth(0.5f).height(10.dp), 5.dp)
                }
            }
        }
        Box(Modifier.padding(start = 20.dp, top = 24.dp).width(110.dp).height(20.dp)) {
            SkeletonBox(Modifier.fillMaxSize(), 8.dp)
        }
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            repeat(3) {
                SkeletonBox(Modifier.fillMaxWidth().height(84.dp), 20.dp)
            }
        }
    }
}
