package com.suchmusic.compose.ui.screens.settings

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.haooz.nexioui.arrowpreference.ArrowPreference
import com.haooz.nexioui.divider.HorizontalDivider
import com.haooz.nexioui.dropdown.DropdownEntry
import com.haooz.nexioui.dropdown.DropdownItem
import com.haooz.nexioui.dropdown.OptionDropdownMenu
import com.haooz.nexioui.overlaydialog.OverlayDialog
import com.haooz.nexioui.button.ButtonDefaults
import com.haooz.nexioui.button.FlatTextButton
import com.haooz.nexioui.scrolledge.scrollEdge
import com.haooz.nexioui.smalltitle.SmallTitle
import com.haooz.nexioui.switchpreference.SwitchPreference
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.theme.NexioTheme
import com.suchmusic.compose.BuildConfig
import com.suchmusic.compose.core.CrashLog
import com.suchmusic.compose.core.formatBytes
import com.suchmusic.compose.data.store.EqPreset
import com.suchmusic.compose.model.Source
import com.suchmusic.compose.data.store.MaterialLevel
import com.suchmusic.compose.data.store.ThemeMode
import com.suchmusic.compose.recommend.ModelStatus
import com.suchmusic.compose.ui.components.PageScaffold
import com.suchmusic.compose.ui.nav.AppRoute
import com.suchmusic.compose.ui.nav.NavController
import com.suchmusic.compose.ui.theme.LocalGraph
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 设置页：外观 / 播放 / 存储与数据 / 关于。所有选项即时生效并持久化。
 */
@Composable
fun SettingsScreen(nav: NavController) {
    val graph = LocalGraph.current
    val store = graph.settingsStore
    val settings by store.state.collectAsState()
    val library by graph.libraryStore.state.collectAsState()
    val modelStatus by graph.modelManager.status.collectAsState()
    val updateState by graph.updateManager.state.collectAsState()
    val currentSource by graph.musicRouter.currentSource.collectAsState()
    val fallbackEnabled by graph.musicRouter.fallbackEnabled.collectAsState()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var cacheSize by remember { mutableStateOf<Long?>(null) }
    var showDeleteModel by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        cacheSize = graph.artworkLoader.diskSizeBytes()
    }

    PageScaffold(title = "设置", onBack = { nav.pop() }) { behavior, pads ->
        val listState = rememberLazyListState()
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize().scrollEdge(listState, behavior),
            contentPadding = pads,
        ) {
            item(key = "appearance-title") { SmallTitle("外观") }
            item(key = "theme-mode") {
                OptionDropdownMenu(
                    entry = DropdownEntry(
                        items = ThemeMode.entries.map { mode ->
                            DropdownItem(
                                text = mode.label,
                                selected = settings.themeMode == mode,
                                onClick = { store.setThemeMode(mode) },
                            )
                        },
                    ),
                    title = "主题模式",
                    summary = settings.themeMode.label,
                )
            }
            item(key = "theme-divider") { HorizontalDivider() }
            item(key = "material-level") {
                OptionDropdownMenu(
                    entry = DropdownEntry(
                        items = MaterialLevel.entries.map { level ->
                            DropdownItem(
                                text = level.label,
                                selected = settings.materialLevel == level,
                                onClick = { store.setMaterialLevel(level) },
                            )
                        },
                    ),
                    title = "材质档位",
                    summary = settings.materialLevel.label,
                )
            }
            item(key = "material-divider") { HorizontalDivider() }
            item(key = "dynamic-color") {
                SwitchPreference(
                    checked = settings.dynamicColor,
                    onCheckedChange = { store.setDynamicColor(it) },
                    title = "动态取色",
                    summary = "跟随壁纸主色生成强调色（Android 8.1 以上）",
                )
            }
            item(key = "dynamic-color-divider") { HorizontalDivider() }
            item(key = "dynamic-background") {
                SwitchPreference(
                    checked = settings.dynamicBackground,
                    onCheckedChange = { store.setDynamicBackground(it) },
                    title = "动态背景",
                    summary = "用主题色绘制柔和光晕背景",
                )
            }
            item(key = "appearance-end") { HorizontalDivider() }

            item(key = "source-title") { SmallTitle("音源") }
            item(key = "source-select") {
                val options = listOf(Source.Netease, Source.Kugou, Source.KugouStd)
                OptionDropdownMenu(
                    entry = DropdownEntry(
                        items = options.map { src ->
                            DropdownItem(
                                text = src.label,
                                selected = currentSource == src,
                                onClick = { graph.musicRouter.switchSource(src) },
                            )
                        },
                    ),
                    title = "音乐音源",
                    summary = currentSource.label,
                )
            }
            item(key = "source-divider") { HorizontalDivider() }
            item(key = "source-fallback") {
                SwitchPreference(
                    checked = fallbackEnabled,
                    onCheckedChange = { graph.musicRouter.setFallbackEnabled(it) },
                    title = "失败自动回退网易云",
                    summary = "酷狗未取到完整音源时，按歌名与歌手自动匹配网易云完整版",
                )
            }
            item(key = "source-end") { HorizontalDivider() }

            item(key = "playback-title") { SmallTitle("播放") }
            item(key = "eq-preset") {
                OptionDropdownMenu(
                    entry = DropdownEntry(
                        items = EqPreset.entries.map { preset ->
                            DropdownItem(
                                text = preset.label,
                                selected = settings.eqPreset == preset,
                                onClick = {
                                    store.setEqPreset(preset)
                                    graph.playerController.applyEqualizer(preset)
                                },
                            )
                        },
                    ),
                    title = "均衡器预设",
                    summary = settings.eqPreset.label,
                )
            }
            item(key = "eq-divider") { HorizontalDivider() }
            item(key = "island-lyrics") {
                SwitchPreference(
                    checked = settings.islandLyrics,
                    onCheckedChange = { store.setIslandLyrics(it) },
                    title = "歌词显示在通知 / 灵动岛",
                    summary = "通知栏、锁屏与小米超级岛 / vivo 原子岛实时同步当前歌词",
                )
            }
            item(key = "playback-end") { HorizontalDivider() }

            item(key = "storage-title") { SmallTitle("存储与数据") }
            item(key = "clear-artwork") {
                ArrowPreference(
                    title = "清除封面缓存",
                    summary = "清理本机缓存的专辑封面，不影响收藏与歌单",
                    endActions = {
                        NexioText(
                            text = cacheSize?.let(::formatBytes) ?: "计算中…",
                            style = NexioTheme.textStyles.footnote1,
                            color = NexioTheme.colorScheme.onSurfaceVariantSummary,
                        )
                    },
                    onClick = {
                        graph.artworkLoader.clear()
                        cacheSize = 0L
                        Toast.makeText(context, "已清除封面缓存", Toast.LENGTH_SHORT).show()
                    },
                )
            }
            item(key = "clear-artwork-divider") { HorizontalDivider() }
            item(key = "clear-history") {
                ArrowPreference(
                    title = "清除搜索历史",
                    summary = "当前共 ${library.searchHistory.size} 条搜索记录",
                    enabled = library.searchHistory.isNotEmpty(),
                    onClick = {
                        graph.libraryStore.clearSearchHistory()
                        Toast.makeText(context, "已清除搜索历史", Toast.LENGTH_SHORT).show()
                    },
                )
            }
            item(key = "clear-recommend") {
                ArrowPreference(
                    title = "清除猜你想听缓存",
                    summary = "清空上次的推荐结果，不影响播放记录与音乐库",
                    onClick = {
                        graph.recommendationEngine.clearCache()
                        Toast.makeText(context, "已清除推荐缓存", Toast.LENGTH_SHORT).show()
                    },
                )
            }
            item(key = "clear-recommend-divider") { HorizontalDivider() }
            item(key = "model-manage") {
                val summary = when (val status = modelStatus) {
                    is ModelStatus.Ready -> "已下载 ${formatBytes(status.sizeBytes)} · 猜你想听本机推理"
                    is ModelStatus.Downloading -> "模型下载中 ${(status.fraction * 100).toInt()}%"
                    is ModelStatus.Verifying -> "模型校验中…"
                    is ModelStatus.Failed -> "模型异常，可进入猜你想听重新下载"
                    is ModelStatus.Absent -> if (status.partialBytes > 0L) {
                        "未下载完（已缓存 ${formatBytes(status.partialBytes)}）"
                    } else {
                        "未下载（约 378 MB，按需下载）"
                    }
                }
                ArrowPreference(
                    title = "本机小模型 Qwen3-0.6B",
                    summary = summary,
                    enabled = modelStatus is ModelStatus.Ready ||
                        (modelStatus as? ModelStatus.Absent)?.partialBytes?.let { it > 0L } == true,
                    onClick = { showDeleteModel = true },
                )
            }
            item(key = "storage-end") { HorizontalDivider() }

            item(key = "about-title") { SmallTitle("关于") }
            item(key = "about-app") {
                ArrowPreference(
                    title = "关于 SuchMusic",
                    summary = "版本 ${BuildConfig.VERSION_NAME} · Compose 原生重写",
                    onClick = { nav.push(AppRoute.About) },
                )
            }
            item(key = "about-divider-1") { HorizontalDivider() }
            item(key = "check-update") {
                ArrowPreference(
                    title = "检查更新",
                    summary = when {
                        updateState.available != null -> "发现新版本 v${updateState.available!!.versionName} · 应用内直接升级"
                        updateState.checking -> "正在检查…"
                        updateState.upToDate -> "已是最新版本 v${BuildConfig.VERSION_NAME}"
                        else -> "当前版本 v${BuildConfig.VERSION_NAME}（${BuildConfig.VERSION_CODE}）"
                    },
                    onClick = { nav.push(AppRoute.Update) },
                )
            }
            item(key = "check-update-divider") { HorizontalDivider() }
            item(key = "changelog") {
                ArrowPreference(
                    title = "更新日志",
                    onClick = { nav.push(AppRoute.Changelog) },
                )
            }
            item(key = "about-divider-2") { HorizontalDivider() }
            item(key = "agreement") {
                ArrowPreference(
                    title = "用户协议与隐私",
                    summary = "不登录、不收集、不上传",
                    onClick = { nav.push(AppRoute.Agreement) },
                )
            }
            item(key = "error-log-divider") { HorizontalDivider() }
            item(key = "error-log") {
                ArrowPreference(
                    title = "错误日志",
                    summary = if (CrashLog.latestFile(context) != null) "有最近一次异常记录" else "暂无崩溃记录",
                    onClick = { nav.push(AppRoute.ErrorLog) },
                )
            }
        }
    }

    OverlayDialog(
        show = showDeleteModel,
        title = "删除本机小模型？",
        summary = "会释放约 378 MB 空间；下次使用「猜你想听」时需要重新下载。播放记录与音乐库不受影响。",
        onDismissRequest = { showDeleteModel = false },
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.End),
        ) {
            FlatTextButton(
                text = "取消",
                onClick = { showDeleteModel = false },
                colors = ButtonDefaults.textButtonColors(),
                textColor = NexioTheme.colorScheme.primary,
            )
            FlatTextButton(
                text = "删除模型",
                onClick = {
                    showDeleteModel = false
                    scope.launch {
                        graph.modelManager.cancelDownload()
                        withContext(Dispatchers.IO) {
                            graph.recommendationEngine.releaseModel()
                            graph.modelManager.deleteAll()
                        }
                        Toast.makeText(context, "已删除本机小模型", Toast.LENGTH_SHORT).show()
                    }
                },
                colors = ButtonDefaults.textButtonColors(),
                textColor = NexioTheme.colorScheme.error,
            )
        }
    }
}
