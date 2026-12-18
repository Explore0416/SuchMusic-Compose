package com.suchmusic.compose.ui.screens.sheets

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.haooz.nexioui.basiccomponent.BasicComponent
import com.haooz.nexioui.blurbottomsheet.BlurBottomSheet
import com.haooz.nexioui.divider.HorizontalDivider
import com.haooz.nexioui.icon.NexioIcons
import com.haooz.nexioui.icon.extended.Ok
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.softglass.backdrop.GlassBackdrop
import com.suchmusic.compose.data.store.EqPreset
import com.suchmusic.compose.ui.components.AppIcon
import com.suchmusic.compose.ui.theme.LocalGraph

private val PresetHints: Map<EqPreset, String> = mapOf(
    EqPreset.Off to "关闭均衡器，保持系统原始输出",
    EqPreset.Pop to "轻提低频与高频，流行人声更通透",
    EqPreset.Rock to "强化低频鼓点与高频镲片，节奏更冲",
    EqPreset.Vocal to "突出中频，人声细节更靠前",
    EqPreset.Bass to "大幅提升低频，适合电子与嘻哈",
)

/**
 * 音效弹层：系统均衡器预设（真实作用于当前音频会话）。
 */
@Composable
fun SoundEffectSheet(
    show: Boolean,
    backdrop: GlassBackdrop,
    onDismissRequest: () -> Unit,
) {
    val graph = LocalGraph.current
    val store = graph.settingsStore
    val controller = graph.playerController
    val settings by store.state.collectAsState()
    val playerState by controller.state.collectAsState()

    BlurBottomSheet(
        show = show,
        title = "音效与均衡器",
        onDismissRequest = onDismissRequest,
        liquidGlassBackdrop = backdrop,
        contentRecordKey = "sound-effect-sheet",
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(bottom = 20.dp)) {
            EqPreset.entries.forEachIndexed { index, preset ->
                val selected = settings.eqPreset == preset
                BasicComponent(
                    modifier = Modifier.fillMaxWidth(),
                    onClick = {
                        store.setEqPreset(preset)
                        controller.applyEqualizer(preset)
                    },
                    onClickLabel = "选择均衡器预设 ${preset.label}",
                    insideMargin = androidx.compose.foundation.layout.PaddingValues(horizontal = 20.dp, vertical = 12.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            NexioText(
                                text = preset.label,
                                style = NexioTheme.textStyles.headline2,
                                color = if (selected) NexioTheme.colorScheme.primary else NexioTheme.colorScheme.onSurface,
                            )
                            NexioText(
                                text = PresetHints[preset].orEmpty(),
                                style = NexioTheme.textStyles.footnote1,
                                color = NexioTheme.colorScheme.onSurfaceVariantSummary,
                                modifier = Modifier.padding(top = 2.dp),
                            )
                        }
                        if (selected) {
                            AppIcon(
                                icon = NexioIcons.Ok,
                                contentDescription = "已选择",
                                tint = NexioTheme.colorScheme.primary,
                                size = 20.dp,
                            )
                        }
                    }
                }
                if (index != EqPreset.entries.lastIndex) HorizontalDivider()
            }

            NexioText(
                text = when (playerState.eqSupported) {
                    false -> "当前设备或音频会话不支持系统均衡器，档位会保存但不会生效"
                    null -> "正在播放时自动生效；不同机型支持的频段数量不同"
                    true -> "均衡器直接作用于系统音频管线，实时生效"
                },
                style = NexioTheme.textStyles.footnote1,
                color = NexioTheme.colorScheme.onSurfaceVariantSummary,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 14.dp),
            )
        }
    }
}
