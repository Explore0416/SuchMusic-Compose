package com.suchmusic.compose.ui.nav

/**
 * 应用路由。
 *
 * 主界面（4 个 tab）不在页面栈里，它是常驻底座；这里列出的都是**入栈**的二级页，
 * 外加 [Main] 用来表达「栈空 = 主界面」这个概念（详情见 [NavController.currentRoute]）。
 */
sealed interface AppRoute {
    /** 稳定 key：`NexioNavStack` 的 `SaveableStateHolder` 靠它恢复状态，不要用下标（AGENT §10.4）。 */
    val key: String

    /** 主界面占位路由：永远不会真正入栈。 */
    data object Main : AppRoute {
        override val key: String = "main"
    }

    data object Player : AppRoute {
        override val key: String = "player"
    }

    data class PlaylistDetail(
        val id: String,
        val name: String = "",
        val coverUrl: String? = null,
    ) : AppRoute {
        override val key: String get() = "playlist:$id"
    }

    data object Settings : AppRoute {
        override val key: String = "settings"
    }

    data object About : AppRoute {
        override val key: String = "about"
    }

    data object Changelog : AppRoute {
        override val key: String = "changelog"
    }

    data object Agreement : AppRoute {
        override val key: String = "agreement"
    }

    data object LocalMusic : AppRoute {
        override val key: String = "local-music"
    }

    data object ThirdPartyAuthList : AppRoute {
        override val key: String = "third-party-auth-list"
    }

    data class ThirdPartyAuth(val platform: String) : AppRoute {
        override val key: String get() = "third-party-auth:$platform"
    }

    data object Band : AppRoute {
        override val key: String = "band"
    }
}
