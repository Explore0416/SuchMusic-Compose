package com.suchmusic.compose.ui.screens.misc

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.theme.NexioTheme
import com.suchmusic.compose.ui.components.PageScaffold
import com.suchmusic.compose.ui.nav.NavController

/** 更新日志（静态内容）。 */
@Composable
fun ChangelogScreen(nav: NavController) {
    PageScaffold(title = "更新日志", onBack = { nav.pop() }) { _, pads ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(pads)
                .padding(horizontal = 16.dp),
        ) {
            ChangelogEntry(
                version = "0.1.0",
                date = "首个可运行版本",
                items = listOf(
                    "原生 Compose 重写：首页 / 搜索 / 播放 / 设置 四个 P0 页面真实可用",
                    "搜索滚动分页：首屏 20 条、触底续 20 条、按 id 去重",
                    "播放页竖屏单列 / 宽屏双列，歌词按 250ms 高亮并自动滚动",
                    "全应用走 NexioUI 语义色板、G2 圆角与四档材质",
                    "材质档位 / 动态取色 / 深浅色即时生效并持久化",
                ),
            )
            NexioText(
                text = "历史 Flutter 版本的功能对齐将在后续版本逐步补齐（酷狗概念版音源、本地音乐、手环）。",
                style = NexioTheme.textStyles.footnote1,
                color = NexioTheme.colorScheme.onSurfaceVariantSummary,
                modifier = Modifier.padding(top = 16.dp, bottom = 24.dp),
            )
        }
    }
}

@Composable
private fun ChangelogEntry(version: String, date: String, items: List<String>) {
    NexioText(
        text = version,
        style = NexioTheme.textStyles.title4,
        modifier = Modifier.padding(top = 16.dp),
    )
    NexioText(
        text = date,
        style = NexioTheme.textStyles.footnote1,
        color = NexioTheme.colorScheme.onSurfaceVariantSummary,
        modifier = Modifier.padding(top = 2.dp),
    )
    items.forEach { line ->
        NexioText(
            text = "· $line",
            style = NexioTheme.textStyles.body2,
            color = NexioTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 8.dp),
        )
    }
}
