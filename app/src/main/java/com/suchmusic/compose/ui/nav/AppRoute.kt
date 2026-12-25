package com.suchmusic.compose.ui.nav

import com.suchmusic.compose.model.CollectionKind

/** 应用路由（主壳的 4 个页签不进栈，其余都是入栈页面）。 */
sealed interface AppRoute {
    /** 稳定 key：NexioNavStack 的 SaveableStateHolder 靠它恢复每页状态。 */
    val key: String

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

    data class UserPlaylistDetail(val id: String) : AppRoute {
        override val key: String get() = "user-playlist:$id"
    }

    data class Collection(val kind: CollectionKind) : AppRoute {
        override val key: String get() = "collection:${kind.name}"
    }

    data object LocalMusic : AppRoute {
        override val key: String = "local-music"
    }

    data object GuessYouLike : AppRoute {
        override val key: String = "guess-you-like"
    }

    data object Settings : AppRoute {
        override val key: String = "settings"
    }

    data object Update : AppRoute {
        override val key: String = "update"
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

    data object ErrorLog : AppRoute {
        override val key: String = "error-log"
    }
}
