package com.suchmusic.compose.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import com.haooz.nexioui.theme.NexioColorScheme
import com.haooz.nexioui.theme.NexioDarkColorScheme
import com.haooz.nexioui.theme.NexioLightColorScheme
import com.haooz.nexioui.theme.NexioTheme

/**
 * SuchMusic 旗舰视觉令牌（Gemini 鲜艳极光 × ChatGPT 极净画布 × NexioUI 液态玻璃）：
 *
 * - **浅色模式**：清透瓷白画布 `#F5F7FC` + 纯白 `#FFFFFF` 浮层卡片 + 冰蓝细描边，彻底告别白底糊白卡与发闷灰块
 * - **深色模式**：星夜黑曜 `#090C14` + 深海蓝灰 `#131928` 浮层 + 星光白字，彻底告别 `#242424` 灰糊底
 * - **极光点缀**：电光蓝 → 兰花紫 → 霓虹粉 / 珊瑚红 / 晴空青 / 翠绿，明亮高级、有克制的高光焦点
 */
val SuchLightColorScheme: NexioColorScheme = NexioLightColorScheme.copy(
    primary = Color(0xFF2563EB),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFDBEAFE),
    onPrimaryContainer = Color(0xFF1D4ED8),
    background = Color(0xFFF5F7FC),
    onBackground = Color(0xFF0F172A),
    surface = Color(0xFFF5F7FC),
    onSurface = Color(0xFF0F172A),
    surfaceVariant = Color(0xFFEDF2FC),
    onSurfaceVariant = Color(0xFF475569),
    onSurfaceVariantSummary = Color(0xFF64748B),
    onSurfaceVariantActions = Color(0xFF64748B),
    outline = Color(0xFFDCE5F5),
    dividerLine = Color(0xFF0F172A).copy(alpha = 0.06f),
    secondary = Color(0xFF7C3AED),
    onSecondary = Color.White,
    onSecondaryVariant = Color(0xFF334155),
    secondaryContainer = Color(0xFFEDE9FE),
    onSecondaryContainer = Color(0xFF6D28D9),
    tertiaryContainer = Color(0xFFE0F2FE),
    onTertiaryContainer = Color(0xFF0284C7),
    secondaryVariant = Color(0xFFEFF4FF),
    onSurfaceSecondary = Color(0xFF334155),
    surfaceContainer = Color.White,
    onSurfaceContainer = Color(0xFF0F172A),
    onSurfaceContainerHigh = Color(0xFF64748B),
    onSurfaceContainerHighest = Color(0xFF0F172A),
    surfaceContainerHigh = Color(0xFFEEF3FD),
    surfaceContainerHighest = Color(0xFFE3ECFC),
    error = Color(0xFFEF4444),
    sliderBackground = Color(0xFF2563EB).copy(alpha = 0.14f),
    sliderKeyPoint = Color(0xFF8B5CF6).copy(alpha = 0.35f),
    sliderKeyPointForeground = Color(0xFF3B82F6),
)

val SuchDarkColorScheme: NexioColorScheme = NexioDarkColorScheme.copy(
    primary = Color(0xFF60A5FA),
    onPrimary = Color(0xFF07152B),
    primaryContainer = Color(0xFF1A2F5A),
    onPrimaryContainer = Color(0xFFBFDBFE),
    background = Color(0xFF090C14),
    onBackground = Color(0xFFF8FAFC),
    surface = Color(0xFF090C14),
    onSurface = Color(0xFFF8FAFC),
    surfaceVariant = Color(0xFF161D2F),
    onSurfaceVariant = Color(0xFFCBD5E1),
    onSurfaceVariantSummary = Color(0xFF94A3B8),
    onSurfaceVariantActions = Color(0xFF94A3B8),
    outline = Color(0xFF24304A),
    dividerLine = Color.White.copy(alpha = 0.08f),
    secondary = Color(0xFFA78BFA),
    onSecondary = Color(0xFF130B2E),
    onSecondaryVariant = Color(0xFFE2E8F0),
    secondaryContainer = Color(0xFF251E4A),
    onSecondaryContainer = Color(0xFFDDD6FE),
    tertiaryContainer = Color(0xFF0E2C47),
    onTertiaryContainer = Color(0xFF7DD3FC),
    secondaryVariant = Color(0xFF1A2236),
    onSurfaceSecondary = Color(0xFFE2E8F0),
    surfaceContainer = Color(0xFF131928),
    onSurfaceContainer = Color(0xFFF8FAFC),
    onSurfaceContainerHigh = Color(0xFF94A3B8),
    onSurfaceContainerHighest = Color(0xFFF8FAFC),
    surfaceContainerHigh = Color(0xFF1B2338),
    surfaceContainerHighest = Color(0xFF232E49),
    error = Color(0xFFF87171),
    sliderBackground = Color.White.copy(alpha = 0.18f),
    sliderKeyPoint = Color(0xFFA78BFA).copy(alpha = 0.40f),
    sliderKeyPointForeground = Color(0xFF60A5FA),
)

/** Gemini 极光色系与共享渐变画笔。 */
object SuchDesign {
    // ── 明亮高饱和点缀色 ──
    val BlueLight = Color(0xFF2563EB)
    val BlueDark = Color(0xFF60A5FA)
    val IndigoLight = Color(0xFF4F46E5)
    val IndigoDark = Color(0xFF818CF8)
    val VioletLight = Color(0xFF7C3AED)
    val VioletDark = Color(0xFFA78BFA)
    val PinkLight = Color(0xFFEC4899)
    val PinkDark = Color(0xFFF472B6)
    val CoralHeart = Color(0xFFFF3B6B)
    val CoralHeartDark = Color(0xFFFF6388)
    val CyanLight = Color(0xFF06B6D4)
    val CyanDark = Color(0xFF22D3EE)
    val EmeraldLight = Color(0xFF10B981)
    val EmeraldDark = Color(0xFF34D399)
    val AmberLight = Color(0xFFF59E0B)
    val AmberDark = Color(0xFFFBBF24)

    @Composable
    fun heartColor(): Color = if (NexioTheme.isDark) CoralHeartDark else CoralHeart

    @Composable
    fun cardBorder(): Color = if (NexioTheme.isDark) {
        Color.White.copy(alpha = 0.08f)
    } else {
        Color(0xFF1E3A8A).copy(alpha = 0.07f)
    }

    /** Gemini 标志性极光文字渐变（首页大问候、AI 标题）。 */
    @Composable
    fun auroraTextBrush(): Brush = if (NexioTheme.isDark) {
        Brush.horizontalGradient(listOf(Color(0xFF60A5FA), Color(0xFFA78BFA), Color(0xFFF472B6)))
    } else {
        Brush.horizontalGradient(listOf(Color(0xFF1D4ED8), Color(0xFF7C3AED), Color(0xFFEC4899)))
    }

    /** 搜索/命令胶囊的微光炫彩边框（Gemini 标志性细节）。 */
    @Composable
    fun auroraBorderBrush(): Brush = if (NexioTheme.isDark) {
        Brush.horizontalGradient(
            listOf(
                Color(0xFF60A5FA).copy(alpha = 0.55f),
                Color(0xFFA78BFA).copy(alpha = 0.45f),
                Color(0xFFF472B6).copy(alpha = 0.48f),
            ),
        )
    } else {
        Brush.horizontalGradient(
            listOf(
                Color(0xFF3B82F6).copy(alpha = 0.34f),
                Color(0xFF8B5CF6).copy(alpha = 0.28f),
                Color(0xFFEC4899).copy(alpha = 0.30f),
            ),
        )
    }

    /** 「猜你想听」主视觉极光卡片渐变（鲜艳明亮、一眼高级）。 */
    @Composable
    fun spotlightAuroraBrush(): Brush = if (NexioTheme.isDark) {
        Brush.linearGradient(
            listOf(Color(0xFF2563EB), Color(0xFF6D28D9), Color(0xFFDB2777)),
        )
    } else {
        Brush.linearGradient(
            listOf(Color(0xFF2F6BFF), Color(0xFF7C3AED), Color(0xFFEC4899)),
        )
    }

    /** 雕塑感主播放键 / 进度条极光渐变。 */
    @Composable
    fun accentGradientBrush(): Brush = if (NexioTheme.isDark) {
        Brush.horizontalGradient(listOf(Color(0xFF38BDF8), Color(0xFF6366F1), Color(0xFFA855F7)))
    } else {
        Brush.horizontalGradient(listOf(Color(0xFF2563EB), Color(0xFF6366F1), Color(0xFF9333EA)))
    }

    /** 柔和透亮的 Bento 磁贴底色。 */
    @Composable
    fun bentoTint(accent: Color): Color = accent.copy(alpha = if (NexioTheme.isDark) 0.16f else 0.10f)

    /** 柔和透亮的 Bento 磁贴细描边。 */
    @Composable
    fun bentoBorder(accent: Color): Color = accent.copy(alpha = if (NexioTheme.isDark) 0.28f else 0.18f)

    /** 官方榜单精选明亮渐变色板（每张榜单卡片都有鲜活辨识度）。 */
    fun chartGradient(index: Int, isDark: Boolean): List<Color> {
        val palettes = if (isDark) {
            listOf(
                listOf(Color(0xFF1D4ED8), Color(0xFF0E7490)),
                listOf(Color(0xFF7C3AED), Color(0xFFBE185D)),
                listOf(Color(0xFF047857), Color(0xFF0369A1)),
                listOf(Color(0xFFB45309), Color(0xFFBE123C)),
                listOf(Color(0xFF4338CA), Color(0xFF6D28D9)),
                listOf(Color(0xFF0F766E), Color(0xFF1D4ED8)),
            )
        } else {
            listOf(
                listOf(Color(0xFF2563EB), Color(0xFF06B6D4)),
                listOf(Color(0xFF8B5CF6), Color(0xFFEC4899)),
                listOf(Color(0xFF10B981), Color(0xFF0EA5E9)),
                listOf(Color(0xFFF97316), Color(0xFFFF4D79)),
                listOf(Color(0xFF4F46E5), Color(0xFF9333EA)),
                listOf(Color(0xFF14B8A6), Color(0xFF3B82F6)),
            )
        }
        return palettes[index.mod(palettes.size)]
    }
}
