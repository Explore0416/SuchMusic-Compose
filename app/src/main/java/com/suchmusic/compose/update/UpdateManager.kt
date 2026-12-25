package com.suchmusic.compose.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.core.content.FileProvider
import com.suchmusic.compose.BuildConfig
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.json.JSONObject

/** update.json 的远端版本信息。 */
data class UpdateInfo(
    val versionName: String,
    val versionCode: Int,
    val force: Boolean = false,
    val apkUrl: String = "",
    val githubUrl: String = "",
    val changelog: String = "",
    val sha256: String = "",
)

sealed interface DownloadState {
    data object Idle : DownloadState

    data class Downloading(
        val downloaded: Long,
        val total: Long,
        val speedBytesPerSec: Long,
        val sourceLabel: String,
    ) : DownloadState {
        val fraction: Float
            get() = if (total > 0L) (downloaded.toFloat() / total).coerceIn(0f, 1f) else 0f
    }

    data object Verifying : DownloadState

    data class Ready(val apkPath: String) : DownloadState

    data class Failed(val message: String) : DownloadState
}

data class UpdateUiState(
    val checking: Boolean = false,
    val checked: Boolean = false,
    val available: UpdateInfo? = null,
    val upToDate: Boolean = false,
    val error: String? = null,
    val download: DownloadState = DownloadState.Idle,
    val dismissed: Boolean = false,
) {
    val hasUpdate: Boolean get() = available != null
}

/**
 * 应用内升级：拉取远端清单 → 比较 versionCode → 下载 APK → 校验 → 调起系统安装器。
 *
 * 清单地址优先自建下载站（Cloudflare Pages，国内快），失败回退 GitHub raw。
 */
class UpdateManager(
    private val context: Context,
    private val scope: CoroutineScope,
) {
    private val _state = MutableStateFlow(UpdateUiState())
    val state: StateFlow<UpdateUiState> = _state.asStateFlow()

    private var checkJob: Job? = null
    private var downloadJob: Job? = null

    fun dismissBanner() {
        _state.update { it.copy(dismissed = true) }
    }

    /** 检查更新；已有可用更新时静默返回，避免每次进入页面都重拉。 */
    fun check(force: Boolean = false) {
        val snapshot = _state.value
        if (snapshot.checking) return
        if (!force && snapshot.checked) return
        checkJob?.cancel()
        checkJob = scope.launch(Dispatchers.IO) {
            _state.update { it.copy(checking = true, error = null) }
            var lastError: Exception? = null
            for (url in manifestUrls()) {
                try {
                    val raw = readText(url)
                    val info = parseManifest(raw)
                    if (info.versionCode > BuildConfig.VERSION_CODE) {
                        _state.update {
                            it.copy(
                                checking = false,
                                checked = true,
                                available = info,
                                upToDate = false,
                                error = null,
                                dismissed = false,
                            )
                        }
                    } else {
                        _state.update {
                            it.copy(
                                checking = false,
                                checked = true,
                                available = null,
                                upToDate = true,
                                error = null,
                            )
                        }
                    }
                    return@launch
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    lastError = e
                }
            }
            _state.update {
                it.copy(
                    checking = false,
                    checked = true,
                    error = lastError?.message?.takeIf { m -> m.isNotBlank() } ?: "无法连接更新服务器",
                )
            }
        }
    }

    fun startDownload() {
        val info = _state.value.available ?: return
        if (downloadJob?.isActive == true) return
        downloadJob = scope.launch(Dispatchers.IO) {
            val dir = File(context.filesDir, "updates").apply { mkdirs() }
            val target = File(dir, "SuchMusic-${info.versionName}.apk")
            val part = File(dir, "SuchMusic-${info.versionName}.apk.part")

            // 已下好且校验通过：直接进入可安装状态
            if (target.exists() && target.length() > 0L && matchesSha(target, info.sha256)) {
                _state.update { it.copy(download = DownloadState.Ready(target.absolutePath)) }
                return@launch
            }
            target.delete()

            val active = { isActive }
            val sources = buildList {
                if (info.apkUrl.isNotBlank()) add("Cloudflare" to info.apkUrl)
                if (info.githubUrl.isNotBlank()) add("GitHub" to info.githubUrl)
            }
            if (sources.isEmpty()) {
                _state.update { it.copy(download = DownloadState.Failed("清单里没有可用的下载地址")) }
                return@launch
            }

            var lastError: Exception? = null
            for ((label, url) in sources) {
                if (!active()) return@launch
                try {
                    fetch(url, label, part, active)
                    if (!active()) return@launch
                    _state.update { it.copy(download = DownloadState.Verifying) }
                    if (!matchesSha(part, info.sha256)) {
                        part.delete()
                        throw IllegalStateException("安装包校验失败，请重试")
                    }
                    if (target.exists()) target.delete()
                    if (!part.renameTo(target)) {
                        part.copyTo(target, overwrite = true)
                        part.delete()
                    }
                    _state.update { it.copy(download = DownloadState.Ready(target.absolutePath)) }
                    return@launch
                } catch (e: CancellationException) {
                    _state.update { it.copy(download = DownloadState.Idle) }
                    throw e
                } catch (e: Exception) {
                    lastError = e
                }
            }
            _state.update {
                it.copy(
                    download = DownloadState.Failed(
                        lastError?.message?.takeIf { m -> m.isNotBlank() } ?: "下载失败，请检查网络后重试",
                    ),
                )
            }
        }
    }

    fun cancelDownload() {
        downloadJob?.cancel()
        downloadJob = null
        _state.update { it.copy(download = DownloadState.Idle) }
    }

    fun canRequestInstall(): Boolean =
        runCatching { context.packageManager.canRequestPackageInstalls() }.getOrDefault(true)

    fun openInstallPermission() {
        runCatching {
            context.startActivity(
                Intent(
                    Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    Uri.parse("package:${context.packageName}"),
                ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        }
    }

    /** 调起系统安装器；失败返回 false 由界面提示。 */
    fun install(apkPath: String): Boolean {
        val file = File(apkPath)
        if (!file.exists() || file.length() <= 0L) return false
        return runCatching {
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            val intent = Intent(Intent.ACTION_VIEW)
                .setDataAndType(uri, "application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }

    // ── 内部实现 ──

    private fun fetch(url: String, label: String, part: File, active: () -> Boolean) {
        var existing = if (part.exists()) part.length() else 0L
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15_000
            readTimeout = 30_000
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", "SuchMusic-Compose/${BuildConfig.VERSION_NAME}")
            if (existing > 0L) setRequestProperty("Range", "bytes=$existing-")
        }
        try {
            val code = conn.responseCode
            if (code !in 200..299 && code != 416) throw IllegalStateException("下载服务返回 $code")
            val append = when {
                code == HttpURLConnection.HTTP_PARTIAL && existing > 0L -> true
                code == HttpURLConnection.HTTP_OK -> {
                    existing = 0L
                    false
                }
                code == 416 -> {
                    _state.update { it.copy(download = DownloadState.Verifying) }
                    return
                }
                else -> throw IllegalStateException("下载服务返回 $code")
            }
            val total = if (append && conn.contentLengthLong > 0L) existing + conn.contentLengthLong
            else conn.contentLengthLong.coerceAtLeast(0L)
            conn.inputStream.use { input ->
                FileOutputStream(part, append).use { output ->
                    val buffer = ByteArray(128 * 1024)
                    var downloaded = existing
                    var lastAt = 0L
                    var lastBytes = existing
                    while (active()) {
                        val read = input.read(buffer)
                        if (read <= 0) break
                        output.write(buffer, 0, read)
                        downloaded += read
                        val now = System.currentTimeMillis()
                        if (now - lastAt >= 250L) {
                            val speed = if (now > lastAt) ((downloaded - lastBytes) * 1000.0 / (now - lastAt)).toLong() else 0L
                            _state.update {
                                it.copy(
                                    download = DownloadState.Downloading(
                                        downloaded = downloaded,
                                        total = total,
                                        speedBytesPerSec = speed,
                                        sourceLabel = label,
                                    ),
                                )
                            }
                            lastAt = now
                            lastBytes = downloaded
                        }
                    }
                    output.flush()
                }
            }
            if (!active()) throw CancellationException("cancelled")
        } finally {
            conn.disconnect()
        }
    }

    private fun matchesSha(file: File, expected: String): Boolean {
        if (expected.isBlank()) return file.exists() && file.length() > 0L
        if (!file.exists()) return false
        return runCatching { sha256OfFile(file).equals(expected.trim(), ignoreCase = true) }.getOrDefault(false)
    }

    private fun sha256OfFile(file: File): String {
        val digest = java.security.MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(1 shl 20)
            while (true) {
                val read = input.read(buffer)
                if (read <= 0) break
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    private fun readText(url: String): String {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 10_000
            readTimeout = 12_000
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", "SuchMusic-Compose/${BuildConfig.VERSION_NAME}")
            setRequestProperty("Cache-Control", "no-cache")
        }
        try {
            val code = conn.responseCode
            if (code !in 200..299) throw IllegalStateException("更新服务返回 $code")
            val text = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            if (text.trimStart().startsWith("<")) throw IllegalStateException("更新清单返回了网页")
            return text
        } finally {
            conn.disconnect()
        }
    }

    private fun parseManifest(raw: String): UpdateInfo {
        val json = JSONObject(raw)
        val name = json.optString("versionName").trim()
        val code = json.optInt("versionCode", 0)
        if (name.isBlank() || code <= 0) throw IllegalStateException("更新清单格式不正确")
        return UpdateInfo(
            versionName = name,
            versionCode = code,
            force = json.optBoolean("force", false),
            apkUrl = json.optString("apk").ifBlank { json.optString("cf") },
            githubUrl = json.optString("github"),
            changelog = json.optString("changelog"),
            sha256 = json.optString("sha256"),
        )
    }

    private fun manifestUrls(): List<String> {
        val stamp = System.currentTimeMillis()
        return listOf(
            // 独立升级通道（与应用官网解耦）
            "https://suchmusic-compose-updates.pages.dev/update.json?t=$stamp",
            "https://raw.githubusercontent.com/Explore0416/SuchMusic-Compose/main/update.json?t=$stamp",
        )
    }
}
