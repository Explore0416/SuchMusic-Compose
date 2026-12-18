package com.suchmusic.compose.ui.screens.misc

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.haooz.nexioui.card.Card
import com.haooz.nexioui.card.CardDefaults
import com.haooz.nexioui.icon.NexioIcons
import com.haooz.nexioui.icon.extended.Music
import com.haooz.nexioui.scrolledge.scrollEdge
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.softglass.shape.continuousBackground
import com.suchmusic.compose.ui.components.PageScaffold
import com.suchmusic.compose.ui.nav.NavController

private data class ChangelogEntry(
    val version: String,
    val date: String,
    val title: String,
    val items: List<String>,
)

private val Changelog = listOf(
    ChangelogEntry(
        version = "1.0.0",
        date = "2026-12-18",
        title = "从零重写：原生 Compose + NexioUI",
        items = listOf(
            "全新 Kotlin 工程，删除全部 Flutter 旧代码与历史分支",
            "NexioUI 液态玻璃界面：四档材质、G2 圆角、动态取色、预测性返回转场",
            "真实后台播放：前台服务、媒体通知、锁屏与蓝牙控制、音频焦点",
            "首页推荐歌单 / 新歌速递 / 热歌速听 / 热门榜单四个真实数据区块",
            "搜索支持历史、热搜、20 条分页去重与触底自动续页",
            "完整播放页：封面虚化背景、进度拖动、歌词与翻译同步高亮",
            "音乐库：我喜欢 / 最近播放 / 自建歌单 / 本地音乐扫描",
            "系统均衡器预设、封面内存 + 磁盘缓存、播放队列管理",
        ),
    ),
)

@Composable
fun ChangelogScreen(nav: NavController) {
    PageScaffold(title = "更新日志", onBack = { nav.pop() }) { behavior, pads ->
        val listState = rememberLazyListState()
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize().scrollEdge(listState, behavior),
            contentPadding = pads,
        ) {
            items(Changelog.size, key = { "changelog-${Changelog[it].version}" }) { index ->
                val entry = Changelog[index]
                Card(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
                    cornerRadius = CardDefaults.CornerRadius,
                    insideMargin = PaddingValues(16.dp),
                    colors = CardDefaults.defaultColors(color = NexioTheme.colorScheme.surfaceContainer),
                ) {
                    Row(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier
                                .size(44.dp)
                                .continuousBackground(NexioTheme.colorScheme.primaryContainer, 15.dp),
                            horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally,
                            verticalArrangement = androidx.compose.foundation.layout.Arrangement.Center,
                        ) {
                            NexioText(
                                text = "v",
                                style = NexioTheme.textStyles.footnote2,
                                color = NexioTheme.colorScheme.onPrimaryContainer,
                            )
                            NexioText(
                                text = entry.version,
                                style = NexioTheme.textStyles.footnote1.copy(fontWeight = FontWeight.Bold),
                                color = NexioTheme.colorScheme.onPrimaryContainer,
                            )
                        }
                        Column(modifier = Modifier.weight(1f).padding(start = 14.dp)) {
                            NexioText(
                                text = entry.title,
                                style = NexioTheme.textStyles.headline2.copy(fontWeight = FontWeight.SemiBold),
                            )
                            NexioText(
                                text = entry.date,
                                style = NexioTheme.textStyles.footnote2,
                                color = NexioTheme.colorScheme.onSurfaceVariantSummary,
                                modifier = Modifier.padding(top = 2.dp),
                            )
                            Column(modifier = Modifier.padding(top = 10.dp)) {
                                entry.items.forEach { line ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
                                    ) {
                                        NexioText(
                                            text = "·",
                                            style = NexioTheme.textStyles.body2,
                                            color = NexioTheme.colorScheme.primary,
                                        )
                                        Spacer(Modifier.width(8.dp))
                                        NexioText(
                                            text = line,
                                            style = NexioTheme.textStyles.body2,
                                            color = NexioTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.weight(1f),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
