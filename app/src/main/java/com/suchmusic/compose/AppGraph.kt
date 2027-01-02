package com.suchmusic.compose

import android.content.Context
import com.suchmusic.compose.data.net.GdStudioApi
import com.suchmusic.compose.data.net.HttpFetcher
import com.suchmusic.compose.data.net.NeteaseApi
import com.suchmusic.compose.data.net.UrlHttpFetcher
import com.suchmusic.compose.data.repo.MusicSourceRouter
import com.suchmusic.compose.data.repo.NeteaseRepository
import com.suchmusic.compose.data.store.LibraryStore
import com.suchmusic.compose.data.store.PlayHistoryStore
import com.suchmusic.compose.data.store.RecommendationStore
import com.suchmusic.compose.data.store.SettingsStore
import com.suchmusic.compose.data.store.SharedPrefsStore
import com.suchmusic.compose.data.store.SourceSettings
import com.suchmusic.compose.data.store.TasteFeedbackStore
import com.suchmusic.compose.kugou.KugouApi
import com.suchmusic.compose.kugou.KugouCredentials
import com.suchmusic.compose.kugou.KugouDeviceManager
import com.suchmusic.compose.kugou.KugouPlatform
import com.suchmusic.compose.media.AndroidAudioFocus
import com.suchmusic.compose.media.ArtworkLoader
import com.suchmusic.compose.media.MediaPlayerEngine
import com.suchmusic.compose.media.PlaybackService
import com.suchmusic.compose.media.PlayerController
import com.suchmusic.compose.recommend.ModelManager
import com.suchmusic.compose.recommend.RecommendationEngine
import com.suchmusic.compose.update.UpdateManager
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/**
 * 手动依赖容器（Application 级单例）。
 *
 * 只持有真正需要跨页面/跨进程存活的东西：设置、音乐库、网络仓储、封面缓存、播放器与推荐引擎。
 */
class AppGraph(context: Context) {

    val appContext: Context = context.applicationContext

    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mainScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val prefs = SharedPrefsStore(appContext)

    val settingsStore: SettingsStore = SettingsStore(prefs)
    val libraryStore: LibraryStore = LibraryStore(prefs, ioScope)
    val playHistoryStore: PlayHistoryStore = PlayHistoryStore(prefs, ioScope)
    val tasteFeedbackStore: TasteFeedbackStore = TasteFeedbackStore(prefs, ioScope)

    private val http: HttpFetcher = UrlHttpFetcher()
    private val api: NeteaseApi = NeteaseApi(http)
    private val mirror: GdStudioApi = GdStudioApi(http)

    val repository: NeteaseRepository = NeteaseRepository(api, mirror)

    // ── 酷狗概念版 / 酷狗音乐多音源 ──
    val sourceSettings: SourceSettings = SourceSettings(prefs)
    val kugouCredentials: KugouCredentials = KugouCredentials(prefs)
    val kugouDeviceManager: KugouDeviceManager = KugouDeviceManager(prefs)
    val kugouLiteApi: KugouApi = KugouApi(KugouPlatform.Lite, kugouDeviceManager, kugouCredentials)
    val kugouStdApi: KugouApi = KugouApi(KugouPlatform.Standard, kugouDeviceManager, kugouCredentials)
    val musicRouter: MusicSourceRouter = MusicSourceRouter(repository, kugouLiteApi, kugouStdApi, sourceSettings)

    /** 0.6B 本机小模型：按需下载 / 校验 / 删除。 */
    val modelManager: ModelManager = ModelManager(File(appContext.filesDir, "models"), ioScope)

    private val recommendationStore: RecommendationStore = RecommendationStore(prefs, libraryStore)

    /** 应用内更新检查与 APK 下载。 */
    val updateManager: UpdateManager = UpdateManager(appContext, ioScope)

    val artworkLoader: ArtworkLoader = ArtworkLoader(
        context = appContext,
        http = http,
        scope = ioScope,
    )

    val playerController: PlayerController = PlayerController(
        repo = musicRouter,
        library = libraryStore,
        settings = settingsStore,
        engine = MediaPlayerEngine(appContext),
        focus = AndroidAudioFocus(appContext),
        scope = mainScope,
        playHistory = playHistoryStore,
    ).apply {
        onPlaybackStarted = { PlaybackService.start(appContext) }
        onPlaybackStopped = { PlaybackService.stop(appContext) }
    }

    /** 猜你想听：协同过滤 + 本地画像 + 在线反馈学习 + 可选本机 0.6B 语义增强。 */
    val recommendationEngine: RecommendationEngine = RecommendationEngine(
        source = repository,
        history = playHistoryStore,
        library = libraryStore,
        models = modelManager,
        cache = recommendationStore,
        feedback = tasteFeedbackStore,
        nowPlayingProvider = { playerController.state.value.current },
        ioScope = ioScope,
    )

    init {
        playerController.onTrackFinished = { song, completion ->
            recommendationEngine.recordPlaybackOutcome(song, completion)
        }
        // 设置页切换均衡器预设后实时应用到当前音频会话
        mainScope.launch {
            settingsStore.state
                .map { it.eqPreset }
                .distinctUntilChanged()
                .drop(1)
                .collect { preset -> playerController.applyEqualizer(preset) }
        }
    }

    /** 响应应用退到后台或系统内存回收：落盘待写数据并回收大模型和图片冗余内存。 */
    fun onAppTrimMemory(aggressive: Boolean) {
        ioScope.launch {
            libraryStore.flush()
            playHistoryStore.flush()
            tasteFeedbackStore.flush()
            recommendationEngine.releaseModel()
        }
        artworkLoader.trimMemory(aggressive = aggressive)
        if (aggressive) musicRouter.clearMemoryCaches()
    }
}
