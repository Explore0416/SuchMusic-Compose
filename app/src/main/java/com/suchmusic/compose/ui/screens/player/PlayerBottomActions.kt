package com.suchmusic.compose.ui.screens.player

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.haooz.nexioui.icon.NexioIcons
import com.haooz.nexioui.icon.extended.More
import com.haooz.nexioui.icon.extended.Notes
import com.haooz.nexioui.icon.extended.Playlist
import com.haooz.nexioui.icon.extended.Tune
import com.haooz.nexioui.iconbutton.IconButton
import com.haooz.nexioui.iconbutton.IconButtonDefaults
import com.haooz.softglass.backdrop.GlassBackdrop
import com.suchmusic.compose.ui.components.GlassBar

/**
 * 播放页底部四入口（队列 / 歌词 / 音效 / 更多）。
 *
 * 四个槽位尺寸取整数 dp（`IconButtonDefaults.ButtonHeight = 42.dp`，间距 8dp），
 * 保证沿用旧版 5 槽网格的像素对齐规则（PRD §6 网格对齐）。
 */
@Composable
fun PlayerBottomActions(
    backdrop: GlassBackdrop,
    onOpenQueue: () -> Unit,
    onOpenLyrics: () -> Unit,
    onOpenSoundEffect: () -> Unit,
    onOpenMore: () -> Unit,
    modifier: Modifier = Modifier,
) {
    GlassBar(
        backdrop = backdrop,
        modifier = modifier,
        cornerRadius = 24.dp,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(
                onClick = onOpenQueue,
                backdrop = backdrop,
                icon = NexioIcons.Playlist,
                contentDescription = "播放队列",
                buttonHeight = IconButtonDefaults.ButtonHeight,
            )
            IconButton(
                onClick = onOpenLyrics,
                backdrop = backdrop,
                icon = NexioIcons.Notes,
                contentDescription = "歌词搜索",
                buttonHeight = IconButtonDefaults.ButtonHeight,
            )
            IconButton(
                onClick = onOpenSoundEffect,
                backdrop = backdrop,
                icon = NexioIcons.Tune,
                contentDescription = "音效",
                buttonHeight = IconButtonDefaults.ButtonHeight,
            )
            IconButton(
                onClick = onOpenMore,
                backdrop = backdrop,
                icon = NexioIcons.More,
                contentDescription = "更多",
                buttonHeight = IconButtonDefaults.ButtonHeight,
            )
        }
    }
}
