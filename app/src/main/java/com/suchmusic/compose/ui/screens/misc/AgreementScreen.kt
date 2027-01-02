package com.suchmusic.compose.ui.screens.misc

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.haooz.nexioui.card.Card
import com.haooz.nexioui.card.CardDefaults
import com.haooz.nexioui.overscroll.overScrollVertical
import com.haooz.nexioui.scrolledge.scrollEdge
import com.haooz.nexioui.scrollhaptic.scrollEndHaptic
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.theme.NexioTheme
import com.suchmusic.compose.ui.components.PageScaffold
import com.suchmusic.compose.ui.nav.NavController

private data class Section(val title: String, val body: String)

private val Sections = listOf(
    Section(
        title = "我们收集什么",
        body = "不收集。SuchMusic 没有账号体系，也不需要登录。你的收藏、歌单、最近播放、搜索历史、推荐口味偏好、主题设置与播放现场全部只保存在这台设备的本地存储里，不会上传到任何服务器。",
    ),
    Section(
        title = "网络请求去了哪里",
        body = "为了搜索歌曲、获取榜单 / 歌单详情、歌词与播放地址，应用会直接向网易云音乐与酷狗音乐的公开接口发起 HTTPS 请求；封面图片从对应图片 CDN 下载并缓存在本机。请求中只包含搜索关键词、歌曲 / 歌单编号等必要参数，不包含任何可识别你身份的信息。",
    ),
    Section(
        title = "本地音乐",
        body = "本地音乐功能需要读取音频文件的系统权限，仅用于扫描并播放你设备上的音频。扫描结果只存在于内存与本地播放记录中，不会上传，也不会被分享给第三方。",
    ),
    Section(
        title = "缓存与清理",
        body = "封面缓存保存在应用私有缓存目录，可在「设置 → 清除封面缓存」里一键清理；所有本地数据可在系统设置里清除应用数据，或卸载应用一并删除。",
    ),
    Section(
        title = "版权声明",
        body = "曲库、歌词与封面版权归网易云音乐、酷狗音乐及原作者所有。本应用为第三方客户端，仅用于学习交流与个人使用，请支持正版音乐。",
    ),
    Section(
        title = "免责声明",
        body = "应用按「现状」提供，不对接口可用性、播放可用性或数据完整性作任何担保。因网络、版权或第三方接口调整导致的不可用，开发者不承担责任。",
    ),
)

@Composable
fun AgreementScreen(nav: NavController) {
    PageScaffold(title = "用户协议与隐私", onBack = { nav.pop() }, recordKey = "agreement") { behavior, pads ->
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
            item(key = "agreement-intro") {
                NexioText(
                    text = "简洁版：不登录、不收集、不上传，一切数据留在你的手机里。",
                    style = NexioTheme.textStyles.body1,
                    color = NexioTheme.colorScheme.primary,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp),
                )
            }
            items(Sections.size, key = { "section-$it" }) { index ->
                val section = Sections[index]
                Card(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
                    cornerRadius = CardDefaults.CornerRadius,
                    insideMargin = androidx.compose.foundation.layout.PaddingValues(16.dp),
                    colors = CardDefaults.defaultColors(color = NexioTheme.colorScheme.surfaceContainer),
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        NexioText(
                            text = section.title,
                            style = NexioTheme.textStyles.headline2.copy(fontWeight = FontWeight.SemiBold),
                        )
                        NexioText(
                            text = section.body,
                            style = NexioTheme.textStyles.body2,
                            color = NexioTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 8.dp),
                        )
                    }
                }
            }
        }
    }
}
