package com.suchmusic.compose.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.haooz.nexioui.bottombar.BottomBar
import com.haooz.nexioui.bottombar.BottomBarItem
import com.haooz.nexioui.icon.NexioIcons
import com.haooz.nexioui.icon.extended.Contacts
import com.haooz.nexioui.icon.extended.Home
import com.haooz.nexioui.icon.extended.Playlist
import com.haooz.nexioui.icon.extended.Search
import com.haooz.nexioui.scaffold.Scaffold
import com.haooz.nexioui.tabletnav.TabletNavItem
import com.haooz.nexioui.tabletnav.TabletNavState
import com.haooz.nexioui.tabletnav.TabletNavigation
import com.haooz.softglass.backdrop.backdrops.layerBackdrop
import com.haooz.softglass.backdrop.backdrops.rememberLayerBackdrop
import com.suchmusic.compose.model.CollectionKind
import com.suchmusic.compose.ui.components.AmbientBackground
import com.suchmusic.compose.ui.components.LocalPageBackdrop
import com.suchmusic.compose.ui.components.MiniPlayerBar
import com.suchmusic.compose.ui.nav.AppRoute
import com.suchmusic.compose.ui.nav.NavController
import com.suchmusic.compose.ui.screens.home.HomeScreen
import com.suchmusic.compose.ui.screens.home.HomeState
import com.suchmusic.compose.ui.screens.library.LibraryScreen
import com.suchmusic.compose.ui.screens.profile.ProfileScreen
import com.suchmusic.compose.ui.screens.search.SearchScreen
import com.suchmusic.compose.ui.screens.search.SearchState
import com.suchmusic.compose.ui.theme.LocalGraph
import com.suchmusic.compose.ui.theme.isWideLayout
import com.suchmusic.compose.ui.theme.rememberScreenCornerRadii

/** 主壳四个页签。 */
enum class MainTab(val label: String, val icon: ImageVector) {
    Home("首页", NexioIcons.Home),
    Search("搜索", NexioIcons.Search),
    Library("音乐库", NexioIcons.Playlist),
    Profile("我的", NexioIcons.Contacts),
}

/**
 * 常驻主壳：
 * - 手机（< 840dp）：页面内容 + 底部玻璃导航 + 悬浮迷你播放条
 * - 平板 / 宽屏（≥ 840dp）：左侧玻璃侧栏 + 内容区 + 迷你播放条
 *
 * 层级：最外层 `Scaffold` 只提供系统栏内边距与最顶层弹层宿主（保证弹层盖住底栏与迷你条）；
 * 录制层（`layerBackdrop`）只包背景与页面内容，玻璃控件放在录制层外做兄弟。
 */
@Composable
fun MainShell(nav: NavController) {
    val graph = LocalGraph.current
    val tabs = remember { MainTab.entries.toList() }
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    val tabStateHolder = rememberSaveableStateHolder()
    val wide = isWideLayout()
    val radii = rememberScreenCornerRadii()

    val bottomItems = remember { tabs.map { BottomBarItem(icon = it.icon, label = it.label) } }
    val tabletItems = remember {
        tabs.map { TabletNavItem(icon = it.icon, label = it.label, inTopBar = true) }
    }
    val openPlayer: () -> Unit = { nav.push(AppRoute.Player) }
    val scope = rememberCoroutineScope()
    // 状态挂在主壳上：切 tab / 进二级页再回来，首页数据与搜索结果都还在
    val homeState = remember { HomeState(graph.repository, scope) }
    val searchState = remember { SearchState(graph.repository, scope, graph.libraryStore) }

    @Composable
    fun TabScreen(padding: PaddingValues, bottomInset: Dp) {
        val current = tabs.getOrElse(selectedTab) { MainTab.Home }
        tabStateHolder.SaveableStateProvider(current.name) {
            when (current) {
                MainTab.Home -> HomeScreen(
                    state = homeState,
                    onOpenSearch = { selectedTab = MainTab.Search.ordinal },
                    onOpenGuess = { nav.push(AppRoute.GuessYouLike) },
                    onOpenUpdate = { nav.push(AppRoute.Update) },
                    onOpenPlaylist = { summary ->
                        nav.push(AppRoute.PlaylistDetail(summary.id, summary.name, summary.coverUrl))
                    },
                    onPlaySong = { songs, index ->
                        graph.playerController.playQueue(songs, index)
                        openPlayer()
                    },
                    padding = padding,
                    bottomInset = bottomInset,
                )

                MainTab.Search -> SearchScreen(
                    state = searchState,
                    onOpenPlayer = openPlayer,
                    padding = padding,
                    bottomInset = bottomInset,
                )

                MainTab.Library -> LibraryScreen(
                    onOpenCollection = { kind: CollectionKind -> nav.push(AppRoute.Collection(kind)) },
                    onOpenUserPlaylist = { id -> nav.push(AppRoute.UserPlaylistDetail(id)) },
                    onOpenLocalMusic = { nav.push(AppRoute.LocalMusic) },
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

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = Color.Transparent,
    ) { outerPadding ->
        if (wide) {
            // 宽屏：全屏环境背景作为侧栏玻璃的采样层；内容区另有自己的录制层
            val navBackdrop = rememberLayerBackdrop()
            val contentBackdrop = rememberLayerBackdrop()
            val navState = remember { TabletNavState(expanded = true, topBarMode = false) }

            Box(modifier = Modifier.fillMaxSize()) {
                // 侧栏采样层：铺满整屏的环境背景（被内容区覆盖的部分不可见）
                Box(modifier = Modifier.fillMaxSize().layerBackdrop(navBackdrop)) {
                    AmbientBackground(modifier = Modifier.fillMaxSize())
                }
                Row(modifier = Modifier.fillMaxSize()) {
                    TabletNavigation(
                        items = tabletItems,
                        selectedIndex = selectedTab,
                        onSelect = { selectedTab = it },
                        backdrop = navBackdrop,
                        state = navState,
                        screenCornerRadiusPx = radii.maxRadius,
                        navigationLabel = "主导航",
                    )
                    Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                        Box(modifier = Modifier.fillMaxSize().layerBackdrop(contentBackdrop)) {
                            AmbientBackground(modifier = Modifier.fillMaxSize())
                            CompositionLocalProvider(LocalPageBackdrop provides contentBackdrop) {
                                TabScreen(padding = outerPadding, bottomInset = 96.dp)
                            }
                        }
                        MiniPlayerBar(
                            backdrop = contentBackdrop,
                            onClick = openPlayer,
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .navigationBarsPadding()
                                .padding(horizontal = 16.dp, vertical = 10.dp),
                        )
                    }
                }
            }
        } else {
            val pageBackdrop = rememberLayerBackdrop()
            Box(modifier = Modifier.fillMaxSize()) {
                Box(modifier = Modifier.fillMaxSize().layerBackdrop(pageBackdrop)) {
                    AmbientBackground(modifier = Modifier.fillMaxSize())
                    CompositionLocalProvider(LocalPageBackdrop provides pageBackdrop) {
                        TabScreen(padding = outerPadding, bottomInset = 156.dp)
                    }
                }
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(bottom = 4.dp),
                ) {
                    MiniPlayerBar(
                        backdrop = pageBackdrop,
                        onClick = openPlayer,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 2.dp),
                    )
                    BottomBar(
                        items = bottomItems,
                        selectedIndex = selectedTab,
                        onSelect = { selectedTab = it },
                        backdrop = pageBackdrop,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                    )
                }
            }
        }
    }
}
