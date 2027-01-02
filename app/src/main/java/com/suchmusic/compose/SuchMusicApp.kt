package com.suchmusic.compose

import android.app.Application
import android.content.ComponentCallbacks2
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

    @Suppress("DEPRECATION")
    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (!::graph.isInitialized) return
        when {
            level >= ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN -> {
                // 退到后台或内存紧张：立即落盘并释放本机小模型常驻内存与封面冗余缓存
                graph.onAppTrimMemory(aggressive = level >= ComponentCallbacks2.TRIM_MEMORY_COMPLETE)
            }

            level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_MODERATE -> {
                graph.onAppTrimMemory(aggressive = false)
            }
        }
    }

    override fun onLowMemory() {
        super.onLowMemory()
        if (::graph.isInitialized) graph.onAppTrimMemory(aggressive = true)
    }
}
