package com.suchmusic.compose.ui.screens.misc

import androidx.compose.runtime.Composable
import com.suchmusic.compose.ui.nav.NavController

/** 单个平台的授权详情（P2 壳）。 */
@Composable
fun ThirdPartyAuthScreen(platform: String, nav: NavController) {
    ShellPage(
        title = "授权 · $platform",
        message = "「$platform」的扫码/回调授权将在 P2 支持。",
        onBack = { nav.pop() },
    )
}
