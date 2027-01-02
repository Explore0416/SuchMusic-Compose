package com.suchmusic.compose.ui.screens.profile

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.haooz.nexioui.arrowpreference.ArrowPreference
import com.haooz.nexioui.divider.HorizontalDivider
import com.haooz.nexioui.icon.NexioIcons
import com.haooz.nexioui.icon.extended.ChevronForward
import com.haooz.nexioui.icon.extended.Download
import com.haooz.nexioui.icon.extended.Info
import com.haooz.nexioui.icon.extended.Link
import com.haooz.nexioui.icon.extended.Music
import com.haooz.nexioui.icon.extended.Playlist
import com.haooz.nexioui.icon.extended.Settings
import com.haooz.nexioui.icon.extended.Update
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
import com.suchmusic.compose.BuildConfig
import com.suchmusic.compose.core.CrashLog
import com.suchmusic.compose.core.formatBytes
import com.suchmusic.compose.kugou.KugouPlatform
import com.suchmusic.compose.recommend.ModelStatus
import com.suchmusic.compose.ui.components.AppIcon
import com.suchmusic.compose.ui.components.SectionHeader
import com.suchmusic.compose.ui.nav.AppRoute
import com.suchmusic.compose.ui.nav.NavController
import com.suchmusic.compose.ui.theme.LocalGraph
import com.suchmusic.compose.ui.theme.SuchDesign

/**
 * 旗舰「我的」空间（Gemini 极光视觉卡片 × ChatGPT 极净分组卡片 × NexioUI G2 连续圆角）：
 * - 顶部光感听众名片卡（极光徽标 + 三色统计磁贴，一键直达曲库）
 * - 鲜艳极光「猜你想听」主推横幅（实时展示推荐氛围 / 模型状态）
 * - 酷狗概念版、标准版与系统设置采用清晰细描边浮层卡 + 彩色图标徽章，一目了然
 */
@Composable
fun ProfileScreen(
    nav: NavController,
    scrollBehavior: SharedScrollBehavior,
    onOpenLibrary: () -> Unit,
    topInset: Dp,
    bottomInset: Dp,
) {
    val graph = LocalGraph.current
    val context = LocalContext.current
    val library by graph.libraryStore.state.collectAsState()
    val playHistory by graph.playHistoryStore.state.collectAsState()
    val update by graph.updateManager.state.collectAsState()
    val recommendation by graph.recommendationEngine.cached.collectAsState()
    val modelStatus by graph.modelManager.status.collectAsState()
    val kugouAccounts by graph.kugouCredentials.accounts.collectAsState()
    val currentSource by graph.musicRouter.currentSource.collectAsState()
    val hasCrashLog = remember { CrashLog.latestFile(context) != null }
    val totalPlays = remember(playHistory.entries) { playHistory.entries.sumOf { it.count } }
    val listState = rememberLazyListState()
    val isDark = NexioTheme.isDark

    val blue = if (isDark) SuchDesign.BlueDark else SuchDesign.BlueLight
    val indigo = if (isDark) SuchDesign.IndigoDark else SuchDesign.IndigoLight
    val violet = if (isDark) SuchDesign.VioletDark else SuchDesign.VioletLight
    val pink = if (isDark) SuchDesign.PinkDark else SuchDesign.PinkLight
    val cyan = if (isDark) SuchDesign.CyanDark else SuchDesign.CyanLight
    val emerald = if (isDark) SuchDesign.EmeraldDark else SuchDesign.EmeraldLight
    val amber = if (isDark) SuchDesign.AmberDark else SuchDesign.AmberLight
    val coral = SuchDesign.heartColor()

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
        item(key = "profile-hero") {
            ProfileHero(
                liked = library.liked.size,
                playlists = library.playlists.size,
                totalPlays = totalPlays,
                onOpenLibrary = onOpenLibrary,
            )
        }

        item(key = "profile-guess-spotlight") {
            val status = modelStatus
            val summary = recommendation?.let { "此刻氛围：${it.mood} · ${it.model}" }
                ?: when (status) {
                    is ModelStatus.Ready -> "智能引擎 + 0.6B 模型已就绪，点我立刻挑歌"
                    is ModelStatus.Downloading -> "可选模型下载中 ${(status.fraction * 100).toInt()}%"
                    is ModelStatus.Verifying -> "模型校验中…"
                    else -> "本机画像与实时口味学习，即开即用"
                }
            val badge = when (status) {
                is ModelStatus.Ready -> "0.6B · ${formatBytes(status.sizeBytes)}"
                is ModelStatus.Downloading -> "${(status.fraction * 100).toInt()}%"
                else -> "立即挑歌"
            }
            ProfileGuessBanner(
                summary = summary,
                badge = badge,
                onClick = { nav.push(AppRoute.GuessYouLike()) },
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp),
            )
        }

        item(key = "profile-kugou-title") {
            SectionHeader(title = "音源与酷狗账号", subtitle = "当前音源：${currentSource.label}")
        }
        item(key = "profile-kugou") {
            val lite = kugouAccounts[KugouPlatform.Lite]
            val std = kugouAccounts[KugouPlatform.Standard]
            ProfileGroupCard {
                ProfileEntry(
                    icon = NexioIcons.Music,
                    accent = emerald,
                    title = "酷狗概念版",
                    summary = if (lite?.isLoggedIn == true) {
                        "已登录 · uid ${lite.userId} · 可领每日免费 VIP"
                    } else {
                        "扫码登录后可领每日免费 VIP、畅听完整曲库"
                    },
                    badgeText = if (lite?.isLoggedIn == true) "已登录" else "去登录",
                    badgeAccent = if (lite?.isLoggedIn == true) emerald else blue,
                    onClick = { nav.push(AppRoute.KugouAccount("lite")) },
                )
                HorizontalDivider(modifier = Modifier.padding(horizontal = 18.dp))
                ProfileEntry(
                    icon = NexioIcons.Music,
                    accent = blue,
                    title = "酷狗音乐（标准版）",
                    summary = if (std?.isLoggedIn == true) "已登录 · uid ${std.userId}" else "标准版账号扫码登录",
                    badgeText = if (std?.isLoggedIn == true) "已登录" else "登录",
                    badgeAccent = if (std?.isLoggedIn == true) emerald else NexioTheme.colorScheme.onSurfaceVariantSummary,
                    onClick = { nav.push(AppRoute.KugouAccount("standard")) },
                )
                HorizontalDivider(modifier = Modifier.padding(horizontal = 18.dp))
                ProfileEntry(
                    icon = NexioIcons.Playlist,
                    accent = violet,
                    title = "酷狗歌单与电台",
                    summary = "我的歌单、每日推荐、私人 FM、排行榜与链接导入",
                    onClick = { nav.push(AppRoute.KugouPlaylists) },
                )
            }
        }

        item(key = "profile-settings-title") {
            SectionHeader(title = "设置与关于", subtitle = "外观、材质、灵动岛歌词、音效与隐私")
        }
        item(key = "profile-settings") {
            ProfileGroupCard {
                ProfileEntry(
                    icon = NexioIcons.Settings,
                    accent = indigo,
                    title = "设置",
                    summary = "主题、材质档位、音源回退、均衡器与存储管理",
                    onClick = { nav.push(AppRoute.Settings) },
                )
                HorizontalDivider(modifier = Modifier.padding(horizontal = 18.dp))
                ProfileEntry(
                    icon = NexioIcons.Download,
                    accent = pink,
                    title = "检查更新",
                    summary = update.available?.let { "发现新版本 v${it.versionName}，点击升级" }
                        ?: "当前 v${BuildConfig.VERSION_NAME}",
                    badgeText = update.available?.let { "v${it.versionName}" },
                    badgeAccent = pink,
                    onClick = { nav.push(AppRoute.Update) },
                )
                HorizontalDivider(modifier = Modifier.padding(horizontal = 18.dp))
                ProfileEntry(
                    icon = NexioIcons.Info,
                    accent = cyan,
                    title = "关于 SuchMusic",
                    summary = "版本与开源项目说明",
                    onClick = { nav.push(AppRoute.About) },
                )
                HorizontalDivider(modifier = Modifier.padding(horizontal = 18.dp))
                ProfileEntry(
                    icon = NexioIcons.Update,
                    accent = amber,
                    title = "更新日志",
                    summary = "查看历史版本改进",
                    onClick = { nav.push(AppRoute.Changelog) },
                )
                HorizontalDivider(modifier = Modifier.padding(horizontal = 18.dp))
                ProfileEntry(
                    icon = NexioIcons.Link,
                    accent = emerald,
                    title = "用户协议与隐私",
                    summary = "本机离线画像，绝不上传听歌记录",
                    onClick = { nav.push(AppRoute.Agreement) },
                )
                HorizontalDivider(modifier = Modifier.padding(horizontal = 18.dp))
                ProfileEntry(
                    icon = NexioIcons.Info,
                    accent = coral,
                    title = "错误日志",
                    summary = if (hasCrashLog) "有最近一次异常记录，点进查看" else "运行正常，暂无崩溃记录",
                    badgeText = if (hasCrashLog) "查看" else null,
                    badgeAccent = coral,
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
private fun ProfileHero(
    liked: Int,
    playlists: Int,
    totalPlays: Int,
    onOpenLibrary: () -> Unit,
) {
    val isDark = NexioTheme.isDark
    val cardShape = remember { ContinuousRoundedRectangle(28.dp) }
    val emblemShape = remember { ContinuousRoundedRectangle(20.dp) }
    val auroraBrush = SuchDesign.spotlightAuroraBrush()
    val blue = if (isDark) SuchDesign.BlueDark else SuchDesign.BlueLight
    val emerald = if (isDark) SuchDesign.EmeraldDark else SuchDesign.EmeraldLight
    val violet = if (isDark) SuchDesign.VioletDark else SuchDesign.VioletLight
    val coral = SuchDesign.heartColor()

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 8.dp)
            .clip(cardShape)
            .background(NexioTheme.colorScheme.surfaceContainer)
            .drawBehind {
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            blue.copy(alpha = if (isDark) 0.16f else 0.10f),
                            Color.Transparent,
                        ),
                        center = Offset(size.width * 0.92f, size.height * 0.08f),
                        radius = size.width * 0.65f,
                    ),
                    radius = size.width * 0.65f,
                    center = Offset(size.width * 0.92f, size.height * 0.08f),
                )
            }
            .continuousBorder(0.85.dp, SuchDesign.cardBorder(), 28.dp)
            .clickable(
                role = Role.Button,
                onClickLabel = "进入我的曲库",
                onClick = onOpenLibrary,
            )
            .padding(20.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(58.dp)
                    .clip(emblemShape)
                    .background(auroraBrush),
                contentAlignment = Alignment.Center,
            ) {
                AppIcon(
                    icon = NexioIcons.Music,
                    contentDescription = null,
                    tint = Color.White,
                    size = 28.dp,
                )
            }
            Column(modifier = Modifier.weight(1f).padding(start = 14.dp)) {
                NexioText(
                    text = "SuchMusic 听众",
                    style = NexioTheme.textStyles.title3.copy(
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = (-0.3).sp,
                    ),
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(top = 6.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .continuousBackground(SuchDesign.bentoTint(emerald), 8.dp)
                            .padding(horizontal = 8.dp, vertical = 2.dp),
                    ) {
                        NexioText(
                            text = "本地优先",
                            style = NexioTheme.textStyles.footnote2.copy(fontWeight = FontWeight.SemiBold),
                            color = emerald,
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    NexioText(
                        text = "收藏、画像与历史仅存本机",
                        style = NexioTheme.textStyles.footnote1,
                        color = NexioTheme.colorScheme.onSurfaceVariantSummary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        Spacer(Modifier.height(16.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            HeroStatPill(
                value = totalPlays.toString(),
                label = "累计播放",
                accent = blue,
                modifier = Modifier.weight(1f),
            )
            HeroStatPill(
                value = liked.toString(),
                label = "我喜欢",
                accent = coral,
                modifier = Modifier.weight(1f),
            )
            HeroStatPill(
                value = playlists.toString(),
                label = "自建歌单",
                accent = violet,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun HeroStatPill(
    value: String,
    label: String,
    accent: Color,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .continuousBackground(SuchDesign.bentoTint(accent), 18.dp)
            .continuousBorder(0.75.dp, SuchDesign.bentoBorder(accent), 18.dp)
            .padding(vertical = 11.dp, horizontal = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        NexioText(
            text = value,
            style = NexioTheme.textStyles.title3.copy(
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                fontFeatureSettings = "tnum",
            ),
            color = accent,
        )
        NexioText(
            text = label,
            style = NexioTheme.textStyles.footnote2.copy(fontWeight = FontWeight.Medium),
            color = NexioTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 2.dp),
        )
    }
}

/** 鲜艳 Gemini 极光「猜你想听」快捷横幅。 */
@Composable
private fun ProfileGuessBanner(
    summary: String,
    badge: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = remember { ContinuousRoundedRectangle(24.dp) }
    val brush = SuchDesign.spotlightAuroraBrush()
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(brush)
            .drawBehind {
                drawCircle(
                    color = Color.White.copy(alpha = 0.16f),
                    radius = size.height * 0.95f,
                    center = Offset(size.width * 0.95f, size.height * 0.15f),
                )
            }
            .clickable(
                role = Role.Button,
                onClickLabel = "打开猜你想听",
                onClick = onClick,
            )
            .padding(horizontal = 18.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            NexioText(
                text = "✦ 猜你想听",
                style = NexioTheme.textStyles.headline1.copy(
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                ),
                color = Color.White,
            )
            NexioText(
                text = summary,
                style = NexioTheme.textStyles.footnote1,
                color = Color.White.copy(alpha = 0.88f),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 4.dp),
            )
        }
        Row(
            modifier = Modifier
                .continuousBackground(Color.White.copy(alpha = 0.22f), 14.dp)
                .continuousBorder(0.75.dp, Color.White.copy(alpha = 0.34f), 14.dp)
                .padding(horizontal = 11.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            NexioText(
                text = badge,
                style = NexioTheme.textStyles.footnote2.copy(fontWeight = FontWeight.SemiBold),
                color = Color.White,
            )
            AppIcon(
                icon = NexioIcons.ChevronForward,
                contentDescription = null,
                tint = Color.White,
                size = 13.dp,
            )
        }
    }
}

@Composable
private fun ProfileGroupCard(
    content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit,
) {
    val shape = remember { ContinuousRoundedRectangle(24.dp) }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp)
            .clip(shape)
            .background(NexioTheme.colorScheme.surfaceContainer)
            .continuousBorder(0.75.dp, SuchDesign.cardBorder(), 24.dp)
            .padding(vertical = 4.dp),
        content = content,
    )
}

@Composable
private fun ProfileEntry(
    icon: ImageVector,
    accent: Color,
    title: String,
    summary: String,
    onClick: () -> Unit,
    badgeText: String? = null,
    badgeAccent: Color = accent,
) {
    ArrowPreference(
        title = title,
        summary = summary,
        insideMargin = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        startAction = {
            Box(
                modifier = Modifier
                    .padding(end = 13.dp)
                    .size(40.dp)
                    .continuousBackground(SuchDesign.bentoTint(accent), 14.dp),
                contentAlignment = Alignment.Center,
            ) {
                AppIcon(
                    icon = icon,
                    contentDescription = null,
                    tint = accent,
                    size = 20.dp,
                )
            }
        },
        endActions = {
            if (!badgeText.isNullOrBlank()) {
                Box(
                    modifier = Modifier
                        .continuousBackground(SuchDesign.bentoTint(badgeAccent), 10.dp)
                        .padding(horizontal = 9.dp, vertical = 3.dp),
                ) {
                    NexioText(
                        text = badgeText,
                        style = NexioTheme.textStyles.footnote2.copy(fontWeight = FontWeight.SemiBold),
                        color = badgeAccent,
                    )
                }
            }
        },
        onClick = onClick,
    )
}
