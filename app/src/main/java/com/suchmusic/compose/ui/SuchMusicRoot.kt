package com.suchmusic.compose.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import com.haooz.nexioui.navstack.MainLayerTransition
import com.haooz.nexioui.navstack.NexioNavStack
import com.haooz.nexioui.navstack.rememberNavTransitionState
import com.suchmusic.compose.AppGraph
import com.suchmusic.compose.ui.nav.AppRoute
import com.suchmusic.compose.ui.nav.NavController
import com.suchmusic.compose.ui.screens.library.CollectionScreen
import com.suchmusic.compose.ui.screens.library.LocalMusicScreen
import com.suchmusic.compose.ui.screens.library.PlaylistDetailScreen
import com.suchmusic.compose.ui.screens.library.UserPlaylistDetailScreen
import com.suchmusic.compose.ui.screens.misc.AboutScreen
import com.suchmusic.compose.ui.screens.misc.AgreementScreen
import com.suchmusic.compose.ui.screens.misc.ChangelogScreen
import com.suchmusic.compose.ui.screens.player.PlayerScreen
import com.suchmusic.compose.ui.screens.recommend.GuessYouLikeScreen
import com.suchmusic.compose.ui.screens.settings.SettingsScreen
import com.suchmusic.compose.ui.screens.settings.UpdateScreen
import com.suchmusic.compose.ui.theme.LocalGraph
import com.suchmusic.compose.ui.theme.SuchMusicTheme
import com.suchmusic.compose.ui.theme.rememberScreenCornerRadii

/**
 * 应用根：
 * - `SuchMusicTheme` 下发语义色 / 材质档位 / 动态背景开关
 * - 主壳常驻，二级页交给 `NexioNavStack`（预测性返回 + 弹簧转场）
 * - 不写 `BackHandler`，返回手势统一由 `NexioNavStack(onBack)` 接管
 */
@Composable
fun SuchMusicRoot(graph: AppGraph) {
    val settings by graph.settingsStore.state.collectAsState()

    SuchMusicTheme(settings) {
        CompositionLocalProvider(LocalGraph provides graph) {
            val nav = remember { NavController() }
            LaunchedEffect(Unit) { graph.updateManager.check() }
            val routes by remember(nav) { derivedStateOf { nav.routes.toList() } }
            val mainTransition = rememberNavTransitionState(initialValue = if (routes.isEmpty()) 0f else 1f)
            val screenRadii = rememberScreenCornerRadii()

            Box(modifier = Modifier.fillMaxSize()) {
                MainLayerTransition(mainTransition) {
                    MainShell(nav = nav)
                }

                NexioNavStack(
                    routes = routes,
                    current = routes.lastOrNull(),
                    direction = nav.direction,
                    lastPopped = nav.lastPopped,
                    routeKey = { it.key },
                    mainTransition = mainTransition,
                    screenCornerRadii = screenRadii,
                    onBack = { nav.pop() },
                ) { _, route ->
                    RouteContent(route = route, nav = nav)
                }
            }
        }
    }
}

@Composable
private fun RouteContent(route: AppRoute, nav: NavController) {
    when (route) {
        AppRoute.Player -> PlayerScreen(nav = nav)
        is AppRoute.PlaylistDetail -> PlaylistDetailScreen(route = route, nav = nav)
        is AppRoute.UserPlaylistDetail -> UserPlaylistDetailScreen(route = route, nav = nav)
        is AppRoute.Collection -> CollectionScreen(kind = route.kind, nav = nav)
        AppRoute.LocalMusic -> LocalMusicScreen(nav = nav)
        AppRoute.GuessYouLike -> GuessYouLikeScreen(nav = nav)
        AppRoute.Settings -> SettingsScreen(nav = nav)
        AppRoute.Update -> UpdateScreen(nav = nav)
        AppRoute.About -> AboutScreen(nav = nav)
        AppRoute.Changelog -> ChangelogScreen(nav = nav)
        AppRoute.Agreement -> AgreementScreen(nav = nav)
    }
}
