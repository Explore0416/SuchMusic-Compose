package com.suchmusic.compose.ui.screens.sheets

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.haooz.nexioui.blurbottomsheet.BlurBottomSheet
import com.haooz.nexioui.divider.HorizontalDivider
import com.haooz.nexioui.dropdown.DropdownEntry
import com.haooz.nexioui.dropdown.DropdownItem
import com.haooz.nexioui.dropdown.OptionDropdownMenu
import com.haooz.nexioui.slider.Slider
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.softglass.backdrop.GlassBackdrop
import com.suchmusic.compose.LocalAppContainer

/** 均衡器预设名（P1：只持久化档位，不改音频管线）。 */
private val EqPresets = listOf("原声", "流行", "古典", "摇滚", "人声")

/**
 * 音效弹层：音量增益 + 均衡器档位。
 *
 * 两个值都落 `SettingsStore`，松手才写（拖动期只改本地状态，避免每帧写磁盘）。
 */
@Composable
fun SoundEffectSheet(
    show: Boolean,
    backdrop: GlassBackdrop,
    onDismissRequest: () -> Unit,
) {
    val store = LocalAppContainer.current.settingsStore
    val settings by store.state.collectAsState()
    var boost by remember(settings.volumeBoost) { mutableStateOf(settings.volumeBoost) }

    BlurBottomSheet(
        show = show,
        title = "音效",
        onDismissRequest = onDismissRequest,
        liquidGlassBackdrop = backdrop,
        contentRecordKey = "sound-effect-sheet",
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
            NexioText(
                text = "音量增益 ${"%.2f".format(boost)}x",
                style = NexioTheme.textStyles.body1,
                modifier = Modifier.padding(top = 8.dp),
            )
            Slider(
                value = boost,
                onValueChange = { boost = it },
                valueRange = 1f..1.5f,
                onValueChangeFinished = { store.setVolumeBoost(boost) },
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
            )
            HorizontalDivider()
            OptionDropdownMenu(
                entry = DropdownEntry(
                    items = EqPresets.mapIndexed { index, label ->
                        DropdownItem(
                            text = label,
                            selected = settings.eqPreset == index,
                            onClick = { store.setEqPreset(index) },
                        )
                    },
                ),
                title = "均衡器预设",
                summary = EqPresets.getOrElse(settings.eqPreset) { "原声" },
            )
            NexioText(
                text = "音效管线将在 P1 接入，这里先把档位存下来",
                style = NexioTheme.textStyles.footnote1,
                color = NexioTheme.colorScheme.onSurfaceVariantSummary,
                modifier = Modifier.padding(top = 12.dp, bottom = 16.dp),
            )
        }
    }
}
