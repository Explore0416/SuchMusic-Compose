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
import com.haooz.nexioui.overscroll.overScrollVertical
import com.haooz.nexioui.scrolledge.scrollEdge
import com.haooz.nexioui.scrollhaptic.scrollEndHaptic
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
        version = "2.0.0",
        date = "2027-01-02",
        title = "全新极光光感 UI 重构 · 全品牌灵动岛歌词 · 智能推荐升级",
        items = listOf(
            "全新光感视觉系统：升级 NexioUI 0.2.5，重塑浅色瓷白 / 深色星夜双套主题色板与四点极光画布，彻底消除旧版发灰发闷观感",
            "全页面重构：首页极光问候 + 炫彩微光搜索胶囊 + 心情快捷入口 + 无框大封面画廊；搜索页热搜胶囊云与实时联想；音乐库 2×2 彩色 Bento 磁贴 + 双列封面歌单网格；我的页光感名片 + 彩色图标徽章",
            "光感全屏播放页：浅色日光极光柔光背景 + 封面主色弥散投影 + 70dp 极光主播放键 + 2 行实时歌词轻预览条，迷你条支持实时同步歌词与左右轻滑切歌",
            "多品牌灵动岛 / 超级岛歌词：独立媒体控制与歌词胶囊双通知架构，深度适配小米 HyperOS 3 超级岛、Android 16+ 原生 Live Updates、OPPO ColorOS、vivo 原子岛与魅族 Flyme 实时同步",
            "网易云 & 酷狗接口现代化：接入网易云 EAPI AES-128-ECB 加密与匿名凭证、实时搜索联想、默认热词、相似歌曲协同过滤与歌手热门金曲；酷狗概念版补齐热搜与搜索联想，支持网易云 ↔ 酷狗双向完整版回退",
            "性能与推荐升级：播放队列异步分表持久化、封面 RGB_565 与 48×48 预模糊降内存；新增本机在线口味学习与实时喜欢/不感兴趣反馈，推理模型 45 秒空闲自动释放内存",
            "版本号 2.0.0（189）",
        ),
    ),
    ChangelogEntry(
        version = "1.9.0",
        date = "2026-12-26",
        title = "酷狗概念版完整移植 · 多音源切换与扫码登录",
        items = listOf(
            "新增酷狗概念版与酷狗音乐（标准版）音源：在「设置 → 音乐音源」切换网易云 / 酷狗概念版 / 酷狗音乐，首页、搜索同步切换数据源",
            "签名与参数对齐 GitHub 仍在维护的 MakcRe/KuGouMusicApi（2026-12 最新版）并实测修正：设备注册走可用的 v2 接口 + 真实 uuid，搜索支持三级回退",
            "取链识别完整音频与试听片段：非 VIP 歌曲免登录直出概念版完整源；VIP 歌曲酷狗无权限时自动按歌名 + 歌手匹配回网易云完整版（可开关，带轻提示）",
            "酷狗扫码登录：「我的 → 酷狗概念版」扫码即可登录，自动轮询与过期自动换码，token 按平台分区本机存储；也支持手动填 token / 剪贴板识别",
            "概念版每日免费 VIP：登录后在账号页一键领取畅听 VIP / 升级概念版 VIP（对齐 MoeKoe 玩法）",
            "酷狗歌单与电台：我的酷狗歌单、推荐歌单、排行榜、链接/ID 导入歌单、每日推荐、私人 FM（未登录用每日推荐兜底）",
            "酷狗歌词：歌词搜索 + LRC 下载解码，与网易云歌词共用播放页高亮与灵动岛显示",
            "版本号 1.9.0（188）",
        ),
    ),
    ChangelogEntry(
        version = "1.8.0",
        date = "2026-12-26",
        title = "重做「我的」与页面导航 · 稳定性修复",
        items = listOf(
            "重写二级页导航：轻量栈式转场 + 系统返回统一出栈，不再出现点击入口后异常退出应用",
            "「我的」页按 NexioUI 重新设计：听众卡片 + 快捷入口（我喜欢 / 最近播放 / 自建歌单 / 本地音乐）",
            "「我的」页补齐猜你想听、设置、检查更新、关于、更新日志、用户协议与错误日志入口，全部直达真实页面",
            "新增本机错误日志：未捕获异常自动落盘，可在「我的 → 错误日志」查看、复制与清除",
            "二级页骨架改为严格遵循 NexioUI 玻璃层级：录制层只画背景和内容，玻璃顶栏作为兄弟层覆盖其上",
            "搜索栏改为主壳内的实色样式，避免在录制层里自采样；推荐页序号角标改用语义色",
            "版本号 1.8.0（187）",
        ),
    ),
    ChangelogEntry(
        version = "1.7.2",
        date = "2026-12-25",
        title = "修复平板 / 宽屏内容区不显示",
        items = listOf(
            "修复宽屏（≥ 840dp）下 TabletNavigation 被当成 Row 子项导致内容区宽度被挤成 0、只剩侧栏的问题",
            "宽屏改为按 NexioUI 官方配方：全屏录制层绘制背景与内容，侧栏作为悬浮层覆盖其上，并按展开 / 折叠 / 顶栏形态动态让出内容起始内边距",
            "录制层开启 alwaysRecord，避免玻璃侧栏在部分设备上采样到透明像素",
            "手机竖屏布局同步加上 alwaysRecord 兜底；版本号 1.7.2（186）",
        ),
    ),
    ChangelogEntry(
        version = "1.7.1",
        date = "2026-12-25",
        title = "独立升级通道：官网与更新服务分离",
        items = listOf(
            "应用内升级迁移到独立更新 Pages（suchmusic-compose-updates.pages.dev），不再依赖官网域名",
            "官网只负责介绍与下载引导，APK 与 update.json 统一由升级通道分发",
            "官网保留旧 /update.json 与旧安装包地址的 302 跳转，已安装的 1.7.0 也能正常发现并升级",
            "版本号 1.7.1（185）",
        ),
    ),
    ChangelogEntry(
        version = "1.7.0",
        date = "2026-12-25",
        title = "猜你想听 · 灵动岛歌词 · 应用内升级",
        items = listOf(
            "猜你想听：本机 Qwen3-0.6B 小模型根据播放画像与此刻时段预测，离线推理、数据不上云",
            "27 个官方歌单标签封闭分类 + 常听歌手专辑 + 高赞主题歌单候选 + 候选复排，每首附推荐理由",
            "模型按需下载：约 378 MB，支持断点续传、双源回退与 SHA-256 校验，设置里可随时删除",
            "灵动岛歌词：通知栏 / 锁屏实时显示当前歌词，适配小米超级岛与 vivo 原子岛，其它品牌标准通知兜底",
            "应用内升级：启动自动检查新版本，应用内下载 APK、校验并调起安装器",
            "版本号接续旧版为 v1.7.0（184），猜你想听结果本机缓存，再次打开秒展示",
            "播放记录画像：次数、完成度、跳过与时段分布，只保存在本机",
        ),
    ),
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
    PageScaffold(title = "更新日志", onBack = { nav.pop() }, recordKey = "changelog") { behavior, pads ->
        val listState = rememberLazyListState()
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .overScrollVertical()
                .scrollEndHaptic()
                .scrollEdge(listState, behavior),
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
