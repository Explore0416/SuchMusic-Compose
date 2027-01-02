package com.suchmusic.compose.ui.screens.library

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.haooz.nexioui.button.Button
import com.haooz.nexioui.button.ButtonDefaults
import com.haooz.nexioui.icon.NexioIcons
import com.haooz.nexioui.icon.extended.Folder
import com.haooz.nexioui.icon.extended.Play
import com.haooz.nexioui.overscroll.overScrollVertical
import com.haooz.nexioui.scrolledge.scrollEdge
import com.haooz.nexioui.scrollhaptic.scrollEndHaptic
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.theme.NexioTheme
import com.suchmusic.compose.core.runCatchingIo
import com.suchmusic.compose.model.Song
import com.suchmusic.compose.model.Source
import com.suchmusic.compose.ui.components.AppIcon
import com.suchmusic.compose.ui.components.EmptyState
import com.suchmusic.compose.ui.components.ErrorState
import com.suchmusic.compose.ui.components.LoadingState
import com.suchmusic.compose.ui.components.PageRecordOnChange
import com.suchmusic.compose.ui.components.PageScaffold
import com.suchmusic.compose.ui.components.SongRow
import com.suchmusic.compose.ui.components.currentDialogBackdrop
import com.suchmusic.compose.ui.nav.AppRoute
import com.suchmusic.compose.ui.nav.NavController
import com.suchmusic.compose.ui.screens.sheets.SongActionOverlayHost
import com.suchmusic.compose.ui.theme.LocalGraph
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private class LocalMusicState(private val scope: CoroutineScope) {
    var scanning by mutableStateOf(false)
        private set
    var songs by mutableStateOf<List<Song>>(emptyList())
        private set
    var error by mutableStateOf<String?>(null)
        private set
    var scanned by mutableStateOf(false)
        private set

    fun scan(context: Context) {
        if (scanning) return
        scanning = true
        error = null
        scope.launch {
            val result = runCatchingIo {
                withContext(Dispatchers.IO) { queryLocalSongs(context) }
            }
            result.fold(
                onSuccess = { songs = it },
                onFailure = { error = it.message ?: "扫描本机音乐失败" },
            )
            scanning = false
            scanned = true
        }
    }
}

/** 扫描系统媒体库里的音频（过滤短于 10 秒的提示音）。 */
private fun queryLocalSongs(context: Context): List<Song> {
    val resolver = context.contentResolver
    val projection = arrayOf(
        MediaStore.Audio.Media._ID,
        MediaStore.Audio.Media.TITLE,
        MediaStore.Audio.Media.ARTIST,
        MediaStore.Audio.Media.ALBUM,
        MediaStore.Audio.Media.ALBUM_ID,
        MediaStore.Audio.Media.DURATION,
        MediaStore.Audio.Media.DISPLAY_NAME,
    )
    val selection = "${MediaStore.Audio.Media.IS_MUSIC} != 0 AND ${MediaStore.Audio.Media.DURATION} >= ?"
    val args = arrayOf("10000")
    val sort = "${MediaStore.Audio.Media.TITLE} COLLATE NOCASE ASC"

    val songs = ArrayList<Song>()
    resolver.query(
        MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
        projection,
        selection,
        args,
        sort,
    )?.use { cursor ->
        val idCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
        val titleCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
        val artistCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
        val albumCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM)
        val albumIdCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM_ID)
        val durationCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
        val displayCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DISPLAY_NAME)

        while (cursor.moveToNext()) {
            val id = cursor.getLong(idCol)
            if (id <= 0L) continue
            val displayName = cursor.getString(displayCol).orEmpty()
            val title = cursor.getString(titleCol)?.takeIf { it.isNotBlank() }
                ?: displayName.substringBeforeLast('.').ifBlank { "未知歌曲" }
            val artist = cursor.getString(artistCol)?.takeIf { it.isNotBlank() && it != MediaStore.UNKNOWN_STRING }
                ?: "未知歌手"
            val album = cursor.getString(albumCol)?.takeIf { it.isNotBlank() && it != MediaStore.UNKNOWN_STRING }.orEmpty()
            val albumId = cursor.getLong(albumIdCol)
            val duration = cursor.getLong(durationCol)
            songs.add(
                Song(
                    id = id.toString(),
                    name = title,
                    artist = artist,
                    album = album,
                    coverUrl = if (albumId > 0L) "content://media/external/audio/albumart/$albumId" else null,
                    durationMs = duration.coerceAtLeast(0L),
                    source = Source.Local,
                    localUri = ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, id).toString(),
                ),
            )
        }
    }
    return songs
}

private fun mediaPermission(): String =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        Manifest.permission.READ_MEDIA_AUDIO
    } else {
        Manifest.permission.READ_EXTERNAL_STORAGE
    }

/**
 * 本地音乐页：授权后扫描 MediaStore，支持播放全部 / 单曲播放。
 */
@Composable
fun LocalMusicScreen(nav: NavController) {
    val graph = LocalGraph.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val state = remember { LocalMusicState(scope) }
    val permission = remember { mediaPermission() }
    var granted by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED,
        )
    }
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { allowed ->
        granted = allowed
        if (allowed) state.scan(context)
    }

    LaunchedEffect(granted) {
        if (granted) state.scan(context)
    }

    val library by graph.libraryStore.state.collectAsState()
    val playerState by graph.playerController.state.collectAsState()
    val currentKey = playerState.current?.key
    val likedKeys = remember(library.liked) { library.liked.mapTo(HashSet()) { it.key } }
    var actionSong by remember { mutableStateOf<Song?>(null) }

    PageScaffold(title = "本地音乐", onBack = { nav.pop() }, recordKey = "local-music") { behavior, pads ->
        val dialogBackdrop = currentDialogBackdrop()
        PageRecordOnChange(granted, state.scanning, state.songs.size, state.error, currentKey)
        val listState = rememberLazyListState()
        when {
            !granted -> Box(
                modifier = Modifier.fillMaxSize().padding(top = pads.calculateTopPadding()),
                contentAlignment = Alignment.Center,
            ) {
                EmptyState(
                    icon = NexioIcons.Folder,
                    title = "授权读取本地音乐",
                    subtitle = "仅用于扫描并播放本机音频，不会上传任何文件",
                    actionText = "授权并扫描",
                    onAction = {
                        try {
                            permissionLauncher.launch(permission)
                        } catch (_: Throwable) {
                        }
                    },
                )
            }

            state.scanning && state.songs.isEmpty() -> Box(
                modifier = Modifier.fillMaxSize().padding(top = pads.calculateTopPadding()),
                contentAlignment = Alignment.Center,
            ) {
                LoadingState(text = "正在扫描本机音乐…")
            }

            state.error != null && state.songs.isEmpty() -> Box(
                modifier = Modifier.fillMaxSize().padding(top = pads.calculateTopPadding()),
                contentAlignment = Alignment.Center,
            ) {
                ErrorState(
                    message = state.error.orEmpty(),
                    onRetry = { state.scan(context) },
                )
            }

            state.scanned && state.songs.isEmpty() -> Box(
                modifier = Modifier.fillMaxSize().padding(top = pads.calculateTopPadding()),
                contentAlignment = Alignment.Center,
            ) {
                EmptyState(
                    icon = NexioIcons.Folder,
                    title = "没有找到本地音乐",
                    subtitle = "把音频文件放进手机后重新进入本页即可扫描",
                    actionText = "重新扫描",
                    onAction = { state.scan(context) },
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
                item(key = "local-header") {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            NexioText(
                                text = "共 ${state.songs.size} 首",
                                style = NexioTheme.textStyles.headline1,
                            )
                            NexioText(
                                text = if (state.scanning) "正在刷新…" else "来自系统媒体库",
                                style = NexioTheme.textStyles.footnote1,
                                color = NexioTheme.colorScheme.onSurfaceVariantSummary,
                                modifier = Modifier.padding(top = 2.dp),
                            )
                        }
                        Button(
                            onClick = {
                                if (state.songs.isNotEmpty()) {
                                    graph.playerController.playQueue(state.songs, 0)
                                    nav.push(AppRoute.Player)
                                }
                            },
                            enabled = state.songs.isNotEmpty(),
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
                itemsIndexed(
                    items = state.songs,
                    key = { _, song -> song.key },
                    contentType = { _, _ -> "song" },
                ) { index, song ->
                    SongRow(
                        song = song,
                        isPlaying = song.key == currentKey,
                        isLiked = song.key in likedKeys,
                        onToggleLike = { graph.libraryStore.toggleLike(song) },
                        onMore = { actionSong = song },
                        onClick = {
                            graph.playerController.playQueue(state.songs, index)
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
