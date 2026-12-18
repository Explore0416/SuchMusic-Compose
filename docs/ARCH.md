# SuchMusic Compose 版 — 系统架构设计（ARCH）

> 架构师：高见远 ｜ 版本：v1.0 ｜ 输入：`docs/PRD.md`（许清楚 v0.1）、NexioUI 0.1.11（AGENT.md / 源码 / CHANGELOG）、旧 Flutter 工程 `suchmusic/`
> 适用对象：实现工程师（按 §12 任务列表逐条执行）。**本文所有 Gradle 片段与签名均已在本机核实，可直接照抄。**

---

## 1. 关键决策摘要（先看这 8 条）

| # | 决策 | 理由 |
| --- | --- | --- |
| D1 | **单模块 `:app`**（`com.android.application`），不建多模块 | 23 个页面 + 1 条数据链路，单模块最省构建时间，避免 KMP/多模块的变体对齐成本 |
| D2 | **不需要 `org.jetbrains.compose` 插件**，只用 `com.android.application` + `org.jetbrains.kotlin.android` + `org.jetbrains.kotlin.plugin.compose` | 已核对 `nexioui-android-0.1.11.module`：它 `api` 暴露 `org.jetbrains.compose.{foundation,ui,material3}:1.13.0`，而这些的 android 变体直接依赖 `androidx.compose.*:1.13.0`（已实测 `foundation-android` 依赖 `androidx.compose.foundation:foundation:1.13.0`）。我们写的是普通 Android 代码，不需要 CMP 的 desktop/resources 那套 |
| D3 | **不用 `androidx.navigation:navigation-compose`**，用 NexioUI 自带 `NexioNavStack` + 自写 `NavController`（sealed route + `mutableStateListOf`） | `NexioNavStack` 是库内页面栈（整栈常驻 + 视差 + 屏幕圆角裁剪 + 预测性返回跟手 + 每层 `SaveableStateHolder`）。用 navigation-compose 会与其抢返回手势，且拿不到库的转场观感（AGENT §10.4 红线） |
| D4 | **不用 OkHttp / 不用 jsoup / 不引入任何 JSON 库**：网络用 `HttpURLConnection`，JSON 用 `org.json`（Android 自带，仅在 `testImplementation` 补一份真 `org.json`） | 依赖越少，JitPack 首次构建越快、失败面越小。`org.json` 在单元测试里默认是 stub，加 `testImplementation("org.json:json:20231013")` 即可真解析 |
| D5 | **不用 Media3/ExoPlayer**，用 `android.media.MediaPlayer` 包一层 `AudioPlayer` 接口 | Media3 带来 ~10 个 artifacts（含 exoplayer/session/datasource），P0 只要"能放、能暂停、能 seek、能切歌"。`MediaPlayer` 支持 https 流式 mp3、`prepareAsync`、`seekTo`、`setOnCompletionListener`，零依赖。真需要后台服务时 P1 再换实现，接口不变 |
| D6 | **不用 ViewModel / Hilt / Koin**：`SuchMusicApp : Application` 里建 `AppContainer`（服务定位器），页面状态用 `remember { XxxState(scope, repo) }` 持有 | 省 2 个 artifacts + 一套注解处理。配合 `android:configChanges`（见 §9.1）旋转不重建 Activity，`remember` 状态自然存活；播放器/设置在 Application 级单例里，永远不会随页面销毁 |
| D7 | **设置存 `SharedPreferences`（不用 DataStore）** | 只存 6 个标量/字符串，DataStore 要多一个 artifact + 协程读取样板。`SettingsStore` 对外仍是 `StateFlow<AppSettings>`，将来换实现不影响调用方 |
| D8 | **首页/搜索/取链走网易云"免加密"网关**（`/api/toplist`、`/api/playlist/detail`、`/api/cloudsearch/pc`、`/api/search/hot?type=1111`、`/api/search/get/web`），**所有请求带 `Cookie: os=pc; NMTID=1`** | 旧 Flutter 用 `netease_music_api`（weapi/eapi 加密）。我们**完全不实现加密算法**。实测（本机）：不带 `os=pc` Cookie 会大面积返回 `code:-462 请完成验证操作`，带上就正常 —— 这是本次架构最重要的一条踩坑结论 |

---

## 2. 环境事实（已核实，勿重复踩坑）

| 项 | 事实 |
| --- | --- |
| Android SDK | `/opt/android-sdk`：`platforms/{android-34,35,36,37.1}`，`build-tools/{36.0.0,37.0.0}`，`platform-tools` 有 adb |
| JDK | 只有 JDK 20（`/root/.sdkman/candidates/java/20.fx-zulu`，`JAVA_HOME` 已指向它）。**sdkman 可用**，必要时 `sdk install java 21.x-tem` |
| 机器 | 32 核 / 123 GB 内存 → `-Xmx4g` 完全够 |
| Gradle 缓存 | `~/.gradle/wrapper/dists` 里只有 `gradle-9.1.0-all`；**9.9.3 需要下载** |
| 依赖可达性（已 curl 实测 200） | `dl.google.com/dl/android/maven2`（AGP 9.5.3 ✅、activity-compose 1.13.0 ✅）、`repo1.maven.org`（kotlin-gradle-plugin 2.5.0 ✅、coroutines 1.11.0 ✅）、`jitpack.io`（`nexioui-0.1.11.module` ✅、`nexioui-android-0.1.11.aar` ✅）、`mirrors.cloud.tencent.com/gradle/gradle-9.9.3-bin.zip` ✅ |
| NexioUI 制品 | `com.github.HaoZai000.NexioUI:nexioui:0.1.11`（JitPack）。android 变体 `api`：compose foundation/ui/material3 1.13.0 + softglass 0.1.9 + kotlin-stdlib 2.5.0；`implementation`（不传递）：`navigationevent-compose:1.1.2`、`kotlinx-coroutines-core:1.11.0`、`kotlinx-datetime:0.8.0` |
| `compileSdk` 语法 | 已反编译 AGP 9.0.1：`CommonExtensionImpl.compileSdk(Function1<CompileSdkSpec, Unit>)` 存在，`CompileSdkSpecImpl.release(Int, Function1)` + `CompileSdkReleaseSpecImpl` 存在 → **`compileSdk { version = release(37) { minorApiLevel = 1 } }` 在 `com.android.application` 下同样有效** |
| `buildFeatures.compose` | AGP 9 的 `BuildFeaturesImpl` 仍有 `compose` 属性 → 保留 `buildFeatures { compose = true }` |
| AGP 内置 Kotlin | AGP 9 的内置 Kotlin 是 **opt-in**（properties/`com.android.built-in-kotlin` 插件），常规 `org.jetbrains.kotlin.android` 不冲突 |
| 无模拟器 | 验收 = `./gradlew assembleDebug` 成功 + `./gradlew :app:testDebugUnitTest` 通过 + APK 装真机 |

---

## 3. 工程结构与 Gradle 配置（**T01 照抄**）

### 3.1 目录与 wrapper

```
/workspace/suchmusic-compose/
├── settings.gradle.kts
├── build.gradle.kts
├── gradle.properties
├── local.properties            # 不入库
├── .gitignore
├── gradlew  gradlew.bat        # 从 /workspace/NexioUI-ref 复制
├── gradle/
│   ├── libs.versions.toml
│   └── wrapper/{gradle-wrapper.jar, gradle-wrapper.properties}   # 复制
├── docs/{PRD.md, ARCH.md, class-diagram.mermaid, sequence-diagram.mermaid}
└── app/
    ├── build.gradle.kts
    ├── proguard-rules.pro
    └── src/{main,test}/...
```

复制命令（T01 第一条命令）：

```bash
cd /workspace/suchmusic-compose
cp /workspace/NexioUI-ref/gradlew /workspace/NexioUI-ref/gradlew.bat .
mkdir -p gradle/wrapper && cp /workspace/NexioUI-ref/gradle/wrapper/* gradle/wrapper/
chmod +x gradlew
```

`gradle-wrapper.properties`（复制后确认内容，`distributionUrl` 已是腾讯镜像，实测可达）：

```properties
distributionBase=GRADLE_USER_HOME
distributionPath=wrapper/dists
distributionUrl=https\://mirrors.cloud.tencent.com/gradle/gradle-9.9.3-bin.zip
networkTimeout=10000
retries=0
retryBackOffMs=500
validateDistributionUrl=true
zipStoreBase=GRADLE_USER_HOME
zipStorePath=wrapper/dists
```

> 若腾讯镜像超时：改成 `https://services.gradle.org/distributions/gradle-9.9.3-bin.zip` 且 `networkTimeout=60000`（NexioUI 的 `jitpack.yml` 就是这么切的）。

### 3.2 `settings.gradle.kts`

```kotlin
pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    // PREFER_SETTINGS：给插件自己加仓库留余地，避免 FAIL_ON_PROJECT_REPOS 直接炸构建
    repositoriesMode.set(RepositoriesMode.PREFER_SETTINGS)
    repositories {
        google()
        mavenCentral()
        maven("https://jitpack.io") {
            content { includeGroupByRegex("com\\.github\\.HaoZai000.*") }
        }
    }
}

rootProject.name = "suchmusic-compose"
include(":app")
```

### 3.3 `gradle/libs.versions.toml`

```toml
[versions]
agp = "9.5.3"
kotlin = "2.5.0"
nexioui = "0.1.11"
activityCompose = "1.13.0"
coroutines = "1.11.0"
junit = "4.13.2"
orgJson = "20231013"

[libraries]
nexioui = { module = "com.github.HaoZai000.NexioUI:nexioui", version.ref = "nexioui" }
androidx-activity-compose = { module = "androidx.activity:activity-compose", version.ref = "activityCompose" }
kotlinx-coroutines-android = { module = "org.jetbrains.kotlinx:kotlinx-coroutines-android", version.ref = "coroutines" }
# 仅测试：真 org.json（android.jar 里的是 stub）+ coroutines 测试调度器
kotlinx-coroutines-test = { module = "org.jetbrains.kotlinx:kotlinx-coroutines-test", version.ref = "coroutines" }
junit = { module = "junit:junit", version.ref = "junit" }
org-json = { module = "org.json:json", version.ref = "orgJson" }

[plugins]
android-application = { id = "com.android.application", version.ref = "agp" }
kotlin-android = { id = "org.jetbrains.kotlin.android", version.ref = "kotlin" }
kotlin-compose = { id = "org.jetbrains.kotlin.plugin.compose", version.ref = "kotlin" }
```

**依赖全集就这 3 个（+3 个测试）**：

| 依赖 | 作用 | 为什么必须有 |
| --- | --- | --- |
| `nexioui:0.1.11` | 全部 UI 组件 + 主题 + 玻璃 + **compose foundation/ui/material3（api 传递）** | PRD 设计语言唯一来源 |
| `activity-compose:1.13.0` | `ComponentActivity.setContent` / `enableEdgeToEdge` | Activity 里写 Compose 的最小前提 |
| `kotlinx-coroutines-android:1.11.0` | `Dispatchers.Main`（NexioUI 只 `implementation` 了 coroutines-core，**不传递**） | 播放器/仓储挂主线程调度 |
| `junit` / `coroutines-test` / `org.json`（testImplementation） | 单测 | 可测性（验收只跑到单测） |

> 不要声明 `androidx.compose:compose-bom` 或任何 `androidx.compose.*` 单件：版本由 NexioUI 传递的 1.13.0 决定，手写会打架。
> 不引入 `lifecycle-viewmodel-compose`、`datastore`、`okhttp`、`media3`、`coil`（封面图用 `android.graphics.BitmapFactory` 自己下，见 §9.5）。

### 3.4 根 `build.gradle.kts`

```kotlin
plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.kotlin.android) apply false
    alias(libs.plugins.kotlin.compose) apply false
}
```

### 3.5 `app/build.gradle.kts`

```kotlin
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "com.suchmusic.compose"

    // AGP 9 新语法；NexioUI 的 AAR 里 minCompileSdk=37.1，低于它会依赖校验直接失败
    compileSdk {
        version = release(37) {
            minorApiLevel = 1
        }
    }

    buildToolsVersion = "37.0.0"   // 本机已装（只有 36.0.0 / 37.0.0）

    defaultConfig {
        applicationId = "com.suchmusic.compose"
        minSdk = 26
        targetSdk = 37
        versionCode = 1
        versionName = "0.1.0"
    }

    buildFeatures {
        compose = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildTypes {
        debug {
            isMinifyEnabled = false
        }
        release {
            // P0 不混淆：NexioUI 大量内联/实验 API，先保构建稳定
            isMinifyEnabled = false
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }

    packaging {
        resources.excludes += setOf("/META-INF/{AL2.0,LGPL2.1}")
    }

    testOptions {
        // android.jar 里的 org.json/Log 等是 stub；配合 testImplementation(org.json) 双保险
        unitTests.isReturnDefaultValues = true
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)   // 本机只有 JDK 20，别写 jvmToolchain(17)，会去下 JDK
    }
}

dependencies {
    implementation(libs.nexioui)
    implementation(libs.androidx.activity.compose)
    implementation(libs.kotlinx.coroutines.android)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.org.json)
}
```

**踩坑提示（写进 T01 验收）**
- 不要写 `kotlin { jvmToolchain(17) }`：本机没有 JDK 17，会触发 toolchain 下载。
- `targetSdk = 37` 若报错（要求与 compileSdk 同带 minor），改成 `targetSdk { version = release(37) { minorApiLevel = 1 } }` 或直接删掉该行。
- 若 AGP 报"内置 Kotlin 冲突"，删掉 `alias(libs.plugins.kotlin.android)`，改为在 `gradle.properties` 加 `android.builtInKotlin=true` 后仅保留 `kotlin-compose` 插件（备用路径，先走常规路径）。
- 若 AGP 报 JDK 版本过低：`sdk install java 21.0.6-tem`，然后 `gradle.properties` 加 `org.gradle.java.home=/root/.sdkman/candidates/java/21.0.6-tem`。

### 3.6 `gradle.properties`

```properties
org.gradle.jvmargs=-Xmx4g -XX:MaxMetaspaceSize=1g -XX:+UseParallelGC -Dfile.encoding=UTF-8
org.gradle.parallel=true
org.gradle.caching=true
org.gradle.configuration-cache=true
kotlin.code.style=official
android.useAndroidX=true
```

> AGP 9 已移除 `android.enableJetifier`，别写。`configuration-cache` 若与某任务打架，先降级为 `=false` 并记录，不要卡构建。

### 3.7 `local.properties` 与 `.gitignore`

```properties
# local.properties（不入库）
sdk.dir=/opt/android-sdk
```

```gitignore
# .gitignore
.gradle/
build/
**/build/
.kotlin/
.idea/
*.iml
local.properties
.DS_Store
captures/
```

### 3.8 `app/src/main/AndroidManifest.xml`

```xml
<?xml version="1.0" encoding="utf-8"?>
<manifest xmlns:android="http://schemas.android.com/apk/res/android">

    <uses-permission android:name="android.permission.INTERNET" />
    <uses-permission android:name="android.permission.ACCESS_NETWORK_STATE" />

    <application
        android:name=".SuchMusicApp"
        android:allowBackup="true"
        android:icon="@mipmap/ic_launcher"
        android:label="@string/app_name"
        android:supportsRtl="true"
        android:theme="@style/Theme.SuchMusic"
        android:usesCleartextTraffic="true">

        <activity
            android:name=".MainActivity"
            android:configChanges="orientation|screenSize|screenLayout|smallestScreenSize|keyboardHidden"
            android:exported="true"
            android:theme="@style/Theme.SuchMusic">
            <intent-filter>
                <action android:name="android.intent.action.MAIN" />
                <category android:name="android.intent.category.LAUNCHER" />
            </intent-filter>
        </activity>
    </application>
</manifest>
```

- `usesCleartextTraffic="true"`：网易云部分封面/音频返回 `http://` 链接（实测 `track.album.picUrl` 就是 `http://p3.music.126.net/...`）。P0 放行明文，同时代码里做 `http→https` 归一（§6.3）。
- `configChanges` 故意**不含 `uiMode`**：否则系统深浅色切换时 `isSystemInDarkTheme()` 不刷新，破坏验收 #6。
- 不开 `android:enableOnBackInvokedCallback`（不用手写返回，交给 `NexioNavStack`）。

### 3.9 资源文件（全部 XML，无需二进制 PNG）

| 文件 | 内容 |
| --- | --- |
| `res/values/strings.xml` | `<string name="app_name">SuchMusic</string>`（**唯一必须的资源**；其余文案按 §13.4 直接写 Kotlin 中文常量） |
| `res/values/themes.xml` | `Theme.SuchMusic`，`parent="android:Theme.Material.Light.NoActionBar"`，`android:windowBackground=@android:color/background_light` |
| `res/values-night/themes.xml` | 同上但 `parent="android:Theme.Material.NoActionBar"`，`android:windowBackground=@android:color/background_dark` |
| `res/drawable/ic_launcher_foreground.xml` | 一个 vector（音符/圆形都行） |
| `res/values/ic_launcher_background.xml` | `<color name="ic_launcher_background">#3482FF</color>`（这是**图标资源**，不属于 UI 硬编码色） |
| `res/mipmap-anydpi-v26/ic_launcher.xml` | `<adaptive-icon>` 组合上面两个 |

---

## 4. 包结构与文件清单

根：`app/src/main/java/com/suchmusic/compose/`

```
SuchMusicApp.kt                 # Application：建 AppContainer
AppContainer.kt                 # 服务定位器（手动 DI）
MainActivity.kt                 # ComponentActivity + enableEdgeToEdge + setContent

settings/
  AppSettings.kt                # data class AppSettings / ThemeMode
  SettingsStore.kt              # SharedPreferences ⇄ StateFlow<AppSettings>

data/
  model/Song.kt                 # Song, SongSource, isVip
  model/Playlist.kt             # SearchPage, PlaylistSummary, PlaylistDetail
  model/Lyrics.kt               # LyricLine, Lyrics
  api/HttpFetcher.kt            # 接口（可 fake）
  api/UrlConnectionFetcher.kt   # HttpURLConnection 实现
  api/NeteaseHeaders.kt         # Cookie/Referer/UA 常量（关键！）
  api/NeteaseJson.kt            # 纯函数解析器（可单测，不碰网络）
  api/NeteaseApi.kt             # 端点封装
  api/GdStudioApi.kt            # 取链/歌词兜底镜像
  repo/MusicRepository.kt       # 接口
  repo/NeteaseMusicRepository.kt# 实现（含降级链路）
  repo/LyricsRepository.kt      # 歌词获取 + 本地搜索（LyricPickerSheet 用）

lyrics/LrcParser.kt             # LRC 解析（纯函数）

player/
  PlayerState.kt                # PlayerState / PlayMode
  AudioPlayer.kt                # 接口（可 fake）
  MediaAudioPlayer.kt           # MediaPlayer 实现
  PlayerController.kt           # 接口
  DefaultPlayerController.kt    # 实现（协程 + StateFlow）

ui/
  theme/SuchMusicTheme.kt       # NexioTheme 包装 + 材质档位写入
  theme/DynamicColor.kt         # 壁纸取色 → NexioColorScheme（纯函数可测）
  theme/ScreenCorners.kt        # rememberScreenCornerRadii()
  theme/WindowSize.kt           # WidthClass + rememberWidthClass()
  nav/AppRoute.kt               # sealed interface AppRoute
  nav/NavController.kt          # 栈 + 方向 + lastPopped
  nav/AppRoot.kt                # MainLayerTransition + NexioNavStack + 路由分发
  components/PageScaffold.kt    # 二级页骨架（backdrop + 折叠顶栏 + 返回）
  components/SongRow.kt         # 列表行（封面 + 歌名 + 歌手 + 时长 + 更多）
  components/SectionHeader.kt   # 分组标题 + 右侧"更多"
  components/LoadState.kt       # LoadState<T> + LoadStateHost（空/加载/错误三态）
  components/CoverArt.kt        # 异步封面（BitmapFactory + 内存 LRU）
  components/MiniPlayerBar.kt   # 迷你播放条（玻璃）
  components/AppBottomDock.kt   # 手机底部导航（BottomBar 封装）
  components/AppSideNav.kt      # 平板侧栏（TabletNavigation 封装）
  components/ResponsiveScaffold.kt # <840dp Dock / ≥840dp 侧栏
  components/SourceSwitcher.kt  # 音源切换（SegmentedControl 封装）
  screens/home/HomeScreen.kt
  screens/home/HomeState.kt
  screens/search/SearchScreen.kt
  screens/search/SearchState.kt
  screens/player/PlayerScreen.kt
  screens/player/PlayerBottomActions.kt
  screens/player/LyricList.kt
  screens/library/LibraryScreen.kt
  screens/library/PlaylistDetailScreen.kt
  screens/profile/ProfileScreen.kt
  screens/settings/SettingsScreen.kt
  screens/sheets/QueueSheet.kt
  screens/sheets/LyricPickerSheet.kt
  screens/sheets/SoundEffectSheet.kt
  screens/sheets/LoginSheet.kt
  screens/misc/LocalMusicScreen.kt
  screens/misc/ThirdPartyAuthListScreen.kt
  screens/misc/ThirdPartyAuthScreen.kt
  screens/misc/BandScreen.kt
  screens/misc/AboutScreen.kt
  screens/misc/ChangelogScreen.kt
  screens/misc/AgreementScreen.kt
```

测试：`app/src/test/java/com/suchmusic/compose/`

```
lyrics/LrcParserTest.kt
data/NeteaseJsonTest.kt
data/NeteaseApiTest.kt        # 用 FakeHttpFetcher 喂固定 JSON（把 curl 结果存成字符串常量）
player/PlayerControllerTest.kt# 用 FakeAudioPlayer + StandardTestDispatcher
ui/theme/DynamicColorTest.kt
```

---

## 5. 核心数据结构与接口（Kotlin 签名）

### 5.1 模型

```kotlin
package com.suchmusic.compose.data.model

enum class SongSource(val code: String, val label: String) {
    Netease("netease", "网易云"),
    Kugou("kugou", "酷狗概念版"),
    Local("local", "本地音乐"),
}

data class Song(
    val id: String,
    val name: String,
    val artist: String,
    val album: String = "",
    val coverUrl: String? = null,
    val durationMs: Long = 0L,
    val source: SongSource = SongSource.Netease,
    /** 0 免费 / 1 VIP / 4 购买专辑 / 8 低音质免费 / null 未知 */
    val fee: Int? = null,
) {
    val key: String get() = "${source.code}:$id"
    val isVip: Boolean get() = fee == 1 || fee == 4

    companion object {
        val Empty = Song(id = "", name = "", artist = "")
    }
}

data class SearchPage(
    val items: List<Song>,
    val total: Int,
    val offset: Int,
    val limit: Int,
) {
    val nextOffset: Int get() = offset + items.size
    val hasMore: Boolean get() = items.isNotEmpty() && nextOffset < total
}

data class PlaylistSummary(
    val id: String,
    val name: String,
    val coverUrl: String?,
    val trackCount: Int = 0,
    val updateFrequency: String? = null,
)

data class PlaylistDetail(
    val id: String,
    val name: String,
    val coverUrl: String?,
    val tracks: List<Song>,
)
```

```kotlin
data class LyricLine(val timeMs: Long, val text: String)

data class Lyrics(
    val lines: List<LyricLine> = emptyList(),
    val translated: Map<Long, String> = emptyMap(),
) {
    val isEmpty: Boolean get() = lines.isEmpty()

    /** 当前时间落在第几行（无歌词返回 -1）；二分查找，滚动时按 250ms 调用不心疼 */
    fun indexAt(positionMs: Long): Int { /* lastIndex { it.timeMs <= positionMs } */ }

    companion object { val Empty = Lyrics() }
}
```

### 5.2 设置

```kotlin
package com.suchmusic.compose.settings

import com.haooz.nexioui.material.NexioMaterialLevel
import com.suchmusic.compose.data.model.SongSource

enum class ThemeMode { System, Light, Dark }

data class AppSettings(
    val themeMode: ThemeMode = ThemeMode.System,
    val materialLevel: NexioMaterialLevel = NexioMaterialLevel.Liquid,  // PRD：默认 Liquid
    val dynamicColor: Boolean = true,
    val source: SongSource = SongSource.Netease,
    val searchHistory: List<String> = emptyList(),      // 最多 10 条，新的在前
    val eqPreset: Int = 0,                             // 0..N 档位，P1 音效面板写
    val volumeBoost: Float = 1f,                       // 1f..1.5f
    val loggedInNickname: String? = null,               // P1 登录壳占位
)
```

### 5.3 网络与仓储

```kotlin
package com.suchmusic.compose.data.api

interface HttpFetcher {
    suspend fun get(url: String, headers: Map<String, String> = emptyMap()): String
    suspend fun postForm(url: String, form: Map<String, String>, headers: Map<String, String> = emptyMap()): String
    /** 不跟随重定向，直接取 302 Location；无则返回 null */
    suspend fun resolveRedirect(url: String, headers: Map<String, String> = emptyMap()): String?
}

class HttpException(val code: Int, message: String) : Exception(message)
```

```kotlin
object NeteaseHeaders {
    val default: Map<String, String> = mapOf(
        "Referer" to "https://music.163.com/",
        "User-Agent" to "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36",
        "Accept" to "*/*",
        // 【关键】没有 os=pc 会大面积 code:-462 请完成验证操作（本机实测）
        "Cookie" to "os=pc; NMTID=1",
    )
}
```

```kotlin
class NeteaseApi(private val http: HttpFetcher) {
    suspend fun search(keyword: String, offset: Int, limit: Int = 20): SearchPage
    suspend fun hotSearches(): List<String>
    suspend fun topLists(): List<PlaylistSummary>
    suspend fun playlistDetail(id: String): PlaylistDetail
    suspend fun songDetails(ids: List<String>): List<Song>
    suspend fun lyricText(id: String): Pair<String, String?>          // (lrc, tlyric?)
    suspend fun outerUrl(id: String): String?                        // 302 Location
    suspend fun enhanceUrl(id: String): String?                      // /api/song/enhance/player/url/v1
}

/** 纯函数解析层：不依赖网络，单测主战场 */
object NeteaseJson {
    fun parseCloudSearch(json: String, offset: Int, limit: Int): SearchPage
    fun parseSearchWeb(json: String, offset: Int, limit: Int): SearchPage   // 无封面，需回填
    fun parseHotSearch(json: String): List<String>
    fun parseTopLists(json: String): List<PlaylistSummary>
    fun parsePlaylistDetail(json: String): PlaylistDetail
    fun parseSongDetails(json: String): List<Song>
    fun parseLyrics(json: String): Pair<String, String?>
    fun normalizeUrl(raw: String?): String?      // http:// → https://
}

class GdStudioApi(private val http: HttpFetcher) {
    suspend fun url(id: String): String?         // types=url&source=netease
    suspend fun lyric(id: String): String?       // types=lyric&source=netease
    suspend fun search(keyword: String): List<Song>
}
```

```kotlin
package com.suchmusic.compose.data.repo

interface MusicRepository {
    suspend fun search(keyword: String, offset: Int, limit: Int = 20): Result<SearchPage>
    suspend fun hotSearches(): Result<List<String>>
    /** 首页"榜单"区块 */
    suspend fun topLists(limit: Int = 8): Result<List<PlaylistSummary>>
    /** 首页"热歌"区块：飙升榜前 N */
    suspend fun hotSongs(limit: Int = 20): Result<List<Song>>
    suspend fun playlistDetail(id: String): Result<PlaylistDetail>
    suspend fun songDetail(id: String): Result<Song?>
    /** 取可播放直链：outer → 镜像 → enhance，全失败返回 Result.failure */
    suspend fun resolvePlayUrl(song: Song): Result<String>
    suspend fun lyrics(song: Song): Result<Lyrics>
}

class NeteaseMusicRepository(
    private val api: NeteaseApi,
    private val mirror: GdStudioApi,
) : MusicRepository { /* ... */ }
```

### 5.4 播放器

```kotlin
package com.suchmusic.compose.player

enum class PlayMode { Sequential, RepeatAll, RepeatOne, Shuffle }

data class PlayerState(
    val current: Song? = null,
    val queue: List<Song> = emptyList(),
    val index: Int = -1,
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val mode: PlayMode = PlayMode.Sequential,
    val lyrics: Lyrics = Lyrics.Empty,
    val error: String? = null,
) {
    val hasSong: Boolean get() = current != null
    val progress: Float get() = if (durationMs <= 0L) 0f else (positionMs.toFloat() / durationMs).coerceIn(0f, 1f)
}

interface AudioPlayer {
    fun setSource(url: String)
    fun prepare(onPrepared: () -> Unit, onError: (String) -> Unit)
    fun start()
    fun pause()
    fun stop()
    fun seekTo(positionMs: Long)
    fun release()
    val positionMs: Long
    val durationMs: Long
    var onCompletion: (() -> Unit)?
    var onError: ((String) -> Unit)?
}

class MediaAudioPlayer : AudioPlayer { /* android.media.MediaPlayer 包装，见 §7.2 */ }

interface PlayerController {
    val state: StateFlow<PlayerState>
    fun playQueue(songs: List<Song>, startIndex: Int)
    fun toggle()
    fun playNext()
    fun playPrevious()
    fun seekTo(positionMs: Long)
    fun setMode(mode: PlayMode)
    fun removeAt(index: Int)
    fun clearQueue()
    fun release()
}

class DefaultPlayerController(
    private val audio: AudioPlayer,
    private val repo: MusicRepository,
    private val scope: CoroutineScope,           // Dispatchers.Main.immediate
) : PlayerController { /* 见 §7.1 */ }
```

### 5.5 UI 通用状态

```kotlin
package com.suchmusic.compose.ui.components

sealed interface LoadState<out T> {
    data object Loading : LoadState<Nothing>
    data class Success<T>(val data: T) : LoadState<T>
    data class Failure(val message: String) : LoadState<Nothing>
}

@Composable
fun <T> LoadStateHost(
    state: LoadState<T>,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
    isEmpty: (T) -> Boolean = { false },
    emptyText: String = "暂无内容",
    content: @Composable (T) -> Unit,
)
```

---

## 6. 数据层协议（**全部本机实测**）

### 6.1 端点表

| 能力 | 方法 & URL | 参数 | 解析路径 |
| --- | --- | --- | --- |
| 搜索（**首选**，带封面） | `POST https://music.163.com/api/cloudsearch/pc` | form: `s=<kw>&type=1&limit=20&offset=0` | `result.songs[]`：`id`、`name`、`ar[].name`、`al.name`、`al.picUrl`、`dt`(ms)、`fee`；总数 `result.songCount` |
| 搜索（备选，无封面） | `GET https://music.163.com/api/search/get/web?s=&type=1&limit=&offset=` | — | `result.songs[]`：`id`、`name`、`artists[].name`、`album.name`、`duration`(ms)、`fee`；`result.songCount` |
| 热搜 | `GET https://music.163.com/api/search/hot?type=1111` | 必须带 `type=1111`，否则 `{"msg":"参数错误","code":400}` | `result.hots[].first` |
| 榜单列表 | `GET https://music.163.com/api/toplist` | — | `list[]`：`id`、`name`、`coverImgUrl`、`updateFrequency`（实测 65 条，含飙升榜 19723756） |
| 榜单/歌单详情 | `GET https://music.163.com/api/playlist/detail?id=<id>` | — | `result.name`、`result.coverImgUrl`、`result.trackCount`、`result.tracks[]`（实测一次给 100 首，字段 `name`/`id`/`artists[].name`/`album.name`/`album.picUrl`/`duration`/`fee`） |
| 歌曲详情 | `POST https://music.163.com/api/song/detail/` | form: `ids=[1,2]`、`c=[{"id":1},{"id":2}]`（**必须 URL 编码**，否则 400） | `songs[]`：`name`、`id`、`artists[].name`、`album.name`、`album.picUrl`、`duration` |
| 歌词 | `GET https://music.163.com/api/song/lyric?id=<id>&lv=1&kv=1&tv=-1` | — | `lrc.lyric`（LRC 文本）、`tlyric.lyric`（翻译，可空） |
| 取直链 A（首选） | `GET https://music.163.com/song/media/outer/url?id=<id>.mp3`，**不跟随重定向** | — | 302 的 `Location` 头即音频地址 |
| 取直链 B（备选） | `POST https://music.163.com/api/song/enhance/player/url/v1?ids=[<id>]&level=standard&encodeType=mp3` | — | `data[0].url`（可能 `null`：`code:-110` = VIP 无权限） |
| 取直链 C（镜像兜底） | `GET https://music-api.gdstudio.xyz/api.php?types=url&id=<id>&source=netease` | — | `url` |
| 歌词镜像兜底 | `GET https://music-api.gdstudio.xyz/api.php?types=lyric&id=<id>&source=netease` | — | `lyric` |
| 搜索镜像兜底 | `GET https://music-api.gdstudio.xyz/api.php?types=search&source=netease&name=<kw>&count=20&pages=1` | — | 数组：`id`、`name`、`artist[]`、`album` |

**所有 `music.163.com` 请求都必须带 `NeteaseHeaders.default`**（Referer + 桌面 UA + `Cookie: os=pc; NMTID=1`）。

### 6.2 错误码与降级约定

- `{"code": -462, "message":"请完成验证操作"}` = 被风控。**先检查 Cookie**；仍 -462 时按顺序降级（搜索 → 镜像搜索；直链 → A→C→B）。
- `{"code": 404, ...}` = 端点不存在（别用未验证的端点，本表里的都是实测可用）。
- `code: 200` 之外一律抛 `HttpException(code, message)`，由 Repository 转成 `Result.failure`。
- 网络层：连接 8s / 读取 12s 超时；失败重试 1 次（仅 GET）。
- **取链降级顺序（重要）**：`outerUrl`（302）→ `GdStudioApi.url` → `enhanceUrl`。原因：outer 最简单且国内真机最稳；本机沙箱 IP 被 -462，兜底 C 才通；enhance 需要登录态。

### 6.3 URL 归一

所有 `coverUrl` / 音频地址过 `normalizeUrl()`：`http://` → `https://`。网易云 `track.album.picUrl` 实测返回 `http://`。

---

## 7. 播放器与歌词

### 7.1 `DefaultPlayerController` 规则

```
playQueue(songs, startIndex):
  state = state.copy(queue = songs, index = startIndex, current = songs[startIndex], error = null)
  loadCurrent()

loadCurrent():
  loadJob?.cancel()                       // 切歌打断上一次取链
  loadJob = scope.launch {
      state = state.copy(isBuffering = true, positionMs = 0, durationMs = song.durationMs, lyrics = Empty)
      repo.resolvePlayUrl(song).fold(
          onSuccess = { url -> audio.setSource(url); audio.prepare(onPrepared = { audio.start(); isPlaying = true }, onError = { fail(it) }) },
          onFailure = { fail("无法获取播放地址：${it.message}") }
      )
      // 歌词并行：repo.lyrics(song) → state.lyrics（失败不当作播放失败）
  }

进度：独立 ticker，只在 isPlaying 时跑，delay(250) → positionMs = audio.positionMs
切歌：onCompletion → mode 决定 next()（RepeatOne 重播同一首）
mode.Next/Previous：Sequential 到末尾停；RepeatAll 回绕；Shuffle 随机（当前 index 除外）
release()：loadJob.cancel() + ticker.cancel() + audio.release()
```

约束：
- **所有公开方法只在主线程调用**（`scope` = `Dispatchers.Main.immediate`），不需要 `Mutex`；异步只有 `loadJob`，用 `Job.cancel()` 保证顺序。
- `state` 用 `MutableStateFlow`，`update {}` 原子更新。
- 播放失败不能把 App 打死：`error` 进 state，UI 在迷你条/播放页显式提示，可点重试。

### 7.2 `MediaAudioPlayer`

```kotlin
class MediaAudioPlayer : AudioPlayer {
    private var player: MediaPlayer? = null
    // setSource: MediaPlayer().apply { setAudioStreamType(AudioManager.STREAM_MUSIC); setDataSource(url) }
    // prepare:   prepareAsync() + setOnPreparedListener / setOnErrorListener
    // start/pause/seekTo: 直接转发；positionMs/durationMs: currentPosition/duration（未 prepare 时返回 0，用 runCatching 包住）
    // stop/release: reset + release，注意 release 后置 null
}
```

> P0 不做音频焦点、不做通知栏/前台服务（PRD 验收不含）；P1 再把 `AudioPlayer` 换成 Media3 实现，`PlayerController` 不动。

### 7.3 `LrcParser`（纯函数，必须单测）

```kotlin
object LrcParser {
    /** 解析 [mm:ss.xx] / [mm:ss:xx] / [mm:ss]，一行可含多个时间戳；忽略 [ti:]/[ar:]/[by:]/[offset:] 等元数据；按时间升序；去空行 */
    fun parse(lrc: String): List<LyricLine>
    /** 翻译：与主歌词按时间戳就近匹配（±300ms），返回 Map<主歌词timeMs, 译文> */
    fun parseTranslation(tlyric: String, main: List<LyricLine>): Map<Long, String>
}
```

边界要求：毫秒 1/2/3 位都要支持（`[00:37.2]`、`[00:37.229]`）；无时间戳的纯文本行整段当单行歌词（首行 timeMs=0）。

---

## 8. 主题 / 材质 / 动态取色

```kotlin
// ui/theme/SuchMusicTheme.kt
@Composable
fun SuchMusicTheme(settings: AppSettings, content: @Composable () -> Unit) {
    val dark = when (settings.themeMode) {
        ThemeMode.System -> isSystemInDarkTheme()
        ThemeMode.Light -> false
        ThemeMode.Dark -> true
    }
    val base = if (dark) NexioDarkColorScheme else NexioLightColorScheme
    val seed = rememberDynamicSeed(enabled = settings.dynamicColor)
    val scheme = remember(base, seed, dark) {
        if (seed != null) deriveScheme(base, seed, dark) else base
    }
    // 材质档位是全局单例（内部是 mutableStateOf，写入即触发重组/重绘）
    SideEffect { NexioMaterial.level = settings.materialLevel }
    NexioTheme(isDark = dark, colorScheme = scheme, isDynamicColor = settings.dynamicColor) {
        CompositionLocalProvider(LocalAppContainer provides container, content = content)
    }
}
```

`ui/theme/DynamicColor.kt`

```kotlin
/** 读系统壁纸主色（API 27+）；读不到/关掉返回 null */
@Composable
fun rememberDynamicSeed(enabled: Boolean): Color?

/** 纯函数：以 seed 重算强调色组，其余槽位沿用 base（保证对比度与深浅色一致） */
fun deriveScheme(base: NexioColorScheme, seed: Color, isDark: Boolean): NexioColorScheme
```

- `deriveScheme` 只改：`primary`、`onPrimary`、`primaryContainer`、`onPrimaryContainer`、`secondary`、`onSecondary`、`surfaceContainer*` 的轻微染色。实现用 `Color.luminance()` 保证 `onPrimary` 对比度 ≥ 4.5。
- `NexioColorScheme` 是 data class（41 个槽位），直接 `base.copy(...)`。
- API 26 上 `WallpaperManager.getWallpaperColors` 不存在 → 返回 `null` → 退化为静态色板（在设置页标注"Android 8.1 以下不支持动态取色"）。

`ui/theme/WindowSize.kt`

```kotlin
enum class WidthClass { Compact, Medium, Expanded }
@Composable fun rememberWidthClass(): WidthClass   // <600 Compact / 600..839 Medium / >=840 Expanded
@Composable fun rememberScreenCornerRadii(): ScreenCornerRadiiPx  // 手机 uniform(40.dp.toPx())，平板 Zero
```

`ScreenCornerRadiiPx` 要从 `com.haooz.nexioui.window` 取；NexioUI **没有**读真实屏幕圆角的 Android 实现，我们自己给常数值并在注释里说明（`NexioNavStack(screenCornerRadii=...)` 不能传 Zero 时才用手机值）。

---

## 9. UI 架构与玻璃采样落地

### 9.1 应用根

```kotlin
// nav/AppRoot.kt
@Composable
fun AppRoot(container: AppContainer) {
    val settings by container.settingsStore.state.collectAsState()
    SuchMusicTheme(settings) {
        val nav = remember { NavController() }
        val routes by remember { derivedStateOf { nav.routes.toList() } }   // 传只读快照（NexioNavStack 契约）
        val mainTransition = rememberNavTransitionState(initialValue = if (routes.isEmpty()) 0f else 1f)

        MainLayerTransition(mainTransition) {
            MainShell(nav, container)     // 4 个 tab：首页/搜索/音乐库/我的 + 迷你条 + 底部导航/侧栏
        }
        NexioNavStack(
            routes = routes,
            current = routes.lastOrNull(),
            direction = nav.direction,
            lastPopped = nav.lastPopped,
            routeKey = { it.key },
            mainTransition = mainTransition,
            screenCornerRadii = rememberScreenCornerRadii(),
            onBack = { nav.pop() },
        ) { _, route ->
            RouteContent(route, nav, container)
        }
    }
}
```

- **不写 `BackHandler`**，`NexioNavStack(onBack = ...)` 内部走预测性返回（验收 #2/#8）。
- 主界面不在栈里（常驻底座），播放页 `Player` 在栈里 → 返回手势自然回到底部 tab。
- 页面内容里若要停动效，读 `LocalPageVisible.current` / `LocalContentFrozen.current`。

### 9.2 页面骨架 + 玻璃采样（PRD 硬约束落地）

**铁律：`layerBackdrop` 录制层与玻璃节点必须是同一父容器的兄弟节点。** 三条具体写法：

1. **二级页骨架 `PageScaffold`**（照抄 AGENT §13.1）：`Scaffold(modifier = Modifier.layerBackdrop(pageBackdrop))`，顶栏 `CollapsibleTopAppBar` 的 `startAction` 里 `IconButton(backdrop = pageBackdrop, backdropAlpha = alpha, shadowAlpha = shadowAlpha)`；页面内容的玻璃组件共用同一个 `pageBackdrop`，**不许半路新建**。
2. **悬浮玻璃层**（迷你条、底部导航、播放页底部四入口）：放在 `Box` 里与带 `layerBackdrop` 的 `Scaffold` **同级**，绘制顺序在 Scaffold 之后 → 采到的是整页内容：

```kotlin
Box(Modifier.fillMaxSize()) {
    val pageBackdrop = rememberLayerBackdrop()
    Scaffold(modifier = Modifier.layerBackdrop(pageBackdrop), /* 无 bottomBar */) { padding ->
        TabContent(padding, contentBottomPad = 56.dp + 64.dp)   // 自己留出悬浮层高度
    }
    Column(Modifier.align(Alignment.BottomCenter)) {
        MiniPlayerBar(backdrop = pageBackdrop)
        AppBottomDock(backdrop = pageBackdrop)
    }
}
```
3. **弹层**（`QueueSheet`/`LyricPickerSheet`/`SoundEffectSheet`/`LoginSheet`/`OverlayDialog`）：`liquidGlassBackdrop = overlayDialogBackdrop(pageBackdrop)`，玻璃控件只放 `header` 或 `Sheet` 之外的常驻区，避免"糊上糊"；退场必须先 `show = false` 等 `onDismissFinished` 再清数据（红线 #12）。

> 全局只有一个 `NexioPopupHost`（`Scaffold.popupHost` 默认值），别再放第二个。

### 9.3 导航结构

- `MainShell`：`ResponsiveScaffold` 决定 <840dp 用 `AppBottomDock`（`BottomBar`，4 项：首页/搜索/音乐库/我的）+ 迷你条；≥840dp 用 `AppSideNav`（`TabletNavigation` + `TabletNavState(expanded=true)`）。
- 手机底部导航 4 槽（PRD 默认假设 Q3）：`BottomBarItem(NexioIcons.Home,"首页")`、`(Search,"搜索")`、`(Playlist,"音乐库")`、`(Contacts,"我的")`。
- 二级路由（入栈）：`Player`、`PlaylistDetail(id,name,cover)`、`Settings`、`About`、`Changelog`、`Agreement`、`LocalMusic`、`ThirdPartyAuthList`、`ThirdPartyAuth(platform)`、`Band`。
- 平板：侧栏选中项与栈互不影响；`TabletNavigation` 的 `screenCornerRadiusPx` 传实测值（我们给 `rememberScreenCornerRadii().maxRadius`）。

### 9.4 播放页（竖/横）

- 竖屏单列：封面 → 歌名/歌手 → 进度条 → 控制行 → 歌词区 → 底部四入口（队列/歌词/音效/更多）。
- 横屏 / `rememberWidthClass() != Compact`（≥600dp）：`Row { 左播放器 weight(0.5f) ｜ 右 LyricList weight(0.5f) }`，底部四入口仍居中横排（PRD 验收 #5）。
- 底部四入口是**玻璃横条**，与播放器内容同级（§9.2 第 2 条写法）；槽位尺寸取整数 dp（`IconButtonDefaults.ButtonHeight = 42.dp`，间距 8dp），保证像素对齐（PRD 网格约束）。
- 进度条：`Slider(value = progress, onValueChange = { dragging = true; ... }, onValueChangeFinished = { player.seekTo(...) })`，拖动期用本地值，不要每 250ms 回写导致回跳。

### 9.5 封面图（不引入图片库）

```kotlin
@Composable
fun CoverArt(url: String?, size: Dp, cornerRadius: Dp = 12.dp, modifier: Modifier = Modifier)
```
- 实现：`UrlConnectionFetcher.getBytes` → `BitmapFactory.decodeByteArray` → `androidx.compose.foundation.Image(bitmap.asImageBitmap())`；内存 LRU（`LruCache<String, Bitmap>`，上限 24 张或 ~16MB）+ `remember` 缓存 `ImageBitmap`。
- 占位用 `continuousSurface(NexioTheme.colorScheme.surfaceVariant, radius)`，不要 `background(灰)`。
- 圆角用 `Modifier.continuousClip(radius)`（G2），**不许 `RoundedCornerShape`**。

---

## 10. 调用时序

### 10.1 冷启动 → 首页

```mermaid
sequenceDiagram
    autonumber
    actor U as 用户
    participant MA as MainActivity
    participant AC as AppContainer
    participant ST as SettingsStore
    participant TH as SuchMusicTheme
    participant HS as HomeState
    participant RP as NeteaseMusicRepository
    participant API as NeteaseApi
    participant NET as music.163.com

    U->>MA: 点击图标
    MA->>AC: (应用已 onCreate) container
    AC->>ST: read() → StateFlow<AppSettings>
    MA->>MA: enableEdgeToEdge()
    MA->>TH: setContent { SuchMusicTheme(settings) }
    TH->>TH: dark = themeMode ?: isSystemInDarkTheme()
    TH->>TH: SideEffect { NexioMaterial.level = Liquid }
    TH->>HS: Compose 首帧 → remember HomeState
    HS->>RP: hotSongs(20) / topLists(8)
    par 热歌
        RP->>API: topLists() → playlistDetail("19723756")
        API->>NET: GET /api/toplist（带 os=pc Cookie）
        NET-->>API: JSON
    and 榜单
        RP->>API: playlistDetail(id)
        API->>NET: GET /api/playlist/detail?id=19723756
        NET-->>API: JSON(tracks 100)
    end
    API-->>RP: List<Song> / List<PlaylistSummary>
    RP-->>HS: Result.success
    HS-->>U: LoadState.Success → 渲染；失败 → LoadState.Failure(重试)
```

### 10.2 搜索（防抖 → 分页）

1. `InputField.onQueryChange` → `SearchState.onQueryChanged(q)`：更新 `query`，`debounce 350ms` 后触发 `resetSearch()`（取消在飞的请求、清 `items`、`offset=0`）。
2. `onSearch(q)`（回车/点搜索）：写 `searchHistory`（去重、置顶、最多 10 条），立即 `loadNext()`。
3. `loadNext()`：`offset = items.size`，`repo.search(q, offset, 20)` → 结果按 `song.key` 去重后 append → `hasMore = page.hasMore`。
4. 触底：`LazyColumn` 的 `derivedStateOf { lastVisibleIndex >= items.lastIndex - 3 }` 为真且 `hasMore && !loading` → `loadNext()`。
5. 到底：`hasMore == false` 时列表尾部显示"没有更多了"。
6. 空态：`Success(items.isEmpty())` → `LoadStateHost(isEmpty = { it.items.isEmpty() }, emptyText = "没找到相关歌曲")`。
7. **列表不跳动**：给 `items` 用 `key = { it.key }`，`contentType` 固定。

### 10.3 点击播放 → 迷你条 → 播放页

```mermaid
sequenceDiagram
    autonumber
    actor U as 用户
    participant SC as SearchScreen/SongRow
    participant PC as DefaultPlayerController
    participant RP as MusicRepository
    participant API as NeteaseApi
    participant MP as MediaAudioPlayer
    participant MB as MiniPlayerBar
    participant PS as PlayerScreen

    U->>SC: 点某首歌
    SC->>PC: playQueue(results, index)
    PC->>PC: state = copy(queue, index, current, isBuffering=true)
    PC->>RP: resolvePlayUrl(song)
    RP->>API: outerUrl(id) → 302 Location
    API-->>RP: url（失败 → GdStudioApi.url → enhanceUrl）
    RP-->>PC: Result.success(url)
    PC->>MP: setSource(url); prepare()
    MP-->>PC: onPrepared
    PC->>MP: start()
    PC-->>MB: state(isPlaying=true, current)
    MB-->>U: 迷你条出现（歌名/封面/播放暂停/下一首）
    U->>MB: 点击迷你条
    MB->>PS: nav.push(AppRoute.Player)
    PS->>PC: state.collectAsState()
    loop 每 250ms
        PC->>MP: positionMs
        PC-->>PS: state.positionMs → 进度条 + 歌词高亮(indexAt)
    end
    U->>PS: 点暂停
    PS->>PC: toggle()
    PC->>MP: pause()
```

---

## 11. 关键风险与规避

| # | 风险 | 规避（按顺序尝试） |
| --- | --- | --- |
| R1 | **JitPack 首次解析 `nexioui:0.1.11` 慢/失败**（多模块、聚合 POM、`nexioui-android` 变体） | ① 确认坐标是"仓库+模块"两级 `com.github.HaoZai000.NexioUI:nexioui`（不要省略 `:nexioui`）；② `curl -I https://jitpack.io/com/github/HaoZai000/NexioUI/nexioui/0.1.11/nexioui-0.1.11.module` 确认 200（本机已 200）；③ **备选 A（推荐）**：把 `nexioui` 源码编译成本地模块 —— 新建 `:nexioui-local` Android library，`sourceSets["main"].java.srcDirs = ["../NexioUI-ref/nexioui/src/commonMain/kotlin", "../NexioUI-ref/nexioui/src/androidMain/kotlin"]`，依赖 `org.jetbrains.compose.foundation:foundation:1.13.0`（等）+ `softglass:0.1.9`（JitPack）+ `navigationevent-compose:1.1.2`，`kotlin.compilerOptions.freeCompilerArgs += "-Xexpect-actual-classes"`；④ 备选 B：`includeBuild("../NexioUI-ref")`（需 `-Pnexioui.wasm=false -Pnexioui.ios=false`，且 `:gallery` 会拖 Node/Binaryen，**不推荐**） |
| R2 | Gradle 9.9.3 下载失败 | 腾讯镜像已配（实测 200）；失败则改回 `services.gradle.org` + `networkTimeout=60000`；再失败可在 `~/.gradle/wrapper/dists` 手工放入 zip |
| R3 | AGP 9.5.3 与 JDK 20 | AGP 9 要求 JDK 17+、Gradle 9.9 支持 17–25，20 应可用。若报 JDK 过低：`sdk install java 21.0.6-tem` + `org.gradle.java.home=...`（sdkman 已装好可用）。**不要用 toolchain 自动下载**（本机无 JDK 17） |
| R4 | `compileSdk 37.1` 语法在 application 插件下不认 | 已反编译确认 `CommonExtensionImpl.compileSdk(Function1)` 存在（§2），语法可用。若 9.5.3 有变动，退路：`compileSdkVersion = "android-37.1"`（字符串形式，AGP 支持 `android-XX.Y` 写法）或 `compileSdk = 37; compileSdkMinor = 1` |
| R5 | AAR `minCompileSdk=37.1` 校验失败 | 必须 ≥37.1，已按此配；不要降到 36 |
| R6 | 网易云 `-462` 风控 | ① 所有请求带 `Cookie: os=pc; NMTID=1` + Referer + 桌面 UA（§6）；② 搜索降级 `cloudsearch/pc` → `search/get/web`(+`song/detail` 补封面)；③ 直链降级 outer → gdstudio → enhance；④ 全部失败走 `LoadState.Failure` + 重试 |
| R7 | 玻璃"糊团/全黑" | 严格按 §9.2 三条；`recordKey` 一旦设置必须配 `mustRecord`；`backdrop` 一律 `remember` 传入；lambda 参数用 `remember` 包（引用比较） |
| R8 | 玻璃叠玻璃 | 卡片内再放玻璃按钮 → 改 `FlatIconButton`（`backgroundColor = colorScheme.surfaceVariant`）；弹层内玻璃控件只放 `header` |
| R9 | 无模拟器无法验收 UI | 验收靠 ①`./gradlew assembleDebug` ②`./gradlew :app:testDebugUnitTest` ③真机 `adb install`。故架构保证数据层/播放器/歌词解析/动态取色**全是可单测的纯逻辑**（`HttpFetcher`/`AudioPlayer` 均接口化） |
| R10 | `MediaPlayer` 不能播 `http://` | Manifest 已 `usesCleartextTraffic=true`；代码仍做 `normalizeUrl` 升 https |
| R11 | 配置变更（旋转）丢状态 | Manifest `configChanges` 兜住（§3.8），`remember` 状态存活；播放器/设置在 Application 单例里 |
| R12 | `NexioNavStack` 传 Zero 圆角 | `rememberScreenCornerRadii()` 统一给值，禁止在调用点写 `ScreenCornerRadiiPx.Zero` |

**最小可构建闭环（第一版能装上的最低要求）**：`settings.gradle.kts` + `build.gradle.kts` + `gradle.properties` + `app/build.gradle.kts` + `libs.versions.toml` + wrapper（4 文件）+ `AndroidManifest.xml` + `res/values/{strings,themes}.xml` + `res/values-night/themes.xml` + 图标 3 文件 + `SuchMusicApp.kt`(空壳) + `MainActivity.kt`(只放 `NexioTheme { Scaffold { NexioText("SuchMusic") } }`)。**这一组必须先在 T01 单独跑通 `assembleDebug`，再往上叠任何东西。**

---

## 12. 任务列表（T01–T11，有序，带依赖）

> 分 5 个阶段（对应"≤5 个任务组"的阶段划分）：**M1 基建**（T01）、**M2 骨架**（T02–T03）、**M3 数据与播放**（T04–T05）、**M4 页面**（T06–T10）、**M5 收尾**（T11）。
> 每个任务的验收都必须包含：`./gradlew assembleDebug` 成功（涉及数据/逻辑的任务还要 `:app:testDebugUnitTest` 绿）。

| ID | 任务 | 依赖 | 优先级 | 涉及文件（相对 `/workspace/suchmusic-compose/`） | 验收标准 |
| --- | --- | --- | --- | --- | --- |
| **T01** | 工程骨架（可 `assembleDebug`） | — | P0 | `settings.gradle.kts`、`build.gradle.kts`、`gradle.properties`、`local.properties`、`.gitignore`、`gradlew`、`gradlew.bat`、`gradle/wrapper/*`、`gradle/libs.versions.toml`、`app/build.gradle.kts`、`app/proguard-rules.pro`、`app/src/main/AndroidManifest.xml`、`app/src/main/res/values/{strings,themes}.xml`、`res/values-night/themes.xml`、`res/values/ic_launcher_background.xml`、`res/drawable/ic_launcher_foreground.xml`、`res/mipmap-anydpi-v26/ic_launcher.xml`、`SuchMusicApp.kt`、`MainActivity.kt`(占位：`NexioTheme{NexioText("SuchMusic")}`) | ① `./gradlew assembleDebug` 成功产出 `app/build/outputs/apk/debug/app-debug.apk`；② `./gradlew :app:dependencies --configuration debugRuntimeClasspath | grep nexioui` 命中；③ APK 安装后不崩、能看到一行 NexioText（证明主题+组件+依赖链路通） |
| **T02** | 主题 / 材质 / 设置持久化 | T01 | P0 | `settings/AppSettings.kt`、`settings/SettingsStore.kt`、`ui/theme/SuchMusicTheme.kt`、`ui/theme/DynamicColor.kt`、`ui/theme/ScreenCorners.kt`、`ui/theme/WindowSize.kt`、`ui/components/CoverArt.kt`、`AppContainer.kt`（初版，只装 settings）、`test/.../ui/theme/DynamicColorTest.kt` | ① 默认 `materialLevel=Liquid`、`dynamicColor=true`、`themeMode=System`；② 改设置 → 主题/材质**即时**变化且重启后保持；③ `deriveScheme` 单测通过（对比度断言）；④ 全工程 `grep -rn "Color(0xFF"` 只剩 `ui/theme/DynamicColor.kt` 内的派生计算与 `ic_launcher_background` |
| **T03** | 导航骨架 + 响应式外壳 | T02 | P0 | `ui/nav/AppRoute.kt`、`ui/nav/NavController.kt`、`ui/nav/AppRoot.kt`、`ui/components/PageScaffold.kt`、`ui/components/ResponsiveScaffold.kt`、`ui/components/AppBottomDock.kt`、`ui/components/AppSideNav.kt`、四个占位页面 `screens/{home,search,library,profile}/*.kt` | ① 4 tab 可切，切换不重建 `BottomBar`；② 宽 ≥840dp 切侧栏（`WindowSize` 判定），<840dp 走底部导航；③ `Settings` 路由 `push/pop` 正常，返回键逐级退出且是预测性返回手势；④ 每个页面根都有 `rememberLayerBackdrop` + `Scaffold(modifier=layerBackdrop)` |
| **T04** | 数据层（搜索/榜单/取链/歌词）+ 单测 | T01 | P0 | `data/model/{Song,Playlist,Lyrics}.kt`、`data/api/{HttpFetcher,UrlConnectionFetcher,NeteaseHeaders,NeteaseJson,NeteaseApi,GdStudioApi}.kt`、`data/repo/{MusicRepository,NeteaseMusicRepository}.kt`、`lyrics/LrcParser.kt`、`test/.../data/{NeteaseJsonTest,NeteaseApiTest}.kt`、`test/.../lyrics/LrcParserTest.kt` | ① `NeteaseJsonTest` 用固化 JSON 断言 `songs[].id/name/artist/album/coverUrl/durationMs/fee` 与 `hasMore`；② `LrcParserTest` 覆盖 `[mm:ss.xx]`/多时间戳/元数据行/翻译匹配；③ `NeteaseApiTest` 用 `FakeHttpFetcher` 断言发出的 URL 与 **Cookie/Referer 头存在**；④ 降级顺序在 `NeteaseMusicRepositoryTest` 可验证（outer 抛错 → 走 mirror） |
| **T05** | 播放控制器 + 音频实现 | T04 | P0 | `player/{PlayerState,AudioPlayer,MediaAudioPlayer,PlayerController,DefaultPlayerController}.kt`、`test/.../player/PlayerControllerTest.kt` | ① `FakeAudioPlayer` + `StandardTestDispatcher` 下断言：`playQueue` → 取链 → `start`；`toggle`；`onCompletion` 按 mode 切歌；`removeAt` 后 index 正确；取链失败 → `error != null` 且 `isPlaying=false`；② `playQueue` 连续调用不产生两次播放（旧 job 被取消）；③ `release()` 后 ticker 停 |
| **T06** | 首页（推荐/热歌/榜单）+ 通用列表组件 | T03,T04 | P0 | `ui/components/{SongRow,SectionHeader,LoadState}.kt`、`ui/screens/home/{HomeScreen,HomeState}.kt` | ① 冷启动进入首页，热歌横滑 + 榜单列表有真实数据；② 断网/接口 462 → `LoadState.Failure` + 重试按钮；③ 空数据显示空态；④ 点热歌项 → `player.playQueue(list, index)`（迷你条尚未做则先看日志/状态） |
| **T07** | 搜索页（历史/热搜/结果滚动分页） | T06 | P0 | `ui/screens/search/{SearchScreen,SearchState}.kt` | ① 输入 → 350ms 防抖 → 首屏 20 条；② 触底自动加载下一屏，去重、无重复项；③ 到底显示"没有更多了"；④ 历史（最多 10 条、去重置顶）与热搜来自真实接口；⑤ 空/错/加载三态齐全；⑥ 搜索框使用 `SearchBar` + `InputField`（禁 `TextField`） |
| **T08** | 播放页（竖屏单列 / 横屏双列） | T05,T06 | P0 | `ui/screens/player/{PlayerScreen,PlayerBottomActions,LyricList}.kt`、`ui/nav/AppRoute.kt`(+`Player` 路由)、`ui/components/MiniPlayerBar.kt`（最小版） | ① 竖屏单列：封面/歌名/进度/控制/歌词；② ≥600dp 变双列（左播放器右歌词）；③ 进度随播放走动、可暂停、可切歌、可拖动 seek；④ 歌词按 250ms 高亮并自动滚动（当前行居中，用户手滑后 3s 恢复）；⑤ 底部四入口两形态都可见可点；⑥ 迷你条在播放后出现、点击进入播放页 |
| **T09** | 队列 / 歌词搜索 / 音效 / 登录 弹层 | T08 | P1 | `ui/screens/sheets/{QueueSheet,LyricPickerSheet,SoundEffectSheet,LoginSheet}.kt`、`data/repo/LyricsRepository.kt` | ① `QueueSheet` 用 `BlurBottomSheet`：显示当前队列、可跳播、可删除、可清空；② `LyricPickerSheet` 能搜索并替换当前歌词；③ `SoundEffectSheet` 的 `Slider` 改 `settings.volumeBoost`/`eqPreset` 并持久化（音效管线 P1 不改）；④ 弹层玻璃采样正确（`overlayDialogBackdrop`）、退场走 `onDismissFinished` |
| **T10** | 设置 / 音乐库 / 歌单详情 / 我的 | T03,T04 | P0 | `ui/screens/settings/SettingsScreen.kt`、`ui/screens/library/{LibraryScreen,PlaylistDetailScreen}.kt`、`ui/screens/profile/ProfileScreen.kt`、`ui/components/SourceSwitcher.kt` | ① 设置页 4 分组（外观/音源/数据/关于）全部用 `SmallTitle` + `SwitchPreference`/`ArrowPreference`/`OptionDropdownMenu` + `HorizontalDivider`；② 外观三项（主题模式、材质档位、动态取色）改完即时生效；③ 音源切换 `SourceSwitcher`（默认…酷狗选项未实现，需要 toast 提示"P1 支持"）；④ 榜单/歌单详情列出真实曲目并支持"播放全部"；⑤ 我的页统计占位 + 退出登录真实清 cookie/缓存 |
| **T11** | P2 壳页面 + 收尾（无障碍/性能/清理） | T10 | P2 | `ui/screens/misc/{LocalMusicScreen,ThirdPartyAuthListScreen,ThirdPartyAuthScreen,BandScreen,AboutScreen,ChangelogScreen,AgreementScreen}.kt`、`AppRoute.kt`(补路由)、`ui/screens/settings`(关于分组入口) | ① 7 个壳页面可达、有返回、无自绘弹层；② 所有 `IconButton` 有 `contentDescription`，列表项有 `onClickLabel`；③ 全工程无 `RoundedCornerShape`/`CircleShape`/`MaterialTheme`/`androidx.compose.material3.*` 组件/自写 `BackHandler`/手写 `Dialog`；④ `assembleDebug` + `testDebugUnitTest` 全绿，APK 冷启动到首页 ≤2s（真机 `adb shell am start -W` 粗测） |

---

## 13. 共享知识（跨文件约定，必须遵守）

### 13.1 组件 import 白名单（精确包名，已核对源码）

| 用途 | import |
| --- | --- |
| 主题 | `com.haooz.nexioui.theme.NexioTheme` / `NexioColorScheme` / `NexioLightColorScheme` / `NexioDarkColorScheme` / `NexioTextStyles` |
| 骨架 | `com.haooz.nexioui.scaffold.Scaffold`、`com.haooz.nexioui.surface.Surface` |
| 容器 | `com.haooz.nexioui.card.Card` / `CardDefaults` / `PressFeedbackType`、`com.haooz.nexioui.cardexpand.CardExpand` |
| 文本 | `com.haooz.nexioui.text.NexioText`（**唯一文本入口，禁 `Text`**） |
| 分割/标题 | `com.haooz.nexioui.divider.HorizontalDivider` / `VerticalDivider`、`com.haooz.nexioui.smalltitle.SmallTitle` |
| 按钮 | `com.haooz.nexioui.button.Button` / `FlatTextButton` / `FlatIconButton` / `ButtonDefaults`、`com.haooz.nexioui.textbutton.TextButton`、`com.haooz.nexioui.iconbutton.IconButton` / `IconButtonDefaults` |
| 输入 | `com.haooz.nexioui.searchbar.SearchBar` / `InputField`、`com.haooz.nexioui.switch.Switch`、`com.haooz.nexioui.slider.Slider`、`com.haooz.nexioui.checkbox.Checkbox`、`com.haooz.nexioui.segmentedcontrol.SegmentedControl` |
| 偏好项 | `com.haooz.nexioui.basiccomponent.BasicComponent`、`com.haooz.nexioui.arrowpreference.ArrowPreference`、`com.haooz.nexioui.switchpreference.SwitchPreference`、`com.haooz.nexioui.dropdown.{OptionDropdownMenu,DropdownEntry,DropdownItem,MorphDropdownMenu,MorphDropdownMenuItem}` |
| 弹层 | `com.haooz.nexioui.overlaydialog.{OverlayDialog,overlayDialogBackdrop}`、`com.haooz.nexioui.overlaypopup.{OverlayPopup,PopupColumn}`、`com.haooz.nexioui.blurbottomsheet.{BlurBottomSheet,BlurBottomSheetTablet}` |
| 进度 | `com.haooz.nexioui.progressbar.ProgressBar`、`com.haooz.nexioui.progressindicator.CircularProgressIndicator` / `LinearProgressIndicator` / `InfiniteProgressIndicator` |
| 导航 | `com.haooz.nexioui.bottombar.{BottomBar,BottomBarItem}`、`com.haooz.nexioui.tabletnav.{TabletNavigation,TabletNavState,TabletNavItem}` |
| 页面栈 | `com.haooz.nexioui.navstack.{NexioNavStack,MainLayerTransition,rememberNavTransitionState,NavStackDirection,LocalPageVisible,LocalContentFrozen}` |
| 顶栏 | `com.haooz.nexioui.topappbar.{CollapsibleTopAppBar,rememberSharedScrollBehavior}` + `Modifier.scrollEdge` / `topBarContentTopPadding` |
| 材质 | `com.haooz.nexioui.material.{NexioMaterial,NexioMaterialLevel}` |
| 窗口 | `com.haooz.nexioui.window.{ScreenCornerRadiiPx,isTabletWidth}` |
| 图标 | `com.haooz.nexioui.icon.NexioIcons` + `com.haooz.nexioui.icon.extended.*`（图标是**扩展属性**，必须 import 具体图标，例：`import com.haooz.nexioui.icon.extended.Play`） |
| G2 圆角 | `com.haooz.softglass.shape.*`（`continuousClip` / `continuousSurface` / `continuousBackground` / `continuousBorder` / `ContinuousRoundedRectangle` / `ContinuousCapsule`） |
| 采样层 | `com.haooz.softglass.backdrop.GlassBackdrop`、`com.haooz.softglass.backdrop.backdrops.{rememberLayerBackdrop,layerBackdrop}`（**两个包别混**） |

### 13.2 图标映射（已核对存在）

| 语义 | 图标 |
| --- | --- |
| 首页 / 搜索 / 音乐库 / 我的 | `Home` / `Search` / `Playlist` / `Contacts` |
| 播放 / 暂停 | `Play` / `Pause` |
| 下一首 / 上一首 | `FastForward` / 库内无 `FastBackward` → 用 `FastForward` + `Modifier.graphicsLayer { scaleX = -1f }`，或统一用 `ChevronForward` / `ChevronBackward` |
| 返回 | `ChevronBackward` |
| 更多 | `More` / `MoreCircle` |
| 队列 / 歌词 / 音效 | `Playlist` / `Notes` / `Tune` |
| 音量 | `VolumeUp` / `VolumeOff` |
| 收藏 | `Favorites` / `FavoritesFill` |
| 删除 / 关闭 | `Delete` / `Close` |
| 重试 / 刷新 | `Refresh` |
| 外观 / 设置 | `Theme` / `Settings` |
| 侧栏展开 | `Sidebar` |
| 下载 / 更新 | `Download` / `Update` |
| 信息 / 帮助 | `Info` / `Help` |
| 收起/展开 | `ExpandLess` / `ExpandMore` |

### 13.3 硬约束 Checklist（违反即返工）

1. 颜色只用 `NexioTheme.colorScheme.*`；**禁** `Color(0xFF…)`、`MaterialTheme.colorScheme.*`（唯一例外：`ui/theme/DynamicColor.kt` 的派生计算）。
2. 圆角只用 G2：`continuousClip/continuousSurface/continuousBackground/continuousBorder/ContinuousRoundedRectangle/ContinuousCapsule`；**禁** `RoundedCornerShape`/`CircleShape`/`drawRoundRect`/`Path.addRoundRect`/手写 `Shape`。半径取默认值（卡片 20dp、按钮 16dp）。
3. 文本只用 `NexioText`，字号只从 `NexioTheme.textStyles.*` 取（一页最多三档）。
4. 控件只用 NexioUI 现成组件；**禁** material3 的 `Button/Switch/Slider/TextField/AlertDialog/DropdownMenu`，**禁** `androidx.compose.ui.window.Dialog`，**禁**自绘弹层/开关。
5. 玻璃组件必须传页面级 `backdrop`；**禁**半路新建 backdrop；弹层用 `overlayDialogBackdrop(pageBackdrop)`。
6. 玻璃节点必须是录制层的**兄弟**（§9.2）；卡片里再放玻璃 → 换 `FlatIconButton`。
7. **禁**自写 `BackHandler`；返回交给 `NexioNavStack(onBack)`。
8. `Divider` 不传 `thickness`/`color`；`ProgressBar` 不改高度；模糊/半透明不写死数字（从 `NexioMaterial` 取）。
9. 弹层退场先 `show = false`，等 `onDismissFinished` 再清数据。
10. 每个列表页/详情页必须有 空 / 加载 / 错误（含重试）三态，统一用 `LoadStateHost`。
11. 无 `ripple` 残留（`LocalIndication` 由 `NexioTheme` 下发，不要覆盖）。
12. 不引用 `androidx.compose.material3.*`（除 Compose 基础布局/动画/`androidx.compose.foundation.*`）。

### 13.4 字符串

- **P0 直接写 Kotlin 中文常量**（减少资源复杂度），不建多语言 `strings.xml`。
- 例外：`app_name` 必须在 `strings.xml`（Manifest 引用）。
- 需要参数化时用 Kotlin 字符串模板；不要 `stringResource`。
- 时间格式：`mm:ss`（`"%d:%02d".format(...)`），时长 `durationMs/1000`。

### 13.5 日志与异常

- 统一 `private const val TAG = "SuchMusic"`，日志用 `android.util.Log.d/w/e`（`@Suppress("unused")` 可不要）。
- **数据层不外抛**：`NeteaseApi` 内部抛 → `Repository` 一律 `Result<T>` 包住，`onFailure` 只记 `Log.w`。
- 空 `catch` 一律写 `Log.w(TAG, "xxx failed", it)`，**禁止静默吞异常**（玻璃库内部吞异常的行为我们不改，但业务代码不许学）。
- `CancellationException` 必须重抛（`catch (e: Exception)` 里先 `if (e is CancellationException) throw e`）。
- 播放错误要进 `PlayerState.error` 并在 UI 提示。

### 13.6 数据/时间/ID 约定

- `Song.id` 是 **String**（网易云 int64 会超 Int；JSON 用 `optLong`/`getString` 取）。
- 时长统一 `durationMs: Long`（网易云 `dt`/`duration` 本来就是 ms）。
- 列表 key 一律 `song.key = "${source.code}:${id}"`；分页去重用 `Set<String>`。
- 新页码约定：**offset/limit**（网易云原生），`limit = 20`，`offset = 已加载条数`。
- 时间戳：仅出现在歌词，用 `Long` ms；不引 `kotlinx-datetime`。

### 13.7 协程与线程

- 页内一次性数据加载：`LaunchedEffect(key) { state.load() }` + `state` 内 `scope`（`rememberCoroutineScope()`）。
- 结构化的 State holder 形如：`class SearchState(private val repo: MusicRepository, private val scope: CoroutineScope)`，字段用 `mutableStateOf` + `SnapshotStateList<Song>`（比 StateFlow 在 Compose 里更省事，UI 侧不用 `collectAsState`）。**PlayerController 例外**：它跨页面存在，用 `StateFlow`。
- 网络/IO：`HttpFetcher` 内部 `withContext(Dispatchers.IO)`；其余一律主线程。
- 取消：State holder 在 `DisposableEffect` 里 `scope.cancel()` 由 `rememberCoroutineScope()` 自动处理；`PlayerController` 的 scope 挂在 `AppContainer`，不随页面销毁。

---

## 14. 任务依赖图

```mermaid
graph LR
    T01["T01 工程骨架<br/>assembleDebug ✅"] --> T02["T02 主题/材质/设置"]
    T01 --> T04["T04 数据层+单测"]
    T02 --> T03["T03 导航骨架+响应式外壳"]
    T04 --> T05["T05 播放控制器"]
    T03 --> T06["T06 首页+列表组件"]
    T04 --> T06
    T06 --> T07["T07 搜索页(分页)"]
    T05 --> T08["T08 播放页 竖/横"]
    T06 --> T08
    T08 --> T09["T09 弹层: 队列/歌词/音效/登录"]
    T03 --> T10["T10 设置/库/歌单/我的"]
    T04 --> T10
    T10 --> T11["T11 P2 壳页+收尾"]
```

## 15. Anything UNCLEAR（默认假设，不回答即按此执行）

| # | 问题 | 默认假设 |
| --- | --- | --- |
| A1 | 首页「推荐」区块用什么数据 | 用 `/api/toplist` 挑 3 张榜单卡片做"推荐"，`/api/playlist/detail?id=19723756`（飙升榜）取 20 首做"热歌横滑"。不做每日推荐（需登录 Cookie） |
| A2 | 动态取色在 API 26 不可用怎么办 | 静默退化为静态色板；设置页副标题标注"Android 8.1 以上生效" |
| A3 | 后台播放/通知栏 | P0 不做（无前台服务、无 MediaSession）；进程被杀即停。P1 换 Media3 时补 |
| A4 | 是否要 `AndroidManifest` 的 `FOREGROUND_SERVICE`/`WAKE_LOCK` | 不要，P0 不申请额外权限（仅 INTERNET + ACCESS_NETWORK_STATE） |
| A5 | 「音乐库」P1 内容来源 | P0 只做"最近播放（内存里最后 50 条，从 PlayerState 历史推导） + 榜单收藏位"，不接登录态歌单 |
| A6 | 专辑/封面缓存是否落盘 | P0 只做内存 LRU（重启重新拉），不写磁盘缓存 |
| A7 | 音源切换后搜索是否真的换实现 | 酷狗 P1 才做；P0 `SourceSwitcher` 可切换但选酷狗时提示"酷狗概念版 P1 支持"并回退网易云 |
| A8 | 是否需要 `proguard` 混淆 | release 也 `isMinifyEnabled = false`（P0 只保构建成功） |
