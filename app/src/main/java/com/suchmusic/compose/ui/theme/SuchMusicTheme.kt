package com.suchmusic.compose.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import com.haooz.nexioui.material.NexioMaterial
import com.haooz.nexioui.theme.NexioDarkColorScheme
import com.haooz.nexioui.theme.NexioLightColorScheme
import com.haooz.nexioui.theme.NexioTheme
import com.suchmusic.compose.settings.AppSettings
import com.suchmusic.compose.settings.ThemeMode

/**
 * 全应用主题：NexioTheme 包装 + 材质档位写入。
 *
 * 材质档位是全局单例（内部 `mutableStateOf`），写入即触发重组/重绘，所以放 SideEffect。
 */
@Composable
fun SuchMusicTheme(settings: AppSettings, content: @Composable () -> Unit) {
    val dark = when (settings.themeMode) {
        ThemeMode.System -> isSystemInDarkTheme()
        ThemeMode.Light -> false
        ThemeMode.Dark -> true
    }
    val base = if (dark) NexioDarkColorScheme else NexioLightColorScheme
    val seed = rememberDynamicSeed(enabled = settings.dynamicColor)
    val scheme = remember(base, seed, dark) {
        if (seed != null) deriveScheme(base, seed, dark) else base
    }

    SideEffect {
        if (NexioMaterial.level != settings.materialLevel) {
            NexioMaterial.level = settings.materialLevel
        }
    }

    NexioTheme(
        isDark = dark,
        colorScheme = scheme,
        isDynamicColor = settings.dynamicColor,
        content = content,
    )
}
