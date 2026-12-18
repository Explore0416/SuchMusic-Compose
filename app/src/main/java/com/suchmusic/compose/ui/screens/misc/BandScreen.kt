package com.suchmusic.compose.ui.screens.misc

import androidx.compose.runtime.Composable
import com.suchmusic.compose.ui.nav.NavController

/** 手环联动（P2 壳）。 */
@Composable
fun BandScreen(nav: NavController) {
    ShellPage(
        title = "手环",
        message = "手环协议依赖私有 SDK，暂不迁移，先保留入口（P2）。",
        onBack = { nav.pop() },
    )
}
