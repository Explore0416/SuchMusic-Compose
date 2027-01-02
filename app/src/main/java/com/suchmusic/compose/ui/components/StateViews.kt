package com.suchmusic.compose.ui.components

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.haooz.nexioui.button.Button
import com.haooz.nexioui.button.ButtonDefaults
import com.haooz.nexioui.progressindicator.CircularProgressIndicator
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.softglass.shape.continuousBackground
import com.suchmusic.compose.ui.theme.SuchDesign

/** 居中的清透加载态。 */
@Composable
fun LoadingState(
    modifier: Modifier = Modifier,
    text: String = "正在加载…",
    compact: Boolean = false,
) {
    Column(
        modifier = modifier.fillMaxWidth().padding(vertical = if (compact) 24.dp else 56.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        CircularProgressIndicator(progress = null, size = 24.dp, strokeWidth = 2.4.dp)
        Spacer(Modifier.height(12.dp))
        NexioText(
            text = text,
            style = NexioTheme.textStyles.footnote1,
            color = NexioTheme.colorScheme.onSurfaceVariantSummary,
        )
    }
}

/** 居中的简洁错误态（带重试胶囊按钮）。 */
@Composable
fun ErrorState(
    message: String,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
) {
    Column(
        modifier = modifier.fillMaxWidth().padding(horizontal = 28.dp, vertical = if (compact) 24.dp else 48.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        NexioText(
            text = message.ifBlank { "加载失败，请稍后重试" },
            style = NexioTheme.textStyles.body2,
            color = NexioTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(16.dp))
        Button(
            onClick = onRetry,
            colors = ButtonDefaults.buttonColorsPrimary(),
            cornerRadius = 20.dp,
            insideMargin = PaddingValues(horizontal = 22.dp, vertical = 10.dp),
        ) {
            NexioText(
                text = "重试",
                style = NexioTheme.textStyles.headline2.copy(fontWeight = FontWeight.SemiBold),
                color = NexioTheme.colorScheme.onPrimary,
            )
        }
    }
}

/** 极简明亮空态：柔彩图标徽章 + 清晰标题 + 轻盈说明 + 可选主动作。 */
@Composable
fun EmptyState(
    icon: ImageVector,
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    actionText: String? = null,
    onAction: (() -> Unit)? = null,
) {
    val accent = if (NexioTheme.isDark) SuchDesign.BlueDark else SuchDesign.BlueLight
    Column(
        modifier = modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 52.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .size(68.dp)
                .continuousBackground(SuchDesign.bentoTint(accent), 22.dp),
            contentAlignment = Alignment.Center,
        ) {
            AppIcon(
                icon = icon,
                contentDescription = null,
                tint = accent,
                size = 30.dp,
            )
        }
        Spacer(Modifier.height(16.dp))
        NexioText(
            text = title,
            style = NexioTheme.textStyles.headline1.copy(fontWeight = FontWeight.SemiBold),
            textAlign = TextAlign.Center,
        )
        if (!subtitle.isNullOrBlank()) {
            Spacer(Modifier.height(6.dp))
            NexioText(
                text = subtitle,
                style = NexioTheme.textStyles.footnote1,
                color = NexioTheme.colorScheme.onSurfaceVariantSummary,
                textAlign = TextAlign.Center,
            )
        }
        if (actionText != null && onAction != null) {
            Spacer(Modifier.height(18.dp))
            Button(
                onClick = onAction,
                colors = ButtonDefaults.buttonColorsPrimary(),
                cornerRadius = 20.dp,
                insideMargin = PaddingValues(horizontal = 24.dp, vertical = 11.dp),
            ) {
                NexioText(
                    text = actionText,
                    style = NexioTheme.textStyles.headline2.copy(fontWeight = FontWeight.SemiBold),
                    color = NexioTheme.colorScheme.onPrimary,
                )
            }
        }
    }
}

/** 骨架屏色块：通透呼吸，不产生逐帧重组。 */
@Composable
fun SkeletonBox(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 18.dp,
) {
    val transition = rememberInfiniteTransition(label = "skeleton")
    val alpha by transition.animateFloat(
        initialValue = 0.45f,
        targetValue = 0.90f,
        animationSpec = infiniteRepeatable(tween(900), RepeatMode.Reverse),
        label = "skeletonAlpha",
    )
    val baseColor: Color = NexioTheme.colorScheme.surfaceContainerHigh
    Box(
        modifier = modifier
            .graphicsLayer { this.alpha = alpha }
            .continuousBackground(baseColor, cornerRadius),
    )
}

/** 首页横向卡片占位。 */
@Composable
fun CardSkeleton(size: Dp = 160.dp) {
    Column(modifier = Modifier.width(size)) {
        SkeletonBox(modifier = Modifier.size(size), cornerRadius = 24.dp)
        Spacer(Modifier.height(10.dp))
        SkeletonBox(modifier = Modifier.width(size * 0.82f).height(14.dp), cornerRadius = 7.dp)
        Spacer(Modifier.height(6.dp))
        SkeletonBox(modifier = Modifier.width(size * 0.54f).height(12.dp), cornerRadius = 6.dp)
    }
}
