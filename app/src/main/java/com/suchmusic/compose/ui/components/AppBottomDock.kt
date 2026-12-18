package com.suchmusic.compose.ui.components

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.haooz.nexioui.bottombar.BottomBar
import com.haooz.nexioui.bottombar.BottomBarItem
import com.haooz.softglass.backdrop.GlassBackdrop

/**
 * 手机底部导航（`BottomBar` 封装）。
 *
 * 只做「贴底 + 系统栏避让」，不做页面切换——页签切换由调用方改 `selectedIndex`。
 */
@Composable
fun AppBottomDock(
    items: List<BottomBarItem>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    backdrop: GlassBackdrop,
    modifier: Modifier = Modifier,
) {
    BottomBar(
        items = items,
        selectedIndex = selectedIndex,
        onSelect = onSelect,
        backdrop = backdrop,
        modifier = modifier.fillMaxWidth().navigationBarsPadding(),
    )
}
