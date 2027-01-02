package com.suchmusic.compose.ui.nav

import com.suchmusic.compose.model.CollectionKind
import com.suchmusic.compose.model.Source
import com.suchmusic.compose.kugou.KugouPlatform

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
        val source: Source = Source.Netease,
    ) : AppRoute {
        override val key: String get() = "playlist:${source.id}:$id"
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

    data class GuessYouLike(val initialTag: String? = null) : AppRoute {
        override val key: String get() = "guess-you-like:${initialTag.orEmpty()}"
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

    data class KugouAccount(val platformCode: String) : AppRoute {
        val platform: KugouPlatform get() = KugouPlatform.fromCode(platformCode)
        override val key: String get() = "kugou-account:$platformCode"
    }

    data object KugouPlaylists : AppRoute {
        override val key: String = "kugou-playlists"
    }

    /** 酷狗专题列表：每日推荐 / 私人 FM。 */
    data class KugouFeed(val kind: String, val platformCode: String) : AppRoute {
        override val key: String get() = "kugou-feed:$platformCode:$kind"
    }
}
