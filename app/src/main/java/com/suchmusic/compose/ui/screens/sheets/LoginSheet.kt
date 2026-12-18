package com.suchmusic.compose.ui.screens.sheets

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.haooz.nexioui.blurbottomsheet.BlurBottomSheet
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.textbutton.TextButton
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.softglass.backdrop.GlassBackdrop

/**
 * 登录弹层（P0 只留壳）：说明网易云免登录可用、酷狗概念版登录 P1 支持（ARCH A7）。
 */
@Composable
fun LoginSheet(
    show: Boolean,
    backdrop: GlassBackdrop,
    onDismissRequest: () -> Unit,
) {
    BlurBottomSheet(
        show = show,
        title = "登录",
        onDismissRequest = onDismissRequest,
        liquidGlassBackdrop = backdrop,
        contentRecordKey = "login-sheet",
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
            NexioText(
                text = "网易云曲目无需登录即可搜索与播放。",
                style = NexioTheme.textStyles.body2,
            )
            NexioText(
                text = "酷狗概念版登录与扫码授权将在 P1 支持。",
                style = NexioTheme.textStyles.footnote1,
                color = NexioTheme.colorScheme.onSurfaceVariantSummary,
                modifier = Modifier.padding(top = 4.dp, bottom = 16.dp),
            )
            TextButton(
                text = "知道了",
                onClick = onDismissRequest,
                backdrop = backdrop,
                primary = true,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}
