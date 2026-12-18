package com.suchmusic.compose.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import com.haooz.nexioui.theme.NexioTheme
import com.suchmusic.compose.ui.theme.LocalDynamicBackground

/**
 * 环境背景：语义底色 + 用主题 primary / tertiaryContainer 调出的柔和光晕。
 *
 * 只能放在页面录制层（`layerBackdrop`）**内部**，这样悬浮玻璃才能采样到它。
 * 关闭「动态背景」时只保留语义底色（由主题开关控制）。
 */
@Composable
fun AmbientBackground(
    modifier: Modifier = Modifier,
    accent: Color? = null,
) {
    val scheme = NexioTheme.colorScheme
    val enabled = LocalDynamicBackground.current
    val base = scheme.background
    val primary = accent ?: scheme.primary
    val tertiary = accent ?: scheme.tertiaryContainer
    val secondary = scheme.secondary

    val dark = NexioTheme.isDark
    Canvas(modifier = modifier.fillMaxSize()) {
        drawRect(color = base)
        if (!enabled) return@Canvas
        val alphaBoost = if (dark) 1.25f else 1f
        drawGlow(
            color = primary,
            alpha = 0.20f * alphaBoost,
            center = Offset(size.width * 0.08f, size.height * 0.06f),
            radius = size.maxDimension * 0.72f,
        )
        drawGlow(
            color = tertiary,
            alpha = 0.16f * alphaBoost,
            center = Offset(size.width * 0.96f, size.height * 0.30f),
            radius = size.maxDimension * 0.62f,
        )
        drawGlow(
            color = secondary,
            alpha = 0.12f * alphaBoost,
            center = Offset(size.width * 0.55f, size.height * 0.98f),
            radius = size.maxDimension * 0.78f,
        )
    }
}

private fun DrawScope.drawGlow(color: Color, alpha: Float, center: Offset, radius: Float) {
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(color.copy(alpha = alpha), color.copy(alpha = 0f)),
            center = center,
            radius = radius,
        ),
        radius = radius,
        center = center,
    )
}
