package com.suchmusic.compose.ui.screens.kugou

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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.haooz.nexioui.button.Button
import com.haooz.nexioui.button.ButtonDefaults
import com.haooz.nexioui.icon.NexioIcons
import com.haooz.nexioui.icon.extended.Music
import com.haooz.nexioui.icon.extended.Play
import com.haooz.nexioui.overscroll.overScrollVertical
import com.haooz.nexioui.scrolledge.scrollEdge
import com.haooz.nexioui.scrollhaptic.scrollEndHaptic
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.theme.NexioTheme
import com.suchmusic.compose.kugou.KugouPlatform
import com.suchmusic.compose.model.Song
import com.suchmusic.compose.ui.components.AppIcon
import com.suchmusic.compose.ui.components.EmptyState
import com.suchmusic.compose.ui.components.LoadingState
import com.suchmusic.compose.ui.components.PageRecordOnChange
import com.suchmusic.compose.ui.components.PageScaffold
import com.suchmusic.compose.ui.components.SongRow
import com.suchmusic.compose.ui.components.currentDialogBackdrop
import com.suchmusic.compose.ui.nav.AppRoute
import com.suchmusic.compose.ui.nav.NavController
import com.suchmusic.compose.ui.screens.sheets.SongActionOverlayHost
import com.suchmusic.compose.ui.theme.LocalGraph

/** 酷狗专题歌曲列表：每日推荐 / 私人 FM（与自建歌单共用播放器与收藏能力）。 */
@Composable
fun KugouFeedScreen(route: AppRoute.KugouFeed, nav: NavController) {
    val graph = LocalGraph.current
    val platform = KugouPlatform.fromCode(route.platformCode)
    val api = if (platform == KugouPlatform.Lite) graph.kugouLiteApi else graph.kugouStdApi
    val accounts by graph.kugouCredentials.accounts.collectAsState()
    val library by graph.libraryStore.state.collectAsState()
    val playerState by graph.playerController.state.collectAsState()
    val currentKey = playerState.current?.key
    val likedKeys = remember(library.liked) { library.liked.mapTo(HashSet()) { it.key } }

    val isFm = route.kind == "personal_fm"
    val title = if (isFm) "酷狗私人 FM" else "${platform.label} · 每日推荐"

    var loading by remember { mutableStateOf(true) }
    var songs by remember { mutableStateOf<List<Song>>(emptyList()) }
    var subtitle by remember { mutableStateOf("") }
    var retryToken by remember { mutableStateOf(0) }
    var actionSong by remember { mutableStateOf<Song?>(null) }

    LaunchedEffect(platform, isFm, retryToken) {
        loading = true
        if (isFm) {
            val fm = runCatching { api.personalFm() }.getOrDefault(emptyList())
            if (fm.isNotEmpty()) {
                songs = fm
                subtitle = "${platform.label}登录态个性化推荐"
            } else {
                // 未登录或私人 FM 暂空：与旧版 Flutter 一致，用每日推荐兜底
                val daily = runCatching { api.dailyRecommend() }.getOrDefault(emptyList())
                songs = daily
                subtitle = if (accounts[platform]?.isLoggedIn != true) {
                    "未登录 ${platform.label}，已用每日推荐播放"
                } else {
                    "私人 FM 暂未返回内容，已用每日推荐兜底"
                }
            }
        } else {
            songs = runCatching { api.dailyRecommend() }.getOrDefault(emptyList())
            subtitle = "酷狗每日精选（免登录可用）"
        }
        loading = false
    }

    PageScaffold(
        title = title,
        onBack = { nav.pop() },
        recordKey = "kugou-feed-${route.platformCode}-${route.kind}",
    ) { behavior, pads ->
        val dialogBackdrop = currentDialogBackdrop()
        PageRecordOnChange(loading, songs.size, currentKey)
        val listState = rememberLazyListState()
        when {
            loading -> Box(
                modifier = Modifier.fillMaxSize().padding(top = pads.calculateTopPadding()),
                contentAlignment = Alignment.Center,
            ) {
                LoadingState(text = "正在为你取歌…")
            }

            songs.isEmpty() -> Box(
                modifier = Modifier.fillMaxSize().padding(top = pads.calculateTopPadding()),
                contentAlignment = Alignment.Center,
            ) {
                EmptyState(
                    icon = NexioIcons.Music,
                    title = "暂时没有取到歌曲",
                    subtitle = "检查网络后重试",
                    actionText = "重试",
                    onAction = { retryToken++ },
                )
            }

            else -> LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxSize()
                    .overScrollVertical()
                    .scrollEndHaptic()
                    .scrollEdge(listState, behavior),
                contentPadding = pads,
            ) {
                item(key = "feed-header") {
                    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
                        NexioText(
                            text = "${songs.size} 首",
                            style = NexioTheme.textStyles.title3.copy(fontWeight = FontWeight.SemiBold),
                        )
                        NexioText(
                            text = subtitle,
                            style = NexioTheme.textStyles.footnote1,
                            color = NexioTheme.colorScheme.onSurfaceVariantSummary,
                            modifier = Modifier.padding(top = 4.dp),
                        )
                        Row(modifier = Modifier.padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Button(
                                onClick = {
                                    graph.playerController.playQueue(songs, 0)
                                    nav.push(AppRoute.Player)
                                },
                                colors = ButtonDefaults.buttonColorsPrimary(),
                            ) {
                                AppIcon(
                                    icon = NexioIcons.Play,
                                    contentDescription = null,
                                    tint = NexioTheme.colorScheme.onPrimary,
                                    size = 18.dp,
                                )
                                Spacer(Modifier.width(6.dp))
                                NexioText("播放全部", style = NexioTheme.textStyles.button)
                            }
                        }
                    }
                }
                itemsIndexed(songs, key = { index, song -> "${song.key}#$index" }) { index, song ->
                    SongRow(
                        song = song,
                        isPlaying = song.key == currentKey,
                        isLiked = song.key in likedKeys,
                        onToggleLike = { graph.libraryStore.toggleLike(song) },
                        onMore = { actionSong = song },
                        onClick = {
                            graph.playerController.playQueue(songs, index)
                            nav.push(AppRoute.Player)
                        },
                    )
                }
            }
        }

        SongActionOverlayHost(
            song = actionSong,
            isLiked = actionSong?.let { it.key in likedKeys } == true,
            backdrop = dialogBackdrop,
            onDismiss = { actionSong = null },
        )
    }
}
