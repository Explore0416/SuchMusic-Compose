# SuchMusic Compose 版

用 **Kotlin + Jetpack Compose + [NexioUI](https://github.com/HaoZai000/NexioUI)** 从零重写的 SuchMusic 概念版（原生 Android 客户端）。

旧 Flutter 工程只作为功能与交互参考，**没有迁移任何 Dart 代码**；新工程删掉了所有占位壳页与历史包袱，只保留听歌真正需要的链路，追求轻量、顺滑、即开即用。

## 特性

- **设计语言统一走 NexioUI**：语义色板（深浅双套 + 壁纸动态取色）、四档材质（柔光 / 液态 / 清透磨砂 / 无材质）、G2 连续圆角、COUI 光照按压（无 Material 水波纹）、`NexioNavStack` 预测性返回与弹簧转场。
- **真实可用的主链路**
  - 首页：为你推荐（推荐歌单）/ 新歌速递 / 热歌速听 / 热门榜单，四个区块并行加载、单块失败不影响其它区块。
  - 搜索：搜索历史、热门搜索、结果 20 条一页触底自动续页、按 key 去重、到底提示。
  - 播放：封面虚化背景、进度拖动、切歌、播放模式切换（顺序 / 列表循环 / 单曲循环 / 随机）。
  - 歌词：LRC 解析（多时间戳、offset、增强 LRC 标签清洗）、翻译配对、当前句高亮、自动居中滚动、点句跳转；用户手动拖动歌词时暂停自动跟随。
- **原生后台播放**：`PlaybackService` 前台服务 + 系统 `MediaSession` + 媒体通知（上一首 / 播放暂停 / 下一首）+ 锁屏与蓝牙控制；接入音频焦点（丢失自动暂停、瞬时丢失恢复、可闪避时压低音量）；播放现场退出后自动恢复（不自动播放）。
- **音乐库**：我喜欢、最近播放、自建歌单（新建 / 重命名 / 删除 / 加歌 / 移歌）、本地音乐（MediaStore 授权扫描，与在线歌曲共用队列与歌单）。
- **系统均衡器**：原声 / 流行 / 摇滚 / 人声 / 低音增强，直接作用于 `MediaPlayer` 的 `Equalizer`，设置持久化并在播放时自动套用。
- **轻巧的技术底座**：只有 3 个运行时依赖（`nexioui`、`activity-compose`、`kotlinx-coroutines-android`）。网络用 `HttpURLConnection`，JSON 用系统 `org.json`，播放用系统 `MediaPlayer`，封面缓存（内存 LRU + 磁盘 LRU + 并发去重 + 降采样）全部自实现。
- **性能细节**
  - 播放进度走独立 `StateFlow`，只有进度条、时间文本、歌词高亮、迷你条细线这几个小节点订阅；200ms 的进度刷新不会重组整页，歌词只在「跨过一句」时重组。
  - 首页 / 搜索状态挂在主壳上，切 tab、进二级页再回来，数据、搜索结果和滚动位置都还在。
  - 所有列表带稳定 key 与 content type；页面转场走 `NexioNavStack`，返回手势跟手。

## 页面

| 页面 | 说明 |
| --- | --- |
| 主壳 | 手机底部玻璃导航 + 悬浮迷你播放条；≥ 840dp 切为左侧玻璃侧栏 |
| 首页 | 推荐歌单、新歌速递、热歌速听、热门榜单、刷新与骨架屏 |
| 搜索 | 历史 / 热搜 / 分页结果 / 空态与错误重试 |
| 播放页 | 竖屏单列、≥ 600dp 左播放器右歌词；底部玻璃操作条（队列 / 音效 / 更多） |
| 音乐库 | 我喜欢、最近播放、自建歌单、本地音乐 |
| 播放队列 / 音效 / 添加到歌单 / 歌曲信息 | `BlurBottomSheet` 与 `OverlayDialog` 弹层 |
| 设置 | 主题模式、材质档位、动态取色、动态背景、均衡器预设、清除缓存 / 搜索历史 |
| 关于 / 更新日志 / 用户协议与隐私 | 静态说明页 |

## 下载

- 下载页：[suchmusic-compose.pages.dev](https://suchmusic-compose.pages.dev)
- GitHub Release：[v1.0.0](https://github.com/Explore0416/SuchMusic-Compose/releases/tag/v1.0.0)
- 直链 APK：[SuchMusic-Compose-1.0.0.apk](https://suchmusic-compose.pages.dev/SuchMusic-Compose-1.0.0.apk)

## 构建

要求：

- JDK 17+（本机验证使用 JDK 20）
- Android SDK：`platforms;android-37.1`、`build-tools;37.0.0`
- `local.properties` 指向 SDK（例：`sdk.dir=/opt/android-sdk`）

```bash
./gradlew :app:assembleDebug        # app/build/outputs/apk/debug/app-debug.apk
./gradlew :app:assembleRelease      # 需要 keystore.properties，缺省回退 debug 签名
./gradlew :app:testDebugUnitTest    # 79 项 JVM 单元测试
```

Release 签名（`keystore.properties` 不入库）：

```properties
storeFile=signing/suchmusic-release.jks
storePassword=你的口令
keyAlias=suchmusic
keyPassword=你的口令
```

当前版本 `1.0.0`（versionCode 1），minSdk 26 / targetSdk 37 / compileSdk 37.1。

## 代码结构

```
app/src/main/java/com/suchmusic/compose/
├── SuchMusicApp.kt / MainActivity.kt / AppGraph.kt   Application、唯一 Activity、手动依赖容器
├── core/            Loadable 三态、格式化等纯工具
├── model/           Song / Playlist / Lyrics / PlayMode / UserPlaylist 等领域模型
├── data/
│   ├── net/         HttpFetcher + UrlHttpFetcher、NeteaseApi、NeteaseParser、GdStudioApi 镜像
│   ├── repo/        MusicRepository 接口与 NeteaseRepository（主接口 + 镜像兜底）
│   └── store/       SettingsStore、LibraryStore（SharedPreferences + JSON 编解码）
├── lyrics/          LrcParser（LRC / 翻译 / offset / 增强标签）
├── media/           PlaybackEngine、MediaPlayerEngine（含均衡器）、AudioFocus、
│                    PlayerController、PlaybackService、ArtworkLoader
└── ui/
    ├── theme/       SuchMusicTheme（动态取色、材质档位、系统栏、屏幕圆角）
    ├── nav/         AppRoute、NavController
    ├── components/  AmbientBackground、Artwork、GlassSurface、MiniPlayerBar、SongRow、
    │                PageScaffold、StateViews、SectionHeader…
    ├── screens/     home / search / player / library / profile / settings / sheets / misc
    ├── MainShell.kt 主壳（底部导航 / 侧栏 + 迷你条）
    └── SuchMusicRoot.kt 主题 + 主壳 + NexioNavStack
```

更详细的设计取舍见 [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md)。

## 已知取舍

- 在线音源只接网易云音乐公开接口（免登录）；取链顺序：外链 302 → 镜像 → `enhance/player/url`。
- 不接入账号登录、评论、每日推荐等需要登录态的能力；所有收藏 / 歌单 / 历史只保存在本机。
- 曲库与歌词版权归网易云音乐及原作者所有，本项目为第三方客户端，仅用于学习交流与个人使用。

## 许可证

[AGPL-3.0](LICENSE)。本项目是 [Explore0416/SuchMusic-Concept](https://github.com/Explore0416/SuchMusic-Concept) 的原生 Compose 重写版，界面组件来自 [HaoZai000/NexioUI](https://github.com/HaoZai000/NexioUI)。
