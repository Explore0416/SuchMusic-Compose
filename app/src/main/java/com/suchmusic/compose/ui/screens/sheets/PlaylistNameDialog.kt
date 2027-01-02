package com.suchmusic.compose.ui.screens.sheets

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.haooz.nexioui.button.ButtonDefaults
import com.haooz.nexioui.button.FlatTextButton
import com.haooz.nexioui.overlaydialog.OverlayDialog
import com.haooz.nexioui.textfield.TextField
import com.haooz.softglass.backdrop.GlassBackdrop

/**
 * 新建 / 重命名歌单对话框（遵循 NexioUI 规范：弹窗内用 TextField + 等宽 FlatTextButton，避免玻璃叠玻璃）。
 */
@Composable
fun PlaylistNameDialog(
    show: Boolean,
    backdrop: GlassBackdrop,
    title: String,
    initialName: String = "",
    confirmText: String = "创建",
    summary: String = "给歌单起个名字",
    onDismissRequest: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    var name by remember(show, initialName) { mutableStateOf(initialName) }

    OverlayDialog(
        show = show,
        title = title,
        summary = summary,
        liquidGlassBackdrop = backdrop,
        enableWindowDim = true,
        onDismissRequest = onDismissRequest,
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp)) {
            TextField(
                value = name,
                onValueChange = { name = it.replace("\n", "") },
                label = "歌单名称",
                useLabelAsPlaceholder = true,
                singleLine = true,
                maxLength = 40,
                requestFocus = show,
                modifier = Modifier.fillMaxWidth(),
            )
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 18.dp, bottom = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                FlatTextButton(
                    text = "取消",
                    onClick = onDismissRequest,
                    colors = ButtonDefaults.textButtonColors(),
                    modifier = Modifier.weight(1f),
                )
                FlatTextButton(
                    text = confirmText,
                    onClick = { if (name.isNotBlank()) onConfirm(name.trim()) },
                    colors = ButtonDefaults.textButtonColorsPrimary(),
                    enabled = name.isNotBlank(),
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}
