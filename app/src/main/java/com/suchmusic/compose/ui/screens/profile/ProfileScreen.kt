package com.suchmusic.compose.ui.screens.profile

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.haooz.nexioui.arrowpreference.ArrowPreference
import com.haooz.nexioui.card.Card
import com.haooz.nexioui.card.CardDefaults
import com.haooz.nexioui.divider.HorizontalDivider
import com.haooz.nexioui.icon.NexioIcons
import com.haooz.nexioui.icon.extended.Contacts
import com.haooz.nexioui.overlaydialog.overlayDialogBackdrop
import com.haooz.nexioui.smalltitle.SmallTitle
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.softglass.shape.continuousSurface
import com.suchmusic.compose.LocalAppContainer
import com.suchmusic.compose.ui.components.AppIcon
import com.suchmusic.compose.ui.components.LocalPageBackdrop
import com.suchmusic.compose.ui.nav.AppRoute
import com.suchmusic.compose.ui.nav.NavController
import com.suchmusic.compose.ui.screens.misc.AppVersion
import com.suchmusic.compose.ui.screens.sheets.LoginSheet

/**
 * 我的 / 资料：本机统计（队列、搜索历史、当前曲目）+ 入口列表。
 *
 * 头像与昵称 P0 占位（无登录态），退出登录是真实清理（清昵称 + 搜索历史）。
 */
@Composable
fun ProfileScreen(
    nav: NavController,
    padding: PaddingValues,
    bottomInset: Dp,
) {
    val container = LocalAppContainer.current
    val store = container.settingsStore
    val settings by store.state.collectAsState()
    val playerState by container.playerController.state.collectAsState()
    var showLogin by remember { mutableStateOf(false) }

    Box(modifier = Modifier.fillMaxSize().padding(padding)) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = bottomInset),
        ) {
            item(key = "profile-card") {
                Card(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                    cornerRadius = CardDefaults.CornerRadius,
                    insideMargin = PaddingValues(16.dp),
                    colors = CardDefaults.defaultColors(color = NexioTheme.colorScheme.surfaceContainer),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(56.dp)
                                .continuousSurface(
                                    color = NexioTheme.colorScheme.primaryContainer,
                                    cornerRadius = 18.dp,
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            AppIcon(
                                icon = NexioIcons.Contacts,
                                contentDescription = null,
                                tint = NexioTheme.colorScheme.onPrimaryContainer,
                            )
                        }
                        Column(modifier = Modifier.weight(1f).padding(start = 14.dp)) {
                            NexioText(
                                text = settings.loggedInNickname ?: "未登录",
                                style = NexioTheme.textStyles.title4,
                            )
                            NexioText(
                                text = "网易云免登录即可搜索与播放",
                                style = NexioTheme.textStyles.footnote1,
                                color = NexioTheme.colorScheme.onSurfaceVariantSummary,
                                modifier = Modifier.padding(top = 4.dp),
                            )
                        }
                    }
                }
            }

            item(key = "stats-title") { SmallTitle("本机统计") }
            item(key = "stats") {
                Card(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                    cornerRadius = CardDefaults.CornerRadius,
                    insideMargin = PaddingValues(16.dp),
                    colors = CardDefaults.defaultColors(color = NexioTheme.colorScheme.surfaceContainer),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        StatCell(title = "队列", value = "${playerState.queue.size} 首")
                        StatCell(title = "搜索历史", value = "${settings.searchHistory.size} 条")
                        StatCell(
                            title = "正在播放",
                            value = playerState.current?.name ?: "—",
                        )
                    }
                }
            }

            item(key = "entries-title") { SmallTitle("入口") }
            item(key = "entry-settings") {
                ArrowPreference(
                    title = "设置",
                    summary = "外观 / 音源 / 数据 / 关于",
                    onClick = { nav.push(AppRoute.Settings) },
                )
            }
            item(key = "entry-about-divider") { HorizontalDivider() }
            item(key = "entry-about") {
                ArrowPreference(
                    title = "关于 SuchMusic",
                    summary = "版本 $AppVersion",
                    onClick = { nav.push(AppRoute.About) },
                )
            }
            item(key = "entry-account-divider") { HorizontalDivider() }
            item(key = "entry-account") {
                if (settings.loggedInNickname == null) {
                    ArrowPreference(
                        title = "登录",
                        summary = "P1 接入酷狗概念版登录",
                        onClick = { showLogin = true },
                    )
                } else {
                    ArrowPreference(
                        title = "退出登录",
                        summary = "清除昵称与搜索历史",
                        onClick = { store.signOut() },
                    )
                }
            }
        }

        LoginSheet(
            show = showLogin,
            backdrop = overlayDialogBackdrop(LocalPageBackdrop.current),
            onDismissRequest = { showLogin = false },
        )
    }
}

@Composable
private fun StatCell(title: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        NexioText(
            text = value,
            style = NexioTheme.textStyles.headline1,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        NexioText(
            text = title,
            style = NexioTheme.textStyles.footnote1,
            color = NexioTheme.colorScheme.onSurfaceVariantSummary,
            modifier = Modifier.padding(top = 2.dp),
        )
    }
}
