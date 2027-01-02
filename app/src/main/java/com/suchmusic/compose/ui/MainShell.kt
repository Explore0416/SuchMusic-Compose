package com.suchmusic.compose.ui

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import com.haooz.nexioui.text.NexioText
import com.haooz.softglass.shape.ContinuousRoundedRectangle
import com.suchmusic.compose.ui.components.GlassSurface
import com.suchmusic.compose.ui.theme.SuchDesign
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.haooz.nexioui.bottombar.BottomBar
import com.haooz.nexioui.bottombar.BottomBarItem
import com.haooz.nexioui.dropdown.DropdownDefaults
import com.haooz.nexioui.dropdown.DropdownEntry
import com.haooz.nexioui.dropdown.DropdownItem
import com.haooz.nexioui.dropdown.OverlayDropdownPopup
import com.haooz.nexioui.icon.NexioIcons
import com.haooz.nexioui.icon.basic.Close
import com.haooz.nexioui.icon.extended.Add
import com.haooz.nexioui.icon.extended.Contacts
import com.haooz.nexioui.icon.extended.Home
import com.haooz.nexioui.icon.extended.Music
import com.haooz.nexioui.icon.extended.Playlist
import com.haooz.nexioui.icon.extended.Refresh
import com.haooz.nexioui.icon.extended.Search
import com.haooz.nexioui.icon.extended.Settings
import com.haooz.nexioui.iconbutton.IconButton
import com.haooz.nexioui.material.NexioMaterial
import com.haooz.nexioui.material.NexioMaterialLevel
import com.haooz.nexioui.navstack.LocalMainLayerRedrawSignal
import com.haooz.nexioui.navstack.LocalPageVisible
import com.haooz.nexioui.overlaydialog.overlayDialogBackdrop
import com.haooz.nexioui.progressiveblurtopbar.ProgressiveBlurTopBar
import com.haooz.nexioui.scaffold.Scaffold
import com.haooz.nexioui.scrolledge.LocalScrollEdgeState
import com.haooz.nexioui.searchbar.InputField
import com.haooz.nexioui.searchbar.SearchBar
import com.haooz.nexioui.segmentedcontrol.SegmentedControl
import com.haooz.nexioui.tabletnav.TabletNavDefaults
import com.haooz.nexioui.tabletnav.TabletNavItem
import com.haooz.nexioui.tabletnav.TabletNavSamplingTracker
import com.haooz.nexioui.tabletnav.TabletNavState
import com.haooz.nexioui.tabletnav.TabletNavigation
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.nexioui.topappbar.CollapsibleTopAppBar
import com.haooz.nexioui.topappbar.SharedScrollBehavior
import com.haooz.nexioui.topappbar.rememberSharedScrollBehavior
import com.haooz.nexioui.topappbar.topBarContentTopPadding
import com.haooz.nexioui.topbarmaterial.rememberTopBarMaterialState
import com.haooz.softglass.backdrop.GlassBackdrop
import com.haooz.softglass.backdrop.backdrops.layerBackdrop
import com.haooz.softglass.backdrop.backdrops.rememberLayerBackdrop
import com.suchmusic.compose.core.greetingByHour
import com.suchmusic.compose.model.CollectionKind
import com.suchmusic.compose.model.Song
import com.suchmusic.compose.model.Source
import com.suchmusic.compose.ui.components.AmbientBackground
import com.suchmusic.compose.ui.components.LocalPageBackdrop
import com.suchmusic.compose.ui.components.LocalPageRecordInvalidator
import com.suchmusic.compose.ui.components.MiniPlayerBar
import com.suchmusic.compose.ui.nav.AppRoute
import com.suchmusic.compose.ui.nav.NavController
import com.suchmusic.compose.ui.screens.home.HomeScreen
import com.suchmusic.compose.ui.screens.home.HomeState
import com.suchmusic.compose.ui.screens.library.LibraryScreen
import com.suchmusic.compose.ui.screens.profile.ProfileScreen
import com.suchmusic.compose.ui.screens.search.SearchScreen
import com.suchmusic.compose.ui.screens.search.SearchState
import com.suchmusic.compose.ui.screens.sheets.AddToPlaylistSheet
import com.suchmusic.compose.ui.screens.sheets.PlaylistNameDialog
import com.suchmusic.compose.ui.screens.sheets.QueueSheet
import com.suchmusic.compose.ui.screens.sheets.SongActionSheet
import com.suchmusic.compose.ui.theme.LocalGraph
import com.suchmusic.compose.ui.theme.isWideLayout
import com.suchmusic.compose.ui.theme.rememberScreenCornerRadii
import java.util.Calendar

/** 主壳四个页签（简洁两字标签，贴合 NexioUI BottomBar 视觉密度）。 */
enum class MainTab(val label: String, val icon: ImageVector) {
    Home("发现", NexioIcons.Home),
    Search("搜索", NexioIcons.Search),
    Library("曲库", NexioIcons.Playlist),
    Profile("我的", NexioIcons.Contacts),
}

private val SWITCHABLE_SOURCES = listOf(Source.Netease, Source.Kugou, Source.KugouStd)
private val SOURCE_SHORT_LABELS = listOf("网易云", "酷狗概念", "酷狗标准")

/**
 * NexioUI 0.2.5 单采样层旗舰主壳：
 * - 全局唯一 `pageBackdrop` 录制底色与页面内容，按需录制（静止 / 被遮挡 / None 材质档 0fps 录制开销）
 * - 顶部 `ProgressiveBlurTopBar` + `CollapsibleTopAppBar` / 液态玻璃 `SearchBar` 与底部 `MiniPlayerBar` + `BottomBar`
 *   均作为录制层兄弟节点绘制，杜绝玻璃自采样
 * - 共享弹层（播放队列 / 歌曲快捷操作 / 添加到歌单 / 新建歌单 / 音源切换）由根 `Scaffold` 统一承载，始终覆盖底栏与顶栏
 */
@Composable
fun MainShell(nav: NavController) {
    val graph = LocalGraph.current
    val tabs = remember { MainTab.entries.toList() }
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    val tabStateHolder = rememberSaveableStateHolder()
    val wide = isWideLayout()
    val radii = rememberScreenCornerRadii()
    val pageVisible = LocalPageVisible.current
    val redrawSignal = LocalMainLayerRedrawSignal.current
    val isDark = NexioTheme.isDark
    val materialLevel = NexioMaterial.level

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

    val currentSource by graph.musicRouter.currentSource.collectAsState()
    val playerState by graph.playerController.state.collectAsState()
    val library by graph.libraryStore.state.collectAsState()
    val hasActiveSong = playerState.current != null

    val scope = rememberCoroutineScope()
    val homeState = remember { HomeState(graph.musicRouter, scope) }
    val searchState = remember { SearchState(graph.musicRouter, scope, graph.libraryStore) }
    val openPlayer: () -> Unit = { nav.push(AppRoute.Player) }

    // 四个页签各自持有独立的折叠滚动状态，切 tab 不互串
    val homeBehavior = rememberSharedScrollBehavior()
    val searchBehavior = rememberSharedScrollBehavior()
    val libraryBehavior = rememberSharedScrollBehavior()
    val profileBehavior = rememberSharedScrollBehavior()
    val activeBehavior: SharedScrollBehavior = when (tabs.getOrElse(selectedTab) { MainTab.Home }) {
        MainTab.Home -> homeBehavior
        MainTab.Search -> searchBehavior
        MainTab.Library -> libraryBehavior
        MainTab.Profile -> profileBehavior
    }
    val homeMaterial = rememberTopBarMaterialState(homeBehavior)
    val searchMaterial = rememberTopBarMaterialState(searchBehavior)
    val libraryMaterial = rememberTopBarMaterialState(libraryBehavior)
    val profileMaterial = rememberTopBarMaterialState(profileBehavior)

    val greeting = remember {
        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        greetingByHour(hour)
    }

    // 共享弹层状态
    var showQueue by remember { mutableStateOf(false) }
    var showSourceMenu by remember { mutableStateOf(false) }
    var actionSong by remember { mutableStateOf<Song?>(null) }
    var addToPlaylistTarget by remember { mutableStateOf<Song?>(null) }
    var showCreatePlaylist by remember { mutableStateOf(false) }

    val pageBackdrop = rememberLayerBackdrop()
    val dialogBackdrop = overlayDialogBackdrop(pageBackdrop)
    var contentVersion by remember { mutableIntStateOf(0) }
    val invalidateRecord = remember { { contentVersion += 1 } }
    val navState = remember { TabletNavState(expanded = true, topBarMode = false) }

    // 当异步列表加载完成、切 tab、切音源或主题/材质变化时，重录一次采样层
    val recordKey = remember(
        selectedTab,
        currentSource,
        isDark,
        materialLevel,
        contentVersion,
        homeState.data != null,
        searchState.results.size,
        searchState.suggestions.size,
        searchState.searchedKeyword,
        library.playlists.size,
        library.liked.size,
    ) {
        listOf(
            selectedTab,
            currentSource.id,
            isDark,
            materialLevel,
            contentVersion,
            homeState.data != null,
            searchState.results.size,
            searchState.suggestions.size,
            searchState.searchedKeyword,
            library.playlists.size,
            library.liked.size,
        )
    }

    val tabletTracker = remember(navState) { TabletNavSamplingTracker(navState) }
    val mustRecord: () -> Boolean = remember(activeBehavior, pageVisible, wide, tabletTracker, redrawSignal) {
        var lastOffset = Float.NaN
        var lastScrolled = Float.NaN
        var lastOver = Float.NaN
        {
            if (!pageVisible) {
                false
            } else {
                redrawSignal()
                val h = activeBehavior.state.heightOffset
                val s = activeBehavior.edge.scrolledPx
                val o = activeBehavior.edge.overScrollPx
                val tabletMoved = if (wide) tabletTracker.moved() else false
                val moved = h != lastOffset || s != lastScrolled || o != lastOver || tabletMoved
                lastOffset = h
                lastScrolled = s
                lastOver = o
                moved
            }
        }
    }

    CompositionLocalProvider(
        LocalPageBackdrop provides pageBackdrop,
        LocalScrollEdgeState provides activeBehavior.edge,
        LocalPageRecordInvalidator provides invalidateRecord,
    ) {
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = NexioTheme.colorScheme.surface,
            topBar = {},
        ) { outerPadding ->
            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val layoutDirection = LocalLayoutDirection.current
                val safeStart = outerPadding.calculateStartPadding(layoutDirection)
                val safeEnd = outerPadding.calculateEndPadding(layoutDirection)
                val safeTop = outerPadding.calculateTopPadding()
                val safeBottom = outerPadding.calculateBottomPadding()

                val startInset: Dp
                val topExtraForTablet: Dp
                if (wide) {
                    val expandedInset = maxOf(
                        maxWidth * TabletNavDefaults.ExpandedWidthFraction,
                        TabletNavDefaults.ExpandedMinWidth + TabletNavDefaults.SideInset,
                    )
                    val collapsedInset = TabletNavDefaults.RailWidth + TabletNavDefaults.SideInset
                    startInset = when {
                        navState.topBarMode -> 16.dp
                        navState.expanded -> expandedInset + 16.dp
                        else -> collapsedInset + 16.dp
                    }
                    topExtraForTablet = if (navState.topBarMode) TabletNavDefaults.TopBarHeight + 12.dp else 0.dp
                } else {
                    startInset = 0.dp
                    topExtraForTablet = 0.dp
                }

                val activeTab = tabs.getOrElse(selectedTab) { MainTab.Home }
                val topContentInset = when (activeTab) {
                    MainTab.Home -> safeTop + topExtraForTablet + 58.dp
                    MainTab.Search -> safeTop + topExtraForTablet + 126.dp
                    else -> topBarContentTopPadding(activeBehavior) + topExtraForTablet
                }
                val bottomContentInset = when {
                    wide -> safeBottom + if (hasActiveSong) 104.dp else 28.dp
                    else -> safeBottom + if (hasActiveSong) 162.dp else 88.dp
                }

                // ── 录制层（唯一采样源：底色 + 页面内容） ──
                val backdropModifier = if (materialLevel == NexioMaterialLevel.None) {
                    Modifier.fillMaxSize()
                } else {
                    Modifier
                        .fillMaxSize()
                        .layerBackdrop(
                            backdrop = pageBackdrop,
                            recordKey = recordKey,
                            mustRecord = mustRecord,
                        )
                }

                Box(modifier = backdropModifier) {
                    AmbientBackground(modifier = Modifier.fillMaxSize())
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(start = safeStart + startInset, end = safeEnd),
                    ) {
                        tabStateHolder.SaveableStateProvider(activeTab.name) {
                            when (activeTab) {
                                MainTab.Home -> HomeScreen(
                                    state = homeState,
                                    greeting = greeting,
                                    defaultSearchHint = searchState.defaultKeyword,
                                    scrollBehavior = homeBehavior,
                                    onOpenSearch = { selectedTab = MainTab.Search.ordinal },
                                    onOpenGuess = { tag -> nav.push(AppRoute.GuessYouLike(tag)) },
                                    onOpenUpdate = { nav.push(AppRoute.Update) },
                                    onOpenPlaylist = { summary ->
                                        nav.push(
                                            AppRoute.PlaylistDetail(
                                                summary.id,
                                                summary.name,
                                                summary.coverUrl,
                                                summary.source,
                                            ),
                                        )
                                    },
                                    onPlaySong = { songs, index ->
                                        graph.playerController.playQueue(songs, index)
                                    },
                                    onSongMore = { actionSong = it },
                                    topInset = topContentInset,
                                    bottomInset = bottomContentInset,
                                )

                                MainTab.Search -> SearchScreen(
                                    state = searchState,
                                    scrollBehavior = searchBehavior,
                                    onOpenPlayer = openPlayer,
                                    onSongMore = { actionSong = it },
                                    topInset = topContentInset,
                                    bottomInset = bottomContentInset,
                                )

                                MainTab.Library -> LibraryScreen(
                                    scrollBehavior = libraryBehavior,
                                    onOpenCollection = { kind: CollectionKind -> nav.push(AppRoute.Collection(kind)) },
                                    onOpenUserPlaylist = { id -> nav.push(AppRoute.UserPlaylistDetail(id)) },
                                    onOpenLocalMusic = { nav.push(AppRoute.LocalMusic) },
                                    onRequestCreatePlaylist = { showCreatePlaylist = true },
                                    topInset = topContentInset,
                                    bottomInset = bottomContentInset,
                                )

                                MainTab.Profile -> ProfileScreen(
                                    nav = nav,
                                    scrollBehavior = profileBehavior,
                                    onOpenLibrary = { selectedTab = MainTab.Library.ordinal },
                                    topInset = topContentInset,
                                    bottomInset = bottomContentInset,
                                )
                            }
                        }
                    }
                }

                // ── 顶部玻璃渐进模糊顶栏（录制层兄弟，杜绝自采样） ──
                MainTopChrome(
                    activeTab = activeTab,
                    greeting = greeting,
                    wide = wide,
                    startInset = safeStart + startInset,
                    endInset = safeEnd,
                    topExtraForTablet = topExtraForTablet,
                    pageBackdrop = pageBackdrop,
                    dialogBackdrop = dialogBackdrop,
                    homeState = homeState,
                    searchState = searchState,
                    currentSource = currentSource,
                    showSourceMenu = showSourceMenu,
                    homeBehavior = homeBehavior,
                    libraryBehavior = libraryBehavior,
                    profileBehavior = profileBehavior,
                    homeMaterial = homeMaterial,
                    searchMaterial = searchMaterial,
                    libraryMaterial = libraryMaterial,
                    profileMaterial = profileMaterial,
                    onOpenSourceMenu = { showSourceMenu = true },
                    onDismissSourceMenu = { showSourceMenu = false },
                    onSwitchSource = { src ->
                        graph.musicRouter.switchSource(src)
                        Toast.makeText(context, "已切换到 ${src.label}", Toast.LENGTH_SHORT).show()
                    },
                    onCreatePlaylist = { showCreatePlaylist = true },
                    onOpenSettings = { nav.push(AppRoute.Settings) },
                )

                // ── 底部悬浮玻璃迷你播放条 + 导航栏（录制层兄弟） ──
                if (wide) {
                    MiniPlayerBar(
                        backdrop = pageBackdrop,
                        onClick = openPlayer,
                        onOpenQueue = { showQueue = true },
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .navigationBarsPadding()
                            .padding(
                                start = safeStart + startInset + 16.dp,
                                end = safeEnd + 16.dp,
                                bottom = 12.dp,
                            ),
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
                } else {
                    Column(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .padding(bottom = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        MiniPlayerBar(
                            backdrop = pageBackdrop,
                            onClick = openPlayer,
                            onOpenQueue = { showQueue = true },
                            modifier = Modifier.padding(horizontal = 14.dp),
                        )
                        BottomBar(
                            items = bottomItems,
                            selectedIndex = selectedTab,
                            onSelect = { selectedTab = it },
                            backdrop = pageBackdrop,
                            height = 56.dp,
                            modifier = Modifier.padding(horizontal = 14.dp),
                        )
                    }
                }
            }

            // ── 全局共享弹层（挂根 Scaffold，盖住底栏、迷你条与顶栏） ──
            QueueSheet(
                show = showQueue,
                backdrop = dialogBackdrop,
                onDismissRequest = { showQueue = false },
            )
            SongActionSheet(
                song = actionSong,
                backdrop = dialogBackdrop,
                isLiked = actionSong?.let { s -> library.liked.any { it.key == s.key } } == true,
                onDismissRequest = { actionSong = null },
                onAddToPlaylist = { addToPlaylistTarget = it },
            )
            AddToPlaylistSheet(
                show = addToPlaylistTarget != null,
                song = addToPlaylistTarget,
                backdrop = dialogBackdrop,
                onDismissRequest = { addToPlaylistTarget = null },
                onRequestCreate = { showCreatePlaylist = true },
                onAdded = { msg ->
                    Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                    addToPlaylistTarget = null
                },
            )
            PlaylistNameDialog(
                show = showCreatePlaylist,
                backdrop = dialogBackdrop,
                title = "新建歌单",
                confirmText = "创建",
                onDismissRequest = { showCreatePlaylist = false },
                onConfirm = { name ->
                    val id = graph.libraryStore.createPlaylist(name)
                    addToPlaylistTarget?.let { graph.libraryStore.addToPlaylist(id, it) }
                    showCreatePlaylist = false
                    addToPlaylistTarget = null
                    Toast.makeText(context, "已创建歌单「$name」", Toast.LENGTH_SHORT).show()
                },
            )
        }
    }
}

@Composable
private fun MainTopChrome(
    activeTab: MainTab,
    greeting: String,
    wide: Boolean,
    startInset: Dp,
    endInset: Dp,
    topExtraForTablet: Dp,
    pageBackdrop: GlassBackdrop,
    dialogBackdrop: GlassBackdrop,
    homeState: HomeState,
    searchState: SearchState,
    currentSource: Source,
    showSourceMenu: Boolean,
    homeBehavior: SharedScrollBehavior,
    libraryBehavior: SharedScrollBehavior,
    profileBehavior: SharedScrollBehavior,
    homeMaterial: com.haooz.nexioui.topbarmaterial.TopBarMaterialState,
    searchMaterial: com.haooz.nexioui.topbarmaterial.TopBarMaterialState,
    libraryMaterial: com.haooz.nexioui.topbarmaterial.TopBarMaterialState,
    profileMaterial: com.haooz.nexioui.topbarmaterial.TopBarMaterialState,
    onOpenSourceMenu: () -> Unit,
    onDismissSourceMenu: () -> Unit,
    onSwitchSource: (Source) -> Unit,
    onCreatePlaylist: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val isDark = NexioTheme.isDark
    val horizontalInsetModifier = Modifier.padding(start = startInset, end = endInset, top = topExtraForTablet)

    when (activeTab) {
        MainTab.Home -> {
            val topAlpha = homeMaterial.alpha().coerceAtLeast(0.72f)
            val shortSource = when (currentSource) {
                Source.Netease -> "网易云"
                Source.Kugou -> "酷狗概念"
                Source.KugouStd -> "酷狗"
                Source.Local -> "本地"
            }
            val dotShape = remember { ContinuousRoundedRectangle(5.dp) }
            val auroraBrush = SuchDesign.accentGradientBrush()
            ProgressiveBlurTopBar(
                backdrop = pageBackdrop,
                height = 96.dp + topExtraForTablet,
                modifier = horizontalInsetModifier,
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(horizontal = if (wide) 22.dp else 18.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    // ChatGPT / Gemini 标志性左上品牌+音源切换液态玻璃胶囊
                    Box {
                        GlassSurface(
                            backdrop = pageBackdrop,
                            cornerRadius = 21.dp,
                            shadowElevation = 8.dp,
                            modifier = Modifier.clickable(
                                role = Role.Button,
                                onClickLabel = "切换音源（当前 ${currentSource.label}）",
                                onClick = onOpenSourceMenu,
                            ),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(9.dp)
                                        .clip(dotShape)
                                        .background(auroraBrush),
                                )
                                Spacer(Modifier.width(8.dp))
                                NexioText(
                                    text = "SuchMusic",
                                    style = NexioTheme.textStyles.headline2.copy(fontWeight = FontWeight.Bold),
                                )
                                Spacer(Modifier.width(7.dp))
                                NexioText(
                                    text = "$shortSource ▾",
                                    style = NexioTheme.textStyles.footnote1.copy(fontWeight = FontWeight.Medium),
                                    color = NexioTheme.colorScheme.primary,
                                )
                            }
                        }
                        OverlayDropdownPopup(
                            entry = DropdownEntry(
                                items = SWITCHABLE_SOURCES.map { src ->
                                    DropdownItem(
                                        text = src.label,
                                        selected = currentSource == src,
                                        onClick = { onSwitchSource(src) },
                                    )
                                },
                            ),
                            show = showSourceMenu,
                            onDismiss = onDismissSourceMenu,
                            onDismissFinished = {},
                            maxHeight = null,
                            dropdownColors = DropdownDefaults.dropdownColors(),
                            renderInRootScaffold = true,
                            liquidGlassBackdrop = dialogBackdrop,
                        )
                    }

                    IconButton(
                        onClick = { homeState.refresh() },
                        enabled = !homeState.refreshing,
                        backdrop = pageBackdrop,
                        icon = NexioIcons.Refresh,
                        contentDescription = "刷新首页",
                        backdropAlpha = topAlpha,
                        shadowAlpha = 0.35f,
                    )
                }
            }
        }

        MainTab.Search -> {
            val selectedSourceIdx = SWITCHABLE_SOURCES.indexOf(currentSource).coerceAtLeast(0)
            ProgressiveBlurTopBar(
                backdrop = pageBackdrop,
                height = 148.dp + topExtraForTablet,
                modifier = horizontalInsetModifier,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(top = 8.dp, bottom = 6.dp),
                ) {
                    val alpha = searchMaterial.alpha()
                    val placeholder = searchState.defaultKeyword?.let { "大家都在搜：$it" } ?: "搜索歌曲、歌手、歌单"
                    SearchBar(
                        modifier = Modifier.fillMaxWidth(),
                        inputField = {
                            InputField(
                                query = searchState.query,
                                onQueryChange = { searchState.onQueryChange(it) },
                                onSearch = { searchState.submit(it) },
                                expanded = false,
                                onExpandedChange = {},
                                label = placeholder,
                                backdrop = pageBackdrop,
                                backdropAlpha = alpha.coerceAtLeast(0.85f),
                                shadowAlpha = alpha.coerceAtLeast(0.35f),
                                isLightTheme = { !isDark },
                            )
                        },
                        expanded = false,
                        onExpandedChange = {},
                        actionIcon = if (searchState.query.isNotEmpty()) NexioIcons.Basic.Close else null,
                        onActionClick = if (searchState.query.isNotEmpty()) ({ searchState.clearSearch() }) else null,
                        backdrop = pageBackdrop,
                        backdropAlpha = alpha.coerceAtLeast(0.85f),
                    )
                    SegmentedControl(
                        options = SOURCE_SHORT_LABELS,
                        selectedIndex = selectedSourceIdx,
                        onSelect = { idx -> SWITCHABLE_SOURCES.getOrNull(idx)?.let(onSwitchSource) },
                        backdrop = pageBackdrop,
                        surfaceAlpha = alpha.coerceAtLeast(0.82f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = if (wide) 20.dp else 16.dp)
                            .padding(top = 6.dp),
                    )
                }
            }
        }

        MainTab.Library -> {
            ProgressiveBlurTopBar(
                backdrop = pageBackdrop,
                modifier = horizontalInsetModifier,
            ) {
                CollapsibleTopAppBar(
                    title = "曲库",
                    largeTitle = "音乐库",
                    titleStartAligned = true,
                    scrollBehavior = libraryBehavior,
                    materialState = libraryMaterial,
                    contentPadding = {},
                    endAction = { backdropAlpha, shadowAlpha ->
                        IconButton(
                            onClick = onCreatePlaylist,
                            backdrop = pageBackdrop,
                            icon = NexioIcons.Add,
                            contentDescription = "新建歌单",
                            backdropAlpha = backdropAlpha,
                            shadowAlpha = shadowAlpha,
                        )
                    },
                )
            }
        }

        MainTab.Profile -> {
            ProgressiveBlurTopBar(
                backdrop = pageBackdrop,
                modifier = horizontalInsetModifier,
            ) {
                CollapsibleTopAppBar(
                    title = "我的",
                    largeTitle = "我的",
                    titleStartAligned = true,
                    scrollBehavior = profileBehavior,
                    materialState = profileMaterial,
                    contentPadding = {},
                    endAction = { backdropAlpha, shadowAlpha ->
                        IconButton(
                            onClick = onOpenSettings,
                            backdrop = pageBackdrop,
                            icon = NexioIcons.Settings,
                            contentDescription = "设置",
                            backdropAlpha = backdropAlpha,
                            shadowAlpha = shadowAlpha,
                        )
                    },
                )
            }
        }
    }
}
