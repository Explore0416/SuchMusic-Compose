package com.suchmusic.compose.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.haooz.nexioui.window.ScreenCornerRadiiPx
import com.haooz.nexioui.window.isTabletWidth

/**
 * 屏幕物理圆角。
 *
 * NexioUI 没有读真实屏幕圆角的 Android 实现，这里给保守常量（手机 40dp / 平板 24dp）。
 * 关键是不能让调用点传 [ScreenCornerRadiiPx.Zero]（转场中栈顶会露直角，ARCH R12）。
 */
@Composable
fun rememberScreenCornerRadii(): ScreenCornerRadiiPx {
    val tablet = isTabletWidth()
    val density = LocalDensity.current
    return remember(tablet, density) {
        val radius = if (tablet) TABLET_CORNER else PHONE_CORNER
        ScreenCornerRadiiPx.uniform(with(density) { radius.toPx() })
    }
}

/** 手机物理圆角估算值（保守，小于主流机型的实际圆角） */
private val PHONE_CORNER = 40.dp

/** 平板/横屏的估算值 */
private val TABLET_CORNER = 24.dp
