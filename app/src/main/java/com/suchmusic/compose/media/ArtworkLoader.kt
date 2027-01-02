package com.suchmusic.compose.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.net.Uri
import android.util.LruCache
import com.suchmusic.compose.data.net.HttpFetcher
import com.suchmusic.compose.data.net.NeteaseHeaders
import java.io.File
import java.security.MessageDigest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 封面加载器：内存 LRU + 磁盘 LRU + 并发去重 + 按目标尺寸降采样解码 + 封面主色/低分辨率预模糊缓存。
 *
 * - 内存：按字节计，上限取可用堆的 1/10（6–24MB），支持 `onTrimMemory` 主动收缩
 * - 磁盘：`cacheDir/artwork`，超过 64MB 清理最久未用
 * - 预模糊：播放页背景只算一次 48×48 盒式模糊并缓存，避免每帧 GPU 64dp 整屏模糊掉帧与发热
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

    private val memoryBudget = memoryBudgetKb()
    private val memory = object : LruCache<String, Bitmap>(memoryBudget) {
        override fun sizeOf(key: String, value: Bitmap): Int = (value.byteCount / 1024).coerceAtLeast(1)
    }
    private val accentCache = LruCache<String, Int>(64)
    private val blurredCache = LruCache<String, Bitmap>(8)

    init {
        scope.launch(Dispatchers.IO) { trimDisk() }
    }

    /** 内存里已有的封面（不触发加载）。 */
    fun peek(url: String?): Bitmap? = url?.takeIf { it.isNotBlank() }?.let { memory.get(it) }

    fun peekAccent(url: String?): Int? = url?.takeIf { it.isNotBlank() }?.let { accentCache.get(it) }

    fun peekBlurred(url: String?): Bitmap? = url?.takeIf { it.isNotBlank() }?.let { blurredCache.get(it) }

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
        } catch (_: Exception) {
            null
        }
        synchronized(lock) {
            if (inFlight[key] === job) inFlight.remove(key)
        }
        if (bitmap != null) memory.put(url, bitmap)
        return bitmap ?: memory.get(url)
    }

    /**
     * 一次性在后台计算播放页背景所需的「主色调 ARGB + 48×48 预模糊底图」并缓存。
     */
    suspend fun loadAtmosphere(url: String?): Pair<Int?, Bitmap?> {
        if (url.isNullOrBlank()) return null to null
        val cachedAccent = accentCache.get(url)
        val cachedBlur = blurredCache.get(url)
        if (cachedAccent != null && cachedBlur != null) return cachedAccent to cachedBlur

        val source = load(url, 192) ?: return cachedAccent to cachedBlur
        return withContext(Dispatchers.Default) {
            val accent = cachedAccent ?: extractAccentColor(source)?.also { accentCache.put(url, it) }
            val blurred = cachedBlur ?: createBlurredBackdrop(source)?.also { blurredCache.put(url, it) }
            accent to blurred
        }
    }

    /** 响应系统内存回收：后台/内存紧张时主动缩容内存缓存。 */
    fun trimMemory(aggressive: Boolean) {
        if (aggressive) {
            memory.evictAll()
            blurredCache.evictAll()
        } else {
            memory.trimToSize(memoryBudget / 2)
            blurredCache.trimToSize(3)
        }
    }

    fun clear() {
        memory.evictAll()
        accentCache.evictAll()
        blurredCache.evictAll()
        scope.launch(Dispatchers.IO) {
            diskDir.listFiles()?.forEach {
                try {
                    it.delete()
                } catch (_: Throwable) {
                }
            }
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
            try {
                diskDir.mkdirs()
                val tmp = File(diskDir, file.name + ".tmp")
                tmp.writeBytes(bytes)
                if (!tmp.renameTo(file)) {
                    file.writeBytes(bytes)
                    tmp.delete()
                }
            } catch (_: Throwable) {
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
            // 封面不含透明通道，用 RGB_565 对大列表省 50% 内存；小图或回退仍兼容
            inPreferredConfig = if (targetPx <= 384) Bitmap.Config.RGB_565 else Bitmap.Config.ARGB_8888
        }
        return runCatching { BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options) }.getOrNull()
    }

    /** 从封面采样 12×12 网格提取最富表现力的主氛围色（避开过黑/过白/纯灰）。 */
    private fun extractAccentColor(bitmap: Bitmap): Int? = runCatching {
        val w = bitmap.width
        val h = bitmap.height
        if (w <= 0 || h <= 0) return null
        val stepX = (w / 12).coerceAtLeast(1)
        val stepY = (h / 12).coerceAtLeast(1)
        val hsv = FloatArray(3)
        var bestScore = -1f
        var bestColor: Int? = null
        var rSum = 0L
        var gSum = 0L
        var bSum = 0L
        var count = 0
        var y = stepY / 2
        while (y < h) {
            var x = stepX / 2
            while (x < w) {
                val pixel = bitmap.getPixel(x, y)
                val r = Color.red(pixel)
                val g = Color.green(pixel)
                val b = Color.blue(pixel)
                rSum += r
                gSum += g
                bSum += b
                count++
                Color.RGBToHSV(r, g, b, hsv)
                val sat = hsv[1]
                val value = hsv[2]
                if (value in 0.18f..0.92f) {
                    val valueWeight = 1f - kotlin.math.abs(value - 0.58f)
                    val score = sat * 1.4f + valueWeight * 0.5f
                    if (score > bestScore) {
                        bestScore = score
                        bestColor = pixel
                    }
                }
                x += stepX
            }
            y += stepY
        }
        bestColor ?: if (count > 0) Color.rgb((rSum / count).toInt(), (gSum / count).toInt(), (bSum / count).toInt()) else null
    }.getOrNull()

    /** 生成 48×48 两遍盒式模糊低分辨率图：只占 ~9KB 内存，上屏缩放即丝滑柔光背景。 */
    private fun createBlurredBackdrop(bitmap: Bitmap): Bitmap? = runCatching {
        val size = 48
        val small = Bitmap.createScaledBitmap(bitmap, size, size, true)
        val pixels = IntArray(size * size)
        small.getPixels(pixels, 0, size, 0, 0, size, size)
        if (small !== bitmap) small.recycle()
        val temp = IntArray(size * size)
        repeat(2) {
            boxBlurHorizontal(pixels, temp, size, size, radius = 3)
            boxBlurVertical(temp, pixels, size, size, radius = 3)
        }
        Bitmap.createBitmap(pixels, size, size, Bitmap.Config.ARGB_8888)
    }.getOrNull()

    private fun boxBlurHorizontal(src: IntArray, dst: IntArray, w: Int, h: Int, radius: Int) {
        val div = radius * 2 + 1
        for (y in 0 until h) {
            val row = y * w
            for (x in 0 until w) {
                var r = 0
                var g = 0
                var b = 0
                for (dx in -radius..radius) {
                    val p = src[row + (x + dx).coerceIn(0, w - 1)]
                    r += (p shr 16) and 0xFF
                    g += (p shr 8) and 0xFF
                    b += p and 0xFF
                }
                dst[row + x] = (0xFF shl 24) or ((r / div) shl 16) or ((g / div) shl 8) or (b / div)
            }
        }
    }

    private fun boxBlurVertical(src: IntArray, dst: IntArray, w: Int, h: Int, radius: Int) {
        val div = radius * 2 + 1
        for (x in 0 until w) {
            for (y in 0 until h) {
                var r = 0
                var g = 0
                var b = 0
                for (dy in -radius..radius) {
                    val p = src[(y + dy).coerceIn(0, h - 1) * w + x]
                    r += (p shr 16) and 0xFF
                    g += (p shr 8) and 0xFF
                    b += p and 0xFF
                }
                dst[y * w + x] = (0xFF shl 24) or ((r / div) shl 16) or ((g / div) shl 8) or (b / div)
            }
        }
    }

    private fun trimDiskIfNeeded() {
        val files = diskDir.listFiles()?.filter { it.isFile && it.name.endsWith(".img") } ?: return
        val total = files.sumOf { it.length() }
        if (total <= MAX_DISK_BYTES) return
        var remaining = total
        files.sortedBy { it.lastModified() }.forEach { file ->
            if (remaining > MAX_DISK_BYTES * 3 / 4) {
                remaining -= file.length()
                try {
                    file.delete()
                } catch (_: Throwable) {
                }
            }
        }
    }

    private fun trimDisk() = trimDiskIfNeeded()

    private fun bucketOf(targetPx: Int): Int = when {
        targetPx <= 192 -> 192
        targetPx <= 384 -> 384
        targetPx <= 768 -> 768
        else -> 1024
    }

    private fun md5(value: String): String {
        val digest = MessageDigest.getInstance("MD5").digest(value.toByteArray())
        return digest.joinToString("") { "%02x".format(it) }
    }

    private companion object {
        const val MAX_DISK_BYTES = 64L * 1024 * 1024

        fun memoryBudgetKb(): Int {
            val maxKb = (Runtime.getRuntime().maxMemory() / 1024L / 10L).toInt()
            return maxKb.coerceIn(6 * 1024, 24 * 1024)
        }
    }
}
