package com.suchmusic.compose.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.haooz.nexioui.material.NexioMaterial
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.softglass.backdrop.GlassBackdrop
import com.haooz.softglass.backdrop.GlassEffectScope
import com.haooz.softglass.backdrop.drawBackdrop
import com.haooz.softglass.backdrop.effects.blur
import com.haooz.softglass.shape.ContinuousRoundedRectangle
import com.haooz.softglass.shape.continuousSurface

/**
 * 悬浮玻璃条（迷你播放条 / 播放页底部四入口）。
 *
 * NexioUI 没有暴露「通用玻璃容器」，这里用 SoftGlass 的最小事例拼一个：
 * - 底色走语义 token（材质关闭时还看得见底）
 * - 模糊半径从 `NexioMaterial` 取，**不写死**
 * - 形状用 G2 `ContinuousRoundedRectangle`
 *
 * 调用方必须传页面级 `backdrop`，且本节点要是录制层的**兄弟**（ARCH §9.2 第 2 条）。
 */
@Composable
fun GlassBar(
    backdrop: GlassBackdrop,
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 20.dp,
    content: @Composable BoxScope.() -> Unit,
) {
    val blurRadiusDp = NexioMaterial.glassBlurDp()
    val effectsEnabled = NexioMaterial.glassEffectsEnabled()
    // lambda 走引用比较，必须 remember 包住（AGENT §2.5.2）
    val shapeProvider: () -> Shape = remember(cornerRadius) {
        { ContinuousRoundedRectangle(cornerRadius) }
    }
    val effects: GlassEffectScope.() -> Unit = remember(blurRadiusDp, effectsEnabled) {
        {
            if (effectsEnabled) {
                blur(blurRadiusDp.dp.toPx(), TileMode.Mirror)
            }
        }
    }

    Box(
        modifier = modifier
            .continuousSurface(
                color = NexioTheme.colorScheme.surfaceContainerHigh,
                cornerRadius = cornerRadius,
            )
            .drawBackdrop(
                backdrop = backdrop,
                shape = shapeProvider,
                effects = effects,
            ),
        content = content,
    )
}
