# 架构与取舍

## 1. 分层

```
UI (Compose + NexioUI)
  │  只读 StateFlow / 调控制器方法
  ▼
AppGraph（手动依赖容器，Application 级单例）
  ├─ PlayerController ── PlaybackEngine(MediaPlayer + Equalizer) / AudioFocus
  │                    ├─ MusicRepository ── NeteaseApi ── HttpFetcher(HttpURLConnection)
  │                    │                   └─ GdStudioApi（镜像兜底）
  │                    └─ SettingsStore / LibraryStore / PlayHistoryStore（SharedPreferences）
  ├─ RecommendationEngine
  │   ├─ TasteProfileBuilder（播放画像） + TasteHints（本地风格先验）
  │   ├─ LocalLlm → libsuchllm.so（llama.cpp，JNI）
  │   ├─ ModelManager（Qwen3-0.6B 按需下载 / 断点续传 / SHA-256）
  │   └─ RecommendationSource（网易云歌手 / 专辑 / 分类歌单）
  ├─ UpdateManager（update.json / APK 下载 / 校验 / 调起安装器）
  ├─ PlaybackService（前台服务 + MediaSession + 媒体通知 + 灵动岛歌词）
  └─ ArtworkLoader（内存 LRU + 磁盘 LRU + 并发去重 + 降采样）
```

- **手动依赖注入**：`AppGraph` 在 `Application.onCreate` 里组装全部单例，没有 Hilt / Koin / ViewModel。
- **页面状态**：简单页面用 `remember { XxxState(scope) }`；首页与搜索的状态提升到 `MainShell`，切 tab 不丢数据。
- **数据层接口化**：`MusicRepository`、`RecommendationSource`、`PlaybackEngine`、`AudioFocus` 都是接口，单测用假实现即可跑完整播放状态机与推荐链路。

## 2. 关键决策

| 决策 | 原因 |
| --- | --- |
| 不用 Media3 / ExoPlayer | `MediaPlayer` 支持 https 流媒体、content://、`prepareAsync`、`Equalizer`、`setWakeMode`，零额外依赖；release APK 约 11MB。 |
| 不用 OkHttp / 图片库 / JSON 库 | 业务只需要 GET / POST 表单 / 读 302 Location / 下载图片；`org.json` 是系统自带。 |
| 不用 navigation-compose / 第三方页面栈 | 自写 60 行的 `NavController` + `AnimatedContent` + `BackHandler`：页面组合与系统返回完全可控，各 Android 版本行为一致；玻璃与转场都保持 NexioUI 语义。 |
| 进度与状态分离 | `PlayerState` 只放事件型状态；播放进度单独 `StateFlow<Long>`，UI 只有进度条 / 时间 / 歌词高亮 / 迷你条细线订阅它。 |
| 歌词高亮用 `derivedStateOf` | 把 `State<Long>` 读进 `derivedStateOf { lyrics.indexAt(...) }`，200ms 的进度变化只在跨句时触发歌词列表重组。 |
| 首页四区块独立 `Result` | 并行请求，单块失败只影响该区块；刷新失败保留旧数据。 |
| 队列 / 歌词 / 历史只存本机 | 无账号体系，`LibraryStore` 整体 JSON 覆盖写 SharedPreferences（数据量小，避免 DataStore 依赖）。 |
| 封面缓存自实现 | `LruCache` 按字节计（堆 1/8，8–32MB）+ `cacheDir/artwork` 80MB 上限 + 同 URL 同尺寸并发去重 + `inSampleSize` 降采样。 |
| 播放现场恢复 | 切歌 / 暂停 / seek / 每 5 秒持久化队列、下标、进度与模式；下次启动恢复界面但不自动播放。 |
| 小模型本机运行 | 断网也能推理，听歌画像不出设备；模型不塞进 APK，首次使用「猜你想听」时按需下载并校验。 |
| 模型输出只做「选择题」 | 标签走封闭集合的条件对数似然；候选歌只从真实曲库短名单里排序，不让 0.6B 自由生成歌名，避免编造。 |

## 3. 播放状态机

- `playQueue(songs, index)` → `loadToken++` → 并行取链 + 取歌词 → `engine.prepare(url)` → `onPrepared` → 恢复进度（如有）→ 音频焦点 → 均衡器 → `play()` → 启动 ticker（200ms）→ `onPlaybackStarted()`（拉前台服务）→ 记入最近播放与 `PlayHistoryStore`。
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

## 5. 猜你想听

```
PlayHistoryStore + LibraryStore
        │  TasteProfileBuilder（次数 / 完成率 / 跳过 / 最近 / 时段）
        ▼
   TasteProfile ──► TasteHints.affinity（常听歌手 → 风格先验）
        │
        ├──► Qwen3-0.6B classify(37 个封闭标签) ──┐
        │                                        ▼
        │               combineTagScores（模型 35% + 先验 45% + 时段 20%）
        │                                        │  top 4 标签
        ▼                                        ▼
  推荐发现：常听歌手专辑冷门曲  +  标签对应的官方高赞分类歌单
        │  并发 3、小退避重试、按归一化(歌名+主歌手) 去重
        ▼
  候选池打分：来源 / 歌手亲密度 / 歌单热度与排名 / 跳过惩罚 / 已听惩罚
        │  多样性短名单 12 首（同歌手≤2，同来源≤3）
        ▼
  Qwen3-0.6B classify(候选《歌名》- 歌手) → Z 分数 × 24% + 确定性 76%
        │
        ▼
  多样性终选 8 首 → 逐首推荐理由 → 写入本机缓存
```

- **不让模型直接写歌名**：0.6B 会编造歌名或配错歌手；歌只来自真实曲库，模型负责判断标签与在候选里排序。
- **融合先验的原因**：实测 0.6B 对「歌手 → 风格」的世界知识很薄，单独取它的最高概率几乎总落在「治愈 / 夜晚」。融合后：健身型用户落到流行 / 民族 / 舞曲，通勤港乐用户落到粤语 / 经典，深夜华语用户保留夜晚 + 华语；提示词里同时带入风格提示词，模型的原始判断也会明显改善。
- **不阻塞 UI**：`RecommendationEngine.generate` 全程在 `Dispatchers.IO` + `Mutex` 内；进度经主线程回调更新；离开页面会 `cancel` 并触发原生 `llm_cancel`。结果缓存 3 小时，重开秒展示，「换一批」才重新推理。
- **模型下载**：378 MB GGUF 存应用私有目录，`.part` 断点续传（Range）+ 双源（hf-mirror → HuggingFace）+ SHA-256 校验，写入 `.ok` 标记后免重复校验。
- **原生库**：`native/llm`（`llm_engine.cpp` / `suchllm_jni.cpp`）静态链接 llama.cpp，只导出 JNI 符号；预编译 `arm64-v8a` / `armeabi-v7a` 放入 `jniLibs`。其它 ABI 自动退回「本地轻量策略」，不崩溃。

## 6. 灵动岛歌词

- `IslandLyrics` 纯逻辑：品牌识别（小米 / vivo / OPPO 系 / 荣耀 / 华为 / 通用）、当前歌词行选取（二分 + 原文/翻译合并长度限制）。
- `PlaybackService` 每秒（跨句时）用 `Lyrics.indexAt(position)` 取当前句；句子变化才重建通知。开关关闭、前奏或纯音乐回退显示歌手。
- 标准通知 `setContentText(lyric)` + 副标题歌手，保证所有设备在通知栏 / 锁屏 / 展开通知可见；另按品牌注入：
  - 小米 HyperOS 超级岛：`miui.focus.param`（协议 v2，`business=such_music`、`islandId=such_music_lyric`）
  - vivo 原子岛：`notification.superx.*`（capsule state / content / operation）
  - OPPO / 一加 / realme（Android 16+）：系统原生 Live Updates，只用标准内容
- 任何私有 extras 注入失败静默降级，不影响播放与标准通知。

## 7. 应用内升级

- 分工：官网 `suchmusic-compose.pages.dev` 只做产品介绍与下载引导；应用内升级独立部署在 `suchmusic-compose-updates.pages.dev`，托管 `update.json` 与 APK。官网用 `_redirects` 把旧 `/update.json`、旧 APK 地址 302 到升级通道，保证 1.7.0 设备平滑升级。
- 清单：`https://suchmusic-compose-updates.pages.dev/update.json`，失败回退 GitHub raw 同名文件；带时间戳绕开 CDN 缓存，返回 HTML 时判为无效源。
- 启动自动检查一次；有更新时首页顶部显示可忽略的更新条，设置与「我的」都有「检查更新」入口。
- 下载：Cloudflare 主链路、GitHub Release 兜底、`.part` 断点续传、可选 `sha256` 校验；完成后用 `FileProvider` + `ACTION_VIEW` 调起系统安装器；Android 8+ 首次需跳转「允许安装未知应用」。
- 版本号接续旧版序列：当前 `1.8.0` / `versionCode 187`（1.7.2 = 186 修复平板宽屏内容区，1.7.1 = 185 拆分独立升级通道，1.7.0 = 184 为首个功能大版本，旧 Flutter 版最后一版为 `1.6.1` / `183`）。
- 二级页骨架 `PageScaffold`：录制层（`layerBackdrop(alwaysRecord = true)`）只画 `AmbientBackground` 与内容；玻璃顶栏 / 返回按钮作为兄弟层覆盖其上，遵循 NexioUI 不能自采样的铁律。
- 主壳内的搜索栏不采样玻璃（实色样式），避免位于录制层内时采到自己。
- 「我的」页：听众卡片 + 我喜欢 / 最近播放 / 自建歌单 / 本地音乐快捷入口 + 猜你想听 / 设置 / 检查更新 / 关于 / 更新日志 / 用户协议 / 错误日志，全部为真实页面跳转。
- 崩溃日志：`CrashLog` 在 `Application.onCreate` 最先安装未捕获异常处理器，最多保留 3 份写入私有目录，`ErrorLogScreen` 可查看、复制与清除。

## 8. 测试

`./gradlew :app:testDebugUnitTest` 共 107 项 JVM 单测（不需要模拟器）：

- `LrcParserTest`：多时间戳、小数位、offset、增强标签、翻译配对、二分查找。
- `NeteaseParserTest`：搜索 / 热搜 / 榜单 / 推荐歌单 / 新歌 / 歌单详情 / 歌词 / 镜像搜索 / URL 归一化 / 错误码。
- `PlayerControllerTest`：完整播放状态机（预加载、暂停恢复、恢复现场、模式切换、播完行为、随机、删除、清空、失败重试、过期结果丢弃、seek 夹取、焦点事件、缓冲、ticker、均衡器、歌词、释放）。
- `LibraryStoreTest` / `SettingsStoreTest` / `RecommendationStoreTest`：持久化、去重、上限、坏数据降级、推荐缓存。
- `RecommendPromptsTest` / `TasteProfileBuilderTest` / `RecommendationEngineTest`：画像聚合、标签融合（健身 / 粤语通勤 / 怀旧 / 冷启动）、噪声过滤、身份归一化、候选去重与多样性、排除已听、推荐结果落盘。
- `IslandLyricsTest`：品牌识别、歌词行边界、翻译合并长度、空歌词兜底。
- `NavControllerTest`：页面栈 push 去重、pop / lastPopped、popToMain。
- `DynamicColorTest` / `EqualizerCurveTest` / `FormatTest`：动态取色对比度、均衡器曲线、格式化。
