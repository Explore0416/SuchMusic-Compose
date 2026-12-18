package com.suchmusic.compose.ui.components

import android.graphics.Bitmap
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.haooz.nexioui.icon.NexioIcons
import com.haooz.nexioui.icon.extended.Music
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.softglass.shape.continuousBackground
import com.haooz.softglass.shape.continuousClip
import com.suchmusic.compose.ui.theme.LocalGraph

/**
 * 封面图：内存/磁盘缓存 + 降采样 + 淡入。
 *
 * 占位与错误态都走语义色 `surfaceVariant`，不出现写死的灰底。
 */
@Composable
fun Artwork(
    url: String?,
    size: Dp,
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 12.dp,
) {
    val loader = LocalGraph.current.artworkLoader
    val density = LocalDensity.current
    val targetPx = with(density) { size.roundToPx() }.coerceAtLeast(1)

    var bitmap by remember(url, targetPx) { mutableStateOf(loader.peek(url)) }

    LaunchedEffect(url, targetPx) {
        if (url.isNullOrBlank()) {
            bitmap = null
            return@LaunchedEffect
        }
        val cached = loader.peek(url)
        if (cached != null) bitmap = cached
        val loaded = loader.load(url, targetPx)
        if (loaded != null) bitmap = loaded
    }

    val imageAlpha by animateFloatAsState(
        targetValue = if (bitmap != null) 1f else 0f,
        animationSpec = tween(durationMillis = 260),
        label = "artworkAlpha",
    )

    Box(
        modifier = modifier
            .size(size)
            .continuousClip(cornerRadius),
        contentAlignment = Alignment.Center,
    ) {
        // 占位底：封面加载完成前也保持 G2 圆角与语义色
        if (bitmap == null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .continuousBackground(
                        color = NexioTheme.colorScheme.surfaceVariant,
                        cornerRadius = cornerRadius,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                AppIcon(
                    icon = NexioIcons.Music,
                    contentDescription = null,
                    tint = NexioTheme.colorScheme.onSurfaceVariantSummary,
                    size = size * 0.34f,
                )
            }
        }
        val image: Bitmap? = bitmap
        if (image != null) {
            Image(
                bitmap = image.asImageBitmap(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { alpha = imageAlpha }
                    .continuousClip(cornerRadius),
            )
        }
    }
}
