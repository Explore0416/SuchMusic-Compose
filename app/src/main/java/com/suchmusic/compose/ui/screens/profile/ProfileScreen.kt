package com.suchmusic.compose.ui.screens.profile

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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.haooz.nexioui.basiccomponent.BasicComponent
import com.haooz.nexioui.card.Card
import com.haooz.nexioui.card.CardDefaults
import com.haooz.nexioui.divider.HorizontalDivider
import com.haooz.nexioui.icon.NexioIcons
import com.haooz.nexioui.icon.extended.ChevronForward
import com.haooz.nexioui.icon.extended.Folder
import com.haooz.nexioui.icon.extended.Info
import com.haooz.nexioui.icon.extended.Link
import com.haooz.nexioui.icon.extended.Music
import com.haooz.nexioui.icon.extended.Settings
import com.haooz.nexioui.icon.extended.Update
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.softglass.shape.continuousBackground
import com.suchmusic.compose.BuildConfig
import com.suchmusic.compose.ui.components.AppIcon
import com.suchmusic.compose.ui.components.SectionHeader
import com.suchmusic.compose.ui.nav.AppRoute
import com.suchmusic.compose.ui.nav.NavController
import com.suchmusic.compose.ui.theme.LocalGraph

/**
 * 我的：本机听众卡片 + 数据统计 + 功能入口（无账号体系，数据只在本机）。
 */
@Composable
fun ProfileScreen(
    nav: NavController,
    padding: PaddingValues,
    bottomInset: Dp,
) {
    val graph = LocalGraph.current
    val library by graph.libraryStore.state.collectAsState()
    val update by graph.updateManager.state.collectAsState()
    val recommendation by graph.recommendationEngine.cached.collectAsState()

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(padding),
        contentPadding = PaddingValues(top = 8.dp, bottom = bottomInset + 8.dp),
    ) {
        item(key = "profile-header") {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(72.dp)
                        .continuousBackground(NexioTheme.colorScheme.primaryContainer, 24.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    AppIcon(
                        icon = NexioIcons.Music,
                        contentDescription = null,
                        tint = NexioTheme.colorScheme.onPrimaryContainer,
                        size = 34.dp,
                    )
                }
                Column(modifier = Modifier.weight(1f).padding(start = 16.dp)) {
                    NexioText(
                        text = "SuchMusic 听众",
                        style = NexioTheme.textStyles.title3.copy(fontWeight = FontWeight.SemiBold),
                    )
                    NexioText(
                        text = "免登录畅听 · 收藏与歌单只保存在本机",
                        style = NexioTheme.textStyles.footnote1,
                        color = NexioTheme.colorScheme.onSurfaceVariantSummary,
                        modifier = Modifier.padding(top = 6.dp),
                    )
                }
            }
        }

        item(key = "profile-stats") {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                StatCard(
                    value = library.liked.size.toString(),
                    label = "我喜欢",
                    modifier = Modifier.weight(1f),
                )
                StatCard(
                    value = library.playlists.size.toString(),
                    label = "自建歌单",
                    modifier = Modifier.weight(1f),
                )
                StatCard(
                    value = library.recent.size.toString(),
                    label = "最近播放",
                    modifier = Modifier.weight(1f),
                )
            }
        }

        item(key = "profile-menu-title") {
            SectionHeader(title = "常用功能", subtitle = "所有设置与数据都在本机")
        }

        item(key = "profile-menu") {
            Card(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                cornerRadius = CardDefaults.CornerRadius,
                insideMargin = PaddingValues(vertical = 4.dp),
                colors = CardDefaults.defaultColors(color = NexioTheme.colorScheme.surfaceContainer),
            ) {
                ProfileRow(
                    icon = NexioIcons.Folder,
                    title = "本地音乐",
                    summary = "扫描并播放本机音频",
                    onClick = { nav.push(AppRoute.LocalMusic) },
                )
                HorizontalDivider()
                ProfileRow(
                    icon = NexioIcons.Music,
                    title = "猜你想听",
                    summary = recommendation?.let { "上次预测：${it.mood}" } ?: "本机小模型预测此刻想听的歌",
                    onClick = { nav.push(AppRoute.GuessYouLike) },
                )
                HorizontalDivider()
                ProfileRow(
                    icon = NexioIcons.Settings,
                    title = "设置",
                    summary = "外观、材质、均衡器与缓存",
                    onClick = { nav.push(AppRoute.Settings) },
                )
                HorizontalDivider()
                ProfileRow(
                    icon = NexioIcons.Update,
                    title = "检查更新",
                    summary = update.available?.let { "发现新版本 v${it.versionName}，点击升级" } ?: "当前 v${BuildConfig.VERSION_NAME}",
                    onClick = { nav.push(AppRoute.Update) },
                )
                HorizontalDivider()
                ProfileRow(
                    icon = NexioIcons.Info,
                    title = "关于 SuchMusic",
                    summary = "版本与项目说明",
                    onClick = { nav.push(AppRoute.About) },
                )
                HorizontalDivider()
                ProfileRow(
                    icon = NexioIcons.Update,
                    title = "更新日志",
                    summary = "这次重写带来了什么",
                    onClick = { nav.push(AppRoute.Changelog) },
                )
                HorizontalDivider()
                ProfileRow(
                    icon = NexioIcons.Link,
                    title = "用户协议与隐私",
                    summary = "我们如何对待你的数据",
                    onClick = { nav.push(AppRoute.Agreement) },
                )
            }
        }

        item(key = "profile-version") {
            NexioText(
                text = "SuchMusic Compose · v${BuildConfig.VERSION_NAME}",
                style = NexioTheme.textStyles.footnote1,
                color = NexioTheme.colorScheme.onSurfaceVariantSummary,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(top = 22.dp, bottom = 12.dp),
            )
        }
    }
}

@Composable
private fun StatCard(value: String, label: String, modifier: Modifier = Modifier) {
    Card(
        modifier = modifier,
        cornerRadius = 20.dp,
        insideMargin = PaddingValues(vertical = 14.dp, horizontal = 8.dp),
        colors = CardDefaults.defaultColors(color = NexioTheme.colorScheme.surfaceContainer),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            NexioText(
                text = value,
                style = NexioTheme.textStyles.title3.copy(fontWeight = FontWeight.SemiBold),
            )
            Spacer(Modifier.height(3.dp))
            NexioText(
                text = label,
                style = NexioTheme.textStyles.footnote1,
                color = NexioTheme.colorScheme.onSurfaceVariantSummary,
            )
        }
    }
}

@Composable
private fun ProfileRow(
    icon: ImageVector,
    title: String,
    summary: String,
    onClick: () -> Unit,
) {
    BasicComponent(
        modifier = Modifier.fillMaxWidth(),
        onClick = onClick,
        onClickLabel = title,
        insideMargin = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
        startAction = {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .continuousBackground(NexioTheme.colorScheme.surfaceVariant, 13.dp),
                contentAlignment = Alignment.Center,
            ) {
                AppIcon(
                    icon = icon,
                    contentDescription = null,
                    tint = NexioTheme.colorScheme.onSurfaceVariant,
                    size = 20.dp,
                )
            }
        },
        endActions = {
            AppIcon(
                icon = NexioIcons.ChevronForward,
                contentDescription = null,
                tint = NexioTheme.colorScheme.onSurfaceVariantSummary,
                size = 18.dp,
            )
        },
    ) {
        Column(modifier = Modifier.padding(end = 8.dp)) {
            NexioText(text = title, style = NexioTheme.textStyles.headline2)
            NexioText(
                text = summary,
                style = NexioTheme.textStyles.footnote1,
                color = NexioTheme.colorScheme.onSurfaceVariantSummary,
                modifier = Modifier.padding(top = 2.dp),
            )
        }
    }
}
