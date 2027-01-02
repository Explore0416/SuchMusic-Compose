package com.suchmusic.compose.ui.screens.misc

import androidx.compose.foundation.layout.Box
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.haooz.nexioui.card.Card
import com.haooz.nexioui.card.CardDefaults
import com.haooz.nexioui.icon.NexioIcons
import com.haooz.nexioui.icon.extended.Music
import com.haooz.nexioui.overscroll.overScrollVertical
import com.haooz.nexioui.scrolledge.scrollEdge
import com.haooz.nexioui.scrollhaptic.scrollEndHaptic
import com.haooz.nexioui.smalltitle.SmallTitle
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.softglass.shape.continuousBackground
import com.suchmusic.compose.BuildConfig
import com.suchmusic.compose.ui.components.AppIcon
import com.suchmusic.compose.ui.components.PageScaffold
import com.suchmusic.compose.ui.nav.NavController

private val Highlights = listOf(
    "NexioUI 0.2.5 液态玻璃设计：四档材质、G2 连续圆角、按需采样、弹簧回弹",
    "猜你想听：协同相似歌曲 + 时段画像 + 实时不感兴趣学习，可选叠加本机 Qwen3-0.6B（空闲自动卸载）",
    "多音源与跨源回退：网易云 EAPI 加密接口 + 酷狗概念版/标准版，实时搜索联想与双向完整版回退",
    "灵动岛歌词：通知栏 / 锁屏与小米超级岛、vivo 原子岛同步当前歌词",
    "后台播放：前台服务 + 媒体通知 + 锁屏与蓝牙控制，轻量低内存封面与异步存储",
    "歌词：LRC 解析、翻译配对、渐隐滚动、点句跳转与底部迷你预览",
    "本地音乐：MediaStore 扫描，和在线歌曲共用队列与自建歌单",
)

@Composable
fun AboutScreen(nav: NavController) {
    PageScaffold(title = "关于", onBack = { nav.pop() }, recordKey = "about") { behavior, pads ->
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
            item(key = "about-hero") {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(
                        modifier = Modifier
                            .size(88.dp)
                            .continuousBackground(NexioTheme.colorScheme.primaryContainer, 28.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        AppIcon(
                            icon = NexioIcons.Music,
                            contentDescription = null,
                            tint = NexioTheme.colorScheme.onPrimaryContainer,
                            size = 38.dp,
                        )
                    }
                    NexioText(
                        text = "SuchMusic",
                        style = NexioTheme.textStyles.title2.copy(fontWeight = FontWeight.SemiBold),
                        modifier = Modifier.padding(top = 16.dp),
                    )
                    NexioText(
                        text = "Compose 原生重写版 · v${BuildConfig.VERSION_NAME}",
                        style = NexioTheme.textStyles.footnote1,
                        color = NexioTheme.colorScheme.onSurfaceVariantSummary,
                        modifier = Modifier.padding(top = 6.dp),
                    )
                    NexioText(
                        text = "用 Kotlin + Jetpack Compose + NexioUI 从零重写的 SuchMusic 概念版。" +
                            "去掉旧的 Flutter 代码与历史包袱，只留下听歌真正需要的东西。",
                        style = NexioTheme.textStyles.body2,
                        color = NexioTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(top = 16.dp),
                    )
                }
            }

            item(key = "about-features-title") { SmallTitle("这次重写做了什么") }
            item(key = "about-features") {
                Card(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                    cornerRadius = CardDefaults.CornerRadius,
                    insideMargin = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                    colors = CardDefaults.defaultColors(color = NexioTheme.colorScheme.surfaceContainer),
                ) {
                    Highlights.forEachIndexed { index, line ->
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 7.dp),
                            verticalAlignment = Alignment.Top,
                        ) {
                            Box(
                                modifier = Modifier
                                    .padding(top = 7.dp)
                                    .size(6.dp)
                                    .continuousBackground(NexioTheme.colorScheme.primary, 3.dp),
                            )
                            Spacer(Modifier.width(10.dp))
                            NexioText(
                                text = line,
                                style = NexioTheme.textStyles.body2,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            }

            item(key = "about-tech-title") { SmallTitle("轻巧的技术底座") }
            item(key = "about-tech") {
                Card(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                    cornerRadius = CardDefaults.CornerRadius,
                    insideMargin = PaddingValues(16.dp),
                    colors = CardDefaults.defaultColors(color = NexioTheme.colorScheme.surfaceContainer),
                ) {
                    NexioText(
                        text = "依赖只有 NexioUI、Activity Compose 和 Kotlin 协程。" +
                            "网络层用 HttpURLConnection，播放用系统 MediaPlayer 与 Equalizer，" +
                            "封面缓存与状态管理全部自实现，没有引入图片库、JSON 库或播放器框架。",
                        style = NexioTheme.textStyles.body2,
                        color = NexioTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            item(key = "about-note") {
                NexioText(
                    text = "曲库与歌词来自网易云音乐公开接口，版权归原作者所有；" +
                        "本应用仅用于学习与个人使用。",
                    style = NexioTheme.textStyles.footnote1,
                    color = NexioTheme.colorScheme.onSurfaceVariantSummary,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 28.dp, vertical = 20.dp),
                )
            }
        }
    }
}
