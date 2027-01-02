package com.suchmusic.compose.ui.screens.settings

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.haooz.nexioui.button.Button
import com.haooz.nexioui.button.ButtonDefaults
import com.haooz.nexioui.card.Card
import com.haooz.nexioui.card.CardDefaults
import com.haooz.nexioui.icon.NexioIcons
import com.haooz.nexioui.icon.extended.Refresh
import com.haooz.nexioui.iconbutton.IconButton
import com.haooz.nexioui.overscroll.overScrollVertical
import com.haooz.nexioui.progressindicator.CircularProgressIndicator
import com.haooz.nexioui.progressindicator.LinearProgressIndicator
import com.haooz.nexioui.progressindicator.ProgressIndicatorDefaults
import com.haooz.nexioui.scrolledge.scrollEdge
import com.haooz.nexioui.scrollhaptic.scrollEndHaptic
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.theme.NexioTheme
import com.suchmusic.compose.BuildConfig
import com.suchmusic.compose.core.formatBytes
import com.suchmusic.compose.ui.components.ErrorState
import com.suchmusic.compose.ui.components.LoadingState
import com.suchmusic.compose.ui.components.LocalPageBackdrop
import com.suchmusic.compose.ui.components.PageRecordOnChange
import com.suchmusic.compose.ui.components.PageScaffold
import com.suchmusic.compose.ui.nav.NavController
import com.suchmusic.compose.ui.theme.LocalGraph
import com.suchmusic.compose.update.DownloadState
import com.suchmusic.compose.update.UpdateInfo

/** 应用内更新页：检查 → 下载（断点 / 多源）→ 校验 → 调起系统安装器。 */
@Composable
fun UpdateScreen(nav: NavController) {
    val graph = LocalGraph.current
    val manager = graph.updateManager
    val state by manager.state.collectAsState()
    val context = LocalContext.current

    LaunchedEffect(Unit) {
        manager.check(force = true)
    }

    PageScaffold(
        title = "检查更新",
        onBack = { nav.pop() },
        recordKey = "update",
        endAction = { backdropAlpha, shadowAlpha ->
            IconButton(
                onClick = { manager.check(force = true) },
                enabled = !state.checking,
                backdrop = LocalPageBackdrop.current,
                icon = NexioIcons.Refresh,
                contentDescription = "重新检查",
                backdropAlpha = backdropAlpha,
                shadowAlpha = shadowAlpha,
            )
        },
    ) { behavior, pads ->
        PageRecordOnChange(state.checking, state.available != null, state.error, state.download)
        val listState = rememberLazyListState()
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .overScrollVertical()
                .scrollEndHaptic()
                .scrollEdge(listState, behavior),
            contentPadding = pads,
            verticalArrangement = Arrangement.spacedBy(0.dp),
        ) {
            item(key = "current") {
                Card(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                    cornerRadius = CardDefaults.CornerRadius,
                    insideMargin = PaddingValues(18.dp),
                    colors = CardDefaults.defaultColors(color = NexioTheme.colorScheme.surfaceContainer),
                ) {
                    NexioText(
                        text = "当前版本",
                        style = NexioTheme.textStyles.footnote1,
                        color = NexioTheme.colorScheme.onSurfaceVariantSummary,
                    )
                    NexioText(
                        text = "v${BuildConfig.VERSION_NAME}（${BuildConfig.VERSION_CODE}）",
                        style = NexioTheme.textStyles.title3.copy(fontWeight = FontWeight.SemiBold),
                        modifier = Modifier.padding(top = 4.dp),
                    )
                    NexioText(
                        text = "Compose 原生重写版 · 后续版本支持应用内直接升级",
                        style = NexioTheme.textStyles.footnote1,
                        color = NexioTheme.colorScheme.onSurfaceVariantSummary,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }
            }

            when {
                state.checking && state.available == null -> item(key = "checking") {
                    LoadingState(text = "正在检查更新…")
                }

                state.error != null && state.available == null -> item(key = "error") {
                    ErrorState(
                        message = state.error ?: "检查更新失败",
                        onRetry = { manager.check(force = true) },
                    )
                }

                state.available != null -> {
                    val info = state.available!!
                    item(key = "available") {
                        UpdateCard(
                            info = info,
                            download = state.download,
                            canInstall = manager.canRequestInstall(),
                            onDownload = { manager.startDownload() },
                            onCancel = { manager.cancelDownload() },
                            onInstall = {
                                val ready = state.download as? DownloadState.Ready
                                if (ready == null) {
                                    manager.startDownload()
                                } else if (!manager.canRequestInstall()) {
                                    manager.openInstallPermission()
                                } else if (!manager.install(ready.apkPath)) {
                                    Toast.makeText(context, "无法调起系统安装器，请检查安装权限", Toast.LENGTH_SHORT).show()
                                }
                            },
                            onPermission = { manager.openInstallPermission() },
                        )
                    }
                }

                state.upToDate -> item(key = "latest") {
                    Card(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                        cornerRadius = CardDefaults.CornerRadius,
                        insideMargin = PaddingValues(18.dp),
                        colors = CardDefaults.defaultColors(color = NexioTheme.colorScheme.surfaceContainer),
                    ) {
                        NexioText(
                            text = "已经是最新版本",
                            style = NexioTheme.textStyles.headline1.copy(fontWeight = FontWeight.SemiBold),
                        )
                        NexioText(
                            text = "当前已安装 v${BuildConfig.VERSION_NAME}，有新版本时会在这里提示并支持应用内升级。",
                            style = NexioTheme.textStyles.body2,
                            color = NexioTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 8.dp),
                        )
                        Button(
                            onClick = { manager.check(force = true) },
                            colors = ButtonDefaults.buttonColorsPrimary(),
                            cornerRadius = 20.dp,
                            insideMargin = PaddingValues(horizontal = 18.dp, vertical = 10.dp),
                            modifier = Modifier.padding(top = 14.dp),
                        ) {
                            NexioText(
                                text = "再检查一次",
                                style = NexioTheme.textStyles.headline2,
                                color = NexioTheme.colorScheme.onPrimary,
                            )
                        }
                    }
                }
            }

            item(key = "update-foot") {
                NexioText(
                    text = "安装包从官方下载页获取并做 SHA-256 校验；更新不会清除你的歌单、收藏与本机播放记录。",
                    style = NexioTheme.textStyles.footnote2,
                    color = NexioTheme.colorScheme.onSurfaceVariantSummary,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 16.dp),
                )
            }
        }
    }
}

@Composable
private fun UpdateCard(
    info: UpdateInfo,
    download: DownloadState,
    canInstall: Boolean,
    onDownload: () -> Unit,
    onCancel: () -> Unit,
    onInstall: () -> Unit,
    onPermission: () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        cornerRadius = CardDefaults.CornerRadius,
        insideMargin = PaddingValues(18.dp),
        colors = CardDefaults.defaultColors(color = NexioTheme.colorScheme.surfaceContainerHigh),
    ) {
        Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            NexioText(
                text = "发现新版本 v${info.versionName}",
                style = NexioTheme.textStyles.title4.copy(fontWeight = FontWeight.SemiBold),
                modifier = Modifier.weight(1f),
            )
            NexioText(
                text = "版本号 ${info.versionCode}",
                style = NexioTheme.textStyles.footnote2,
                color = NexioTheme.colorScheme.onSurfaceVariantSummary,
            )
        }
        if (info.changelog.isNotBlank()) {
            NexioText(
                text = prettyChangelog(info.changelog),
                style = NexioTheme.textStyles.body2,
                color = NexioTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 12.dp),
            )
        }

        when (download) {
            is DownloadState.Idle -> {
                Button(
                    onClick = onDownload,
                    colors = ButtonDefaults.buttonColorsPrimary(),
                    cornerRadius = 22.dp,
                    insideMargin = PaddingValues(horizontal = 20.dp, vertical = 11.dp),
                    modifier = Modifier.padding(top = 16.dp),
                ) {
                    NexioText(
                        text = "下载并安装",
                        style = NexioTheme.textStyles.headline2.copy(fontWeight = FontWeight.SemiBold),
                        color = NexioTheme.colorScheme.onPrimary,
                    )
                }
            }

            is DownloadState.Downloading -> {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                ) {
                    NexioText(
                        text = "${formatBytes(download.downloaded)} / ${formatBytes(download.total)}",
                        style = NexioTheme.textStyles.footnote1,
                        color = NexioTheme.colorScheme.onSurfaceVariantSummary,
                    )
                    NexioText(
                        text = "${(download.fraction * 100).toInt()}% · ${formatBytes(download.speedBytesPerSec)}/s",
                        style = NexioTheme.textStyles.footnote1,
                        color = NexioTheme.colorScheme.primary,
                    )
                }
                LinearProgressIndicator(
                    progress = if (download.total > 0L) download.fraction else null,
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                    colors = ProgressIndicatorDefaults.progressIndicatorColors(
                        foregroundColor = NexioTheme.colorScheme.primary,
                        backgroundColor = NexioTheme.colorScheme.secondaryContainer,
                    ),
                )
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                ) {
                    NexioText(
                        text = "来源：${download.sourceLabel}",
                        style = NexioTheme.textStyles.footnote2,
                        color = NexioTheme.colorScheme.onSurfaceVariantSummary,
                    )
                    com.haooz.nexioui.button.FlatTextButton(
                        text = "取消下载",
                        onClick = onCancel,
                        colors = ButtonDefaults.textButtonColors(),
                        textColor = NexioTheme.colorScheme.primary,
                    )
                }
            }

            is DownloadState.Verifying -> {
                NexioText(
                    text = "正在校验安装包 SHA-256…",
                    style = NexioTheme.textStyles.footnote1,
                    color = NexioTheme.colorScheme.onSurfaceVariantSummary,
                    modifier = Modifier.padding(top = 16.dp),
                )
                LinearProgressIndicator(
                    progress = null,
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                    colors = ProgressIndicatorDefaults.progressIndicatorColors(
                        foregroundColor = NexioTheme.colorScheme.primary,
                        backgroundColor = NexioTheme.colorScheme.secondaryContainer,
                    ),
                )
            }

            is DownloadState.Ready -> {
                Spacer(Modifier.height(14.dp))
                NexioText(
                    text = "安装包已下载并通过校验",
                    style = NexioTheme.textStyles.footnote1,
                    color = NexioTheme.colorScheme.primary,
                )
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Button(
                        onClick = if (canInstall) onInstall else onPermission,
                        colors = ButtonDefaults.buttonColorsPrimary(),
                        cornerRadius = 22.dp,
                        insideMargin = PaddingValues(horizontal = 20.dp, vertical = 11.dp),
                    ) {
                        NexioText(
                            text = if (canInstall) "立即安装" else "允许安装未知应用",
                            style = NexioTheme.textStyles.headline2.copy(fontWeight = FontWeight.SemiBold),
                            color = NexioTheme.colorScheme.onPrimary,
                        )
                    }
                    if (!canInstall) {
                        com.haooz.nexioui.button.FlatTextButton(
                            text = "我已允许，去安装",
                            onClick = onInstall,
                            colors = ButtonDefaults.textButtonColors(),
                            textColor = NexioTheme.colorScheme.primary,
                        )
                    }
                }
                if (!canInstall) {
                    NexioText(
                        text = "首次升级需要允许「SuchMusic」安装应用；授权后返回本页点「去安装」即可。",
                        style = NexioTheme.textStyles.footnote2,
                        color = NexioTheme.colorScheme.onSurfaceVariantSummary,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                }
            }

            is DownloadState.Failed -> {
                NexioText(
                    text = download.message,
                    style = NexioTheme.textStyles.footnote1,
                    color = NexioTheme.colorScheme.error,
                    modifier = Modifier.padding(top = 14.dp),
                )
                Button(
                    onClick = onDownload,
                    colors = ButtonDefaults.buttonColorsPrimary(),
                    cornerRadius = 22.dp,
                    insideMargin = PaddingValues(horizontal = 20.dp, vertical = 11.dp),
                    modifier = Modifier.padding(top = 10.dp),
                ) {
                    NexioText(
                        text = "重新下载",
                        style = NexioTheme.textStyles.headline2,
                        color = NexioTheme.colorScheme.onPrimary,
                    )
                }
            }
        }
    }
}

/** 把 update.json 里的简单 Markdown（### / ** / - ）压成易读纯文本。 */
private fun prettyChangelog(raw: String): String = raw.lineSequence()
    .map { it.trim() }
    .filter { it.isNotEmpty() }
    .joinToString("\n") { line ->
        val withoutHeading = line.trimStart('#').trim()
        val clean = withoutHeading.replace("**", "").replace("`", "")
        when {
            clean.startsWith("- ") || clean.startsWith("* ") -> "· " + clean.substring(2).trim()
            else -> clean
        }
    }
