package com.suchmusic.compose.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration

/** 宽度档位：<600 手机 / 600..839 大屏手机或竖屏平板 / ≥840 平板与横屏分栏。 */
enum class WidthClass { Compact, Medium, Expanded }

@Composable
fun rememberWidthClass(): WidthClass {
    val widthDp = LocalConfiguration.current.screenWidthDp
    return remember(widthDp) {
        when {
            widthDp >= 840 -> WidthClass.Expanded
            widthDp >= 600 -> WidthClass.Medium
            else -> WidthClass.Compact
        }
    }
}
