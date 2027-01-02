package com.suchmusic.compose.ui.screens.misc

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.haooz.nexioui.button.Button
import com.haooz.nexioui.button.ButtonDefaults
import com.haooz.nexioui.button.FlatTextButton
import com.haooz.nexioui.card.Card
import com.haooz.nexioui.card.CardDefaults
import com.haooz.nexioui.icon.NexioIcons
import com.haooz.nexioui.icon.extended.Info
import com.haooz.nexioui.overscroll.overScrollVertical
import com.haooz.nexioui.scrolledge.scrollEdge
import com.haooz.nexioui.scrollhaptic.scrollEndHaptic
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.theme.NexioTheme
import com.suchmusic.compose.core.CrashLog
import com.suchmusic.compose.ui.components.EmptyState
import com.suchmusic.compose.ui.components.PageRecordOnChange
import com.suchmusic.compose.ui.components.PageScaffold
import com.suchmusic.compose.ui.nav.NavController

/**
 * 错误日志（只读）：展示最近一次未捕获异常，便于用户复制反馈。
 * 日志只保存在应用私有目录，不会上传。
 */
@Composable
fun ErrorLogScreen(nav: NavController) {
    val context = LocalContext.current
    var log by remember { mutableStateOf(CrashLog.latest(context)) }

    PageScaffold(
        title = "错误日志",
        onBack = { nav.pop() },
        recordKey = "error-log",
    ) { behavior, pads ->
        PageRecordOnChange(log != null)
        val listState = rememberLazyListState()
        val content = log
        if (content.isNullOrBlank()) {
            Box(
                modifier = Modifier.fillMaxSize().padding(top = pads.calculateTopPadding()),
                contentAlignment = Alignment.Center,
            ) {
                EmptyState(
                    icon = NexioIcons.Info,
                    title = "没有崩溃记录",
                    subtitle = "应用运行正常。如果遇到闪退，最近一次异常都会记录在这里",
                )
            }
        } else {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxSize()
                    .overScrollVertical()
                    .scrollEndHaptic()
                    .scrollEdge(listState, behavior),
                contentPadding = pads,
            ) {
                item(key = "hint") {
                    Card(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                        cornerRadius = CardDefaults.CornerRadius,
                        insideMargin = PaddingValues(16.dp),
                        colors = CardDefaults.defaultColors(color = NexioTheme.colorScheme.surfaceContainer),
                    ) {
                        NexioText(
                            text = "最近一次崩溃记录（只存本机）",
                            style = NexioTheme.textStyles.headline2,
                        )
                        NexioText(
                            text = "点下方按钮复制全文，发给开发者即可定位问题。",
                            style = NexioTheme.textStyles.footnote1,
                            color = NexioTheme.colorScheme.onSurfaceVariantSummary,
                            modifier = Modifier.padding(top = 4.dp),
                        )
                        Button(
                            onClick = {
                                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                clipboard?.setPrimaryClip(ClipData.newPlainText("SuchMusic 崩溃日志", content))
                            },
                            colors = ButtonDefaults.buttonColorsPrimary(),
                            modifier = Modifier.padding(top = 12.dp),
                        ) {
                            NexioText("复制日志", style = NexioTheme.textStyles.button)
                        }
                    }
                }
                item(key = "log") {
                    Card(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
                        cornerRadius = CardDefaults.CornerRadius,
                        insideMargin = PaddingValues(14.dp),
                        colors = CardDefaults.defaultColors(color = NexioTheme.colorScheme.surfaceContainer),
                    ) {
                        NexioText(
                            text = content,
                            style = NexioTheme.textStyles.footnote2.copy(fontFamily = FontFamily.Monospace),
                            color = NexioTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                item(key = "clear") {
                    Box(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        FlatTextButton(
                            text = "清除日志",
                            onClick = {
                                CrashLog.clear(context)
                                log = null
                            },
                            colors = ButtonDefaults.textButtonColors(),
                            textColor = NexioTheme.colorScheme.error,
                        )
                    }
                }
            }
        }
    }
}
