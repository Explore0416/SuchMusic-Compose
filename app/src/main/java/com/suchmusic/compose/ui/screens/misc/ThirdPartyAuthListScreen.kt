package com.suchmusic.compose.ui.screens.misc

import androidx.compose.runtime.Composable
import com.suchmusic.compose.ui.nav.NavController

/** 第三方平台授权列表（P2 壳）。 */
@Composable
fun ThirdPartyAuthListScreen(nav: NavController) {
    ShellPage(
        title = "第三方授权",
        message = "开放平台授权回调尚未接入，这里只保留入口（P2）。",
        onBack = { nav.pop() },
    )
}
