package com.suchmusic.compose.ui.screens.sheets

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.haooz.nexioui.basiccomponent.BasicComponent
import com.haooz.nexioui.blurbottomsheet.BlurBottomSheet
import com.haooz.nexioui.divider.HorizontalDivider
import com.haooz.nexioui.icon.NexioIcons
import com.haooz.nexioui.icon.extended.Add
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.softglass.backdrop.GlassBackdrop
import com.haooz.softglass.shape.continuousBackground
import com.suchmusic.compose.model.Song
import com.suchmusic.compose.ui.components.AppIcon
import com.suchmusic.compose.ui.components.Artwork
import com.suchmusic.compose.ui.theme.LocalGraph

/**
 * 添加到歌单弹层：列出用户歌单，点一行即加入；顶部可新建歌单。
 */
@Composable
fun AddToPlaylistSheet(
    show: Boolean,
    song: Song?,
    backdrop: GlassBackdrop,
    onDismissRequest: () -> Unit,
    onRequestCreate: () -> Unit,
    onAdded: (String) -> Unit,
) {
    val library = LocalGraph.current.libraryStore
    val snapshot by library.state.collectAsState()

    BlurBottomSheet(
        show = show && song != null,
        title = "添加到歌单",
        onDismissRequest = onDismissRequest,
        liquidGlassBackdrop = backdrop,
        contentRecordKey = "add-to-playlist",
    ) {
        val target = song ?: return@BlurBottomSheet
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(bottom = 20.dp),
        ) {
            BasicComponent(
                modifier = Modifier.fillMaxWidth(),
                onClick = onRequestCreate,
                onClickLabel = "新建歌单",
                insideMargin = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .continuousBackground(NexioTheme.colorScheme.primaryContainer, 14.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        AppIcon(
                            icon = NexioIcons.Add,
                            contentDescription = null,
                            tint = NexioTheme.colorScheme.onPrimaryContainer,
                            size = 22.dp,
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    NexioText(
                        text = "新建歌单",
                        style = NexioTheme.textStyles.headline2,
                        color = NexioTheme.colorScheme.primary,
                    )
                }
            }
            HorizontalDivider()

            if (snapshot.playlists.isEmpty()) {
                NexioText(
                    text = "还没有自建歌单，点上面新建一个并加入这首歌",
                    style = NexioTheme.textStyles.footnote1,
                    color = NexioTheme.colorScheme.onSurfaceVariantSummary,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 20.dp),
                )
            } else {
                snapshot.playlists.forEach { playlist ->
                    key(playlist.id) {
                        val contains = playlist.songs.any { it.key == target.key }
                        BasicComponent(
                            modifier = Modifier.fillMaxWidth(),
                            onClick = {
                                if (contains) {
                                    onAdded("「${playlist.name}」里已经有这首歌了")
                                } else {
                                    library.addToPlaylist(playlist.id, target)
                                    onAdded("已添加到「${playlist.name}」")
                                }
                            },
                            onClickLabel = "添加到歌单 ${playlist.name}",
                            insideMargin = PaddingValues(horizontal = 20.dp, vertical = 10.dp),
                            startAction = {
                                Artwork(
                                    url = playlist.songs.firstOrNull()?.coverUrl,
                                    size = 44.dp,
                                    cornerRadius = 12.dp,
                                )
                            },
                        ) {
                            Column(modifier = Modifier.padding(end = 8.dp)) {
                                NexioText(
                                    text = playlist.name,
                                    style = NexioTheme.textStyles.headline2,
                                    maxLines = 1,
                                )
                                NexioText(
                                    text = if (contains) "${playlist.songs.size} 首 · 已包含" else "${playlist.songs.size} 首",
                                    style = NexioTheme.textStyles.footnote1,
                                    color = if (contains) NexioTheme.colorScheme.primary else NexioTheme.colorScheme.onSurfaceVariantSummary,
                                )
                            }
                        }
                        HorizontalDivider()
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}
