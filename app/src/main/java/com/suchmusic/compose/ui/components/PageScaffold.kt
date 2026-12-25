package com.suchmusic.compose.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.haooz.nexioui.icon.NexioIcons
import com.haooz.nexioui.icon.extended.ChevronBackward
import com.haooz.nexioui.iconbutton.IconButton
import com.haooz.nexioui.scaffold.Scaffold
import com.haooz.nexioui.topappbar.CollapsibleTopAppBar
import com.haooz.nexioui.topappbar.SharedScrollBehavior
import com.haooz.nexioui.topappbar.rememberSharedScrollBehavior
import com.haooz.nexioui.topappbar.topBarContentTopPadding
import com.haooz.softglass.backdrop.GlassBackdrop
import com.haooz.softglass.backdrop.backdrops.layerBackdrop
import com.haooz.softglass.backdrop.backdrops.rememberLayerBackdrop

/** 页面级采样层（由 PageScaffold / 壳层下发），页面里的弹层用 `overlayDialogBackdrop` 复用。 */
val LocalPageBackdrop = staticCompositionLocalOf<GlassBackdrop> {
    error("LocalPageBackdrop 未提供：页面必须由 PageScaffold 或主壳承载")
}

/**
 * 二级页骨架：
 * - 录制层（`layerBackdrop(alwaysRecord = true)`）只画环境背景 + 页面内容
 * - 玻璃顶栏 / 返回按钮 / 右侧动作与录制层互为**兄弟**，在录制层之上绘制
 *   （NexioUI 铁律：玻璃节点不能画在它采样的子树里，否则会采到自己）
 *
 * 用法三件套：
 * 1. `LazyColumn(state = listState, modifier = Modifier.fillMaxSize().scrollEdge(listState, behavior))`
 * 2. `contentPadding = pads`（已含顶栏大标题占位、系统栏与底部安全区）
 * 3. 顶栏右侧动作走 `endAction` 回调，并把两个 alpha 透传给按钮
 */
@Composable
fun PageScaffold(
    title: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    endAction: (@Composable (backdropAlpha: Float, shadowAlpha: Float) -> Unit)? = null,
    content: @Composable (behavior: SharedScrollBehavior, pads: PaddingValues) -> Unit,
) {
    val pageBackdrop = rememberLayerBackdrop()
    val behavior = rememberSharedScrollBehavior()
    val topInset = topBarContentTopPadding(behavior)

    CompositionLocalProvider(LocalPageBackdrop provides pageBackdrop) {
        Box(modifier = modifier.fillMaxSize()) {
            // 录制层：环境背景 + 内容（与玻璃顶栏互不嵌套）
            Box(modifier = Modifier.fillMaxSize().layerBackdrop(pageBackdrop, alwaysRecord = true)) {
                AmbientBackground(modifier = Modifier.fillMaxSize())
                Scaffold(containerColor = Color.Transparent) { padding ->
                    content(
                        behavior,
                        PaddingValues(
                            top = topInset,
                            bottom = padding.calculateBottomPadding() + 28.dp,
                        ),
                    )
                }
            }

            // 玻璃顶栏：覆盖在录制层之上
            CollapsibleTopAppBar(
                title = title,
                largeTitle = title,
                scrollBehavior = behavior,
                titleStartAligned = false,
                modifier = Modifier.align(Alignment.TopCenter),
                startAction = { backdropAlpha, shadowAlpha ->
                    IconButton(
                        onClick = onBack,
                        backdrop = pageBackdrop,
                        icon = NexioIcons.ChevronBackward,
                        contentDescription = "返回",
                        backdropAlpha = backdropAlpha,
                        shadowAlpha = shadowAlpha,
                    )
                },
                endAction = endAction,
            )
        }
    }
}
