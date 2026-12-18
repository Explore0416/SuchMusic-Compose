package com.suchmusic.compose.ui.screens.misc

import androidx.compose.runtime.Composable
import com.suchmusic.compose.ui.nav.NavController

/** 本地音乐（P2 壳）。 */
@Composable
fun LocalMusicScreen(nav: NavController) {
    ShellPage(
        title = "本地音乐",
        message = "本地音频扫描与封面读取需要媒体库权限，排在 P2。",
        onBack = { nav.pop() },
    )
}
