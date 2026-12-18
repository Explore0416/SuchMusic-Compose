package com.suchmusic.compose.ui.components

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.haooz.nexioui.icon.NexioIcons
import com.haooz.nexioui.icon.extended.Music
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.softglass.shape.continuousBackground
import com.haooz.softglass.shape.continuousClip
import com.suchmusic.compose.LocalAppContainer

/**
 * 封面图内存缓存（ARCH §9.5 / A6：P0 只做内存 LRU，不落盘）。
 */
private object CoverCache {
    private const val MAX_ENTRIES = 24

    private val cache = LruCache<String, Bitmap>(MAX_ENTRIES)

    fun get(url: String): Bitmap? = cache.get(url)

    fun put(url: String, bitmap: Bitmap) {
        cache.put(url, bitmap)
    }
}

/**
 * 异步封面（不引入图片库）：`UrlConnectionFetcher.getBytes` → `BitmapFactory` → `Image`。
 *
 * 圆角走 G2 `continuousClip`，占位用语义色 `surfaceVariant`（禁灰底常量）。
 */
@Composable
fun CoverArt(
    url: String?,
    size: Dp,
    cornerRadius: Dp = 12.dp,
    modifier: Modifier = Modifier,
) {
    val fetcher = LocalAppContainer.current.imageFetcher
    var bitmap by remember(url) { mutableStateOf(url?.let { CoverCache.get(it) }) }

    LaunchedEffect(url) {
        if (url.isNullOrBlank() || bitmap != null) return@LaunchedEffect
        val bytes = fetcher.getBytes(url) ?: return@LaunchedEffect
        val decoded = runCatching { BitmapFactory.decodeByteArray(bytes, 0, bytes.size) }.getOrNull()
        if (decoded != null) {
            CoverCache.put(url, decoded)
            bitmap = decoded
        }
    }

    Box(
        modifier = modifier.size(size).continuousClip(cornerRadius),
        contentAlignment = Alignment.Center,
    ) {
        val placeholder = Modifier.fillMaxSize().continuousBackground(
            color = NexioTheme.colorScheme.surfaceVariant,
            cornerRadius = cornerRadius,
        )
        val cover = bitmap
        if (cover != null) {
            Image(
                bitmap = cover.asImageBitmap(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize().continuousClip(cornerRadius),
            )
        } else {
            Box(modifier = placeholder, contentAlignment = Alignment.Center) {
                AppIcon(
                    icon = NexioIcons.Music,
                    contentDescription = null,
                    modifier = Modifier.size(size * 0.36f),
                    tint = NexioTheme.colorScheme.onSurfaceVariantSummary,
                )
            }
        }
    }
}
