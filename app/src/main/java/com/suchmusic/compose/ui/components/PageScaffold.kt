package com.suchmusic.compose.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import com.haooz.nexioui.icon.NexioIcons
import com.haooz.nexioui.icon.extended.ChevronBackward
import com.haooz.nexioui.iconbutton.IconButton
import com.haooz.nexioui.material.NexioMaterial
import com.haooz.nexioui.material.NexioMaterialLevel
import com.haooz.nexioui.navstack.LocalPageVisible
import com.haooz.nexioui.overlaydialog.overlayDialogBackdrop
import com.haooz.nexioui.progressiveblurtopbar.ProgressiveBlurTopBar
import com.haooz.nexioui.scaffold.Scaffold
import com.haooz.nexioui.scrolledge.LocalScrollEdgeState
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.nexioui.topappbar.CollapsibleTopAppBar
import com.haooz.nexioui.topappbar.CollapsibleTopAppBarDefaults
import com.haooz.nexioui.topappbar.SharedScrollBehavior
import com.haooz.nexioui.topappbar.collapsibleTopInset
import com.haooz.nexioui.topappbar.rememberSharedScrollBehavior
import com.haooz.nexioui.topappbar.topBarContentTopPadding
import com.haooz.nexioui.topbarmaterial.LocalTopBarMaterial
import com.haooz.nexioui.topbarmaterial.rememberTopBarMaterialState
import com.haooz.softglass.backdrop.GlassBackdrop
import com.haooz.softglass.backdrop.backdrops.layerBackdrop
import com.haooz.softglass.backdrop.backdrops.rememberLayerBackdrop

/** 页面级采样层（由 PageScaffold / 壳层下发），页面里的弹层用 `overlayDialogBackdrop` 复用。 */
val LocalPageBackdrop = staticCompositionLocalOf<GlassBackdrop> {
    error("LocalPageBackdrop 未提供：页面必须由 PageScaffold 或主壳承载")
}

/** 页内采样失效口：滚动与折叠由脚手架自动跟踪，页内异步数据加载完成后可上报重录。 */
val LocalPageRecordInvalidator = compositionLocalOf<() -> Unit> { {} }

/** 任一 [keys] 变化时触发采样层重录一次。 */
@Composable
fun PageRecordOnChange(vararg keys: Any?) {
    val invalidate = LocalPageRecordInvalidator.current
    SideEffect { invalidate() }
}

/**
 * 标准 NexioUI 0.2.5 二级页骨架（严格对齐 NexioSchedule `DocumentPageScaffold`）：
 * - 最外层 `Scaffold` 负责系统栏内边距与 `NexioPopupHost`（确保弹层始终覆盖顶栏）
 * - 录制层使用 `recordKey + mustRecord` 按需录制（静止 / 被遮挡 / 无材质档 0fps 录制开销）
 * - `ProgressiveBlurTopBar` + `CollapsibleTopAppBar` + `rememberTopBarMaterialState` 作为录制层兄弟叠加其上
 * - 返回按钮遵循官方规范：`iconSize = 25.dp`, `iconOffset = (-2).dp`, 透传 `backdropAlpha / shadowAlpha`
 */
@Composable
fun PageScaffold(
    title: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    recordKey: Any = title,
    headerOverlay: (@Composable ColumnScope.(backdrop: GlassBackdrop) -> Unit)? = null,
    headerExtraHeight: Dp = 0.dp,
    endAction: (@Composable (backdropAlpha: Float, shadowAlpha: Float) -> Unit)? = null,
    content: @Composable (behavior: SharedScrollBehavior, pads: PaddingValues) -> Unit,
) {
    val pageBackdrop = rememberLayerBackdrop()
    val behavior = rememberSharedScrollBehavior()
    val material = rememberTopBarMaterialState(behavior)
    val pageVisible = LocalPageVisible.current
    val isDark = NexioTheme.isDark
    val materialLevel = NexioMaterial.level
    val isNoneTier = materialLevel == NexioMaterialLevel.None

    var contentVersion by remember { mutableIntStateOf(0) }
    val invalidateRecord = remember { { contentVersion += 1 } }

    val mustRecord: () -> Boolean = remember(behavior, pageVisible) {
        var lastOffset = Float.NaN
        var lastScrolled = Float.NaN
        var lastOverScroll = Float.NaN
        {
            if (!pageVisible) {
                false
            } else {
                val h = behavior.state.heightOffset
                val s = behavior.edge.scrolledPx
                val o = behavior.edge.overScrollPx
                val moved = h != lastOffset || s != lastScrolled || o != lastOverScroll
                lastOffset = h
                lastScrolled = s
                lastOverScroll = o
                moved
            }
        }
    }

    val resolvedKey = remember(recordKey, contentVersion, isDark, materialLevel) {
        listOf(recordKey, contentVersion, isDark, materialLevel)
    }

    CompositionLocalProvider(
        LocalPageBackdrop provides pageBackdrop,
        LocalScrollEdgeState provides behavior.edge,
        LocalPageRecordInvalidator provides invalidateRecord,
    ) {
        Scaffold(
            modifier = modifier.fillMaxSize(),
            containerColor = NexioTheme.colorScheme.surface,
            topBar = {},
        ) { outerPadding ->
            val topInset = topBarContentTopPadding(behavior) + headerExtraHeight
            Box(modifier = Modifier.fillMaxSize()) {
                // 录制层：仅包环境背景与页面内容（绝不包顶栏与弹层）
                val backdropModifier = if (isNoneTier) {
                    Modifier.fillMaxSize()
                } else {
                    Modifier
                        .fillMaxSize()
                        .layerBackdrop(
                            backdrop = pageBackdrop,
                            recordKey = resolvedKey,
                            mustRecord = mustRecord,
                        )
                }

                Box(modifier = backdropModifier) {
                    AmbientBackground(modifier = Modifier.fillMaxSize())
                    content(
                        behavior,
                        PaddingValues(
                            top = topInset,
                            bottom = outerPadding.calculateBottomPadding() + 28.dp,
                        ),
                    )
                }

                // 渐进模糊玻璃顶栏（录制层兄弟）
                ProgressiveBlurTopBar(
                    backdrop = pageBackdrop,
                    height = if (headerOverlay != null) {
                        outerPadding.calculateTopPadding() + CollapsibleTopAppBarDefaults.CollapsedHeight + headerExtraHeight + 24.dp
                    } else {
                        Dp.Unspecified
                    },
                ) {
                    CollapsibleTopAppBar(
                        title = title,
                        largeTitle = title,
                        scrollBehavior = behavior,
                        materialState = material,
                        contentPadding = {},
                        startAction = { backdropAlpha, shadowAlpha ->
                            IconButton(
                                onClick = onBack,
                                backdrop = pageBackdrop,
                                icon = NexioIcons.ChevronBackward,
                                contentDescription = "返回",
                                performHapticFeedback = false,
                                iconSize = 25.dp,
                                iconOffset = DpOffset(x = (-2).dp, y = 0.dp),
                                backdropAlpha = backdropAlpha,
                                shadowAlpha = shadowAlpha,
                            )
                        },
                        endAction = endAction,
                    )
                }

                if (headerOverlay != null) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(
                                top = outerPadding.calculateTopPadding() + CollapsibleTopAppBarDefaults.CollapsedHeight,
                            )
                            .collapsibleTopInset(behavior),
                    ) {
                        CompositionLocalProvider(LocalTopBarMaterial provides material) {
                            headerOverlay(pageBackdrop)
                        }
                    }
                }
            }
        }
    }
}

/** 快捷读取弹窗采样层（复用当前页面层）。 */
@Composable
fun currentDialogBackdrop(): GlassBackdrop = overlayDialogBackdrop(LocalPageBackdrop.current)
