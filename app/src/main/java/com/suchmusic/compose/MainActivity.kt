package com.suchmusic.compose

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.suchmusic.compose.ui.nav.AppRoot

/**
 * 唯一 Activity：整应用都是 Compose。
 *
 * 旋转/尺寸变化不重建 Activity（Manifest `configChanges` 兜住），
 * 所以页面 `remember` 出来的状态与 Application 级播放器都能活着。
 */
class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val container = (application as SuchMusicApp).container
        setContent {
            AppRoot(container = container)
        }
    }
}
