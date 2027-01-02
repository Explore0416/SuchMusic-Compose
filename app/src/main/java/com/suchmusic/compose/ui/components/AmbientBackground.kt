package com.suchmusic.compose.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import com.haooz.nexioui.navstack.LocalContentFrozen
import com.haooz.nexioui.navstack.LocalPageVisible
import com.haooz.nexioui.theme.NexioTheme
import com.suchmusic.compose.ui.theme.LocalDynamicBackground
import com.suchmusic.compose.ui.theme.SuchDesign

/**
 * Gemini 风格明亮极光大气画布：
 * - 浅色模式：清透日光瓷白底 + 晴空电光蓝 / 兰花紫 / 珊瑚粉三点轻盈弥散光晕，明亮通透不发灰
 * - 深色模式：星夜黑曜底 + 宝石蓝 / 靛紫 / 霓虹青通透光斑，给液态玻璃顶栏与底栏提供高质感折射基底
 * - 支持封面主色平滑过渡，同时遵守 `LocalPageVisible` / `LocalContentFrozen` 零空转约束
 */
@Composable
fun AmbientBackground(
    modifier: Modifier = Modifier,
    accent: Color? = null,
    intensity: Float = 1f,
) {
    val scheme = NexioTheme.colorScheme
    val enabled = LocalDynamicBackground.current
    val visible = LocalPageVisible.current
    val frozen = LocalContentFrozen.current
    val dark = NexioTheme.isDark
    val base = scheme.background

    val primaryTarget = accent ?: if (dark) SuchDesign.BlueDark else SuchDesign.BlueLight
    val primary by animateColorAsState(
        targetValue = primaryTarget,
        animationSpec = tween(durationMillis = if (frozen) 0 else 480),
        label = "ambientAuroraPrimary",
    )
    val violet = if (dark) SuchDesign.VioletDark else SuchDesign.VioletLight
    val pink = if (dark) SuchDesign.PinkDark else SuchDesign.PinkLight
    val cyan = if (dark) SuchDesign.CyanDark else SuchDesign.CyanLight

    Canvas(modifier = modifier.fillMaxSize()) {
        drawRect(color = base)
        if (!enabled || !visible) return@Canvas
        val scale = intensity.coerceIn(0.4f, 1.8f)

        // 左上：明亮天蓝主光晕
        drawGlow(
            color = primary,
            alpha = ((if (dark) 0.24f else 0.16f) * scale).coerceAtMost(0.45f),
            center = Offset(size.width * 0.08f, size.height * 0.06f),
            radius = size.maxDimension * 0.68f,
        )
        // 右上：兰花紫 / 霓虹粉交织极光（Gemini 标志性高光）
        drawGlow(
            color = if (accent != null) accent else pink,
            alpha = ((if (dark) 0.18f else 0.13f) * scale).coerceAtMost(0.36f),
            center = Offset(size.width * 0.96f, size.height * 0.18f),
            radius = size.maxDimension * 0.56f,
        )
        // 中右：清透靛紫过渡
        drawGlow(
            color = violet,
            alpha = ((if (dark) 0.14f else 0.09f) * scale).coerceAtMost(0.28f),
            center = Offset(size.width * 0.72f, size.height * 0.42f),
            radius = size.maxDimension * 0.50f,
        )
        // 底部：轻盈晴空青光晕，让底部液态玻璃导航栏和迷你条折射出鲜活光感
        drawGlow(
            color = cyan,
            alpha = ((if (dark) 0.16f else 0.11f) * scale).coerceAtMost(0.30f),
            center = Offset(size.width * 0.35f, size.height * 0.96f),
            radius = size.maxDimension * 0.62f,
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
