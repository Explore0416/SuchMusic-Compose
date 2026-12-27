package com.suchmusic.compose.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.platform.LocalContext
import android.widget.Toast
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalLayoutDirection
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
import com.haooz.nexioui.tabletnav.TabletNavDefaults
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
    val context = LocalContext.current
    LaunchedEffect(Unit) {
        graph.musicRouter.fallbackHint.collect { message ->
            Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
        }
    }
    val openPlayer: () -> Unit = { nav.push(AppRoute.Player) }
    val scope = rememberCoroutineScope()
    // 状态挂在主壳上：切 tab / 进二级页再回来，首页数据与搜索结果都还在
    val homeState = remember { HomeState(graph.musicRouter, scope) }
    val searchState = remember { SearchState(graph.musicRouter, scope, graph.libraryStore) }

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
                        nav.push(AppRoute.PlaylistDetail(summary.id, summary.name, summary.coverUrl, summary.source))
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
                    onOpenLibrary = { selectedTab = MainTab.Library.ordinal },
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
            // 宽屏：TabletNavigation 是覆盖全屏的悬浮玻璃侧栏（内部按最大宽度计算 22% 宽度），
            // 内容必须铺在它下面并按侧栏几何让出 start 内边距，不能再塞进 Row——那样内容宽度会被挤成 0。
            val pageBackdrop = rememberLayerBackdrop()
            val navState = remember { TabletNavState(expanded = true, topBarMode = false) }
            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val layoutDirection = LocalLayoutDirection.current
                val safeStart = outerPadding.calculateStartPadding(layoutDirection)
                val safeEnd = outerPadding.calculateEndPadding(layoutDirection)
                val safeTop = outerPadding.calculateTopPadding()
                val safeBottom = outerPadding.calculateBottomPadding()

                val expandedInset = maxOf(
                    maxWidth * TabletNavDefaults.ExpandedWidthFraction,
                    TabletNavDefaults.ExpandedMinWidth + TabletNavDefaults.SideInset,
                )
                val collapsedInset = TabletNavDefaults.RailWidth + TabletNavDefaults.SideInset
                val navTopBar = navState.topBarMode
                val navExpanded = navState.expanded
                val startInset = when {
                    navTopBar -> 16.dp
                    navExpanded -> expandedInset + 16.dp
                    else -> collapsedInset + 16.dp
                }
                // 收成顶栏胶囊时，页面顶部额外让出胶囊的高度
                val topExtra = if (navTopBar) TabletNavDefaults.TopBarHeight + 16.dp else 0.dp
                val contentPadding = PaddingValues(
                    start = safeStart + startInset,
                    top = safeTop + topExtra,
                    end = safeEnd,
                    bottom = safeBottom,
                )

                // 录制层同时画底色 + 内容：侧栏玻璃采样到的才是完整像素（含 alwaysRecord 防止被覆盖后空白）
                Box(modifier = Modifier.fillMaxSize().layerBackdrop(pageBackdrop, alwaysRecord = true)) {
                    AmbientBackground(modifier = Modifier.fillMaxSize())
                    CompositionLocalProvider(LocalPageBackdrop provides pageBackdrop) {
                        TabScreen(padding = contentPadding, bottomInset = 96.dp)
                    }
                }

                MiniPlayerBar(
                    backdrop = pageBackdrop,
                    onClick = openPlayer,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .navigationBarsPadding()
                        .padding(start = safeStart + startInset, end = safeEnd + 16.dp, bottom = 10.dp, top = 10.dp),
                )

                TabletNavigation(
                    items = tabletItems,
                    selectedIndex = selectedTab,
                    onSelect = { selectedTab = it },
                    backdrop = pageBackdrop,
                    state = navState,
                    screenCornerRadiusPx = radii.maxRadius,
                    navigationLabel = "主导航",
                    modifier = Modifier.fillMaxSize(),
                )
            }
        } else {
            val pageBackdrop = rememberLayerBackdrop()
            Box(modifier = Modifier.fillMaxSize()) {
                Box(modifier = Modifier.fillMaxSize().layerBackdrop(pageBackdrop, alwaysRecord = true)) {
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
