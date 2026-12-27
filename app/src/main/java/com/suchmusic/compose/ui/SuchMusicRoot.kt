package com.suchmusic.compose.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import com.haooz.nexioui.motion.OobeQuartOutEasing
import com.haooz.nexioui.navstack.NavStackDirection
import com.suchmusic.compose.AppGraph
import com.suchmusic.compose.ui.nav.AppRoute
import com.suchmusic.compose.ui.nav.NavController
import com.suchmusic.compose.ui.screens.library.CollectionScreen
import com.suchmusic.compose.ui.screens.library.LocalMusicScreen
import com.suchmusic.compose.ui.screens.library.PlaylistDetailScreen
import com.suchmusic.compose.ui.screens.library.UserPlaylistDetailScreen
import com.suchmusic.compose.ui.screens.kugou.KugouAccountScreen
import com.suchmusic.compose.ui.screens.kugou.KugouFeedScreen
import com.suchmusic.compose.ui.screens.kugou.KugouPlaylistsScreen
import com.suchmusic.compose.ui.screens.misc.AboutScreen
import com.suchmusic.compose.ui.screens.misc.AgreementScreen
import com.suchmusic.compose.ui.screens.misc.ChangelogScreen
import com.suchmusic.compose.ui.screens.misc.ErrorLogScreen
import com.suchmusic.compose.ui.screens.player.PlayerScreen
import com.suchmusic.compose.ui.screens.recommend.GuessYouLikeScreen
import com.suchmusic.compose.ui.screens.settings.SettingsScreen
import com.suchmusic.compose.ui.screens.settings.UpdateScreen
import com.suchmusic.compose.ui.theme.LocalGraph
import com.suchmusic.compose.ui.theme.SuchMusicTheme

/**
 * 应用根：
 * - `SuchMusicTheme` 下发语义色 / 材质档位 / 动态背景开关
 * - 主壳常驻；二级页用轻量的栈式转场覆盖其上（弹簧缩放主壳 + 横向滑入）
 * - 返回统一由 `BackHandler` 消费：栈非空则出栈，栈空才交给系统退出
 *
 * 刻意不依赖第三方页面栈：自己控制组合与返回，行为确定、各系统版本一致；
 * 页面内容仍全部使用 NexioUI 组件与语义色。
 */
@Composable
fun SuchMusicRoot(graph: AppGraph) {
    val settings by graph.settingsStore.state.collectAsState()

    SuchMusicTheme(settings) {
        CompositionLocalProvider(LocalGraph provides graph) {
            val nav = remember { NavController() }
            LaunchedEffect(Unit) { graph.updateManager.check() }
            val routes by remember(nav) { derivedStateOf { nav.routes.toList() } }
            val top = routes.lastOrNull()
            val hasRoute = top != null
            val stateHolder = rememberSaveableStateHolder()

            // 返回键 / 手势：有二级页时先出栈，绝不直接退出应用
            BackHandler(enabled = nav.canPop) { nav.pop() }

            val mainScale by animateFloatAsState(
                targetValue = if (hasRoute) 0.94f else 1f,
                animationSpec = spring(dampingRatio = 0.86f, stiffness = 380f),
                label = "main-scale",
            )
            val scrim by animateFloatAsState(
                targetValue = if (hasRoute) 1f else 0f,
                animationSpec = tween(260),
                label = "main-scrim",
            )

            Box(modifier = Modifier.fillMaxSize()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            scaleX = mainScale
                            scaleY = mainScale
                        },
                ) {
                    MainShell(nav = nav)
                }

                // 主壳上的压暗遮罩：二级页滑入时背景平滑变暗，避免生硬切页
                if (scrim > 0.01f) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = 0.3f * scrim)),
                    )
                }

                AnimatedContent(
                    targetState = top,
                    transitionSpec = {
                        if (nav.direction == NavStackDirection.Pop) {
                            // 出栈：旧页向右滑出，下层页面从左侧轻微回位
                            (slideInHorizontally(tween(340, easing = OobeQuartOutEasing)) { -it / 6 } +
                                fadeIn(tween(240))) togetherWith
                                (slideOutHorizontally(tween(340)) { it } + fadeOut(tween(200)))
                        } else {
                            // 入栈：新页从右滑入，旧页略微左移
                            (slideInHorizontally(tween(380, easing = OobeQuartOutEasing)) { it } +
                                fadeIn(tween(200))) togetherWith
                                (slideOutHorizontally(tween(380)) { -it / 6 } + fadeOut(tween(220)))
                        }
                    },
                    label = "route-transition",
                ) { route ->
                    if (route != null) {
                        key(route.key) {
                            stateHolder.SaveableStateProvider(route.key) {
                                RouteContent(route = route, nav = nav)
                            }
                        }
                    }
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
        AppRoute.ErrorLog -> ErrorLogScreen(nav = nav)
        is AppRoute.KugouAccount -> KugouAccountScreen(route = route, nav = nav)
        AppRoute.KugouPlaylists -> KugouPlaylistsScreen(nav = nav)
        is AppRoute.KugouFeed -> KugouFeedScreen(route = route, nav = nav)
    }
}
