package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.dp
import com.example.data.AppThemeConfig
import com.example.data.SurfaceStyle
import com.example.data.ThemeMode

private fun hslToColor(hue: Float, sat: Float, light: Float): Color {
    val c = (1f - kotlin.math.abs(2f * light - 1f)) * sat
    val h = ((hue % 360f) + 360f) % 360f
    val x = c * (1f - kotlin.math.abs((h / 60f) % 2f - 1f))
    val m = light - c * 0.5f
    val (r1, g1, b1) = when {
        h < 60f -> Triple(c, x, 0f)
        h < 120f -> Triple(x, c, 0f)
        h < 180f -> Triple(0f, c, x)
        h < 240f -> Triple(0f, x, c)
        h < 300f -> Triple(x, 0f, c)
        else -> Triple(c, 0f, x)
    }
    return Color((r1 + m).coerceIn(0f, 1f), (g1 + m).coerceIn(0f, 1f), (b1 + m).coerceIn(0f, 1f))
}

fun resolveAccentColor(config: AppThemeConfig, isDark: Boolean): Color =
    if (config.useCustomHue) {
        hslToColor(config.customHue, if (isDark) 0.85f else 0.78f, if (isDark) 0.58f else 0.42f)
    } else {
        val base = Color(config.accentPreset.hex)
        if (isDark) base else base.copy(
            red = (base.red * 0.76f).coerceIn(0f, 1f),
            green = (base.green * 0.76f).coerceIn(0f, 1f),
            blue = (base.blue * 0.76f).coerceIn(0f, 1f),
        )
    }

@Composable
fun MeshForgeTheme(
    config: AppThemeConfig = AppThemeConfig(),
    content: @Composable () -> Unit,
) {
    val isDark = when (config.themeMode) {
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }

    val primary = resolveAccentColor(config, isDark)
    val onPrimary = if (primary.luminance() > 0.48f) Color(0xFF0A0D12) else Color.White
    val primaryContainer = if (isDark) {
        Color(
            red = (primary.red * 0.22f + 0.04f).coerceIn(0f, 1f),
            green = (primary.green * 0.22f + 0.06f).coerceIn(0f, 1f),
            blue = (primary.blue * 0.22f + 0.08f).coerceIn(0f, 1f),
        )
    } else {
        Color(
            red = (primary.red * 0.16f + 0.84f).coerceIn(0f, 1f),
            green = (primary.green * 0.16f + 0.84f).coerceIn(0f, 1f),
            blue = (primary.blue * 0.16f + 0.84f).coerceIn(0f, 1f),
        )
    }

    val colorScheme = if (isDark) {
        val (bg, surf, elev, high, outline, outlineVar) = when (config.surfaceStyle) {
            SurfaceStyle.OBSIDIAN -> SurfacePalette(ObsidianBg, SlateSurface, SlateElevated, SlateHigh, HairlineBorder, HairlineSubtle)
            SurfaceStyle.CARBON -> SurfacePalette(Color(0xFF040507), Color(0xFF0C0E12), Color(0xFF14181F), Color(0xFF1D222C), Color(0xFF282E3A), Color(0xFF1B202A))
            SurfaceStyle.GRAPHITE -> SurfacePalette(Color(0xFF161618), Color(0xFF1E1E22), Color(0xFF27272C), Color(0xFF313138), Color(0xFF3F3F47), Color(0xFF2C2C33))
        }
        darkColorScheme(
            primary = primary,
            onPrimary = onPrimary,
            primaryContainer = primaryContainer,
            onPrimaryContainer = if (isDark) Color(0xFFE2F5FA) else Color(0xFF0E1726),
            secondary = AmberForge,
            onSecondary = ObsidianBg,
            secondaryContainer = AmberContainer,
            onSecondaryContainer = AmberOnContainer,
            tertiary = EmeraldGrid,
            onTertiary = ObsidianBg,
            tertiaryContainer = EmeraldContainer,
            onTertiaryContainer = BoneWhite,
            background = bg,
            onBackground = BoneWhite,
            surface = surf,
            onSurface = BoneWhite,
            surfaceVariant = elev,
            onSurfaceVariant = CoolSilver,
            surfaceContainerLowest = bg,
            surfaceContainerLow = surf,
            surfaceContainer = elev,
            surfaceContainerHigh = high,
            surfaceContainerHighest = outline,
            outline = outline,
            outlineVariant = outlineVar,
            error = CoralAxis,
            onError = BoneWhite,
        )
    } else {
        lightColorScheme(
            primary = primary,
            onPrimary = onPrimary,
            primaryContainer = primaryContainer,
            onPrimaryContainer = Color(0xFF0F172A),
            secondary = Color(0xFFD97706),
            onSecondary = Color.White,
            secondaryContainer = Color(0xFFFEF3C7),
            onSecondaryContainer = Color(0xFF78350F),
            tertiary = Color(0xFF059669),
            onTertiary = Color.White,
            tertiaryContainer = Color(0xFFD1FAE5),
            onTertiaryContainer = Color(0xFF064E3B),
            background = Color(0xFFF3F5F8),
            onBackground = Color(0xFF0F172A),
            surface = Color(0xFFFFFFFF),
            onSurface = Color(0xFF0F172A),
            surfaceVariant = Color(0xFFE8ECF2),
            onSurfaceVariant = Color(0xFF475569),
            surfaceContainerLowest = Color(0xFFFFFFFF),
            surfaceContainerLow = Color(0xFFF8FAFC),
            surfaceContainer = Color(0xFFEEF2F6),
            surfaceContainerHigh = Color(0xFFE2E8F0),
            surfaceContainerHighest = Color(0xFFCBD5E1),
            outline = Color(0xFFCBD5E1),
            outlineVariant = Color(0xFFE2E8F0),
            error = Color(0xFFDC2626),
            onError = Color.White,
        )
    }

    val c = config.cornerStyle
    val shapes = Shapes(
        extraSmall = RoundedCornerShape((c.smallDp - 2).coerceAtLeast(2).dp),
        small = RoundedCornerShape(c.smallDp.dp),
        medium = RoundedCornerShape(c.mediumDp.dp),
        large = RoundedCornerShape(c.largeDp.dp),
        extraLarge = RoundedCornerShape((c.largeDp + 6).dp),
    )

    MaterialTheme(
        colorScheme = colorScheme,
        typography = MeshForgeTypography,
        shapes = shapes,
        content = content,
    )
}

private data class SurfacePalette(
    val bg: Color,
    val surface: Color,
    val elevated: Color,
    val high: Color,
    val outline: Color,
    val outlineVar: Color,
)
