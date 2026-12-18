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

/** 用户协议与隐私政策（静态正文，足够说明当前版本的数据边界）。 */
@Composable
fun AgreementScreen(nav: NavController) {
    PageScaffold(title = "用户协议与隐私政策", onBack = { nav.pop() }) { _, pads ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(pads)
                .padding(horizontal = 16.dp),
        ) {
            Section(
                title = "一、我们收集什么",
                body = "本应用不收集任何个人信息，不上传听歌记录。设置项（主题、材质档位、音源、搜索历史）只保存在本机。",
            )
            Section(
                title = "二、网络请求",
                body = "搜索、榜单、歌词与播放地址来自网易云音乐的公开接口。请求由你的设备直接发起，不经过任何中间服务器。",
            )
            Section(
                title = "三、本地数据",
                body = "搜索历史与设置保存在应用私有目录的 SharedPreferences 中，卸载应用即删除。封面图只缓存在内存里，不写磁盘。",
            )
            Section(
                title = "四、第三方服务",
                body = "第三方开放平台授权、酷狗概念版音源将在后续版本提供，届时会单独说明数据用途。",
            )
            NexioText(
                text = "最近更新：$AppVersion",
                style = NexioTheme.textStyles.footnote1,
                color = NexioTheme.colorScheme.onSurfaceVariantSummary,
                modifier = Modifier.padding(top = 24.dp, bottom = 24.dp),
            )
        }
    }
}

@Composable
private fun Section(title: String, body: String) {
    NexioText(
        text = title,
        style = NexioTheme.textStyles.title4,
        modifier = Modifier.padding(top = 20.dp),
    )
    NexioText(
        text = body,
        style = NexioTheme.textStyles.body2,
        color = NexioTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 8.dp),
    )
}
