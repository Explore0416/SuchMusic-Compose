package com.suchmusic.compose.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.softglass.shape.continuousBackground

/**
 * 编辑级极简区块标题：大气留白 + 醒目清晰字重 + 可选极简清透胶囊按钮。
 */
@Composable
fun SectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    actionText: String? = null,
    onActionClick: (() -> Unit)? = null,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(start = 20.dp, end = 20.dp, top = 26.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            NexioText(
                text = title,
                style = NexioTheme.textStyles.title3.copy(
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-0.3).sp,
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (!subtitle.isNullOrBlank()) {
                NexioText(
                    text = subtitle,
                    style = NexioTheme.textStyles.footnote1,
                    color = NexioTheme.colorScheme.onSurfaceVariantSummary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 3.dp),
                )
            }
        }
        if (actionText != null && onActionClick != null) {
            Box(
                modifier = Modifier
                    .padding(start = 12.dp)
                    .continuousBackground(
                        NexioTheme.colorScheme.primary.copy(alpha = if (NexioTheme.isDark) 0.18f else 0.10f),
                        14.dp,
                    )
                    .clickable(
                        role = Role.Button,
                        onClickLabel = actionText,
                        onClick = onActionClick,
                    )
                    .padding(horizontal = 13.dp, vertical = 6.dp),
                contentAlignment = Alignment.Center,
            ) {
                NexioText(
                    text = actionText,
                    style = NexioTheme.textStyles.footnote1.copy(fontWeight = FontWeight.SemiBold),
                    color = NexioTheme.colorScheme.primary,
                )
            }
        }
    }
}
