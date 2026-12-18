package com.suchmusic.compose.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.LruCache
import com.suchmusic.compose.data.net.HttpFetcher
import com.suchmusic.compose.data.net.NeteaseHeaders
import java.io.File
import java.security.MessageDigest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 封面加载器：内存 LRU + 磁盘 LRU + 并发去重 + 按目标尺寸降采样解码。
 *
 * - 内存：按字节计，上限取可用堆的 1/8（8–32MB）
 * - 磁盘：`cacheDir/artwork`，超过 80MB 清最久未用的
 * - 在线 http(s) 走 [HttpFetcher]，本地 content:// 走 ContentResolver
 */
class ArtworkLoader(
    context: Context,
    private val http: HttpFetcher,
    private val scope: CoroutineScope,
) {
    private val appContext = context.applicationContext
    private val diskDir = File(appContext.cacheDir, "artwork")
    private val lock = Any()
    private val inFlight = HashMap<String, Deferred<Bitmap?>>()

    private val memory = object : LruCache<String, Bitmap>(memoryBudgetKb()) {
        override fun sizeOf(key: String, value: Bitmap): Int = (value.byteCount / 1024).coerceAtLeast(1)
    }

    init {
        scope.launch(Dispatchers.IO) { trimDisk() }
    }

    /** 内存里已有的封面（不触发加载）。 */
    fun peek(url: String?): Bitmap? = url?.takeIf { it.isNotBlank() }?.let { memory.get(it) }

    /**
     * 取封面：内存命中且尺寸够用直接返回；否则走磁盘 / 网络并按目标像素降采样。
     * 失败返回 null。
     */
    suspend fun load(url: String?, targetPx: Int): Bitmap? {
        if (url.isNullOrBlank()) return null
        val needPx = (targetPx * 0.6f).toInt().coerceAtLeast(1)

        memory.get(url)?.let { cached ->
            if (cached.width >= needPx) return cached
        }

        val bucket = bucketOf(targetPx)
        val key = "$url@$bucket"
        val job = synchronized(lock) {
            inFlight[key]?.takeIf { it.isActive }
                ?: scope.async(Dispatchers.IO) { fetchAndDecode(url, bucket) }.also { inFlight[key] = it }
        }

        val bitmap = try {
            job.await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        }
        synchronized(lock) {
            if (inFlight[key] === job) inFlight.remove(key)
        }
        if (bitmap != null) memory.put(url, bitmap)
        return bitmap ?: memory.get(url)
    }

    fun clear() {
        memory.evictAll()
        scope.launch(Dispatchers.IO) {
            diskDir.listFiles()?.forEach { runCatching { it.delete() } }
        }
    }

    suspend fun diskSizeBytes(): Long = withContext(Dispatchers.IO) {
        diskDir.listFiles()?.sumOf { it.length() } ?: 0L
    }

    // ── 内部实现 ──

    private suspend fun fetchAndDecode(url: String, targetPx: Int): Bitmap? {
        val bytes = readBytes(url) ?: return null
        return withContext(Dispatchers.Default) { decode(bytes, targetPx) }
    }

    private suspend fun readBytes(url: String): ByteArray? {
        if (url.startsWith("content://")) {
            return withContext(Dispatchers.IO) {
                runCatching {
                    appContext.contentResolver.openInputStream(Uri.parse(url))?.use { it.readBytes() }
                }.getOrNull()
            }
        }
        if (!url.startsWith("http")) return null

        val file = File(diskDir, md5(url) + ".img")
        if (file.exists() && file.length() > 0L) {
            file.setLastModified(System.currentTimeMillis())
            return withContext(Dispatchers.IO) { runCatching { file.readBytes() }.getOrNull() }
        }

        val bytes = http.getBytes(url, mapOf("User-Agent" to NeteaseHeaders.USER_AGENT)) ?: return null
        withContext(Dispatchers.IO) {
            runCatching {
                diskDir.mkdirs()
                val tmp = File(diskDir, file.name + ".tmp")
                tmp.writeBytes(bytes)
                if (!tmp.renameTo(file)) {
                    file.writeBytes(bytes)
                    tmp.delete()
                }
            }
            trimDiskIfNeeded()
        }
        return bytes
    }

    private fun decode(bytes: ByteArray, targetPx: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sample = 1
        while (bounds.outWidth / (sample * 2) >= targetPx && bounds.outHeight / (sample * 2) >= targetPx) {
            sample *= 2
        }
        val options = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        return runCatching { BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options) }.getOrNull()
    }

    private fun trimDiskIfNeeded() {
        val files = diskDir.listFiles()?.filter { it.isFile && it.name.endsWith(".img") } ?: return
        val total = files.sumOf { it.length() }
        if (total <= MAX_DISK_BYTES) return
        var remaining = total
        files.sortedBy { it.lastModified() }.forEach { file ->
            if (remaining > MAX_DISK_BYTES * 3 / 4) {
                remaining -= file.length()
                runCatching { file.delete() }
            }
        }
    }

    private fun trimDisk() = trimDiskIfNeeded()

    private fun bucketOf(targetPx: Int): Int = when {
        targetPx <= 192 -> 192
        targetPx <= 384 -> 384
        targetPx <= 768 -> 768
        else -> 1280
    }

    private fun md5(value: String): String {
        val digest = MessageDigest.getInstance("MD5").digest(value.toByteArray())
        return digest.joinToString("") { "%02x".format(it) }
    }

    private companion object {
        const val MAX_DISK_BYTES = 80L * 1024 * 1024

        fun memoryBudgetKb(): Int {
            val maxKb = (Runtime.getRuntime().maxMemory() / 1024L / 8L).toInt()
            return maxKb.coerceIn(8 * 1024, 32 * 1024)
        }
    }
}
