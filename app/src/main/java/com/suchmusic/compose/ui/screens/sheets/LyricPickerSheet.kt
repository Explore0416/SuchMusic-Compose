package com.suchmusic.compose.ui.screens.sheets

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.haooz.nexioui.blurbottomsheet.BlurBottomSheet
import com.haooz.nexioui.searchbar.InputField
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.softglass.backdrop.GlassBackdrop
import com.suchmusic.compose.LocalAppContainer
import com.suchmusic.compose.ui.components.SongRow

/**
 * 歌词搜索弹层：在内存歌词库里搜（歌名 / 歌手 / 歌词正文），点一条即替换当前歌词。
 *
 * 输入框放 `header` 槽——那里不随内容滚动，玻璃控件采样才采不到自己。
 */
@Composable
fun LyricPickerSheet(
    show: Boolean,
    backdrop: GlassBackdrop,
    onDismissRequest: () -> Unit,
) {
    val container = LocalAppContainer.current
    var query by remember { mutableStateOf("") }
    val picks = remember(query) {
        if (query.isBlank()) {
            container.lyricsRepository.cachedPicks()
        } else {
            container.lyricsRepository.searchLocal(query)
        }
    }

    BlurBottomSheet(
        show = show,
        title = "歌词搜索",
        onDismissRequest = onDismissRequest,
        header = {
            Box(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
                InputField(
                    query = query,
                    onQueryChange = { query = it },
                    onSearch = { query = it },
                    expanded = false,
                    onExpandedChange = { },
                    label = "输入歌名、歌手或歌词",
                    backdrop = backdrop,
                )
            }
        },
        liquidGlassBackdrop = backdrop,
        contentRecordKey = "lyric-picker-sheet",
    ) {
        Column(modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
            if (picks.isEmpty()) {
                Box(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 32.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    NexioText(
                        text = if (query.isBlank()) {
                            "还没缓存到歌词，先播几首歌"
                        } else {
                            "本地歌词库没有匹配结果"
                        },
                        style = NexioTheme.textStyles.body2,
                        color = NexioTheme.colorScheme.onSurfaceVariantSummary,
                    )
                }
            } else {
                picks.forEach { pick ->
                    key(pick.song.key) {
                        SongRow(
                            song = pick.song,
                            onClick = {
                                container.playerController.overrideLyrics(pick.lyrics)
                                onDismissRequest()
                            },
                            trailingText = pick.preview.take(16),
                            onClickLabel = "使用这版歌词：${pick.song.name}",
                        )
                    }
                }
            }
        }
    }
}
