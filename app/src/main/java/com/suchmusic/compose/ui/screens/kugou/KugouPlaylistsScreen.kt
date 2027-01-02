package com.suchmusic.compose.ui.screens.kugou

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import com.haooz.nexioui.button.Button
import com.haooz.nexioui.button.ButtonDefaults
import com.haooz.nexioui.card.Card
import com.haooz.nexioui.card.CardDefaults
import com.haooz.nexioui.dropdown.DropdownEntry
import com.haooz.nexioui.dropdown.DropdownItem
import com.haooz.nexioui.dropdown.OptionDropdownMenu
import com.haooz.nexioui.icon.NexioIcons
import com.haooz.nexioui.icon.extended.Music
import com.haooz.nexioui.overscroll.overScrollVertical
import com.haooz.nexioui.progressindicator.CircularProgressIndicator
import com.haooz.nexioui.scrolledge.scrollEdge
import com.haooz.nexioui.scrollhaptic.scrollEndHaptic
import com.haooz.nexioui.smalltitle.SmallTitle
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.textfield.TextField
import com.haooz.nexioui.theme.NexioTheme
import com.suchmusic.compose.core.formatCount
import com.suchmusic.compose.kugou.KugouApi
import com.suchmusic.compose.kugou.KugouPlatform
import com.suchmusic.compose.model.PlaylistSummary
import com.suchmusic.compose.model.Source
import com.suchmusic.compose.ui.components.Artwork
import com.suchmusic.compose.ui.components.EmptyState
import com.suchmusic.compose.ui.components.LoadingState
import com.suchmusic.compose.ui.components.PageRecordOnChange
import com.suchmusic.compose.ui.components.PageScaffold
import com.suchmusic.compose.ui.components.currentDialogBackdrop
import com.suchmusic.compose.ui.nav.AppRoute
import com.suchmusic.compose.ui.nav.NavController
import com.suchmusic.compose.ui.theme.LocalGraph
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

/**
 * 酷狗歌单总页：导入歌单（链接 / 分享文案 / ID）+ 我的酷狗歌单（登录态）+ 推荐歌单 + 排行榜 + 每日推荐 / 私人 FM。
 */
@Composable
fun KugouPlaylistsScreen(nav: NavController) {
    val graph = LocalGraph.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val accounts by graph.kugouCredentials.accounts.collectAsState()
    val currentSource by graph.musicRouter.currentSource.collectAsState()

    val defaultImportPlatform = remember {
        when {
            graph.kugouCredentials.hasCredentials(KugouPlatform.Lite) -> KugouPlatform.Lite
            graph.kugouCredentials.hasCredentials(KugouPlatform.Standard) -> KugouPlatform.Standard
            currentSource == Source.KugouStd -> KugouPlatform.Standard
            else -> KugouPlatform.Lite
        }
    }
    var importPlatform by remember { mutableStateOf(defaultImportPlatform) }
    var importText by remember { mutableStateOf("") }
    var importing by remember { mutableStateOf(false) }

    var loading by remember { mutableStateOf(true) }
    var topPlaylists by remember { mutableStateOf<List<PlaylistSummary>>(emptyList()) }
    var ranks by remember { mutableStateOf<List<PlaylistSummary>>(emptyList()) }
    var myGroups by remember { mutableStateOf<List<Pair<KugouPlatform, List<PlaylistSummary>>>>(emptyList()) }
    var reloadKey by remember { mutableStateOf(0) }

    suspend fun loadAll() {
        loading = true
        coroutineScope {
            val lite = graph.kugouLiteApi
            val std = graph.kugouStdApi
            val activeApi = if (importPlatform == KugouPlatform.Lite) lite else std
            val topDeferred = async { runCatching { activeApi.topPlaylists(24) }.getOrDefault(emptyList()) }
            val rankDeferred = async { runCatching { activeApi.topRanks() }.getOrDefault(emptyList()) }
            val myDeferred = async {
                val groups = ArrayList<Pair<KugouPlatform, List<PlaylistSummary>>>()
                for (p in KugouPlatform.entries) {
                    if (graph.kugouCredentials.hasCredentials(p)) {
                        val a: KugouApi = if (p == KugouPlatform.Lite) lite else std
                        val list = runCatching { a.userPlaylists() }.getOrDefault(emptyList())
                        groups += p to list
                    }
                }
                groups
            }
            topPlaylists = topDeferred.await()
            ranks = rankDeferred.await()
            myGroups = myDeferred.await()
        }
        loading = false
    }

    LaunchedEffect(reloadKey, importPlatform) { loadAll() }

    PageScaffold(
        title = "酷狗歌单",
        onBack = { nav.pop() },
        recordKey = "kugou-playlists-${importPlatform.name}",
    ) { behavior, pads ->
        val dialogBackdrop = currentDialogBackdrop()
        PageRecordOnChange(loading, topPlaylists.size, ranks.size, myGroups.size)
        val listState = rememberLazyListState()
        if (loading && topPlaylists.isEmpty() && ranks.isEmpty()) {
            Box(
                modifier = Modifier.fillMaxSize().padding(top = pads.calculateTopPadding()),
                contentAlignment = Alignment.Center,
            ) {
                LoadingState(text = "正在加载酷狗歌单…")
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
                // 导入歌单
                item(key = "import-title") { SmallTitle(text = "导入歌单", modifier = Modifier.padding(start = 20.dp)) }
                item(key = "import-card") {
                    Card(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
                        cornerRadius = CardDefaults.CornerRadius,
                        insideMargin = PaddingValues(16.dp),
                        colors = CardDefaults.defaultColors(color = NexioTheme.colorScheme.surfaceContainer),
                    ) {
                        OptionDropdownMenu(
                            entry = DropdownEntry(
                                items = KugouPlatform.entries.map { p ->
                                    DropdownItem(
                                        text = p.label,
                                        selected = importPlatform == p,
                                        onClick = { importPlatform = p },
                                    )
                                },
                            ),
                            title = "解析音源平台",
                            summary = importPlatform.label,
                            liquidGlassBackdrop = dialogBackdrop,
                            insideMargin = PaddingValues(horizontal = 0.dp, vertical = 6.dp),
                        )
                        TextField(
                            value = importText,
                            onValueChange = { importText = it },
                            label = "粘贴酷狗歌单链接、分享文案或 ID（如 collection_3_...）",
                            useLabelAsPlaceholder = true,
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
                        )
                        Button(
                            onClick = {
                                if (importing) return@Button
                                val text = importText.trim()
                                if (text.isEmpty()) {
                                    Toast.makeText(context, "请粘贴酷狗歌单链接或 ID", Toast.LENGTH_SHORT).show()
                                    return@Button
                                }
                                importing = true
                                val api = if (importPlatform == KugouPlatform.Lite) graph.kugouLiteApi else graph.kugouStdApi
                                scope.launch {
                                    val gcid = api.resolvePlaylistId(text)
                                    if (gcid == null) {
                                        importing = false
                                        Toast.makeText(context, "无法识别歌单，请检查链接或直接粘贴歌单 ID", Toast.LENGTH_SHORT).show()
                                        return@launch
                                    }
                                    val info = runCatching { api.playlistInfo(gcid) }.getOrNull()
                                    importing = false
                                    importText = ""
                                    nav.push(
                                        AppRoute.PlaylistDetail(
                                            id = gcid,
                                            name = info?.name ?: "酷狗歌单",
                                            coverUrl = info?.coverUrl,
                                            source = importPlatform.source,
                                        ),
                                    )
                                }
                            },
                            enabled = !importing,
                            colors = ButtonDefaults.buttonColorsPrimary(),
                            modifier = Modifier.padding(top = 12.dp),
                        ) {
                            if (importing) {
                                CircularProgressIndicator(progress = null, size = 16.dp, strokeWidth = 2.dp)
                                Spacer(Modifier.width(8.dp))
                            }
                            NexioText("解析并打开歌单", style = NexioTheme.textStyles.button)
                        }
                    }
                }

                // 每日推荐 / 私人 FM 快捷入口
                item(key = "quick-title") { SmallTitle(text = "推荐与电台", modifier = Modifier.padding(start = 20.dp)) }
                item(key = "quick-card") {
                    Card(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                        cornerRadius = CardDefaults.CornerRadius,
                        insideMargin = PaddingValues(vertical = 4.dp),
                        colors = CardDefaults.defaultColors(color = NexioTheme.colorScheme.surfaceContainer),
                    ) {
                        ArrowPreference(
                            title = "酷狗每日推荐",
                            summary = "概念版每日精选 30 首（免登录可用）",
                            onClick = { nav.push(AppRoute.KugouFeed("daily", "lite")) },
                        )
                        ArrowPreference(
                            title = "酷狗私人 FM",
                            summary = if (accounts[KugouPlatform.Lite]?.isLoggedIn == true) {
                                "概念版个性化电台"
                            } else {
                                "未登录概念版，将用每日推荐兜底（登录后更准）"
                            },
                            onClick = { nav.push(AppRoute.KugouFeed("personal_fm", "lite")) },
                        )
                    }
                }

                // 我的酷狗歌单
                item(key = "my-title") { SmallTitle(text = "我的酷狗歌单", modifier = Modifier.padding(start = 20.dp)) }
                if (myGroups.isEmpty()) {
                    item(key = "my-empty") {
                        Card(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
                            cornerRadius = CardDefaults.CornerRadius,
                            insideMargin = PaddingValues(16.dp),
                            colors = CardDefaults.defaultColors(color = NexioTheme.colorScheme.surfaceContainer),
                        ) {
                            NexioText(
                                text = "登录酷狗账号后即可查看你收藏的歌单",
                                style = NexioTheme.textStyles.body2,
                                color = NexioTheme.colorScheme.onSurfaceVariant,
                            )
                            Button(
                                onClick = { nav.push(AppRoute.KugouAccount("lite")) },
                                colors = ButtonDefaults.buttonColorsPrimary(),
                                modifier = Modifier.padding(top = 12.dp),
                            ) {
                                NexioText("扫码登录酷狗概念版", style = NexioTheme.textStyles.button)
                            }
                        }
                    }
                } else {
                    for ((p, list) in myGroups) {
                        item(key = "my-group-${p.code}") {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                NexioText(
                                    text = "${p.label}（${list.size}）",
                                    style = NexioTheme.textStyles.footnote1,
                                    color = NexioTheme.colorScheme.onSurfaceVariantSummary,
                                    modifier = Modifier.padding(start = 20.dp, top = 8.dp, bottom = 6.dp),
                                )
                                Card(
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                                    cornerRadius = CardDefaults.CornerRadius,
                                    insideMargin = PaddingValues(vertical = 4.dp),
                                    colors = CardDefaults.defaultColors(color = NexioTheme.colorScheme.surfaceContainer),
                                ) {
                                    if (list.isEmpty()) {
                                        NexioText(
                                            text = "这个账号下还没有歌单",
                                            style = NexioTheme.textStyles.footnote1,
                                            color = NexioTheme.colorScheme.onSurfaceVariantSummary,
                                            modifier = Modifier.padding(16.dp),
                                        )
                                    } else {
                                        list.forEach { summary ->
                                            PlaylistSummaryRow(
                                                summary = summary,
                                                onClick = { nav.push(summary.toDetailRoute()) },
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // 推荐歌单
                item(key = "rec-title") { SmallTitle(text = "推荐歌单（${importPlatform.label}）", modifier = Modifier.padding(start = 20.dp)) }
                items(topPlaylists, key = { "rec-${it.id}" }) { summary ->
                    Card(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 3.dp),
                        cornerRadius = CardDefaults.CornerRadius,
                        insideMargin = PaddingValues(0.dp),
                        colors = CardDefaults.defaultColors(color = NexioTheme.colorScheme.surfaceContainer),
                    ) {
                        PlaylistSummaryRow(summary = summary, onClick = { nav.push(summary.toDetailRoute()) })
                    }
                }

                // 排行榜
                item(key = "rank-title") { SmallTitle(text = "酷狗排行榜", modifier = Modifier.padding(start = 20.dp)) }
                item(key = "rank-card") {
                    Card(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                        cornerRadius = CardDefaults.CornerRadius,
                        insideMargin = PaddingValues(vertical = 4.dp),
                        colors = CardDefaults.defaultColors(color = NexioTheme.colorScheme.surfaceContainer),
                    ) {
                        if (ranks.isEmpty()) {
                            EmptyState(
                                icon = NexioIcons.Music,
                                title = "排行榜加载失败",
                                subtitle = "下拉或点击重试",
                                actionText = "重新加载",
                                onAction = { reloadKey++ },
                            )
                        } else {
                            ranks.forEach { summary ->
                                ArrowPreference(
                                    title = summary.name,
                                    summary = buildString {
                                        if (summary.playCount > 0L) append("${formatCount(summary.playCount)} 次播放")
                                        else append("酷狗官方榜单")
                                    },
                                    onClick = { nav.push(summary.toDetailRoute()) },
                                )
                            }
                        }
                    }
                }

                item(key = "bottom-space") { Spacer(Modifier.padding(bottom = 12.dp)) }
            }
        }
    }
}

@Composable
private fun PlaylistSummaryRow(summary: PlaylistSummary, onClick: () -> Unit) {
    ArrowPreference(
        title = summary.name,
        summary = summary.description?.takeIf { it.isNotBlank() }
            ?: summary.trackCount.takeIf { it > 0 }?.let { "$it 首" }
            ?: summary.source.label,
        startAction = {
            Row(modifier = Modifier.width(54.dp), verticalAlignment = Alignment.CenterVertically) {
                Artwork(url = summary.coverUrl, size = 42.dp, cornerRadius = 12.dp)
            }
        },
        onClick = onClick,
    )
}

private fun PlaylistSummary.toDetailRoute(): AppRoute.PlaylistDetail =
    AppRoute.PlaylistDetail(id = id, name = name, coverUrl = coverUrl, source = source)
