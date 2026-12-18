package com.suchmusic.compose.ui.screens.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.haooz.nexioui.card.Card
import com.haooz.nexioui.card.CardDefaults
import com.haooz.nexioui.card.PressFeedbackType
import com.haooz.nexioui.icon.NexioIcons
import com.haooz.nexioui.icon.extended.Search
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.theme.NexioTheme
import com.suchmusic.compose.LocalAppContainer
import com.suchmusic.compose.data.model.PlaylistSummary
import com.suchmusic.compose.data.model.Song
import com.suchmusic.compose.ui.components.AppIcon
import com.suchmusic.compose.ui.components.CoverArt
import com.suchmusic.compose.ui.components.LoadStateHost
import com.suchmusic.compose.ui.components.SectionHeader
import java.util.Calendar

/**
 * 首页：问候语 + 搜索入口 + 推荐（榜单）+ 热歌横滑（ARCH A1：不做每日推荐，那需要登录态）。
 *
 * 点热歌 = 用它所在的整份列表建队列并直接进播放页；点榜单卡片 = 进歌单详情。
 */
@Composable
fun HomeScreen(
    onOpenSearch: () -> Unit,
    onOpenPlaylist: (PlaylistSummary) -> Unit,
    onPlaySong: (List<Song>, Int) -> Unit,
    padding: PaddingValues,
    bottomInset: Dp,
) {
    val container = LocalAppContainer.current
    val scope = rememberCoroutineScope()
    val state = remember { HomeState(container.repository, scope) }

    LaunchedEffect(Unit) { state.loadIfNeeded() }

    val greeting = remember { greetingText() }

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(padding),
        contentPadding = PaddingValues(bottom = bottomInset),
    ) {
        item(key = "header") {
            HomeHeader(greeting = greeting, onOpenSearch = onOpenSearch)
        }

        item(key = "recommend-header") {
            SectionHeader(
                title = "推荐榜单",
                actionText = "刷新",
                onActionClick = { state.refresh() },
            )
        }
        item(key = "recommend") {
            LoadStateHost(
                state = state.topLists,
                onRetry = { state.refresh() },
                isEmpty = { it.isEmpty() },
                emptyText = "暂时拿不到榜单",
            ) { lists ->
                LazyRow(
                    modifier = Modifier.fillMaxWidth(),
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    items(lists, key = { it.id }) { summary ->
                        CoverCard(
                            coverUrl = summary.coverUrl,
                            title = summary.name,
                            subtitle = summary.updateFrequency ?: "共 ${summary.trackCount} 首",
                            onClick = { onOpenPlaylist(summary) },
                        )
                    }
                }
            }
        }

        item(key = "hot-header") {
            SectionHeader(title = "热歌")
        }
        item(key = "hot") {
            LoadStateHost(
                state = state.hotSongs,
                onRetry = { state.refresh() },
                isEmpty = { it.isEmpty() },
                emptyText = "暂时没有热歌",
            ) { songs ->
                LazyRow(
                    modifier = Modifier.fillMaxWidth(),
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    itemsIndexed(songs, key = { _, song -> song.key }) { index, song ->
                        CoverCard(
                            coverUrl = song.coverUrl,
                            title = song.name,
                            subtitle = song.artist,
                            onClick = { onPlaySong(songs, index) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HomeHeader(greeting: String, onOpenSearch: () -> Unit) {
    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
        NexioText(text = greeting, style = NexioTheme.textStyles.title2)
        Card(
            onClick = onOpenSearch,
            modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
            pressFeedbackType = PressFeedbackType.Sink,
            cornerRadius = CardDefaults.CornerRadius,
            insideMargin = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            colors = CardDefaults.defaultColors(color = NexioTheme.colorScheme.surfaceContainer),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AppIcon(
                    icon = NexioIcons.Search,
                    contentDescription = null,
                    tint = NexioTheme.colorScheme.onSurfaceVariant,
                )
                NexioText(
                    text = "搜索歌曲、歌手、歌单",
                    style = NexioTheme.textStyles.body1,
                    color = NexioTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 10.dp),
                )
            }
        }
    }
}

/** 封面卡（榜单 / 热歌共用）：封面 + 标题 + 副标题。 */
@Composable
private fun CoverCard(
    coverUrl: String?,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
) {
    Card(
        onClick = onClick,
        modifier = Modifier.width(140.dp),
        pressFeedbackType = PressFeedbackType.Sink,
        cornerRadius = CardDefaults.CornerRadius,
        insideMargin = PaddingValues(8.dp),
        colors = CardDefaults.defaultColors(color = NexioTheme.colorScheme.surfaceContainer),
    ) {
        Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            CoverArt(url = coverUrl, size = 124.dp, cornerRadius = 14.dp)
        }
        NexioText(
            text = title,
            style = NexioTheme.textStyles.headline2,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 8.dp, start = 2.dp, end = 2.dp),
        )
        NexioText(
            text = subtitle,
            style = NexioTheme.textStyles.footnote1,
            color = NexioTheme.colorScheme.onSurfaceVariantSummary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(start = 2.dp, end = 2.dp, bottom = 2.dp),
        )
    }
}

/** 按当前时段给一句问候（不引入资源文件，ARCH §13.4）。 */
private fun greetingText(): String {
    val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
    return when (hour) {
        in 5..10 -> "早上好"
        in 11..13 -> "中午好"
        in 14..17 -> "下午好"
        in 18..22 -> "晚上好"
        else -> "夜深了，听点轻的"
    }
}
