package com.suchmusic.compose.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import com.haooz.nexioui.tabletnav.TabletNavItem
import com.haooz.nexioui.tabletnav.TabletNavState
import com.haooz.nexioui.tabletnav.TabletNavigation
import com.haooz.softglass.backdrop.GlassBackdrop
import com.suchmusic.compose.ui.theme.rememberScreenCornerRadii

/**
 * 平板侧栏（`TabletNavigation` 封装，宽 ≥ 840dp 时替代底部导航）。
 *
 * `screenCornerRadiusPx` 传 [rememberScreenCornerRadii] 的值——传 0 侧栏贴边圆角对不上（AGENT §12.2）。
 */
@Composable
fun AppSideNav(
    items: List<TabletNavItem>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    backdrop: GlassBackdrop,
    modifier: Modifier = Modifier,
) {
    val navState = remember { TabletNavState(expanded = true, topBarMode = false) }
    val radii = rememberScreenCornerRadii()

    TabletNavigation(
        items = items,
        selectedIndex = selectedIndex,
        onSelect = onSelect,
        backdrop = backdrop,
        state = navState,
        modifier = modifier,
        screenCornerRadiusPx = radii.maxRadius,
        navigationLabel = "主导航",
    )
}
