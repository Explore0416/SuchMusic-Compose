package com.suchmusic.compose

import android.app.Application

/**
 * 应用入口：持有进程级单例容器（服务定位器）。
 *
 * 播放器/设置都挂在 Application 级，页面销毁或旋转不会影响它们。
 */
class SuchMusicApp : Application() {

    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}
