package com.suchmusic.compose

import android.app.Application
import com.suchmusic.compose.core.CrashLog

class SuchMusicApp : Application() {

    lateinit var graph: AppGraph
        private set

    override fun onCreate() {
        super.onCreate()
        // 最先安装崩溃采集：之后任何未捕获异常都会落盘，供「我的 → 错误日志」查看
        CrashLog.install(this)
        graph = AppGraph(this)
    }
}
