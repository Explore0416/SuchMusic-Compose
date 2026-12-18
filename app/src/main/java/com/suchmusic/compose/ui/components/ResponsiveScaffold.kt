package com.suchmusic.compose.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.haooz.nexioui.bottombar.BottomBarItem
import com.haooz.nexioui.icon.NexioIcons
import com.haooz.nexioui.icon.extended.Contacts
import com.haooz.nexioui.icon.extended.Home
import com.haooz.nexioui.icon.extended.Playlist
import com.haooz.nexioui.icon.extended.Search
import com.haooz.nexioui.scaffold.Scaffold
import com.haooz.nexioui.tabletnav.TabletNavItem
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.softglass.backdrop.backdrops.layerBackdrop
import com.haooz.softglass.backdrop.backdrops.rememberLayerBackdrop
import com.suchmusic.compose.ui.theme.WidthClass
import com.suchmusic.compose.ui.theme.rememberWidthClass

/** 主壳的四个页签（PRD §5：4 槽，不设凸起按钮）。 */
enum class MainTab(val label: String, val icon: ImageVector) {
    Home("首页", NexioIcons.Home),
    Search("搜索", NexioIcons.Search),
    Library("音乐库", NexioIcons.Playlist),
    Profile("我的", NexioIcons.Contacts),
}

/** 手机形态下内容底部要给「迷你条 + 底部导航」让出的高度（两个悬浮层都盖在内容上）。 */
private val CompactBottomInset = 148.dp

/** 平板形态只有迷你条悬浮，留得少一点。 */
private val ExpandedBottomInset = 92.dp

/**
 * 主壳响应式骨架（ARCH §9.2 / §9.3）：
 *
 * - `< 840dp`：`Scaffold`（录制层）+ 底部悬浮列（迷你条 / 底部导航）作为**兄弟**
 * - `≥ 840dp`：`TabletNavigation` 侧栏 + 内容区（内容区里迷你条与 `Scaffold` 同级）
 *
 * 玻璃铁律：`layerBackdrop` 录制层与玻璃节点必须是兄弟 → 悬浮层**不能**放进 `Scaffold` 的 `bottomBar`。
 *
 * @param content 页面内容；参数依次是 Scaffold 的内边距、底部悬浮层需要额外让出的高度
 */
@Composable
fun ResponsiveScaffold(
    tabs: List<MainTab>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    onOpenPlayer: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable (PaddingValues, Dp) -> Unit,
) {
    val pageBackdrop = rememberLayerBackdrop()
    val expanded = rememberWidthClass() == WidthClass.Expanded

    val bottomItems = remember(tabs) {
        tabs.map { BottomBarItem(icon = it.icon, label = it.label) }
    }
    val sideItems = remember(tabs) {
        tabs.map { TabletNavItem(icon = it.icon, label = it.label, inTopBar = true) }
    }

    CompositionLocalProvider(LocalPageBackdrop provides pageBackdrop) {
        Box(modifier.fillMaxSize()) {
            if (expanded) {
                Row(Modifier.fillMaxSize()) {
                    AppSideNav(
                        items = sideItems,
                        selectedIndex = selectedIndex,
                        onSelect = onSelect,
                        backdrop = pageBackdrop,
                    )
                    Box(Modifier.weight(1f).fillMaxHeight()) {
                        Scaffold(
                            modifier = Modifier.fillMaxSize().layerBackdrop(pageBackdrop),
                            containerColor = NexioTheme.colorScheme.background,
                        ) { padding ->
                            content(padding, ExpandedBottomInset)
                        }
                        MiniPlayerBar(
                            backdrop = pageBackdrop,
                            onClick = onOpenPlayer,
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .padding(horizontal = 16.dp, vertical = 10.dp),
                        )
                    }
                }
            } else {
                Scaffold(
                    modifier = Modifier.fillMaxSize().layerBackdrop(pageBackdrop),
                    containerColor = NexioTheme.colorScheme.background,
                ) { padding ->
                    content(padding, CompactBottomInset)
                }
                Column(
                    modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth(),
                ) {
                    MiniPlayerBar(
                        backdrop = pageBackdrop,
                        onClick = onOpenPlayer,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 2.dp),
                    )
                    AppBottomDock(
                        items = bottomItems,
                        selectedIndex = selectedIndex,
                        onSelect = onSelect,
                        backdrop = pageBackdrop,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    )
                }
            }
        }
    }
}
