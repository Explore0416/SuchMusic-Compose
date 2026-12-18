# SuchMusic Compose 版

用 Kotlin + Jetpack Compose + [NexioUI](https://github.com/HaoZai000/NexioUI) 0.1.11 重写的 SuchMusic 概念版（原生 Android）。
设计语言统一走 NexioUI：`NexioTheme` 语义色板（深浅双套 + 动态取色）、G2 连续圆角、四档玻璃材质、COUI 光照按压（无 Material 水波纹）、`NexioNavStack` 预测性返回转场。

## 构建

```bash
cd /workspace/suchmusic-compose
./gradlew :app:assembleDebug        # 产物 app/build/outputs/apk/debug/app-debug.apk
./gradlew :app:testDebugUnitTest    # 53 项单测
```

要求：JDK 17+（本机 JDK 20）、Android SDK `platforms/android-37.1` + `build-tools/37.0.0`、`local.properties` 指向 SDK。
minSdk 26 / targetSdk 37 / compileSdk 37.1；依赖只有 NexioUI + activity-compose + coroutines。

## 代码结构

```
app/src/main/java/com/suchmusic/compose/
├── SuchMusicApp.kt / MainActivity.kt / AppContainer.kt   入口、Application 级服务定位器
├── data/model/        Song / Playlist / Lyrics
├── data/api/          NeteaseApi（搜索/榜单/歌单/歌词/取链，带 os=pc Cookie）、GdStudioApi 镜像
├── data/repo/         MusicRepository / NeteaseMusicRepository / LyricsRepository
├── player/            PlayerController + MediaAudioPlayer（系统 MediaPlayer）
├── lyrics/            LrcParser
├── settings/          SettingsStore（SharedPreferences）：主题/材质/动态取色/搜索历史
└── ui/
    ├── theme/         SuchMusicTheme（NexioTheme 包装 + 动态取色 + 材质档位）
    ├── nav/           AppRoot / AppRoute / NavController（NexioNavStack 驱动）
    ├── components/    PageScaffold、CoverArt、SongRow、MiniPlayerBar、BottomDock/SideNav、LoadStateHost…
    └── screens/       home / search / player / settings / library / profile / sheets / misc
```

## 页面

| 优先级 | 页面 | 状态 |
|---|---|---|
| P0 | 首页（榜单 + 热歌，真实数据） | ✅ |
| P0 | 搜索（历史/热搜/结果，20 条一页触底续页、去重） | ✅ |
| P0 | 播放页（竖屏单列 / 宽 ≥600dp 左播放器右歌词，底部四入口） | ✅ |
| P0 | 迷你播放条、底部导航 4 槽、平板 ≥840dp 侧栏 | ✅ |
| P0 | 设置（主题模式 / 材质档位 / 动态取色 / 音源 / 数据 / 关于 / 登出） | ✅ |
| P1 | 音乐库、歌单详情、我的 | ✅（歌单数据走网易云公开接口） |
| P1 | 队列 / 歌词搜索 / 音效 / 登录 弹层 | ✅ |
| P2 | 关于 / 更新日志 / 协议 | ✅ |
| P2 | 本地音乐 / 第三方授权列表·详情 / 手环 | 壳页（即将上线） |

## 已知取舍

- P0 音源只接网易云（免登录，带 `Cookie: os=pc; NMTID=1` 避免 −462 风控）；酷狗概念版留给 P1。
- 取直链降级：`song/media/outer/url` → GDStudio 镜像 → `enhance/player/url`。
- 无前台服务 / MediaSession，后台播放只靠 Application 级 MediaPlayer（P0 范围）。
- 封面图自实现内存 LRU（24 张），未落盘。
