package com.suchmusic.compose.ui.screens.settings

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.haooz.nexioui.arrowpreference.ArrowPreference
import com.haooz.nexioui.button.ButtonDefaults
import com.haooz.nexioui.button.FlatTextButton
import com.haooz.nexioui.card.CardDefaults
import com.haooz.nexioui.divider.HorizontalDivider
import com.haooz.nexioui.dropdown.DropdownEntry
import com.haooz.nexioui.dropdown.DropdownItem
import com.haooz.nexioui.dropdown.OptionDropdownMenu
import com.haooz.nexioui.overlaydialog.OverlayDialog
import com.haooz.nexioui.overscroll.overScrollVertical
import com.haooz.nexioui.scrolledge.scrollEdge
import com.haooz.nexioui.scrollhaptic.scrollEndHaptic
import com.haooz.nexioui.smalltitle.SmallTitle
import com.haooz.nexioui.switchpreference.SwitchPreference
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.nexioui.topappbar.collapsibleTopInset
import com.haooz.softglass.shape.ContinuousRoundedRectangle
import com.haooz.softglass.shape.continuousBorder
import com.suchmusic.compose.BuildConfig
import com.suchmusic.compose.core.CrashLog
import com.suchmusic.compose.core.formatBytes
import com.suchmusic.compose.data.store.EqPreset
import com.suchmusic.compose.data.store.MaterialLevel
import com.suchmusic.compose.data.store.ThemeMode
import com.suchmusic.compose.model.Source
import com.suchmusic.compose.recommend.ModelStatus
import com.suchmusic.compose.ui.components.PageScaffold
import com.suchmusic.compose.ui.components.currentDialogBackdrop
import com.suchmusic.compose.ui.nav.AppRoute
import com.suchmusic.compose.ui.nav.NavController
import com.suchmusic.compose.ui.theme.LocalGraph
import com.suchmusic.compose.ui.theme.SuchDesign
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 设置页（严格遵循 NexioUI 0.2.5 分组卡片 + 玻璃下拉采样 + 等宽弹窗按钮规范）。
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

    PageScaffold(title = "设置", onBack = { nav.pop() }, recordKey = "settings") { behavior, pads ->
        val dialogBackdrop = currentDialogBackdrop()
        val listState = rememberLazyListState()
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .scrollEdge(listState, behavior)
                .collapsibleTopInset(behavior)
                .overScrollVertical()
                .scrollEndHaptic(),
            contentPadding = pads,
        ) {
            item(key = "appearance-title") { SmallTitle("外观") }
            item(key = "appearance-group") {
                SettingsGroup {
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
                        liquidGlassBackdrop = dialogBackdrop,
                    )
                    HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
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
                        liquidGlassBackdrop = dialogBackdrop,
                    )
                    HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                    SwitchPreference(
                        checked = settings.dynamicColor,
                        onCheckedChange = { store.setDynamicColor(it) },
                        title = "动态取色",
                        summary = "跟随系统壁纸主色生成强调色（Android 8.1+）",
                    )
                    HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                    SwitchPreference(
                        checked = settings.dynamicBackground,
                        onCheckedChange = { store.setDynamicBackground(it) },
                        title = "动态背景",
                        summary = "用主题色与封面主色绘制柔和光晕背景",
                    )
                }
            }

            item(key = "source-title") { SmallTitle("音源与播放") }
            item(key = "source-group") {
                SettingsGroup {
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
                        title = "默认音源",
                        summary = currentSource.label,
                        liquidGlassBackdrop = dialogBackdrop,
                    )
                    HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                    SwitchPreference(
                        checked = fallbackEnabled,
                        onCheckedChange = { graph.musicRouter.setFallbackEnabled(it) },
                        title = "跨源自动补全完整版",
                        summary = "网易云或酷狗遇到 VIP/试听限制时，自动匹配另一音源的完整版",
                    )
                    HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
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
                        liquidGlassBackdrop = dialogBackdrop,
                    )
                    HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                    SwitchPreference(
                        checked = settings.islandLyrics,
                        onCheckedChange = { store.setIslandLyrics(it) },
                        title = "通知栏与灵动岛歌词",
                        summary = "支持小米超级岛、ColorOS 流体云、vivo 原子岛、魅族状态栏与 Android 16 实况胶囊",
                    )
                }
            }

            item(key = "storage-title") { SmallTitle("存储与智能推荐") }
            item(key = "storage-group") {
                SettingsGroup {
                    ArrowPreference(
                        title = "清除封面与接口缓存",
                        summary = "释放本机缓存的专辑封面与短时查询缓存，不影响收藏",
                        endActions = {
                            NexioText(
                                text = cacheSize?.let(::formatBytes) ?: "计算中…",
                                style = NexioTheme.textStyles.footnote1,
                                color = NexioTheme.colorScheme.onSurfaceVariantSummary,
                            )
                        },
                        onClick = {
                            graph.artworkLoader.clear()
                            graph.musicRouter.clearMemoryCaches()
                            cacheSize = 0L
                            Toast.makeText(context, "已清除缓存", Toast.LENGTH_SHORT).show()
                        },
                    )
                    HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                    ArrowPreference(
                        title = "清除搜索历史",
                        summary = "当前共 ${library.searchHistory.size} 条搜索记录",
                        enabled = library.searchHistory.isNotEmpty(),
                        onClick = {
                            graph.libraryStore.clearSearchHistory()
                            Toast.makeText(context, "已清除搜索历史", Toast.LENGTH_SHORT).show()
                        },
                    )
                    HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                    ArrowPreference(
                        title = "清除猜你想听缓存",
                        summary = "清空当前推荐列表，保留已学会的口味权重",
                        onClick = {
                            graph.recommendationEngine.clearCache()
                            Toast.makeText(context, "已清除推荐缓存", Toast.LENGTH_SHORT).show()
                        },
                    )
                    HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                    ArrowPreference(
                        title = "重置推荐口味学习",
                        summary = "清空「不感兴趣」屏蔽与在线正负反馈权重",
                        onClick = {
                            graph.recommendationEngine.resetFeedback()
                            graph.recommendationEngine.clearCache()
                            Toast.makeText(context, "已重置推荐偏好学习", Toast.LENGTH_SHORT).show()
                        },
                    )
                    HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                    val summary = when (val status = modelStatus) {
                        is ModelStatus.Ready -> "已下载 ${formatBytes(status.sizeBytes)} · 推理后 45 秒自动释放内存"
                        is ModelStatus.Downloading -> "模型下载中 ${(status.fraction * 100).toInt()}%"
                        is ModelStatus.Verifying -> "模型校验中…"
                        is ModelStatus.Failed -> "模型异常，可进入猜你想听重新下载"
                        is ModelStatus.Absent -> if (status.partialBytes > 0L) {
                            "未下载完（已缓存 ${formatBytes(status.partialBytes)}）"
                        } else {
                            "未下载（可选，约 378 MB；不下载也可直接使用智能推荐）"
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
            }

            item(key = "about-title") { SmallTitle("关于") }
            item(key = "about-group") {
                SettingsGroup {
                    ArrowPreference(
                        title = "关于 SuchMusic",
                        summary = "版本 ${BuildConfig.VERSION_NAME} · NexioUI 0.2.5",
                        onClick = { nav.push(AppRoute.About) },
                    )
                    HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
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
                    HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                    ArrowPreference(
                        title = "更新日志",
                        onClick = { nav.push(AppRoute.Changelog) },
                    )
                    HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                    ArrowPreference(
                        title = "用户协议与隐私",
                        summary = "不收集、不上传听歌记录",
                        onClick = { nav.push(AppRoute.Agreement) },
                    )
                    HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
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
            summary = "会释放约 378 MB 空间；删除后「猜你想听」仍可继续使用内置智能口味引擎。",
            liquidGlassBackdrop = dialogBackdrop,
            enableWindowDim = true,
            onDismissRequest = { showDeleteModel = false },
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                FlatTextButton(
                    text = "取消",
                    onClick = { showDeleteModel = false },
                    colors = ButtonDefaults.textButtonColors(),
                    modifier = Modifier.weight(1f),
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
                    textColor = NexioTheme.colorScheme.error,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun SettingsGroup(content: @Composable ColumnScope.() -> Unit) {
    val shape = remember { ContinuousRoundedRectangle(CardDefaults.CornerRadius) }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 2.dp)
            .clip(shape)
            .background(NexioTheme.colorScheme.surfaceContainer)
            .continuousBorder(0.75.dp, SuchDesign.cardBorder(), CardDefaults.CornerRadius)
            .padding(vertical = 4.dp),
        content = content,
    )
}
