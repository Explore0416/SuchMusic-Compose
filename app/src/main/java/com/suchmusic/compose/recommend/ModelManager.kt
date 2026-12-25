package com.suchmusic.compose.recommend

import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/** 本地小模型的下载 / 校验状态。 */
sealed interface ModelStatus {
    /** 尚未下载（[partialBytes] > 0 表示有断点文件可续传）。 */
    data class Absent(val partialBytes: Long = 0L) : ModelStatus

    data class Downloading(
        val downloaded: Long,
        val total: Long,
        val speedBytesPerSec: Long,
        val sourceLabel: String,
    ) : ModelStatus {
        val fraction: Float
            get() = if (total > 0L) (downloaded.toFloat() / total.toFloat()).coerceIn(0f, 1f) else 0f
    }

    data class Verifying(val downloaded: Long, val total: Long) : ModelStatus

    data class Ready(val path: String, val sizeBytes: Long) : ModelStatus

    data class Failed(val message: String) : ModelStatus
}

/** 流式计算文件 SHA-256（小写十六进制）。 */
internal fun sha256Of(file: File): String {
    val digest = MessageDigest.getInstance("SHA-256")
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

/**
 * 本地模型文件管理：下载、断点续传、SHA-256 校验、删除。
 *
 * 模型：Qwen3-0.6B-Instruct Q4_K_M（GGUF，约 378 MB）。
 * 只从公开镜像下载到应用私有目录，不参与任何上传。
 */
class ModelManager(
    private val dir: File,
    private val scope: CoroutineScope,
) {
    private val modelFile = File(dir, MODEL_FILE)
    private val partFile = File(dir, "$MODEL_FILE.part")
    private val markerFile = File(dir, "$MODEL_FILE.ok")

    private val _status = MutableStateFlow(initialStatus())
    val status: StateFlow<ModelStatus> = _status.asStateFlow()

    private var downloadJob: Job? = null

    val modelPath: String get() = modelFile.absolutePath

    val isReady: Boolean get() = _status.value is ModelStatus.Ready && modelFile.exists()

    private fun initialStatus(): ModelStatus {
        return when {
            isMarkedReady() -> ModelStatus.Ready(modelFile.absolutePath, modelFile.length())
            partFile.exists() && partFile.length() > 0L -> ModelStatus.Absent(partFile.length())
            else -> ModelStatus.Absent(0L)
        }
    }

    private fun isMarkedReady(): Boolean {
        if (!modelFile.exists() || modelFile.length() != EXPECTED_BYTES) return false
        val marker = runCatching { markerFile.readText() }.getOrNull()?.trim()
        return marker == EXPECTED_SHA256
    }

    /** 开始（或继续）下载；失败后再次调用会从断点继续。 */
    fun download() {
        if (downloadJob?.isActive == true) return
        downloadJob = scope.launch(Dispatchers.IO) {
            val active = { isActive }
            try {
                downloadInternal(active)
            } catch (e: CancellationException) {
                _status.value = ModelStatus.Absent(partFile.takeIf { it.exists() }?.length() ?: 0L)
                throw e
            }
        }
    }

    fun cancelDownload() {
        downloadJob?.cancel()
        downloadJob = null
        if (_status.value is ModelStatus.Downloading || _status.value is ModelStatus.Verifying) {
            _status.value = ModelStatus.Absent(partFile.takeIf { it.exists() }?.length() ?: 0L)
        }
    }

    /** 删除模型与断点文件；调用前请先释放已加载的推理引擎。 */
    suspend fun deleteAll() {
        downloadJob?.cancelAndJoin()
        downloadJob = null
        dir.mkdirs()
        modelFile.delete()
        partFile.delete()
        markerFile.delete()
        _status.value = ModelStatus.Absent(0L)
    }

    private fun downloadInternal(isActive: () -> Boolean) {
        dir.mkdirs()
        if (isMarkedReady()) {
            _status.value = ModelStatus.Ready(modelFile.absolutePath, modelFile.length())
            return
        }
        // 文件完整但标记丢失：直接校验一次，通过就不再重下
        if (modelFile.exists() && modelFile.length() == EXPECTED_BYTES) {
            _status.value = ModelStatus.Verifying(modelFile.length(), EXPECTED_BYTES)
            if (sha256Of(modelFile) == EXPECTED_SHA256) {
                markReady()
                return
            }
            modelFile.delete()
        }

        var lastError: Exception? = null
        for (source in SOURCES) {
            if (!isActive()) throw CancellationException("cancelled")
            try {
                fetchFrom(source, isActive)
                if (!isActive()) throw CancellationException("cancelled")
                verifyAndPromote()
                return
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                lastError = e
                // 换下一个源继续（保留断点）
            }
        }
        _status.value = ModelStatus.Failed(
            lastError?.message?.takeIf { it.isNotBlank() } ?: "下载失败，请检查网络后重试",
        )
    }

    private fun fetchFrom(source: Source, isActive: () -> Boolean) {
        var existing = if (partFile.exists()) partFile.length() else 0L
        if (existing > EXPECTED_BYTES) {
            partFile.delete()
            existing = 0L
        }
        if (existing == EXPECTED_BYTES) {
            _status.value = ModelStatus.Verifying(existing, EXPECTED_BYTES)
            return
        }
        val connection = (URL(source.url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 20_000
            readTimeout = 30_000
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", "SuchMusic-Compose/1.7")
            setRequestProperty("Accept", "*/*")
            if (existing > 0L) setRequestProperty("Range", "bytes=$existing-")
        }
        try {
            val code = connection.responseCode
            val append = when {
                code == HttpURLConnection.HTTP_PARTIAL && existing > 0L -> true
                code == HttpURLConnection.HTTP_OK -> {
                    existing = 0L
                    false
                }
                code == 416 -> {
                    // 服务端认为范围已到文件尾，交给校验步骤
                    _status.value = ModelStatus.Verifying(partFile.length(), EXPECTED_BYTES)
                    return
                }
                else -> throw IllegalStateException("服务器返回 $code")
            }
            val contentLength = connection.contentLengthLong
            val total = if (contentLength > 0L) existing + contentLength else EXPECTED_BYTES
            connection.inputStream.use { input ->
                FileOutputStream(partFile, append).use { output ->
                    copyWithProgress(input, output, existing, total, source.label, isActive)
                }
            }
        } finally {
            connection.disconnect()
        }
        if (!isActive()) throw CancellationException("cancelled")
        val length = partFile.length()
        if (length < EXPECTED_BYTES) {
            throw IllegalStateException("下载不完整（${length / 1024 / 1024}MB / ${EXPECTED_BYTES / 1024 / 1024}MB）")
        }
    }

    private fun copyWithProgress(
        input: InputStream,
        output: FileOutputStream,
        startBytes: Long,
        total: Long,
        sourceLabel: String,
        isActive: () -> Boolean,
    ) {
        val buffer = ByteArray(128 * 1024)
        var downloaded = startBytes
        var lastEmitAt = 0L
        var lastEmitBytes = startBytes
        while (isActive()) {
            val read = input.read(buffer)
            if (read <= 0) break
            output.write(buffer, 0, read)
            downloaded += read
            val now = System.currentTimeMillis()
            if (now - lastEmitAt >= 300L || downloaded >= total) {
                val speed = if (now > lastEmitAt) {
                    ((downloaded - lastEmitBytes) * 1000.0 / (now - lastEmitAt)).toLong()
                } else 0L
                _status.value = ModelStatus.Downloading(downloaded, total, speed, sourceLabel)
                lastEmitAt = now
                lastEmitBytes = downloaded
            }
        }
        output.flush()
    }

    private fun verifyAndPromote() {
        val length = partFile.length()
        if (length != EXPECTED_BYTES) {
            throw IllegalStateException("模型大小不正确（$length）")
        }
        _status.value = ModelStatus.Verifying(length, EXPECTED_BYTES)
        val digest = sha256Of(partFile)
        if (digest != EXPECTED_SHA256) {
            partFile.delete()
            _status.value = ModelStatus.Failed("模型校验失败，请重新下载")
            throw IllegalStateException("SHA-256 不匹配")
        }
        if (modelFile.exists()) modelFile.delete()
        if (!partFile.renameTo(modelFile)) {
            partFile.copyTo(modelFile, overwrite = true)
            partFile.delete()
        }
        markReady()
    }

    private fun markReady() {
        runCatching { markerFile.writeText(EXPECTED_SHA256) }
        _status.value = ModelStatus.Ready(modelFile.absolutePath, modelFile.length())
    }

    private data class Source(val label: String, val url: String)

    companion object {
        const val MODEL_FILE = "Qwen3-0.6B-Q4_K_M.gguf"
        const val MODEL_DISPLAY_NAME = "Qwen3-0.6B"
        const val EXPECTED_BYTES = 396_705_472L
        const val EXPECTED_SHA256 = "ac2d97712095a558e31573f62f466a3f9d93990898b0ec79d7c974c1780d524a"

        /** 国内优先走 hf-mirror，失败自动切 HuggingFace 官方源。 */
        private val SOURCES = listOf(
            Source(
                "HF 镜像",
                "https://hf-mirror.com/unsloth/Qwen3-0.6B-GGUF/resolve/main/Qwen3-0.6B-Q4_K_M.gguf",
            ),
            Source(
                "HuggingFace",
                "https://huggingface.co/unsloth/Qwen3-0.6B-GGUF/resolve/main/Qwen3-0.6B-Q4_K_M.gguf",
            ),
        )
    }
}
