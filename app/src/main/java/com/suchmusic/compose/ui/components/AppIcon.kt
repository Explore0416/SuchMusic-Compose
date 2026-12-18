package com.suchmusic.compose.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.haooz.nexioui.theme.NexioTheme

/**
 * 图标绘制的唯一入口。
 *
 * NexioUI 没有对外暴露 `Icon` 组件（库内部用的是 material3 的 `Icon`），
 * 业务侧统一走这里的 `foundation.Image` + 主题色 tint，避免页面里直接引用 material3。
 *
 * @param icon NexioUI 图标（`NexioIcons.*`）
 * @param contentDescription 语义描述；纯装饰传 null
 */
@Composable
fun AppIcon(
    icon: ImageVector,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    tint: Color = NexioTheme.colorScheme.onSurface,
) {
    Image(
        imageVector = icon,
        contentDescription = contentDescription,
        modifier = modifier.size(24.dp),
        colorFilter = ColorFilter.tint(tint),
    )
}
