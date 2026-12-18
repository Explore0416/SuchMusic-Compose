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
 * 通用悬浮玻璃面板（迷你播放条 / 播放页底部操作条 / 自定义浮层）。
 *
 * 约束：调用方传入的 [backdrop] 必须来自**本节点之外的录制层**，
 * 本节点与被采样的内容互为兄弟，否则会采到自己变成糊团。
 * 模糊半径与效果开关全部来自 [NexioMaterial]，不写死数值。
 */
@Composable
fun GlassSurface(
    backdrop: GlassBackdrop,
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 24.dp,
    content: @Composable BoxScope.() -> Unit,
) {
    val blurRadiusDp = NexioMaterial.glassBlurDp()
    val effectsEnabled = NexioMaterial.glassEffectsEnabled()
    // lambda 走引用比较，必须 remember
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
