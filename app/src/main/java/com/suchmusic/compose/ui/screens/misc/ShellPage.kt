package com.suchmusic.compose.ui.screens.misc

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.theme.NexioTheme
import com.suchmusic.compose.ui.components.PageScaffold

/**
 * P2 壳页的统一骨架：可折叠顶栏 + 返回 + 一句「即将上线」说明。
 *
 * 壳页不自己画弹层、不自己接返回（交给 `NexioNavStack`），所以不需要 `BackHandler`。
 */
@Composable
internal fun ShellPage(
    title: String,
    message: String,
    onBack: () -> Unit,
) {
    PageScaffold(title = title, onBack = onBack) { _, pads ->
        Box(
            modifier = Modifier.fillMaxSize().padding(pads).padding(horizontal = 32.dp, vertical = 24.dp),
            contentAlignment = Alignment.Center,
        ) {
            NexioText(
                text = message,
                style = NexioTheme.textStyles.body2,
                color = NexioTheme.colorScheme.onSurfaceVariantSummary,
                textAlign = TextAlign.Center,
            )
        }
    }
}
