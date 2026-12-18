package com.suchmusic.compose.ui.screens.settings

import android.widget.Toast
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.haooz.nexioui.arrowpreference.ArrowPreference
import com.haooz.nexioui.basiccomponent.BasicComponent
import com.haooz.nexioui.divider.HorizontalDivider
import com.haooz.nexioui.dropdown.DropdownEntry
import com.haooz.nexioui.dropdown.DropdownItem
import com.haooz.nexioui.dropdown.OptionDropdownMenu
import com.haooz.nexioui.material.NexioMaterialLevel
import com.haooz.nexioui.overlaydialog.overlayDialogBackdrop
import com.haooz.nexioui.scrolledge.scrollEdge
import com.haooz.nexioui.smalltitle.SmallTitle
import com.haooz.nexioui.switchpreference.SwitchPreference
import com.suchmusic.compose.LocalAppContainer
import com.suchmusic.compose.data.model.SongSource
import com.suchmusic.compose.settings.ThemeMode
import com.suchmusic.compose.settings.label
import com.suchmusic.compose.ui.components.LocalPageBackdrop
import com.suchmusic.compose.ui.components.PageScaffold
import com.suchmusic.compose.ui.components.SourceSwitcher
import com.suchmusic.compose.ui.nav.AppRoute
import com.suchmusic.compose.ui.nav.NavController
import com.suchmusic.compose.ui.screens.misc.AppVersion
import com.suchmusic.compose.ui.screens.sheets.LoginSheet

/**
 * 设置页：外观 / 音源 / 数据 / 关于 四组（ARCH T10）。
 *
 * 外观三项改完当帧生效——`SettingsStore` 写的是 `StateFlow`，`AppRoot` 订阅它重建 `NexioTheme`。
 */
@Composable
fun SettingsScreen(nav: NavController) {
    val container = LocalAppContainer.current
    val store = container.settingsStore
    val settings by store.state.collectAsState()
    val context = LocalContext.current
    var showLogin by remember { mutableStateOf(false) }

    PageScaffold(title = "设置", onBack = { nav.pop() }) { behavior, pads ->
        val listState = rememberLazyListState()
        Box(modifier = Modifier.fillMaxSize()) {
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
                item(key = "theme-mode-divider") { HorizontalDivider() }
                item(key = "material-level") {
                    OptionDropdownMenu(
                        entry = DropdownEntry(
                            items = NexioMaterialLevel.entries.map { level ->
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
                        summary = "跟随壁纸取色，Android 8.1 以上生效",
                    )
                }
                item(key = "appearance-end") { HorizontalDivider() }

                item(key = "source-title") { SmallTitle("音源") }
                item(key = "source-switcher") {
                    BasicComponent(
                        title = "当前音源",
                        summary = "P0 只接网易云；酷狗概念版 P1 支持",
                        bottomAction = {
                            SourceSwitcher(
                                selected = settings.source,
                                onSelect = { picked ->
                                    if (picked == SongSource.Netease) {
                                        store.setSource(picked)
                                    } else {
                                        // P0 不切实现，只提示（ARCH A7）
                                        Toast.makeText(context, "酷狗概念版将在 P1 支持", Toast.LENGTH_SHORT).show()
                                    }
                                },
                                backdrop = LocalPageBackdrop.current,
                            )
                        },
                    )
                }
                item(key = "source-end") { HorizontalDivider() }
                item(key = "account") {
                    ArrowPreference(
                        title = "账号",
                        summary = settings.loggedInNickname ?: "未登录（网易云免登录可用）",
                        onClick = { showLogin = true },
                    )
                }

                item(key = "data-title") { SmallTitle("数据") }
                item(key = "clear-history") {
                    ArrowPreference(
                        title = "清空搜索历史",
                        summary = "当前 ${settings.searchHistory.size} 条",
                        onClick = { store.clearSearchHistory() },
                    )
                }
                item(key = "data-end") { HorizontalDivider() }

                item(key = "about-title") { SmallTitle("关于") }
                item(key = "about") {
                    ArrowPreference(
                        title = "关于 SuchMusic",
                        summary = "版本 $AppVersion",
                        onClick = { nav.push(AppRoute.About) },
                    )
                }
                item(key = "changelog-divider") { HorizontalDivider() }
                item(key = "changelog") {
                    ArrowPreference(
                        title = "更新日志",
                        onClick = { nav.push(AppRoute.Changelog) },
                    )
                }
                item(key = "agreement-divider") { HorizontalDivider() }
                item(key = "agreement") {
                    ArrowPreference(
                        title = "用户协议与隐私政策",
                        onClick = { nav.push(AppRoute.Agreement) },
                    )
                }

                item(key = "lab-title") { SmallTitle("实验功能（P2）") }
                item(key = "local-music") {
                    ArrowPreference(
                        title = "本地音乐",
                        summary = "扫描本机音频（P2）",
                        onClick = { nav.push(AppRoute.LocalMusic) },
                    )
                }
                item(key = "auth-divider") { HorizontalDivider() }
                item(key = "third-party-auth") {
                    ArrowPreference(
                        title = "第三方授权",
                        summary = "开放平台授权列表（P2）",
                        onClick = { nav.push(AppRoute.ThirdPartyAuthList) },
                    )
                }
                item(key = "band-divider") { HorizontalDivider() }
                item(key = "band") {
                    ArrowPreference(
                        title = "手环",
                        summary = "手环控制与状态同步（P2）",
                        onClick = { nav.push(AppRoute.Band) },
                    )
                }
            }

            LoginSheet(
                show = showLogin,
                backdrop = overlayDialogBackdrop(LocalPageBackdrop.current),
                onDismissRequest = { showLogin = false },
            )
        }
    }
}
