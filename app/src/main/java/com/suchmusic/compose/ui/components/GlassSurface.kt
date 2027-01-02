package com.suchmusic.compose.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import com.haooz.nexioui.material.NexioMaterial
import com.haooz.nexioui.material.NexioMaterialLevel
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.softglass.backdrop.GlassBackdrop
import com.haooz.softglass.backdrop.GlassEffectScope
import com.haooz.softglass.backdrop.drawBackdrop
import com.haooz.softglass.backdrop.effects.blur
import com.haooz.softglass.backdrop.effects.runtimeShaderEffect
import com.haooz.softglass.backdrop.shadow.glassShadow
import com.haooz.softglass.glass.BrightTone
import com.haooz.softglass.glass.SOFT_GLASS_LIVE_SHADER
import com.haooz.softglass.glass.ThemeFill
import com.haooz.softglass.glass.applySoftGlass
import com.haooz.softglass.shape.ContinuousRoundedRectangle
import com.haooz.softglass.shape.continuousBorder
import com.haooz.softglass.shape.continuousSurface

private const val PANEL_GLASS_KEY = "SuchMusicSoftGlassPanel"

/**
 * NexioUI 0.2.5 旗舰级悬浮液态玻璃面板（用于悬浮迷你播放条、播放页操作胶囊等）。
 *
 * - Soft / Liquid 档：SoftGlass 实时折射 + 方向高光着色器 + 柔和外投影 + G2 连续圆角
 * - Frosted 档：清透磨砂（关折射/边光，保留高质量模糊）
 * - None 档：跳过采样与着色器，退化为高对比语义实色面板，零额外 GPU 开销
 *
 * 约束：调用方传入的 [backdrop] 必须来自**本节点之外的录制层**；面板内部按钮应使用 `FlatIconButton`，避免玻璃叠玻璃。
 */
@Composable
fun GlassSurface(
    backdrop: GlassBackdrop,
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 26.dp,
    shadowElevation: Dp = 12.dp,
    content: @Composable BoxScope.() -> Unit,
) {
    val isDark = NexioTheme.isDark
    val level = NexioMaterial.level
    val blurRadiusDp = NexioMaterial.glassPanelBlurDp()
    val effectsEnabled = NexioMaterial.glassEffectsEnabled()
    val shape: Shape = remember(cornerRadius) { ContinuousRoundedRectangle(cornerRadius) }
    val shapeProvider: () -> Shape = remember(shape) { { shape } }

    if (level == NexioMaterialLevel.None) {
        val rimColor = NexioTheme.colorScheme.outline.copy(alpha = if (isDark) 0.22f else 0.14f)
        Box(
            modifier = modifier
                .continuousSurface(
                    color = NexioTheme.colorScheme.surfaceContainerHigh,
                    cornerRadius = cornerRadius,
                )
                .continuousBorder(0.8.dp, rimColor, cornerRadius),
            content = content,
        )
        return
    }

    val glassStyle = NexioMaterial.chromeGlassStyle(
        isDark = isDark,
        fill = ThemeFill,
        tone = BrightTone,
    )
    val surfaceTint = when (level) {
        NexioMaterialLevel.Liquid -> if (isDark) Color(0xFF1F2126).copy(alpha = 0.44f) else Color.White.copy(alpha = 0.56f)
        NexioMaterialLevel.Soft -> if (isDark) Color(0xFF1E2025).copy(alpha = 0.58f) else Color.White.copy(alpha = 0.72f)
        NexioMaterialLevel.Frosted -> NexioTheme.colorScheme.surfaceContainerHigh.copy(alpha = if (isDark) 0.80f else 0.86f)
        NexioMaterialLevel.None -> NexioTheme.colorScheme.surfaceContainerHigh
    }
    val borderColor = if (isDark) {
        Color.White.copy(alpha = if (level == NexioMaterialLevel.Liquid) 0.18f else 0.11f)
    } else {
        Color.White.copy(alpha = if (level == NexioMaterialLevel.Liquid) 0.72f else 0.55f)
    }
    val shadowColor = Color.Black.copy(alpha = if (isDark) 0.34f else 0.11f)

    // drawBackdrop 按引用比较 lambda，必须用 remember 稳住引用避免逐帧重建 shader 链
    val effects: GlassEffectScope.() -> Unit = remember(blurRadiusDp, effectsEnabled, glassStyle) {
        {
            if (effectsEnabled) {
                blur(blurRadiusDp.dp.toPx())
                if (glassStyle.refractionScale > 0f || glassStyle.edgeHighlight) {
                    runtimeShaderEffect(
                        key = PANEL_GLASS_KEY,
                        shaderString = SOFT_GLASS_LIVE_SHADER,
                        uniformShaderName = "content",
                    ) {
                        applySoftGlass(
                            style = glassStyle,
                            width = size.width,
                            height = size.height,
                        )
                    }
                }
            }
        }
    }
    val onDrawSurface: DrawScope.() -> Unit = remember(surfaceTint) {
        { drawRect(surfaceTint) }
    }

    Box(
        modifier = modifier
            .glassShadow(
                binding = null,
                glassShape = shapeProvider,
                radius = shadowElevation,
                color = shadowColor,
                offset = DpOffset(0.dp, 4.dp),
                padding = 20.dp,
            )
            .drawBackdrop(
                backdrop = backdrop,
                shape = shapeProvider,
                effects = effects,
                onDrawSurface = onDrawSurface,
            )
            .continuousBorder(0.75.dp, borderColor, cornerRadius),
        content = content,
    )
}
