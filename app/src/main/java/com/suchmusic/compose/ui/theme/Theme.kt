package com.suchmusic.compose.ui.theme

import android.app.Activity
import android.app.WallpaperManager
import android.content.Context
import android.os.Build
import android.view.WindowManager
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import com.haooz.nexioui.material.NexioMaterial
import com.haooz.nexioui.material.NexioMaterialLevel
import com.haooz.nexioui.theme.NexioDarkColorScheme
import com.haooz.nexioui.theme.NexioLightColorScheme
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.nexioui.window.ScreenCornerRadiiPx
import com.suchmusic.compose.AppGraph
import com.suchmusic.compose.data.store.AppSettings
import com.suchmusic.compose.data.store.MaterialLevel
import com.suchmusic.compose.data.store.ThemeMode
import kotlin.math.max
import kotlin.math.min

/** 全局依赖容器（只在 UI 层读取）。 */
val LocalGraph = staticCompositionLocalOf<AppGraph> { error("LocalGraph 未提供") }

/** 是否启用动态背景光晕（由主题统一下发）。 */
val LocalDynamicBackground = staticCompositionLocalOf { true }

/**
 * 应用主题：NexioTheme（语义色板 + 交互指示 + 弹簧回弹）包装。
 *
 * - 深浅模式：跟随系统 / 浅色 / 深色
 * - 动态取色：读取系统壁纸主色派生强调色，并保证对比度
 * - 材质档位：写入全局 [NexioMaterial.level]
 * - 状态栏 / 导航栏图标明暗与主题同步
 */
@Composable
fun SuchMusicTheme(settings: AppSettings, content: @Composable () -> Unit) {
    val dark = when (settings.themeMode) {
        ThemeMode.System -> isSystemInDarkTheme()
        ThemeMode.Light -> false
        ThemeMode.Dark -> true
    }
    val base = if (dark) NexioDarkColorScheme else NexioLightColorScheme
    val seed = rememberDynamicSeed(settings.dynamicColor)
    val scheme = remember(base, seed, dark) {
        if (seed != null) deriveScheme(base, seed, dark) else base
    }

    val materialLevel = when (settings.materialLevel) {
        MaterialLevel.Soft -> NexioMaterialLevel.Soft
        MaterialLevel.Liquid -> NexioMaterialLevel.Liquid
        MaterialLevel.Frosted -> NexioMaterialLevel.Frosted
        MaterialLevel.None -> NexioMaterialLevel.None
    }

    SideEffect {
        if (NexioMaterial.level != materialLevel) NexioMaterial.level = materialLevel
    }

    NexioTheme(
        isDark = dark,
        colorScheme = scheme,
        isDynamicColor = settings.dynamicColor,
    ) {
        SystemBarsAppearanceEffect(dark)
        CompositionLocalProvider(LocalDynamicBackground provides settings.dynamicBackground) {
            content()
        }
    }
}

/** 状态栏 / 导航栏图标颜色跟随主题，避免深色底黑图标看不清。 */
@Composable
private fun SystemBarsAppearanceEffect(dark: Boolean) {
    val view = LocalView.current
    if (view.isInEditMode) return
    SideEffect {
        val window = (view.context as? Activity)?.window ?: return@SideEffect
        val controller = WindowCompat.getInsetsController(window, view)
        controller.isAppearanceLightStatusBars = !dark
        controller.isAppearanceLightNavigationBars = !dark
    }
}

/** 读取系统壁纸主色作为动态取色的种子（Android 8.1+）。 */
@Composable
private fun rememberDynamicSeed(enabled: Boolean): Color? {
    if (!enabled) return null
    val context = LocalContext.current
    return remember(enabled) { readWallpaperSeed(context) }
}

private fun readWallpaperSeed(context: Context): Color? {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O_MR1) return null
    return try {
        val manager = WallpaperManager.getInstance(context)
        val colors = manager.getWallpaperColors(WallpaperManager.FLAG_SYSTEM)
        val primary = colors?.primaryColor ?: colors?.secondaryColor ?: colors?.tertiaryColor
        if (primary == null) null else Color(primary.toArgb())
    } catch (e: Exception) {
        null
    }
}

/**
 * 以 [seed] 重算强调色组，其余槽位沿用 [base]（纯函数，可单测）。
 *
 * - 深色底把种子提亮、浅色底略压暗，避免刺眼或发闷
 * - 只改 primary / primaryContainer / secondary 与三个 surfaceContainer 的轻微染色
 * - `on*` 颜色按 WCAG 对比度从黑白中选更清楚的那个
 */
fun deriveScheme(base: com.haooz.nexioui.theme.NexioColorScheme, seed: Color, isDark: Boolean): com.haooz.nexioui.theme.NexioColorScheme {
    val primary = if (isDark) lerp(seed, Color.White, 0.28f) else lerp(seed, Color.Black, 0.08f)
    val onPrimary = bestOnColor(primary)
    val primaryContainer = lerp(base.primaryContainer, primary, if (isDark) 0.38f else 0.22f)
    val onPrimaryContainer = bestOnColor(primaryContainer)
    val secondary = lerp(base.secondary, primary, 0.55f)
    val onSecondary = bestOnColor(secondary)

    return base.copy(
        primary = primary,
        onPrimary = onPrimary,
        primaryContainer = primaryContainer,
        onPrimaryContainer = onPrimaryContainer,
        secondary = secondary,
        onSecondary = onSecondary,
        surfaceContainer = lerp(base.surfaceContainer, seed, TINT),
        surfaceContainerHigh = lerp(base.surfaceContainerHigh, seed, TINT),
        surfaceContainerHighest = lerp(base.surfaceContainerHighest, seed, TINT),
    )
}

/** 与黑白两色中对比度更高的一档。 */
fun bestOnColor(background: Color): Color =
    if (contrastRatio(background, Color.Black) >= contrastRatio(background, Color.White)) Color.Black else Color.White

/** WCAG 相对对比度。 */
fun contrastRatio(a: Color, b: Color): Float {
    val la = a.luminance()
    val lb = b.luminance()
    val lighter = max(la, lb)
    val darker = min(la, lb)
    return (lighter + 0.05f) / (darker + 0.05f)
}

private const val TINT = 0.05f

/**
 * 屏幕物理圆角：Android 12+ 读取真实圆角，读不到或低版本给保守值。
 * 转场中栈顶页面按它裁切圆角，不能传 `Zero`。
 */
@Composable
fun rememberScreenCornerRadii(): ScreenCornerRadiiPx {
    val view = LocalView.current
    val density = LocalDensity.current
    val fallbackPx = with(density) { 40.dp.toPx() }
    return remember(view, fallbackPx) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            runCatching {
                val wm = view.context.getSystemService(WindowManager::class.java)
                val insets = wm.currentWindowMetrics.windowInsets
                val tl = insets.getRoundedCorner(android.view.RoundedCorner.POSITION_TOP_LEFT)?.radius ?: 0
                val tr = insets.getRoundedCorner(android.view.RoundedCorner.POSITION_TOP_RIGHT)?.radius ?: 0
                val br = insets.getRoundedCorner(android.view.RoundedCorner.POSITION_BOTTOM_RIGHT)?.radius ?: 0
                val bl = insets.getRoundedCorner(android.view.RoundedCorner.POSITION_BOTTOM_LEFT)?.radius ?: 0
                if (tl > 0 || tr > 0 || br > 0 || bl > 0) {
                    ScreenCornerRadiiPx(
                        topLeft = tl.toFloat(),
                        topRight = tr.toFloat(),
                        bottomRight = br.toFloat(),
                        bottomLeft = bl.toFloat(),
                    )
                } else {
                    ScreenCornerRadiiPx.uniform(fallbackPx)
                }
            }.getOrElse { ScreenCornerRadiiPx.uniform(fallbackPx) }
        } else {
            ScreenCornerRadiiPx.uniform(fallbackPx)
        }
    }
}

/** 断点：<840 用底部导航，≥840 用侧栏导航。 */
@Composable
fun isWideLayout(): Boolean {
    val widthDp = androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp
    return widthDp >= 840
}
