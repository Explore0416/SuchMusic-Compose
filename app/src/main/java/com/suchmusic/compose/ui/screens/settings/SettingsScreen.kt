package com.suchmusic.compose.ui.screens.settings

import android.widget.Toast
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.haooz.nexioui.arrowpreference.ArrowPreference
import com.haooz.nexioui.divider.HorizontalDivider
import com.haooz.nexioui.dropdown.DropdownEntry
import com.haooz.nexioui.dropdown.DropdownItem
import com.haooz.nexioui.dropdown.OptionDropdownMenu
import com.haooz.nexioui.scrolledge.scrollEdge
import com.haooz.nexioui.smalltitle.SmallTitle
import com.haooz.nexioui.switchpreference.SwitchPreference
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.theme.NexioTheme
import com.suchmusic.compose.BuildConfig
import com.suchmusic.compose.core.formatBytes
import com.suchmusic.compose.data.store.EqPreset
import com.suchmusic.compose.data.store.MaterialLevel
import com.suchmusic.compose.data.store.ThemeMode
import com.suchmusic.compose.ui.components.PageScaffold
import com.suchmusic.compose.ui.nav.AppRoute
import com.suchmusic.compose.ui.nav.NavController
import com.suchmusic.compose.ui.theme.LocalGraph

/**
 * 设置页：外观 / 播放 / 存储与数据 / 关于。所有选项即时生效并持久化。
 */
@Composable
fun SettingsScreen(nav: NavController) {
    val graph = LocalGraph.current
    val store = graph.settingsStore
    val settings by store.state.collectAsState()
    val library by graph.libraryStore.state.collectAsState()
    val context = LocalContext.current
    var cacheSize by remember { mutableStateOf<Long?>(null) }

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
                    onClick = { nav.push(AppRoute.Agreement) },
                )
            }
        }
    }
}
