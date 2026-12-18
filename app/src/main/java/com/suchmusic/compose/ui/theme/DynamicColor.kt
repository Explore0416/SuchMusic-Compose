package com.suchmusic.compose.ui.theme

import android.app.WallpaperManager
import android.content.Context
import android.os.Build
import android.util.Log
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import com.haooz.nexioui.theme.NexioColorScheme
import kotlin.math.max
import kotlin.math.min

/**
 * 动态取色：把系统壁纸主色变成强调色组。
 *
 * - API 27 以下没有 `getWallpaperColors`，返回 null → 退化为静态色板（PRD 默认假设 A2）
 * - 只改强调色相关槽位与容器轻微染色，其余保持 base，保证对比度与深浅色一致
 */
@Composable
fun rememberDynamicSeed(enabled: Boolean): Color? {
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
        Log.w(TAG, "read wallpaper color failed", e)
        null
    }
}

/**
 * 纯函数：以 [seed] 重算强调色组，其余槽位沿用 [base]。
 *
 * 只改 `primary` / `onPrimary` / `primaryContainer` / `onPrimaryContainer` /
 * `secondary` / `onSecondary` 与 `surfaceContainer*` 的轻微染色。
 */
fun deriveScheme(base: NexioColorScheme, seed: Color, isDark: Boolean): NexioColorScheme {
    val primary = if (isDark) {
        // 深色底上强调色要提亮，否则在暗背景上发闷
        lerp(seed, Color.White, 0.28f)
    } else {
        // 浅色底上压一点饱和度，避免刺眼
        lerp(seed, Color.Black, 0.08f)
    }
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

/** 与黑白两色中对比度更高的一档（数学上保证 ≥ 4.5）。 */
fun bestOnColor(background: Color): Color =
    if (contrastRatio(background, Color.Black) >= contrastRatio(background, Color.White)) {
        Color.Black
    } else {
        Color.White
    }

/** WCAG 相对对比度。 */
fun contrastRatio(a: Color, b: Color): Float {
    val la = a.luminance()
    val lb = b.luminance()
    val lighter = max(la, lb)
    val darker = min(la, lb)
    return (lighter + 0.05f) / (darker + 0.05f)
}

/** 容器染色的比例（很轻，不破坏语义色） */
private const val TINT = 0.05f
private const val TAG = "SuchMusic"
