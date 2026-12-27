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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.haooz.nexioui.arrowpreference.ArrowPreference
import com.haooz.nexioui.card.Card
import com.haooz.nexioui.card.CardDefaults
import com.haooz.nexioui.divider.HorizontalDivider
import com.haooz.nexioui.icon.NexioIcons
import com.haooz.nexioui.icon.extended.Download
import com.haooz.nexioui.icon.extended.Favorites
import com.haooz.nexioui.icon.extended.FavoritesFill
import com.haooz.nexioui.icon.extended.Folder
import com.haooz.nexioui.icon.extended.Info
import com.haooz.nexioui.icon.extended.Link
import com.haooz.nexioui.icon.extended.Music
import com.haooz.nexioui.icon.extended.Playlist
import com.haooz.nexioui.icon.extended.Recent
import com.haooz.nexioui.icon.extended.Settings
import com.haooz.nexioui.icon.extended.Update
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.softglass.shape.continuousBackground
import com.suchmusic.compose.BuildConfig
import com.suchmusic.compose.core.CrashLog
import com.suchmusic.compose.core.formatBytes
import com.suchmusic.compose.model.CollectionKind
import com.suchmusic.compose.recommend.ModelStatus
import com.suchmusic.compose.ui.components.AppIcon
import com.suchmusic.compose.ui.components.SectionHeader
import com.suchmusic.compose.ui.nav.AppRoute
import com.suchmusic.compose.ui.nav.NavController
import com.suchmusic.compose.ui.theme.LocalGraph

/**
 * 我的：本机听众卡片 + 数据统计 + 全部功能入口（无账号体系，数据只在本机）。
 *
 * 版式全部遵循 NexioUI：语义色 + `Card` 分组 + `ArrowPreference` 行 + G2 圆角，
 * 每一项都跳到真实可用的页面。
 */
@Composable
fun ProfileScreen(
    nav: NavController,
    onOpenLibrary: () -> Unit,
    padding: PaddingValues,
    bottomInset: Dp,
) {
    val graph = LocalGraph.current
    val context = LocalContext.current
    val library by graph.libraryStore.state.collectAsState()
    val update by graph.updateManager.state.collectAsState()
    val recommendation by graph.recommendationEngine.cached.collectAsState()
    val modelStatus by graph.modelManager.status.collectAsState()
    val kugouAccounts by graph.kugouCredentials.accounts.collectAsState()
    val currentSource by graph.musicRouter.currentSource.collectAsState()
    val hasCrashLog = remember { CrashLog.latestFile(context) != null }

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(padding),
        contentPadding = PaddingValues(top = 8.dp, bottom = bottomInset + 8.dp),
    ) {
        item(key = "profile-hero") {
            ProfileHero(
                liked = library.liked.size,
                playlists = library.playlists.size,
                recent = library.recent.size,
            )
        }

        item(key = "profile-quick-title") {
            SectionHeader(title = "我的音乐", subtitle = "喜欢、歌单与本机收藏")
        }
        item(key = "profile-quick") {
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    QuickTile(
                        icon = NexioIcons.FavoritesFill,
                        title = "我喜欢的音乐",
                        subtitle = if (library.liked.isEmpty()) "还没有收藏" else "${library.liked.size} 首 · 点这里播放",
                        modifier = Modifier.weight(1f),
                        onClick = { nav.push(AppRoute.Collection(CollectionKind.Liked)) },
                    )
                    QuickTile(
                        icon = NexioIcons.Recent,
                        title = "最近播放",
                        subtitle = if (library.recent.isEmpty()) "还没有记录" else "${library.recent.size} 首",
                        modifier = Modifier.weight(1f),
                        onClick = { nav.push(AppRoute.Collection(CollectionKind.Recent)) },
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    QuickTile(
                        icon = NexioIcons.Playlist,
                        title = "自建歌单",
                        subtitle = if (library.playlists.isEmpty()) "去音乐库新建" else "${library.playlists.size} 个歌单",
                        modifier = Modifier.weight(1f),
                        onClick = onOpenLibrary,
                    )
                    QuickTile(
                        icon = NexioIcons.Folder,
                        title = "本地音乐",
                        subtitle = "扫描并播放本机音频",
                        modifier = Modifier.weight(1f),
                        onClick = { nav.push(AppRoute.LocalMusic) },
                    )
                }
            }
        }

        item(key = "profile-kugou-title") {
            SectionHeader(title = "音源与酷狗账号", subtitle = "当前音源：${currentSource.label}")
        }
        item(key = "profile-kugou") {
            val lite = kugouAccounts[com.suchmusic.compose.kugou.KugouPlatform.Lite]
            val std = kugouAccounts[com.suchmusic.compose.kugou.KugouPlatform.Standard]
            Card(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                cornerRadius = CardDefaults.CornerRadius,
                insideMargin = PaddingValues(vertical = 4.dp),
                colors = CardDefaults.defaultColors(color = NexioTheme.colorScheme.surfaceContainer),
            ) {
                ProfileEntry(
                    icon = NexioIcons.Music,
                    title = "酷狗概念版",
                    summary = if (lite?.isLoggedIn == true) {
                        "已登录 · uid ${lite.userId} · 可领每日免费 VIP"
                    } else {
                        "扫码登录后可领每日免费 VIP、听完整 VIP 曲库"
                    },
                    endText = if (lite?.isLoggedIn == true) "管理" else "登录",
                    onClick = { nav.push(AppRoute.KugouAccount("lite")) },
                )
                HorizontalDivider()
                ProfileEntry(
                    icon = NexioIcons.Music,
                    title = "酷狗音乐（标准版）",
                    summary = if (std?.isLoggedIn == true) "已登录 · uid ${std.userId}" else "标准版账号扫码登录",
                    endText = if (std?.isLoggedIn == true) "管理" else "登录",
                    onClick = { nav.push(AppRoute.KugouAccount("standard")) },
                )
                HorizontalDivider()
                ProfileEntry(
                    icon = NexioIcons.Playlist,
                    title = "酷狗歌单",
                    summary = "我的歌单、每日推荐、私人 FM、排行榜与链接导入",
                    onClick = { nav.push(AppRoute.KugouPlaylists) },
                )
            }
        }

        item(key = "profile-discover-title") {
            SectionHeader(title = "发现", subtitle = "本机小模型与你的播放口味")
        }
        item(key = "profile-discover") {
            Card(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                cornerRadius = CardDefaults.CornerRadius,
                insideMargin = PaddingValues(vertical = 4.dp),
                colors = CardDefaults.defaultColors(color = NexioTheme.colorScheme.surfaceContainer),
            ) {
                val status = modelStatus
                ProfileEntry(
                    icon = NexioIcons.Music,
                    title = "猜你想听",
                    summary = recommendation?.let { "上次预测：${it.mood} · 点我换一批" }
                        ?: when (status) {
                            is ModelStatus.Ready -> "小模型已就绪，点我开始预测"
                            is ModelStatus.Downloading -> "模型下载中 ${(status.fraction * 100).toInt()}%"
                            is ModelStatus.Verifying -> "模型校验中…"
                            else -> "结合口味与此刻时段，预测接下来想听的歌"
                        },
                    endText = when (status) {
                        is ModelStatus.Ready -> "本机 · ${formatBytes(status.sizeBytes)}"
                        is ModelStatus.Downloading -> "${(status.fraction * 100).toInt()}%"
                        else -> "0.6B"
                    },
                    onClick = { nav.push(AppRoute.GuessYouLike) },
                )
            }
        }

        item(key = "profile-settings-title") {
            SectionHeader(title = "设置与关于", subtitle = "外观、音效、更新与隐私")
        }
        item(key = "profile-settings") {
            Card(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                cornerRadius = CardDefaults.CornerRadius,
                insideMargin = PaddingValues(vertical = 4.dp),
                colors = CardDefaults.defaultColors(color = NexioTheme.colorScheme.surfaceContainer),
            ) {
                ProfileEntry(
                    icon = NexioIcons.Settings,
                    title = "设置",
                    summary = "主题、材质、均衡器、缓存与数据",
                    onClick = { nav.push(AppRoute.Settings) },
                )
                HorizontalDivider()
                ProfileEntry(
                    icon = NexioIcons.Download,
                    title = "检查更新",
                    summary = update.available?.let { "发现新版本 v${it.versionName}，点击升级" }
                        ?: "当前 v${BuildConfig.VERSION_NAME}",
                    endText = update.available?.let { "v${it.versionName}" },
                    onClick = { nav.push(AppRoute.Update) },
                )
                HorizontalDivider()
                ProfileEntry(
                    icon = NexioIcons.Info,
                    title = "关于 SuchMusic",
                    summary = "版本与项目说明",
                    onClick = { nav.push(AppRoute.About) },
                )
                HorizontalDivider()
                ProfileEntry(
                    icon = NexioIcons.Update,
                    title = "更新日志",
                    summary = "每个版本带来了什么",
                    onClick = { nav.push(AppRoute.Changelog) },
                )
                HorizontalDivider()
                ProfileEntry(
                    icon = NexioIcons.Link,
                    title = "用户协议与隐私",
                    summary = "我们如何对待你的数据",
                    onClick = { nav.push(AppRoute.Agreement) },
                )
                HorizontalDivider()
                ProfileEntry(
                    icon = NexioIcons.Info,
                    title = "错误日志",
                    summary = if (hasCrashLog) "有最近一次异常记录，点进查看并复制" else "运行正常，暂无崩溃记录",
                    endText = if (hasCrashLog) "查看" else null,
                    onClick = { nav.push(AppRoute.ErrorLog) },
                )
            }
        }

        item(key = "profile-version") {
            NexioText(
                text = "SuchMusic Compose · v${BuildConfig.VERSION_NAME}（${BuildConfig.VERSION_CODE}）",
                style = NexioTheme.textStyles.footnote1,
                color = NexioTheme.colorScheme.onSurfaceVariantSummary,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(top = 22.dp, bottom = 12.dp),
            )
        }
    }
}

@Composable
private fun ProfileHero(liked: Int, playlists: Int, recent: Int) {
    Card(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
        cornerRadius = 28.dp,
        insideMargin = PaddingValues(18.dp),
        colors = CardDefaults.defaultColors(color = NexioTheme.colorScheme.surfaceContainer),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(62.dp)
                        .continuousBackground(NexioTheme.colorScheme.primaryContainer, 22.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    AppIcon(
                        icon = NexioIcons.Music,
                        contentDescription = null,
                        tint = NexioTheme.colorScheme.onPrimaryContainer,
                        size = 30.dp,
                    )
                }
                Column(modifier = Modifier.weight(1f).padding(start = 14.dp)) {
                    NexioText(
                        text = "SuchMusic 听众",
                        style = NexioTheme.textStyles.title3.copy(fontWeight = FontWeight.SemiBold),
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(top = 6.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .continuousBackground(NexioTheme.colorScheme.primary.copy(alpha = 0.14f), 8.dp)
                                .padding(horizontal = 8.dp, vertical = 2.dp),
                        ) {
                            NexioText(
                                text = "免登录",
                                style = NexioTheme.textStyles.footnote2,
                                color = NexioTheme.colorScheme.primary,
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        NexioText(
                            text = "收藏与历史只保存在本机",
                            style = NexioTheme.textStyles.footnote1,
                            color = NexioTheme.colorScheme.onSurfaceVariantSummary,
                        )
                    }
                }
            }
            HorizontalDivider(modifier = Modifier.padding(vertical = 14.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
            ) {
                HeroStat(value = liked.toString(), label = "我喜欢")
                HeroStat(value = playlists.toString(), label = "自建歌单")
                HeroStat(value = recent.toString(), label = "最近播放")
            }
        }
    }
}

@Composable
private fun HeroStat(value: String, label: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        NexioText(
            text = value,
            style = NexioTheme.textStyles.title3.copy(fontWeight = FontWeight.SemiBold),
        )
        NexioText(
            text = label,
            style = NexioTheme.textStyles.footnote1,
            color = NexioTheme.colorScheme.onSurfaceVariantSummary,
            modifier = Modifier.padding(top = 2.dp),
        )
    }
}

@Composable
private fun QuickTile(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Card(
        onClick = onClick,
        modifier = modifier,
        cornerRadius = 22.dp,
        insideMargin = PaddingValues(14.dp),
        colors = CardDefaults.defaultColors(color = NexioTheme.colorScheme.surfaceContainer),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .continuousBackground(NexioTheme.colorScheme.primary.copy(alpha = 0.14f), 12.dp),
                contentAlignment = Alignment.Center,
            ) {
                AppIcon(
                    icon = icon,
                    contentDescription = null,
                    tint = NexioTheme.colorScheme.primary,
                    size = 19.dp,
                )
            }
            NexioText(
                text = title,
                style = NexioTheme.textStyles.headline2.copy(fontWeight = FontWeight.Medium),
                maxLines = 1,
                modifier = Modifier.padding(top = 10.dp),
            )
            NexioText(
                text = subtitle,
                style = NexioTheme.textStyles.footnote2,
                color = NexioTheme.colorScheme.onSurfaceVariantSummary,
                maxLines = 1,
                modifier = Modifier.padding(top = 2.dp),
            )
        }
    }
}

@Composable
private fun ProfileEntry(
    icon: ImageVector,
    title: String,
    summary: String,
    onClick: () -> Unit,
    endText: String? = null,
) {
    ArrowPreference(
        title = title,
        summary = summary,
        insideMargin = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
        startAction = {
            Box(
                modifier = Modifier
                    .padding(end = 12.dp)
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
            if (!endText.isNullOrBlank()) {
                NexioText(
                    text = endText,
                    style = NexioTheme.textStyles.footnote1,
                    color = NexioTheme.colorScheme.onSurfaceVariantSummary,
                )
            }
        },
        onClick = onClick,
    )
}
