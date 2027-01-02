package com.suchmusic.compose.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.haooz.nexioui.basiccomponent.BasicComponent
import com.haooz.nexioui.button.FlatIconButton
import com.haooz.nexioui.icon.NexioIcons
import com.haooz.nexioui.icon.extended.Delete
import com.haooz.nexioui.icon.extended.Favorites
import com.haooz.nexioui.icon.extended.FavoritesFill
import com.haooz.nexioui.icon.extended.More
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.softglass.shape.continuousBackground
import com.suchmusic.compose.core.formatDuration
import com.suchmusic.compose.model.Song
import com.suchmusic.compose.model.Source
import com.suchmusic.compose.ui.theme.SuchDesign

/**
 * 编辑级极简歌曲行：
 * - 大尺寸 52dp G2 圆角封面 + 可选鲜艳排行序号（Top 3 珊瑚红/电光蓝/兰花紫）
 * - 正在播放行自带柔和主色光晕与主题高亮歌名
 * - 喜欢爱心采用鲜艳珊瑚红（而非沉闷蓝灰），操作区留白克制、清爽好按
 */
@Composable
fun SongRow(
    song: Song,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    rank: Int? = null,
    isLiked: Boolean = false,
    isPlaying: Boolean = false,
    showSourceBadge: Boolean = false,
    onToggleLike: (() -> Unit)? = null,
    onMore: (() -> Unit)? = null,
    trailingText: String? = formatDuration(song.durationMs).takeIf { song.durationMs > 0L },
    onRemove: (() -> Unit)? = null,
    removeDescription: String = "移除 ${song.name}",
) {
    val isDark = NexioTheme.isDark
    val rowBg = if (isPlaying) {
        NexioTheme.colorScheme.primary.copy(alpha = if (isDark) 0.16f else 0.08f)
    } else {
        Color.Transparent
    }
    val heartTint = SuchDesign.heartColor()

    BasicComponent(
        modifier = modifier.continuousBackground(rowBg, 18.dp),
        onClick = onClick,
        onClickLabel = "播放 ${song.name}",
        role = Role.Button,
        insideMargin = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
        startAction = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (rank != null) {
                    val rankColor = when (rank) {
                        1 -> if (isDark) SuchDesign.CoralHeartDark else SuchDesign.CoralHeart
                        2 -> if (isDark) SuchDesign.BlueDark else SuchDesign.BlueLight
                        3 -> if (isDark) SuchDesign.VioletDark else SuchDesign.VioletLight
                        else -> NexioTheme.colorScheme.onSurfaceVariantSummary
                    }
                    NexioText(
                        text = String.format(java.util.Locale.ROOT, "%02d", rank),
                        style = NexioTheme.textStyles.headline2.copy(
                            fontWeight = if (rank <= 3) FontWeight.Bold else FontWeight.Medium,
                        ),
                        color = rankColor,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.width(26.dp).padding(end = 4.dp),
                    )
                }
                Box {
                    Artwork(
                        url = song.coverUrl,
                        size = 52.dp,
                        cornerRadius = 15.dp,
                    )
                    if (isPlaying) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(4.dp)
                                .size(10.dp)
                                .continuousBackground(NexioTheme.colorScheme.primary, 5.dp),
                        )
                    }
                }
            }
        },
        endActions = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (!trailingText.isNullOrBlank()) {
                    NexioText(
                        text = trailingText,
                        style = NexioTheme.textStyles.footnote2,
                        color = if (isPlaying) NexioTheme.colorScheme.primary else NexioTheme.colorScheme.onSurfaceVariantSummary,
                        modifier = Modifier.padding(end = 4.dp),
                    )
                }
                if (onToggleLike != null) {
                    FlatIconButton(
                        onClick = onToggleLike,
                        backgroundColor = Color.Transparent,
                        cornerRadius = 12.dp,
                        minWidth = 36.dp,
                        minHeight = 36.dp,
                    ) {
                        AppIcon(
                            icon = if (isLiked) NexioIcons.FavoritesFill else NexioIcons.Favorites,
                            contentDescription = if (isLiked) "取消喜欢 ${song.name}" else "喜欢 ${song.name}",
                            tint = if (isLiked) heartTint else NexioTheme.colorScheme.onSurfaceVariantSummary.copy(alpha = 0.72f),
                            size = 19.dp,
                        )
                    }
                }
                if (onMore != null) {
                    FlatIconButton(
                        onClick = onMore,
                        backgroundColor = Color.Transparent,
                        cornerRadius = 12.dp,
                        minWidth = 36.dp,
                        minHeight = 36.dp,
                    ) {
                        AppIcon(
                            icon = NexioIcons.More,
                            contentDescription = "更多操作 ${song.name}",
                            tint = NexioTheme.colorScheme.onSurfaceVariantSummary.copy(alpha = 0.78f),
                            size = 19.dp,
                        )
                    }
                }
                if (onRemove != null) {
                    FlatIconButton(
                        onClick = onRemove,
                        backgroundColor = Color.Transparent,
                        cornerRadius = 12.dp,
                        minWidth = 36.dp,
                        minHeight = 36.dp,
                    ) {
                        AppIcon(
                            icon = NexioIcons.Delete,
                            contentDescription = removeDescription,
                            tint = NexioTheme.colorScheme.onSurfaceVariantSummary,
                            size = 19.dp,
                        )
                    }
                }
            }
        },
    ) {
        Column(modifier = Modifier.padding(start = 13.dp, end = 6.dp)) {
            NexioText(
                text = song.name,
                style = NexioTheme.textStyles.headline2.copy(
                    fontWeight = if (isPlaying) FontWeight.Bold else FontWeight.SemiBold,
                ),
                color = if (isPlaying) NexioTheme.colorScheme.primary else NexioTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(3.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (showSourceBadge) {
                    val (badge, tint) = when (song.source) {
                        Source.Kugou -> "酷狗概念" to (if (isDark) SuchDesign.EmeraldDark else SuchDesign.EmeraldLight)
                        Source.KugouStd -> "酷狗" to (if (isDark) SuchDesign.CyanDark else SuchDesign.CyanLight)
                        Source.Local -> "本地" to (if (isDark) SuchDesign.VioletDark else SuchDesign.VioletLight)
                        Source.Netease -> "网易云" to (if (isDark) SuchDesign.CoralHeartDark else SuchDesign.CoralHeart)
                    }
                    Box(
                        modifier = Modifier
                            .padding(end = 6.dp)
                            .continuousBackground(tint.copy(alpha = if (isDark) 0.18f else 0.12f), 6.dp)
                            .padding(horizontal = 6.dp, vertical = 1.dp),
                    ) {
                        NexioText(
                            text = badge,
                            style = NexioTheme.textStyles.footnote2.copy(fontWeight = FontWeight.Medium),
                            color = tint,
                        )
                    }
                } else if (song.isVip) {
                    val vipTint = if (isDark) SuchDesign.AmberDark else SuchDesign.AmberLight
                    Box(
                        modifier = Modifier
                            .padding(end = 6.dp)
                            .continuousBackground(vipTint.copy(alpha = if (isDark) 0.20f else 0.14f), 6.dp)
                            .padding(horizontal = 6.dp, vertical = 1.dp),
                    ) {
                        NexioText(
                            text = "VIP",
                            style = NexioTheme.textStyles.footnote2.copy(fontWeight = FontWeight.Bold),
                            color = vipTint,
                        )
                    }
                }
                NexioText(
                    text = buildString {
                        append(song.artist)
                        if (song.album.isNotBlank() && song.album != song.name) {
                            append(" · ")
                            append(song.album)
                        }
                    },
                    style = NexioTheme.textStyles.footnote1,
                    color = NexioTheme.colorScheme.onSurfaceVariantSummary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
