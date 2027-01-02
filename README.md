# SuchMusic Compose 版

用 **Kotlin + Jetpack Compose + [NexioUI](https://github.com/HaoZai000/NexioUI)** 从零重写的 SuchMusic 概念版（原生 Android 客户端）。

旧 Flutter 工程只作为功能与交互参考，**没有迁移任何 Dart 代码**；新工程删掉了所有占位壳页与历史包袱，只保留听歌真正需要的链路，追求轻量、顺滑、即开即用。

## 特性

- **设计语言统一走 NexioUI**：语义色板（深浅双套 + 壁纸动态取色）、四档材质（柔光 / 液态 / 清透磨砂 / 无材质）、G2 连续圆角、COUI 光照按压（无 Material 水波纹）；页面转场为自研轻量栈（弹簧缩放主壳 + 横向滑入），返回键 / 手势统一出栈。
- **真实可用的主链路**
  - 首页：为你推荐（推荐歌单）/ 新歌速递 / 热歌速听 / 热门榜单，四个区块并行加载、单块失败不影响其它区块。
  - 搜索：搜索历史、热门搜索、结果 20 条一页触底自动续页、按 key 去重、到底提示。
  - 播放：封面虚化背景、进度拖动、切歌、播放模式切换（顺序 / 列表循环 / 单曲循环 / 随机）。
  - 歌词：LRC 解析（多时间戳、offset、增强 LRC 标签清洗）、翻译配对、当前句高亮、自动居中滚动、点句跳转；用户手动拖动歌词时暂停自动跟随。
- **原生后台播放**：`PlaybackService` 前台服务 + 系统 `MediaSession` + 媒体通知（上一首 / 播放暂停 / 下一首）+ 锁屏与蓝牙控制；接入音频焦点（丢失自动暂停、瞬时丢失恢复、可闪避时压低音量）；播放现场退出后自动恢复（不自动播放）。
- **音乐库**：我喜欢、最近播放、自建歌单（新建 / 重命名 / 删除 / 加歌 / 移歌）、本地音乐（MediaStore 授权扫描，与在线歌曲共用队列与歌单）。
- **系统均衡器**：原声 / 流行 / 摇滚 / 人声 / 低音增强，直接作用于 `MediaPlayer` 的 `Equalizer`，设置持久化并在播放时自动套用。
- **猜你想听（本机小模型）**：Qwen3-0.6B-Instruct（Q4_K_M，约 378 MB）通过 JNI + llama.cpp 在本机离线推理，模型按需下载（断点续传 + 双源 + SHA-256）。链路为「本机播放画像 → 37 个官方歌单标签封闭分类（模型 × 风格先验 × 时段融合）→ 常听歌手专辑 + 高赞分类歌单真实候选 → 模型复排 → 多样性终选 8 首」，每首附推荐理由；结果缓存 3 小时，重开秒展示。模型换成新版本或设备不支持时会自动降级为本地轻量策略。
- **灵动岛歌词**：通知栏、锁屏与展开通知实时显示当前歌词（译文仅在合并不会超长时拼接）；小米 HyperOS 超级岛走 `miui.focus.param` v2，vivo 原子岛走 `notification.superx.*`，OPPO 系 Android 16+ 走原生 Live Updates，其余品牌标准通知兜底；设置里可一键关闭。只在句与句变化时刷新通知，不随进度每秒重建。
- **酷狗概念版 + 酷狗音乐（双酷狗音源）**：
  - 「设置 → 音乐音源」可切换 **网易云 / 酷狗概念版 / 酷狗音乐**，首页与搜索跟随切换；歌曲自身的 `source` 决定取链与歌词来源，收藏、历史、歌单里混放两种来源也不会串。
  - 签名、加密与参数对齐 GitHub 持续维护的 [MakcRe/KuGouMusicApi](https://github.com/MakcRe/KuGouMusicApi)，并针对当前线上接口实测修正：设备注册走可用的 `/risk/v2/r_register_dev`（真实 GUID 作 `uuid`），取链走 `gateway.kugou.com/v5/url`（`encryptKey` + `signature` 双参数），搜索支持三级接口回退。
  - **区分完整音源与试听片段**：完整直链路径含 `/yp/full/` 且 `priv_status=1`；VIP 无权限时只返回 60 秒片段（`/p_...`），本版识别后不会把片段当整曲播放——开启「失败自动回退网易云」时按歌名 + 歌手自动匹配网易云完整版并 Toast 提示。
  - **酷狗扫码登录与每日免费 VIP**：本机 ZXing 生成二维码，概念版 / 标准版权益隔离、token 分区存储；登录后可一键领取概念版每日免费 VIP、升级概念版 VIP，直接听完整 VIP 曲库；也支持手动粘贴 token / JSON 导入。
  - **酷狗歌单与电台**：我的酷狗歌单、推荐歌单、56 个排行榜、链接 / 分享文案 / ID 导入歌单、每日推荐（免登录可用）与私人 FM（未登录用每日推荐兜底），附酷狗 LRC 歌词下载与解码。
- **应用内升级**：启动自动检查 `update.json`，发现新版本在首页给出可忽略的更新条；「设置 / 我的 → 检查更新」可手动检查。支持应用内下载 APK（Cloudflare 主链路、GitHub 兜底、断点续传、SHA-256 校验）并调起系统安装器。更新服务放在独立的 Cloudflare Pages 项目（`suchmusic-compose-updates.pages.dev`），与官网分离；当前版本 `1.9.0`（versionCode 188）：完整移植酷狗概念版 / 标准版音源、扫码登录、每日免费 VIP、酷狗歌单与多音源自动回退。
- **「我的」页重做**：NexioUI 听众卡片 + 快捷入口（我喜欢 / 最近播放 / 自建歌单 / 本地音乐）+ 猜你想听、设置、检查更新、关于、更新日志、用户协议与错误日志，每个入口都直达真实页面。
- **本机错误日志**：未捕获异常自动落盘（最多 3 份），在「我的 → 错误日志」或「设置 → 错误日志」查看、复制与清除，方便定位闪退。
- **播放画像**：`PlayHistoryStore` 记录每首歌的播放次数、完成度、跳过与 24 小时时段分布（只存本机，最多 300 首），为猜你想听提供特征；播放器的切歌 / 完成 / 清空都会准确结算完成度。
- **轻巧的技术底座**：只有 4 个运行时依赖（`nexioui`、`activity-compose`、`kotlinx-coroutines-android`，外加纯 JVM 无传递依赖的 `zxing:core` 本地生成登录二维码）。网络用 `HttpURLConnection`，JSON 用系统 `org.json`，播放用系统 `MediaPlayer`，封面缓存（内存 LRU + 磁盘 LRU + 并发去重 + 降采样）全部自实现。
- **性能细节**
  - 播放进度走独立 `StateFlow`，只有进度条、时间文本、歌词高亮、迷你条细线这几个小节点订阅；200ms 的进度刷新不会重组整页，歌词只在「跨过一句」时重组。
  - 首页 / 搜索状态挂在主壳上，切 tab、进二级页再回来，数据、搜索结果和滚动位置都还在。
  - 所有列表带稳定 key 与 content type；页面转场用轻量栈 + 弹簧滑入，玻璃顶栏严格放在录制层外（避免自采样）。

## 页面

| 页面 | 说明 |
| --- | --- |
| 主壳 | 手机底部玻璃导航 + 悬浮迷你播放条；≥ 840dp 切为左侧玻璃侧栏 |
| 首页 | 推荐歌单、新歌速递、热歌速听、热门榜单、刷新与骨架屏 |
| 搜索 | 历史 / 热搜 / 分页结果 / 空态与错误重试 |
| 播放页 | 竖屏单列、≥ 600dp 左播放器右歌词；底部玻璃操作条（队列 / 音效 / 更多） |
| 音乐库 | 我喜欢、最近播放、自建歌单、本地音乐 |
| 酷狗账号页 | 扫码登录（二维码生成 / 轮询 / 换码）、手动 token、领每日 VIP / 升级 VIP、每日推荐 / 私人 FM / 我的歌单快捷入口 |
| 酷狗歌单页 | 我的酷狗歌单、推荐歌单、排行榜、链接 / ID 导入歌单、每日推荐与私人 FM 入口 |
| 酷狗每日推荐 / FM | 封面与曲目列表、播放全部、未登录兜底 |
| 猜你想听 | 模型下载 / 进度、预测步骤动效、心情与标签、推荐理由列表、播放全部 / 换一批 |
| 播放队列 / 音效 / 添加到歌单 / 歌曲信息 | `BlurBottomSheet` 与 `OverlayDialog` 弹层 |
| 检查更新 | 当前版本、更新日志、下载进度、安装入口与未知来源授权引导 |
| 设置 | 音乐音源（网易云 / 酷狗概念版 / 酷狗音乐）、失败自动回退网易云、主题模式、材质档位、动态取色、动态背景、均衡器预设、通知 / 灵动岛歌词、清除缓存 / 搜索历史 / 推荐缓存、本机模型管理、检查更新 |
| 关于 / 更新日志 / 用户协议与隐私 | 静态说明页 |

## 下载

两个 Cloudflare Pages 分工：

| 用途 | 地址 | 内容 |
| --- | --- | --- |
| 官网 | [suchmusic-compose.pages.dev](https://suchmusic-compose.pages.dev) | 产品介绍、截图与下载入口（不托管 APK） |
| 应用内升级 | [suchmusic-compose-updates.pages.dev](https://suchmusic-compose-updates.pages.dev) | `update.json`、最新与历史 APK |

- GitHub Release：[v1.9.0](https://github.com/Explore0416/SuchMusic-Compose/releases/tag/v1.9.0)（`v1.8.0`、`v1.7.2`、`v1.7.1`、`v1.7.0`、`v1.0.0`、旧版归档 `v0.1.0-legacy` 均保留）
- 最新 APK 直链：[SuchMusic-Compose-1.9.0.apk](https://suchmusic-compose-updates.pages.dev/SuchMusic-Compose-1.9.0.apk)
- 更新清单：[update.json](https://suchmusic-compose-updates.pages.dev/update.json)
- 兼容：官网的旧 `/update.json` 与旧安装包地址 302 跳转到升级通道，1.7.x / 1.8.0 设备可以直接发现 1.9.0
- 本机模型（如需手动放置）：[Qwen3-0.6B-Q4_K_M.gguf](https://hf-mirror.com/unsloth/Qwen3-0.6B-GGUF/resolve/main/Qwen3-0.6B-Q4_K_M.gguf)，SHA-256 `ac2d97712095a558e31573f62f466a3f9d93990898b0ec79d7c974c1780d524a`

## 构建

要求：

- JDK 17+（本机验证使用 JDK 20）
- Android SDK：`platforms;android-37.1`、`build-tools;37.0.0`
- 改原生推理库时才需要 Android NDK 29 与 `llama.cpp` 源码（预编译 `.so` 已放进 `app/src/main/jniLibs`）
- `local.properties` 指向 SDK（例：`sdk.dir=/opt/android-sdk`）

```bash
./gradlew :app:assembleDebug        # app/build/outputs/apk/debug/app-debug.apk
./gradlew :app:assembleRelease      # 需要 keystore.properties，缺省回退 debug 签名
./gradlew :app:testDebugUnitTest    # 146 项 JVM 单元测试（另有 1 项联网实测默认跳过）
```

Release 签名（`keystore.properties` 不入库）：

```properties
storeFile=signing/suchmusic-release.jks
storePassword=你的口令
keyAlias=suchmusic
keyPassword=你的口令
```

当前版本 `2.0.0`（versionCode 189），minSdk 26 / targetSdk 37 / compileSdk 37.1。

## 代码结构

```
app/src/main/java/com/suchmusic/compose/
├── SuchMusicApp.kt / MainActivity.kt / AppGraph.kt   Application、唯一 Activity、手动依赖容器
├── core/            Loadable 三态、格式化等纯工具
├── model/           Song（含 source / hash / albumAudioId）/ Playlist / Lyrics 等领域模型
├── data/
│   ├── net/         HttpFetcher + UrlHttpFetcher、NeteaseApi、NeteaseParser、GdStudioApi 镜像
│   ├── repo/        MusicRepository 接口、NeteaseRepository 与 MusicSourceRouter（多音源路由 + 跨源回退）
│   └── store/       SettingsStore、SourceSettings、LibraryStore（SharedPreferences + JSON）
├── kugou/           KugouApi、KugouSign、KugouCrypto、KugouConfig、KugouHttp、KugouDeviceManager、
│                    KugouCredentials、KugouParser、KugouPlatform、SongMatcher
├── lyrics/          LrcParser（LRC / 翻译 / offset / 增强标签）
├── media/           PlaybackEngine、MediaPlayerEngine（含均衡器）、AudioFocus、
│                    PlayerController、PlaybackService、IslandLyrics、ArtworkLoader
├── recommend/       TasteProfileBuilder、TasteHints、RecommendPrompts、RecommendationEngine、
│                    ModelManager、LocalLlm（JNI）、RecommendationSource 发现调用
├── update/          UpdateManager（清单 / 下载 / 校验 / 安装）
└── ui/
    ├── theme/       SuchMusicTheme（动态取色、材质档位、系统栏、屏幕圆角）
    ├── nav/         AppRoute、NavController
    ├── components/  AmbientBackground、Artwork、GlassSurface、MiniPlayerBar、SongRow、
    │                PageScaffold、StateViews、SectionHeader…
    ├── screens/     home / search / player / library / profile / settings / kugou / sheets / misc / recommend
    ├── MainShell.kt 主壳（底部导航 / 侧栏 + 迷你条）
    └── SuchMusicRoot.kt 主题 + 主壳 + 轻量页面栈（AnimatedContent + BackHandler）
```

原生推理库源码在 `native/llm`：`llm_engine.cpp` 封装 llama.cpp（`generate` / `classify` / `cancel`），`suchllm_jni.cpp` 导出 JNI，`CMakeLists.txt` 可交叉编译 `arm64-v8a` / `armeabi-v7a`。

更详细的设计取舍见 [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md)。

## 已知取舍

- 默认音源为网易云音乐公开接口（免登录）；取链顺序：外链 302 → 镜像 → `enhance/player/url`。
- 酷狗音源分「酷狗概念版」与「酷狗音乐（标准版）」两套权益：概念版每天可领免费 VIP 解锁完整 VIP 曲库，未领 VIP / 未登录时酷狗 VIP 曲只能拿到 60 秒片段，默认自动回退到网易云匹配曲目的完整版（可在设置关闭）。
- 网易云侧不接入账号登录、评论等需要登录态的能力；收藏 / 歌单 / 历史只保存在本机，酷狗登录凭证只存本机 SharedPreferences（按平台隔离），不会上传到任何第三方服务器。
- 曲库与歌词版权归网易云音乐、酷狗音乐及原作者所有，本项目为第三方客户端，仅用于学习交流与个人使用。
- 「猜你想听」的推荐结果由本机模型与本地规则共同生成，不保证每首歌都能获取播放地址（受网易云版权 / 风控影响时会自动提示错误）。
- 模型仅在 `arm64-v8a` / `armeabi-v7a` 上运行（覆盖绝大多数 Android 手机）；其它 ABI 自动走轻量策略。模型与 APK 分开发布，首次启用需要联网下载约 378 MB。
- 旧 Flutter 版（包名 `com.lightningteam.suchmusic`）与本 Compose 版（`com.suchmusic.compose`）包名、签名不同，无法直接覆盖安装；首次从旧版迁移需手动卸载旧版后安装（本机数据不互通）。从本版开始，后续版本可在应用内直接升级。

## 许可证

[AGPL-3.0](LICENSE)。本项目是 [Explore0416/SuchMusic-Concept](https://github.com/Explore0416/SuchMusic-Concept) 的原生 Compose 重写版，界面组件来自 [HaoZai000/NexioUI](https://github.com/HaoZai000/NexioUI)。
