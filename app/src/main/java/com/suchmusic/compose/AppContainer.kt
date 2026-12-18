package com.suchmusic.compose

import android.content.Context
import androidx.compose.runtime.staticCompositionLocalOf
import com.suchmusic.compose.data.api.GdStudioApi
import com.suchmusic.compose.data.api.NeteaseApi
import com.suchmusic.compose.data.api.UrlConnectionFetcher
import com.suchmusic.compose.data.repo.LyricsRepository
import com.suchmusic.compose.data.repo.MusicRepository
import com.suchmusic.compose.data.repo.NeteaseMusicRepository
import com.suchmusic.compose.player.AudioPlayer
import com.suchmusic.compose.player.DefaultPlayerController
import com.suchmusic.compose.player.MediaAudioPlayer
import com.suchmusic.compose.player.PlayerController
import com.suchmusic.compose.settings.SettingsStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/**
 * 手动 DI 容器（服务定位器）。
 *
 * 进程级单例都在这里：设置、网络、仓储、播放器。页面状态由 `remember { XxxState(...) }` 持有。
 */
class AppContainer(context: Context) {

    val appContext: Context = context.applicationContext

    val settingsStore: SettingsStore = SettingsStore(appContext)

    private val http: UrlConnectionFetcher = UrlConnectionFetcher()

    /** 封面图下载复用同一个连接实现 */
    val imageFetcher: UrlConnectionFetcher get() = http

    private val api: NeteaseApi = NeteaseApi(http)
    private val mirror: GdStudioApi = GdStudioApi(http)

    private val neteaseRepository: NeteaseMusicRepository = NeteaseMusicRepository(api, mirror)

    val repository: MusicRepository = neteaseRepository

    val lyricsRepository: LyricsRepository = neteaseRepository.lyricsRepo

    private val playerScope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val audioPlayer: AudioPlayer = MediaAudioPlayer()

    val playerController: PlayerController = DefaultPlayerController(
        audio = audioPlayer,
        repo = repository,
        scope = playerScope,
    )
}

/** 页面里读容器（`SuchMusicTheme` 之下的任意 Composable）。 */
val LocalAppContainer = staticCompositionLocalOf<AppContainer> {
    error("LocalAppContainer 未提供：请确认 AppRoot 已提供 AppContainer")
}
