package com.suchmusic.compose.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.haooz.nexioui.segmentedcontrol.SegmentedControl
import com.haooz.softglass.backdrop.GlassBackdrop
import com.suchmusic.compose.data.model.SongSource

/** 音源切换可选列表（P0 只有网易云真正可用，酷狗是先占位）。 */
val SourceSwitcherItems: List<SongSource> = listOf(SongSource.Netease, SongSource.Kugou)

/**
 * 音源切换（`SegmentedControl` 封装）。
 *
 * 酷狗的可用性由调用方判断（P0 选了会提示并回退，见 ARCH A7）。
 */
@Composable
fun SourceSwitcher(
    selected: SongSource,
    onSelect: (SongSource) -> Unit,
    backdrop: GlassBackdrop,
    modifier: Modifier = Modifier,
) {
    val index = SourceSwitcherItems.indexOf(selected).coerceAtLeast(0)
    SegmentedControl(
        options = SourceSwitcherItems.map { it.label },
        selectedIndex = index,
        onSelect = { picked -> SourceSwitcherItems.getOrNull(picked)?.let(onSelect) },
        backdrop = backdrop,
        modifier = modifier,
    )
}
