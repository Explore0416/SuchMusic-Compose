package com.suchmusic.compose.ui.components

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.haooz.nexioui.icon.NexioIcons
import com.haooz.nexioui.icon.extended.ChevronBackward
import com.haooz.nexioui.iconbutton.IconButton
import com.haooz.nexioui.scaffold.Scaffold
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.nexioui.topappbar.CollapsibleTopAppBar
import com.haooz.nexioui.topappbar.SharedScrollBehavior
import com.haooz.nexioui.topappbar.rememberSharedScrollBehavior
import com.haooz.nexioui.topappbar.topBarContentTopPadding
import com.haooz.nexioui.window.isTabletWidth
import com.haooz.softglass.backdrop.backdrops.layerBackdrop
import com.haooz.softglass.backdrop.backdrops.rememberLayerBackdrop

/**
 * 二级页骨架：`Scaffold(layerBackdrop)` + 可折叠顶栏 + 返回按钮（ARCH §9.2 第 1 条）。
 *
 * 内容侧要配合三件套的另一半：`Modifier.scrollEdge(listState, behavior)`，并把 `contentPadding` 用回这里的 `pads`。
 *
 * @param endAction 顶栏右侧动作；回调给的两个 alpha 必须透传给按钮，顶栏收起时按钮才跟着变淡
 * @param content 参数为滚动行为与内容内边距（已含顶栏大标题占位与系统栏）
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
    val topInset: Dp = topBarContentTopPadding(behavior)

    CompositionLocalProvider(LocalPageBackdrop provides pageBackdrop) {
        Scaffold(
            modifier = modifier.fillMaxSize().layerBackdrop(pageBackdrop),
            containerColor = NexioTheme.colorScheme.background,
            topBar = {
                CollapsibleTopAppBar(
                    title = title,
                    largeTitle = title,
                    scrollBehavior = behavior,
                    titleStartAligned = isTabletWidth(),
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
            },
        ) { padding ->
            content(
                behavior,
                PaddingValues(
                    top = topInset,
                    bottom = padding.calculateBottomPadding() + 24.dp,
                ),
            )
        }
    }
}

/** 供页面内容使用的标准「安全内边距」：只补系统栏，不给顶栏让位（顶栏是透明叠层）。 */
@Composable
fun rememberPageContentPadding(padding: PaddingValues): PaddingValues = PaddingValues(
    top = padding.calculateTopPadding(),
    bottom = padding.calculateBottomPadding(),
)
