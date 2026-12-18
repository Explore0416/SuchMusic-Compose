package com.suchmusic.compose.ui.screens.misc

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.haooz.nexioui.arrowpreference.ArrowPreference
import com.haooz.nexioui.card.Card
import com.haooz.nexioui.card.CardDefaults
import com.haooz.nexioui.divider.HorizontalDivider
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.theme.NexioTheme
import com.suchmusic.compose.ui.components.PageScaffold
import com.suchmusic.compose.ui.nav.AppRoute
import com.suchmusic.compose.ui.nav.NavController

/** 关于：版本号 + 一句话定位 + 日志/协议入口（PRD §5）。 */
@Composable
fun AboutScreen(nav: NavController) {
    PageScaffold(title = "关于", onBack = { nav.pop() }) { _, pads ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(pads)
                .padding(horizontal = 16.dp),
        ) {
            NexioText(
                text = "SuchMusic",
                style = NexioTheme.textStyles.title2,
                modifier = Modifier.padding(top = 8.dp),
            )
            NexioText(
                text = "版本 $AppVersion",
                style = NexioTheme.textStyles.footnote1,
                color = NexioTheme.colorScheme.onSurfaceVariantSummary,
                modifier = Modifier.padding(top = 4.dp),
            )

            Card(
                modifier = Modifier.padding(top = 16.dp),
                cornerRadius = CardDefaults.CornerRadius,
                insideMargin = PaddingValues(16.dp),
                colors = CardDefaults.defaultColors(color = NexioTheme.colorScheme.surfaceContainer),
            ) {
                NexioText(
                    text = "用 Kotlin + Compose 重写的概念版音乐客户端，界面全部来自 NexioUI 的语义色板、G2 圆角与四档材质。",
                    style = NexioTheme.textStyles.body2,
                    color = NexioTheme.colorScheme.onSurfaceVariant,
                )
            }

            ArrowPreference(
                title = "更新日志",
                summary = "每个版本改了什么",
                onClick = { nav.push(AppRoute.Changelog) },
                modifier = Modifier.padding(top = 16.dp),
            )
            HorizontalDivider()
            ArrowPreference(
                title = "用户协议与隐私政策",
                summary = "本应用不收集个人信息",
                onClick = { nav.push(AppRoute.Agreement) },
            )
            HorizontalDivider()
            NexioText(
                text = "音频与曲库数据来自网易云音乐公开接口，仅供学习与个人使用。",
                style = NexioTheme.textStyles.footnote1,
                color = NexioTheme.colorScheme.onSurfaceVariantSummary,
                modifier = Modifier.padding(top = 16.dp, bottom = 24.dp),
            )
        }
    }
}
