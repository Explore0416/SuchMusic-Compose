# 架构与取舍

## 1. 分层

```
UI (Compose + NexioUI)
  │  只读 StateFlow / 调控制器方法
  ▼
PlayerController（全局单例，Application 级）
  ├─ MusicRepository ── NeteaseApi ── HttpFetcher(HttpURLConnection)
  │                  └─ GdStudioApi（镜像兜底）
  ├─ PlaybackEngine ── MediaPlayerEngine + Equalizer
  ├─ AudioFocus ────── AndroidAudioFocus
  └─ SettingsStore / LibraryStore（SharedPreferences）
PlaybackService（前台服务 + MediaSession + 媒体通知，只做状态投影）
ArtworkLoader（内存 LRU + 磁盘 LRU + 并发去重 + 降采样）
```

- **手动依赖注入**：`AppGraph` 在 `Application.onCreate` 里组装全部单例，没有 Hilt / Koin / ViewModel。
- **页面状态**：简单页面用 `remember { XxxState(scope) }`；首页与搜索的状态提升到 `MainShell`，切 tab 不丢数据。
- **数据层接口化**：`MusicRepository`、`PlaybackEngine`、`AudioFocus` 都是接口，单测用假实现即可跑完整播放状态机。

## 2. 关键决策

| 决策 | 原因 |
| --- | --- |
| 不用 Media3 / ExoPlayer | `MediaPlayer` 支持 https 流媒体、content://、`prepareAsync`、`Equalizer`、`setWakeMode`，零额外依赖；release APK 约 11MB。 |
| 不用 OkHttp / 图片库 / JSON 库 | 业务只需要 GET / POST 表单 / 读 302 Location / 下载图片；`org.json` 是系统自带。 |
| 不用 navigation-compose | 页面转场统一交给 `NexioNavStack`（预测性返回、弹簧、屏幕圆角裁剪），自写 60 行的 `NavController` 足够。 |
| 进度与状态分离 | `PlayerState` 只放事件型状态；播放进度单独 `StateFlow<Long>`，UI 只有进度条 / 时间 / 歌词高亮 / 迷你条细线订阅它。 |
| 歌词高亮用 `derivedStateOf` | 把 `State<Long>` 读进 `derivedStateOf { lyrics.indexAt(...) }`，200ms 的进度变化只在跨句时触发歌词列表重组。 |
| 首页四区块独立 `Result` | 并行请求，单块失败只影响该区块；刷新失败保留旧数据。 |
| 队列 / 歌词 / 历史只存本机 | 无账号体系，`LibraryStore` 整体 JSON 覆盖写 SharedPreferences（数据量小，避免 DataStore 依赖）。 |
| 封面缓存自实现 | `LruCache` 按字节计（堆 1/8，8–32MB）+ `cacheDir/artwork` 80MB 上限 + 同 URL 同尺寸并发去重 + `inSampleSize` 降采样。 |
| 播放现场恢复 | 切歌 / 暂停 / seek / 每 5 秒持久化队列、下标、进度与模式；下次启动恢复界面但不自动播放。 |

## 3. 播放状态机

- `playQueue(songs, index)` → `loadToken++` → 并行取链 + 取歌词 → `engine.prepare(url)` → `onPrepared` → 恢复进度（如有）→ 音频焦点 → 均衡器 → `play()` → 启动 ticker（200ms）→ `onPlaybackStarted()`（拉前台服务）→ 记入最近播放。
- 任何异步结果（取链 / 歌词 / 回调）都校验 `loadToken`，过期即丢弃；快速切歌不会串音。
- `onCompletion`：单曲循环原地重播；其余按模式 `advance(1)`；顺序播放到末尾停止并回到 0 进度，再点播放重新加载当前曲目。
- 手动上一首：播放超过 3 秒先回到本曲开头，否则真正切上一首。
- 音频焦点：Duck → 音量 25%；LossTransient → 暂停并在 Gain 时恢复；Loss → 暂停且不自动恢复；暂停时主动 `abandon`。
- 服务：`PlaybackService` 观察 `state` 与 `progress`，更新 `MediaSession` 元数据 / 播放状态与通知；通知动作与系统媒体按键回调统一转回 `PlayerController`。队列清空即停止服务。

## 4. UI 层级与玻璃约束

NexioUI 要求玻璃节点不能位于它采样的 `layerBackdrop` 子树内：

- **主壳 / 播放页**：最外层 `Scaffold` 只提供系统栏内边距与**最顶层弹层宿主**（保证底部弹层盖住底栏、迷你条与播放页操作条）；录制层 `Box(layerBackdrop)` 只包「背景 + 页面内容」；玻璃底栏 / 迷你条 / 侧栏 / 播放页操作条 / 返回按钮都是录制层的兄弟。
- **二级页**：`PageScaffold` 按官方骨架把 `layerBackdrop` 挂在 `Scaffold` 上，顶栏玻璃按钮由 `CollapsibleTopAppBar` 的 `backdropAlpha / shadowAlpha` 透传。
- **弹层**：`BlurBottomSheet` / `OverlayDialog` 统一用 `overlayDialogBackdrop(pageBackdrop)` 复用页面层，不新建采样层。
- 页面内的普通按钮（首页刷新、播放控制行等）使用 `FlatIconButton` / `Button` / `FlatTextButton`，避免在录制层内部放玻璃控件造成自采样。

## 5. 测试

`./gradlew :app:testDebugUnitTest` 共 79 项 JVM 单测（不需要模拟器）：

- `LrcParserTest`：多时间戳、小数位、offset、增强标签、翻译配对、二分查找。
- `NeteaseParserTest`：搜索 / 热搜 / 榜单 / 推荐歌单 / 新歌 / 歌单详情 / 歌词 / 镜像搜索 / URL 归一化 / 错误码。
- `PlayerControllerTest`：完整播放状态机（预加载、暂停恢复、恢复现场、模式切换、播完行为、随机、删除、清空、失败重试、过期结果丢弃、seek 夹取、焦点事件、缓冲、ticker、均衡器、歌词、释放）。
- `LibraryStoreTest` / `SettingsStoreTest`：持久化、去重、上限、坏数据降级。
- `DynamicColorTest` / `EqualizerCurveTest` / `FormatTest`：动态取色对比度、均衡器曲线、格式化。
