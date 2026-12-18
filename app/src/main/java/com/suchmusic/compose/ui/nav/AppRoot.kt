package com.suchmusic.compose.ui.nav

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.haooz.nexioui.navstack.MainLayerTransition
import com.haooz.nexioui.navstack.NexioNavStack
import com.haooz.nexioui.navstack.rememberNavTransitionState
import com.suchmusic.compose.AppContainer
import com.suchmusic.compose.LocalAppContainer
import com.suchmusic.compose.ui.components.MainTab
import com.suchmusic.compose.ui.components.ResponsiveScaffold
import com.suchmusic.compose.ui.screens.home.HomeScreen
import com.suchmusic.compose.ui.screens.library.LibraryScreen
import com.suchmusic.compose.ui.screens.library.PlaylistDetailScreen
import com.suchmusic.compose.ui.screens.misc.AboutScreen
import com.suchmusic.compose.ui.screens.misc.AgreementScreen
import com.suchmusic.compose.ui.screens.misc.BandScreen
import com.suchmusic.compose.ui.screens.misc.ChangelogScreen
import com.suchmusic.compose.ui.screens.misc.LocalMusicScreen
import com.suchmusic.compose.ui.screens.misc.ThirdPartyAuthListScreen
import com.suchmusic.compose.ui.screens.misc.ThirdPartyAuthScreen
import com.suchmusic.compose.ui.screens.player.PlayerScreen
import com.suchmusic.compose.ui.screens.profile.ProfileScreen
import com.suchmusic.compose.ui.screens.search.SearchScreen
import com.suchmusic.compose.ui.screens.settings.SettingsScreen
import com.suchmusic.compose.ui.theme.SuchMusicTheme
import com.suchmusic.compose.ui.theme.rememberScreenCornerRadii

/**
 * 应用根（ARCH §9.1）：
 *
 * - `SuchMusicTheme` 包住全部内容（材质档位/动态取色在主题里下发）
 * - 主界面常驻，用 `MainLayerTransition` 推开；二级页走 `NexioNavStack`（自带预测性返回）
 * - **不写 `BackHandler`**：返回手势由 `NexioNavStack(onBack = { nav.pop() })` 接管
 */
@Composable
fun AppRoot(container: AppContainer) {
    val settings by container.settingsStore.state.collectAsState()

    CompositionLocalProvider(LocalAppContainer provides container) {
        SuchMusicTheme(settings) {
            val nav = remember { NavController() }
            // 传只读快照：NexioNavStack 的每层 SaveableStateHolder 靠它恢复状态
            val routes by remember(nav) { derivedStateOf { nav.routes.toList() } }
            val mainTransition = rememberNavTransitionState(initialValue = if (routes.isEmpty()) 0f else 1f)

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
                    screenCornerRadii = rememberScreenCornerRadii(),
                    onBack = { nav.pop() },
                ) { _, route ->
                    RouteContent(route = route, nav = nav)
                }
            }
        }
    }
}

/**
 * 主壳：4 个 tab 常驻，底部导航 / 侧栏 + 迷你条由 [ResponsiveScaffold] 负责。
 *
 * tab 切换只换内容，不重建导航（`ResponsiveScaffold` 在 `when` 之外）。
 */
@Composable
private fun MainShell(nav: NavController) {
    val container = LocalAppContainer.current
    val tabs = remember { MainTab.entries.toList() }
    var tabIndex by rememberSaveable { mutableIntStateOf(0) }

    ResponsiveScaffold(
        tabs = tabs,
        selectedIndex = tabIndex,
        onSelect = { tabIndex = it },
        onOpenPlayer = { nav.push(AppRoute.Player) },
    ) { padding, bottomInset ->
        when (tabs.getOrElse(tabIndex) { MainTab.Home }) {
            MainTab.Home -> HomeScreen(
                onOpenSearch = { tabIndex = MainTab.Search.ordinal },
                onOpenPlaylist = { summary ->
                    nav.push(
                        AppRoute.PlaylistDetail(
                            id = summary.id,
                            name = summary.name,
                            coverUrl = summary.coverUrl,
                        ),
                    )
                },
                onPlaySong = { songs, index ->
                    container.playerController.playQueue(songs, index)
                    nav.push(AppRoute.Player)
                },
                padding = padding,
                bottomInset = bottomInset,
            )

            MainTab.Search -> SearchScreen(
                nav = nav,
                padding = padding,
                bottomInset = bottomInset,
            )

            MainTab.Library -> LibraryScreen(
                nav = nav,
                padding = padding,
                bottomInset = bottomInset,
            )

            MainTab.Profile -> ProfileScreen(
                nav = nav,
                padding = padding,
                bottomInset = bottomInset,
            )
        }
    }
}

/** 二级页路由分发。 */
@Composable
private fun RouteContent(route: AppRoute, nav: NavController) {
    when (route) {
        // 主界面是常驻底座，永远不会作为栈里的页面出现
        AppRoute.Main -> Unit
        AppRoute.Player -> PlayerScreen(nav = nav)
        is AppRoute.PlaylistDetail -> PlaylistDetailScreen(route = route, nav = nav)
        AppRoute.Settings -> SettingsScreen(nav = nav)
        AppRoute.About -> AboutScreen(nav = nav)
        AppRoute.Changelog -> ChangelogScreen(nav = nav)
        AppRoute.Agreement -> AgreementScreen(nav = nav)
        AppRoute.LocalMusic -> LocalMusicScreen(nav = nav)
        AppRoute.ThirdPartyAuthList -> ThirdPartyAuthListScreen(nav = nav)
        is AppRoute.ThirdPartyAuth -> ThirdPartyAuthScreen(platform = route.platform, nav = nav)
        AppRoute.Band -> BandScreen(nav = nav)
    }
}
