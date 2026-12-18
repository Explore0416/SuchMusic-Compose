# SuchMusic Compose 版 PRD（简单版）

> 产品经理：许清楚 ｜ 版本：v0.1 ｜ 语言：简体中文

## 1. 项目信息

| 项 | 内容 |
| --- | --- |
| Project Name | `suchmusic_compose` |
| 平台 | 原生 Android（单模块 app，minSdk 26，compileSdk ≥ 37.1） |
| 技术栈 | Kotlin 2.5.0 + Jetpack Compose 1.13.0（CMP）+ NexioUI 0.1.11 + AGP 9.5.3 / Gradle 9.9.3 |
| 现状 | Flutter 工程 `/workspace/suchmusic`（108 个 dart 文件，18 个 screen + 16 个 widget），Dart 代码不可复用 → **全新原生工程** |
| 原始需求复述 | 参考 NexioUI（Kotlin/CMP 的 HyperOS、COUI 风格控件库），用 Kotlin 重写 SuchMusic 概念版的 UI |

**一句话定位**：把 SuchMusic 的听歌链路搬进原生 Android，用 Kotlin + Compose + NexioUI 做成一套 HyperOS 液态玻璃质感、资源占用更低、播放页信息更完整的音乐客户端。

## 2. 产品目标（3 个正交目标）

1. **质感统一**：全应用只有一个视觉来源（NexioUI 语义色板 + G2 圆角 + 四档材质），不再维护 Flutter 自绘主题。
2. **主链路真实可用**：搜索 → 选歌 → 播放 → 歌词 → 队列/音效，端到端能跑通，竖屏与横屏播放页信息对等。
3. **原生体验**：更快冷启动、更稳后台播放、符合 Android 交互直觉（预测性返回、弹簧滚动、系统深浅色/动态取色）。

## 3. 用户故事

| # | 用户故事 |
| --- | --- |
| US-1 | 作为听歌用户，我想打开应用直接看到推荐和热歌并一键播放，这样我不用翻半天才知道听什么。 |
| US-2 | 作为找歌困难户，我想在搜索页滑到底自动加载下一页结果，这样不用手动点"加载更多"。 |
| US-3 | 作为长文字爱好者，我想在平板/横屏时左边看播放器右边看歌词、底部一键收起，这样躺着看歌词也舒服。 |
| US-4 | 作为通勤用户，我想在任意页面通过底部迷你播放条控制播放并点开全屏播放页，这样切换应用时不丢歌。 |
| US-5 | 作为敏感用户，我想深浅色跟随系统、材质档位可调（省电时降到 Soft），这样晚上看不刺眼。 |
| US-6 | 作为开发者，我想每个页面都有空态/加载态/错误态，这样网络挂了我能知道是没数据还是没连上。 |

## 4. 功能范围与优先级

| 模块 | 优先级 | 交付形态 | 说明 |
| --- | --- | --- | --- |
| 首页（推荐 / 热歌 / 榜单） | P0 | **真实数据** | 至少一个音源有数据即可，失败走错误态 |
| 搜索（历史 / 热搜 / 结果 + 滚动分页） | P0 | **真实数据** | 分页：首屏 20 条，触底续 20，去重、到底提示 |
| 播放页（竖屏单列 + 横屏左播放器右歌词 + 底部四入口） | P0 | **真实播放** | 播放器、进度、切歌、进度条、歌词滚动为真实链路 |
| 迷你播放条 | P0 | 真实接入 | 全局悬浮于底部导航之上，玻璃档 |
| 底部导航（手机）/ 侧栏导航（平板横屏） | P0 | 真实 | 响应式断点 ≥ 840dp 切侧栏 |
| 设置（外观 / 音源 / 数据 / 关于） | P0 | 真实存储 | 主题模式、材质档位、音源切换、动态取色开关 |
| 音乐库 / 歌单详情 | P1 | 真实数据 | 可先只覆盖"收藏 + 歌单列表 → 详情" |
| 我的 / 资料 | P1 | 半真实 | 本机统计/头像可先占位，退出登录真实 |
| 播放队列 | P1 | 真实 | 弹层或整页；拖动/删除/清空可 P1 末位 |
| 歌词搜索弹层 | P1 | 真实 | 本地歌词源搜索并替换当前歌词 |
| 音效面板 | P1 | 壳 + 少量生效 | 均衡器档位可先只改音量/预设值，不改音频管线 |
| 本地音乐 | P2 | 壳 | 扫描/封面/播放待 P2 方案 |
| 第三方授权 / 授权页 | P2 | 壳 + 协议跳转 | 需要开放平台回调，先只做布局 |
| 手环 | P2 | 壳 | 依赖 Band 协议，暂不迁 |
| 更新检查 / 关于 / 协议 / 更新日志 | P2 | 壳（协议与日志可静态） | 更新检查可先只做 UI + 版本号展示 |

**音源与登录取舍（P0 决策）**

| 音源 | P0 结论 | 理由 |
| --- | --- | --- |
| 网易云 | **P0 必选** | 免登录即可搜索 + 取直链播放，端到端演示风险最低 |
| 酷狗概念版 | P1 | 需登录态 + complexsearch 签名 + `/v5/url` 取链，鉴权链路长，先用 UI 壳 + 登录弹层占位 |
| 本地音乐 | P2 | 依赖文件权限与媒体库扫描 |

> P0 结论：**先跑通网易云一条链路，酷狗只保留入口与壳**；音源切换控件（SourceSwitcher）在 P0 就保留位置，避免后续改动导航结构。

## 5. 页面与导航结构

**手机（< 840dp）**：`NexioScaffold` → 内容区 + 迷你播放条（悬浮 BottomBar 上方）+ 底部导航 4 槽（首页 / 搜索 / 音乐库 / 我的），中间不放凸起按钮（保持 5 槽网格像素对齐的旧约束留作扩展位）。

**平板/横屏（≥ 840dp）**：左侧 `NexioNavigationRail`（支持展开/收起）+ 右侧内容区；播放页横屏改为 左播放器 ｜ 右歌词 双列，底部四入口保持居中横排。

### 页面映射表（旧 Flutter → 新 Compose）

| 旧 Flutter | 新 Compose | 一句话说明 |
| --- | --- | --- |
| `home_page.dart` | `HomeScreen` | 顶部问候+搜索入口，下方推荐卡片、热歌横滑、榜单列表 |
| `search_page.dart` | `SearchScreen` | 搜索栏 + 历史/热搜 + 结果列表（滚动分页） |
| `player_page.dart` | `PlayerScreen` | 竖屏单列 / 横屏左右分栏；含播放控制、进度、歌词、底部四入口 |
| `player_bar.dart` | `MiniPlayerBar` | 全局迷你播放条（封面+歌名+播放/下一首） |
| `app_bottom_dock.dart` | `AppBottomDock` | 手机底部导航 |
| `main_side_nav.dart` / `responsive_scaffold.dart` | `AppSideNav` / `ResponsiveScaffold` | 平板侧栏与断点切换 |
| `library_page.dart` | `LibraryScreen` | 收藏、歌单入口 |
| `playlist_detail_page.dart` + `user_playlist_detail_page.dart` + `kugou_playlist_page.dart` | `PlaylistDetailScreen` | 三合一：歌单头图 + 歌曲列表 + 播放入口 |
| `song_picker_page.dart` | `QueueSheet` | 播放队列：当前播放列表、删除、清空 |
| `lyric_picker_sheet.dart` | `LyricPickerSheet` | 歌词搜索弹层 |
| `sound_effect_sheet.dart` | `SoundEffectSheet` | 音效/均衡器面板 |
| `login_sheet.dart` + `kugou_login_dialog.dart` + `kugou_qr_panel.dart` | `LoginSheet` | 登录弹层（P0 只留壳 + 网易云免登录说明） |
| `profile_page.dart` | `ProfileScreen` | 我的/资料：统计、入口列表 |
| `settings_page.dart` | `SettingsScreen` | 外观 / 音源 / 数据 / 关于 四个分组 |
| `local_music_page.dart` + `local_music_view.dart` | `LocalMusicScreen` | 本地音乐（P2） |
| `third_party_auth_list_page.dart` / `third_party_auth_page.dart` | `ThirdPartyAuthListScreen` / `ThirdPartyAuthScreen` | 授权列表与授权详情（P2） |
| `band_page.dart` | `BandScreen` | 手环（P2） |
| `about_page.dart` / `changelog_page.dart` / `agreement_page.dart` | `AboutScreen` / `ChangelogScreen` / `AgreementScreen` | 关于、更新日志、协议正文 |
| `update_checker.dart` | 设置页内区块 | 更新检查入口（P2） |
| `source_switcher.dart` | `SourceSwitcher` 组件 | 音源切换，用于搜索页/设置页 |
| `design_dialog.dart` / `app_ui.dart` / `app_theme.dart` | 全部废弃 | 由 NexioUI 组件与 `NexioTheme` 取代 |

## 6. 设计语言（NexioUI 落地要求）

| 维度 | 要求 |
| --- | --- |
| 色板 | 只用 `NexioTheme.colorScheme`（41 语义槽位），**禁止硬编码颜色**与 `Color(0xFF...)`；深浅双套；动态取色（Android 12+）默认开启且可在设置关闭 |
| 圆角 | 一律使用 NexioUI G2 连续圆角 token；**禁止 `RoundedCornerShape(数字)` 与 `Shape` 手写** |
| 材质 | 四档 `Soft / Liquid / Frosted / None`；默认 Liquid。玻璃仅用于悬浮层（迷你播放条、底部导航、播放页底部四入口、弹层），普通内容卡片用 Soft |
| 按压反馈 | 使用 COUI 光照按压（`LocalIndication` 替换为 Nexio 光照反馈）；**禁止 Material 水波纹**，全局不出现 ripple |
| 弹层 | 底部弹层、对话框、下拉菜单、分段控件、开关、滑块、搜索栏全部调用 NexioUI 现成组件，不得自绘 |
| 动效 | 页面转场用 Nexio 弹簧转场；滚动 overscroll 使用弹簧；返回键接入**预测性返回**（Android 14+） |
| 玻璃采样约束 | `layerBackdrop` 录制层与玻璃组件**必须是兄弟节点**（同一父容器内并列），否则采不到背景；每个路由根用 Nexio 背景容器包裹，玻璃只做其子级兄弟 |
| 网格对齐 | 播放页底部四入口沿用旧版 5 槽网格像素对齐规则（图标槽位尺寸取整数 dp，基线对齐） |
| 明确禁止 | Material 水波纹、Material 默认 `Shape`、`RoundedCornerShape`、硬编码色值、自定义 `Modifier.clickable` 指示器、纯白/纯黑底（必须走语义色） |

## 7. 验收标准

1. `./gradlew assembleDebug` 产出可安装 APK，minSdk 26 模拟器与真机安装启动无崩溃。
2. 所有 P0 页面可互相到达；返回键逐级退出且带预测性返回动画，无卡死栈。
3. 搜索：输入关键词 → 出结果首屏 20 条 → 触底自动加载下一屏 → 底部"没有更多了"；重复项不出现、列表不跳动。
4. 播放：搜索结果点歌 → 迷你播放条出歌名 → 点开全屏播放页 → 进度走动、可暂停/切歌、歌词随时间高亮。
5. 播放页：竖屏单列 + 横屏（宽 ≥ 600dp）左右分栏都实现；两种形态底部四入口均可见可点。
6. 深浅色跟随系统且全局无硬编码色；动态取色开/关切换后主题即时变化。
7. 每个列表页/详情页具备 **空态 / 加载态 / 错误态** 三态（错误态含重试按钮），不得只做成功态。
8. 全应用无 Material ripple 视觉残留，按压有光照反馈；圆角为 G2 连续圆角。
9. 页面导航全量走 NexioUI 组件，无自绘弹层/自绘开关。
10. 冷启动到首页首帧 ≤ 2s（中端机），滚动列表无明显掉帧。

## 8. 待确认问题（含默认假设）

| # | 问题 | 默认假设（不回答即按此执行） |
| --- | --- | --- |
| Q1 | 包名 / 应用名是否沿用 `com.suchmusic` 与 SuchMusic？ | 包名 `com.suchmusic.compose`，应用名 SuchMusic，版本号从 0.1.0 起 |
| Q2 | 是否需要复用 Flutter 端已有音频逻辑（或后端接口）？ | 不迁 Dart 代码；P0 重新实现网易云搜索/直链两条接口，接口协议对齐旧版 |
| Q3 | 底部导航是 4 槽还是保留旧版 5 槽（中间凸起）？ | 4 槽 + 右侧扩展位；如坚持 5 槽请在 P0 首轮确认 |
| Q4 | 是否要求 P0 就能登录酷狗概念版？ | 否，P0 走网易云免登录，酷狗登录在 P1 补齐 |
