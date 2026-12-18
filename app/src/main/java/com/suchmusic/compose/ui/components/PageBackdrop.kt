package com.suchmusic.compose.ui.components

import androidx.compose.runtime.staticCompositionLocalOf
import com.haooz.softglass.backdrop.GlassBackdrop

/**
 * 页面级采样层，由页面骨架下发（[ResponsiveScaffold] / [PageScaffold]）。
 *
 * 页面里的玻璃控件（搜索栏、图标按钮、底部弹层）都读它，**不要**自己再 `rememberLayerBackdrop()`，
 * 否则会出现「每个控件各自采样、模糊口径不一致」（ARCH §13.3 #5）。
 */
val LocalPageBackdrop = staticCompositionLocalOf<GlassBackdrop> {
    error("LocalPageBackdrop 未提供：页面必须由 ResponsiveScaffold / PageScaffold 承载")
}
