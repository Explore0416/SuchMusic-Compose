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
import com.haooz.nexioui.overlaydialog.OverlayDialog
import com.haooz.nexioui.searchbar.InputField
import com.haooz.nexioui.textbutton.TextButton
import com.haooz.softglass.backdrop.GlassBackdrop

/**
 * 新建 / 重命名歌单对话框：标题 + 输入框 + 取消/确认。
 * 输入框不传 backdrop（在弹层内部避免玻璃自采样），保持可读的实色输入区域。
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
    var name by remember(show) { mutableStateOf(initialName) }

    OverlayDialog(
        show = show,
        title = title,
        summary = summary,
        liquidGlassBackdrop = backdrop,
        onDismissRequest = onDismissRequest,
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp)) {
            InputField(
                query = name,
                onQueryChange = { name = it },
                onSearch = { if (name.isNotBlank()) onConfirm(name.trim()) },
                expanded = false,
                onExpandedChange = {},
                label = "歌单名称",
            )
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 18.dp, bottom = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp, androidx.compose.ui.Alignment.End),
            ) {
                TextButton(
                    text = "取消",
                    onClick = onDismissRequest,
                    backdrop = backdrop,
                    primary = false,
                )
                TextButton(
                    text = confirmText,
                    onClick = { onConfirm(name.trim()) },
                    backdrop = backdrop,
                    primary = true,
                    enabled = name.isNotBlank(),
                )
            }
        }
    }
}
