package com.suchmusic.compose.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.haooz.nexioui.button.Button
import com.haooz.nexioui.button.ButtonDefaults
import com.haooz.nexioui.progressindicator.CircularProgressIndicator
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.theme.NexioTheme

/**
 * 数据加载三态。页面状态 holder 一律用它表达「加载中 / 成功 / 失败」。
 */
sealed interface LoadState<out T> {
    data object Loading : LoadState<Nothing>
    data class Success<T>(val data: T) : LoadState<T>
    data class Failure(val message: String) : LoadState<Nothing>
}

/**
 * 三态宿主：加载转圈 / 失败文案 + 重试 / 成功但空 → 空态文案（ARCH §13.3 #10）。
 *
 * @param onRetry 失败时的重试动作
 * @param isEmpty 成功态的「空」判定，只有它为真才显示 [emptyText]
 * @param content 有内容时的渲染
 */
@Composable
fun <T> LoadStateHost(
    state: LoadState<T>,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
    isEmpty: (T) -> Boolean = { false },
    emptyText: String = "暂无内容",
    content: @Composable (T) -> Unit,
) {
    when (state) {
        LoadState.Loading -> Box(
            modifier = modifier.fillMaxWidth().padding(vertical = 32.dp),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                CircularProgressIndicator(progress = null, size = 22.dp, strokeWidth = 2.dp)
                Spacer(Modifier.height(10.dp))
                NexioText(
                    text = "正在加载…",
                    style = NexioTheme.textStyles.footnote1,
                    color = NexioTheme.colorScheme.onSurfaceVariantSummary,
                )
            }
        }

        is LoadState.Failure -> Box(
            modifier = modifier.fillMaxWidth().padding(vertical = 32.dp, horizontal = 24.dp),
            contentAlignment = Alignment.Center,
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                NexioText(
                    text = state.message.ifBlank { "加载失败" },
                    style = NexioTheme.textStyles.body2,
                    color = NexioTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(16.dp))
                Button(
                    onClick = onRetry,
                    colors = ButtonDefaults.buttonColorsPrimary(),
                ) {
                    NexioText("重试", style = NexioTheme.textStyles.button)
                }
            }
        }

        is LoadState.Success -> if (isEmpty(state.data)) {
            Box(
                modifier = modifier.fillMaxWidth().padding(vertical = 32.dp, horizontal = 24.dp),
                contentAlignment = Alignment.Center,
            ) {
                NexioText(
                    text = emptyText,
                    style = NexioTheme.textStyles.body2,
                    color = NexioTheme.colorScheme.onSurfaceVariantSummary,
                )
            }
        } else {
            content(state.data)
        }
    }
}
