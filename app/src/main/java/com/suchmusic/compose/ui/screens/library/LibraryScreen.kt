package com.suchmusic.compose.ui.screens.library

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.haooz.nexioui.icon.NexioIcons
import com.haooz.nexioui.icon.extended.Add
import com.haooz.nexioui.icon.extended.FavoritesFill
import com.haooz.nexioui.icon.extended.Folder
import com.haooz.nexioui.icon.extended.Music
import com.haooz.nexioui.icon.extended.Recent
import com.haooz.nexioui.overscroll.overScrollVertical
import com.haooz.nexioui.scrolledge.scrollEdge
import com.haooz.nexioui.scrollhaptic.scrollEndHaptic
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.nexioui.topappbar.SharedScrollBehavior
import com.haooz.nexioui.topappbar.collapsibleTopInset
import com.haooz.softglass.shape.ContinuousRoundedRectangle
import com.haooz.softglass.shape.continuousBackground
import com.haooz.softglass.shape.continuousBorder
import com.suchmusic.compose.model.CollectionKind
import com.suchmusic.compose.model.UserPlaylist
import com.suchmusic.compose.ui.components.AppIcon
import com.suchmusic.compose.ui.components.Artwork
import com.suchmusic.compose.ui.components.SectionHeader
import com.suchmusic.compose.ui.theme.LocalGraph
import com.suchmusic.compose.ui.theme.SuchDesign

/**
 * 旗舰曲库页（明亮清透 2×2 Bento 彩色磁贴 + 双列视觉画廊歌单网格）：
 * - 我喜欢（珊瑚红）/ 最近播放（电光蓝）/ 本地音乐（翠绿）/ 新建歌单（兰花紫）四格轻快入口
 * - 自建歌单以大封面双列画廊呈现，无封面歌单自动赋予鲜活极光渐变封面，整体通透高级
 */
@Composable
fun LibraryScreen(
    scrollBehavior: SharedScrollBehavior,
    onOpenCollection: (CollectionKind) -> Unit,
    onOpenUserPlaylist: (String) -> Unit,
    onOpenLocalMusic: () -> Unit,
    onRequestCreatePlaylist: () -> Unit,
    topInset: Dp,
    bottomInset: Dp,
) {
    val graph = LocalGraph.current
    val library by graph.libraryStore.state.collectAsState()
    val listState = rememberLazyListState()
    val isDark = NexioTheme.isDark

    val coral = SuchDesign.heartColor()
    val blue = if (isDark) SuchDesign.BlueDark else SuchDesign.BlueLight
    val emerald = if (isDark) SuchDesign.EmeraldDark else SuchDesign.EmeraldLight
    val violet = if (isDark) SuchDesign.VioletDark else SuchDesign.VioletLight
    val playlistRows = remember(library.playlists) { library.playlists.chunked(2) }

    LazyColumn(
        state = listState,
        modifier = Modifier
            .fillMaxSize()
            .scrollEdge(listState, scrollBehavior)
            .collapsibleTopInset(scrollBehavior)
            .overScrollVertical()
            .scrollEndHaptic(),
        contentPadding = PaddingValues(top = topInset, bottom = bottomInset),
    ) {
        // ── 2×2 明亮清透 Bento 磁贴网格 ──
        item(key = "library-bento-row-1") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(top = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                LibraryBentoTile(
                    title = "我喜欢",
                    metric = "${library.liked.size}",
                    metricSuffix = " 首",
                    subtitle = if (library.liked.isEmpty()) "点亮红心收藏" else "随时重温心动",
                    icon = NexioIcons.FavoritesFill,
                    accent = coral,
                    onClick = { onOpenCollection(CollectionKind.Liked) },
                    modifier = Modifier.weight(1f),
                )
                LibraryBentoTile(
                    title = "最近播放",
                    metric = "${library.recent.size}",
                    metricSuffix = " 首",
                    subtitle = if (library.recent.isEmpty()) "听过会记在这里" else "近期循环足迹",
                    icon = NexioIcons.Recent,
                    accent = blue,
                    onClick = { onOpenCollection(CollectionKind.Recent) },
                    modifier = Modifier.weight(1f),
                )
            }
        }

        item(key = "library-bento-row-2") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(top = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                LibraryBentoTile(
                    title = "本地音乐",
                    metric = null,
                    metricSuffix = null,
                    subtitle = "扫描本机无损音频",
                    icon = NexioIcons.Folder,
                    accent = emerald,
                    onClick = onOpenLocalMusic,
                    modifier = Modifier.weight(1f),
                )
                LibraryBentoTile(
                    title = "新建歌单",
                    metric = null,
                    metricSuffix = null,
                    subtitle = "按心情与场景整理",
                    icon = NexioIcons.Add,
                    accent = violet,
                    onClick = onRequestCreatePlaylist,
                    modifier = Modifier.weight(1f),
                )
            }
        }

        item(key = "playlist-title") {
            SectionHeader(
                title = "自建歌单",
                subtitle = if (library.playlists.isEmpty()) "按心情与风格收藏属于你的列表" else "共 ${library.playlists.size} 个歌单",
                actionText = "新建",
                onActionClick = onRequestCreatePlaylist,
            )
        }

        if (library.playlists.isEmpty()) {
            item(key = "playlist-empty") {
                EmptyPlaylistGalleryCard(
                    onCreate = onRequestCreatePlaylist,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
                )
            }
        } else {
            itemsIndexed(
                items = playlistRows,
                key = { rowIndex, row -> "playlist-row-$rowIndex-${row.first().id}" },
            ) { rowIndex, row ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp)
                        .padding(bottom = 14.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    row.forEachIndexed { colIndex, playlist ->
                        PlaylistGalleryCard(
                            playlist = playlist,
                            paletteIndex = rowIndex * 2 + colIndex,
                            onClick = { onOpenUserPlaylist(playlist.id) },
                            modifier = Modifier.weight(1f),
                        )
                    }
                    if (row.size == 1) {
                        Spacer(Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

@Composable
private fun LibraryBentoTile(
    title: String,
    metric: String?,
    metricSuffix: String?,
    subtitle: String,
    icon: ImageVector,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = remember { ContinuousRoundedRectangle(24.dp) }
    val isDark = NexioTheme.isDark
    val tileBg = if (isDark) {
        SuchDesign.bentoTint(accent)
    } else {
        Color.White
    }
    val iconBrush = Brush.linearGradient(
        listOf(accent, accent.copy(alpha = 0.78f)),
    )
    val iconShape = remember { ContinuousRoundedRectangle(14.dp) }

    Column(
        modifier = modifier
            .clip(shape)
            .background(tileBg)
            .background(
                Brush.linearGradient(
                    listOf(
                        accent.copy(alpha = if (isDark) 0.14f else 0.10f),
                        Color.Transparent,
                    ),
                ),
            )
            .continuousBorder(0.85.dp, SuchDesign.bentoBorder(accent), 24.dp)
            .clickable(
                role = Role.Button,
                onClickLabel = title,
                onClick = onClick,
            )
            .padding(16.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(iconShape)
                    .background(iconBrush),
                contentAlignment = Alignment.Center,
            ) {
                AppIcon(icon = icon, contentDescription = null, tint = Color.White, size = 20.dp)
            }
            if (metric != null) {
                Row(verticalAlignment = Alignment.Bottom) {
                    NexioText(
                        text = metric,
                        style = NexioTheme.textStyles.title3.copy(
                            fontSize = 22.sp,
                            fontWeight = FontWeight.Bold,
                            fontFeatureSettings = "tnum",
                        ),
                        color = accent,
                    )
                    if (!metricSuffix.isNullOrBlank()) {
                        NexioText(
                            text = metricSuffix,
                            style = NexioTheme.textStyles.footnote2.copy(fontWeight = FontWeight.Medium),
                            color = NexioTheme.colorScheme.onSurfaceVariantSummary,
                            modifier = Modifier.padding(bottom = 3.dp),
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(14.dp))
        NexioText(
            text = title,
            style = NexioTheme.textStyles.headline2.copy(
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        NexioText(
            text = subtitle,
            style = NexioTheme.textStyles.footnote2,
            color = NexioTheme.colorScheme.onSurfaceVariantSummary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 3.dp),
        )
    }
}

@Composable
private fun PlaylistGalleryCard(
    playlist: UserPlaylist,
    paletteIndex: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val isDark = NexioTheme.isDark
    val cardShape = remember { ContinuousRoundedRectangle(22.dp) }
    val coverShape = remember { ContinuousRoundedRectangle(16.dp) }
    val firstSong = playlist.songs.firstOrNull()
    val coverUrl = firstSong?.coverUrl
    val gradientColors = remember(paletteIndex, isDark) { SuchDesign.chartGradient(paletteIndex, isDark) }

    Column(
        modifier = modifier
            .clip(cardShape)
            .background(NexioTheme.colorScheme.surfaceContainer)
            .continuousBorder(0.75.dp, SuchDesign.cardBorder(), 22.dp)
            .clickable(
                role = Role.Button,
                onClickLabel = "打开歌单 ${playlist.name}",
                onClick = onClick,
            )
            .padding(10.dp),
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(coverShape),
        ) {
            if (!coverUrl.isNullOrBlank()) {
                Artwork(url = coverUrl, size = maxWidth, cornerRadius = 16.dp)
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Brush.linearGradient(gradientColors)),
                    contentAlignment = Alignment.Center,
                ) {
                    AppIcon(
                        icon = NexioIcons.Music,
                        contentDescription = null,
                        tint = Color.White.copy(alpha = 0.92f),
                        size = 42.dp,
                    )
                }
            }
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(8.dp)
                    .continuousBackground(Color.Black.copy(alpha = 0.50f), 10.dp)
                    .padding(horizontal = 8.dp, vertical = 3.dp),
            ) {
                NexioText(
                    text = "${playlist.songs.size} 首",
                    style = NexioTheme.textStyles.footnote2.copy(
                        fontWeight = FontWeight.SemiBold,
                        fontFeatureSettings = "tnum",
                    ),
                    color = Color.White,
                )
            }
        }
        Spacer(Modifier.height(10.dp))
        NexioText(
            text = playlist.name,
            style = NexioTheme.textStyles.body1.copy(
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 2.dp),
        )
        NexioText(
            text = firstSong?.artist?.takeIf { it.isNotBlank() } ?: "空歌单 · 随时添加",
            style = NexioTheme.textStyles.footnote2,
            color = NexioTheme.colorScheme.onSurfaceVariantSummary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(start = 2.dp, end = 2.dp, top = 2.dp, bottom = 2.dp),
        )
    }
}

@Composable
private fun EmptyPlaylistGalleryCard(
    onCreate: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val cardShape = remember { ContinuousRoundedRectangle(26.dp) }
    val buttonShape = remember { ContinuousRoundedRectangle(18.dp) }
    val emblemShape = remember { ContinuousRoundedRectangle(18.dp) }
    val auroraBrush = SuchDesign.spotlightAuroraBrush()
    val buttonBrush = SuchDesign.accentGradientBrush()

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(cardShape)
            .background(NexioTheme.colorScheme.surfaceContainer)
            .continuousBorder(0.75.dp, SuchDesign.cardBorder(), 26.dp)
            .padding(22.dp),
        horizontalAlignment = Alignment.Start,
    ) {
        Box(
            modifier = Modifier
                .size(48.dp)
                .clip(emblemShape)
                .background(auroraBrush),
            contentAlignment = Alignment.Center,
        ) {
            AppIcon(icon = NexioIcons.Music, contentDescription = null, tint = Color.White, size = 24.dp)
        }
        Spacer(Modifier.height(14.dp))
        NexioText(
            text = "把喜欢的歌收进自己的歌单",
            style = NexioTheme.textStyles.headline1.copy(fontWeight = FontWeight.Bold),
        )
        NexioText(
            text = "创建后可在歌曲右侧「…」或播放页中一键收藏，支持随时调整排序与名称",
            style = NexioTheme.textStyles.footnote1.copy(lineHeight = 19.sp),
            color = NexioTheme.colorScheme.onSurfaceVariantSummary,
            modifier = Modifier.padding(top = 6.dp, bottom = 18.dp),
        )
        Box(
            modifier = Modifier
                .clip(buttonShape)
                .background(buttonBrush)
                .clickable(role = Role.Button, onClickLabel = "新建歌单", onClick = onCreate)
                .padding(horizontal = 20.dp, vertical = 10.dp),
        ) {
            NexioText(
                text = "+ 立即新建歌单",
                style = NexioTheme.textStyles.button.copy(fontWeight = FontWeight.SemiBold),
                color = Color.White,
            )
        }
    }
}
