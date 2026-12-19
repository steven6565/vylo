package com.vylo.downloader.theme

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.vylo.downloader.data.AnimationIntensity
import com.vylo.downloader.data.AppThemePalette
import com.vylo.downloader.data.ThemeMode
import com.vylo.downloader.data.UserSettings

@Immutable
data class VyloPaletteColors(
    val primary: Color,
    val secondary: Color,
    val tertiary: Color,
    val indigo: Color,
    val background: Color,
    val surface: Color,
    val surfaceVariant: Color,
    val glassFill: Color,
    val glassBorder: Color,
    val onBackground: Color,
    val onSurfaceMuted: Color,
    val isDark: Boolean,
    val bubbleColors: List<Color>,
    val success: Color = Color(0xFF10B981),
    val warning: Color = Color(0xFFF59E0B),
    val error: Color = Color(0xFFEF4444)
) {
    val accentBrush: Brush
        get() = Brush.linearGradient(listOf(primary, secondary, tertiary))

    val cardBorderBrush: Brush
        get() = Brush.linearGradient(
            listOf(
                primary.copy(alpha = if (isDark) 0.55f else 0.35f),
                secondary.copy(alpha = if (isDark) 0.42f else 0.25f),
                tertiary.copy(alpha = if (isDark) 0.52f else 0.32f)
            )
        )
}

@Immutable
data class VyloVisualPrefs(
    val bubblesEnabled: Boolean = true,
    val glassEffectsEnabled: Boolean = true,
    val reducedMotion: Boolean = false,
    val hapticsEnabled: Boolean = true,
    val animationIntensity: AnimationIntensity = AnimationIntensity.BALANCED
) {
    val motionEnabled: Boolean get() = !reducedMotion
}

fun paletteColorsFor(palette: AppThemePalette, dark: Boolean): VyloPaletteColors {
    if (palette == AppThemePalette.PURE_LIGHT || (!dark && palette != AppThemePalette.AMOLED_BLACK)) {
        val (p, s, t) = when (palette) {
            AppThemePalette.OCEAN_BLUE -> Triple(Color(0xFF0284C7), Color(0xFF2563EB), Color(0xFF06B6D4))
            AppThemePalette.NEON_PINK -> Triple(Color(0xFFDB2777), Color(0xFF9333EA), Color(0xFF0891B2))
            AppThemePalette.EMERALD_GREEN -> Triple(Color(0xFF059669), Color(0xFF0D9488), Color(0xFF0284C7))
            AppThemePalette.SUNSET_ORANGE -> Triple(Color(0xFFEA580C), Color(0xFFE11D48), Color(0xFF9333EA))
            AppThemePalette.AURORA_GRADIENT -> Triple(Color(0xFF6366F1), Color(0xFFEC4899), Color(0xFF06B6D4))
            else -> Triple(Color(0xFF7C3AED), Color(0xFFEC4899), Color(0xFF06B6D4))
        }
        return VyloPaletteColors(
            primary = p,
            secondary = s,
            tertiary = t,
            indigo = Color(0xFF4F46E5),
            background = Color(0xFFF5F3FF),
            surface = Color(0xFFFFFFFF),
            surfaceVariant = Color(0xFFEDE9FE),
            glassFill = Color(0xD9FFFFFF),
            glassBorder = Color(0x998B5CF6),
            onBackground = Color(0xFF141129),
            onSurfaceMuted = Color(0xFF5B567A),
            isDark = false,
            bubbleColors = listOf(p.copy(alpha = 0.22f), s.copy(alpha = 0.18f), t.copy(alpha = 0.20f))
        )
    }

    return when (palette) {
        AppThemePalette.MIDNIGHT_PURPLE -> VyloPaletteColors(
            primary = Color(0xFF8B5CF6),
            secondary = Color(0xFFEC4899),
            tertiary = Color(0xFF22D3EE),
            indigo = Color(0xFF6366F1),
            background = Color(0xFF100E20),
            surface = Color(0xFF1A1633),
            surfaceVariant = Color(0xFF251F47),
            glassFill = Color(0x8C1F1A3D),
            glassBorder = Color(0x4DFFFFFF),
            onBackground = Color(0xFFF8F7FF),
            onSurfaceMuted = Color(0xFFB3ADD6),
            isDark = true,
            bubbleColors = listOf(Color(0x558B5CF6), Color(0x44EC4899), Color(0x4422D3EE), Color(0x446366F1))
        )
        AppThemePalette.OCEAN_BLUE -> VyloPaletteColors(
            primary = Color(0xFF38BDF8),
            secondary = Color(0xFF3B82F6),
            tertiary = Color(0xFF2DD4BF),
            indigo = Color(0xFF6366F1),
            background = Color(0xFF071321),
            surface = Color(0xFF0E2138),
            surfaceVariant = Color(0xFF16304F),
            glassFill = Color(0x8C0F2540),
            glassBorder = Color(0x4D7DD3FC),
            onBackground = Color(0xFFF0F9FF),
            onSurfaceMuted = Color(0xFF9EC5E5),
            isDark = true,
            bubbleColors = listOf(Color(0x5538BDF8), Color(0x443B82F6), Color(0x442DD4BF))
        )
        AppThemePalette.NEON_PINK -> VyloPaletteColors(
            primary = Color(0xFFEC4899),
            secondary = Color(0xFFA855F7),
            tertiary = Color(0xFF22D3EE),
            indigo = Color(0xFF8B5CF6),
            background = Color(0xFF190B1C),
            surface = Color(0xFF2A1230),
            surfaceVariant = Color(0xFF3A1A42),
            glassFill = Color(0x8C311438),
            glassBorder = Color(0x4DF9A8D4),
            onBackground = Color(0xFFFFF1F8),
            onSurfaceMuted = Color(0xFFD9A6C4),
            isDark = true,
            bubbleColors = listOf(Color(0x55EC4899), Color(0x44A855F7), Color(0x4422D3EE))
        )
        AppThemePalette.EMERALD_GREEN -> VyloPaletteColors(
            primary = Color(0xFF10B981),
            secondary = Color(0xFF14B8A6),
            tertiary = Color(0xFF38BDF8),
            indigo = Color(0xFF059669),
            background = Color(0xFF061A16),
            surface = Color(0xFF0C2B24),
            surfaceVariant = Color(0xFF133B32),
            glassFill = Color(0x8C0E2F28),
            glassBorder = Color(0x4D6EE7B7),
            onBackground = Color(0xFFECFDF5),
            onSurfaceMuted = Color(0xFF94C9B8),
            isDark = true,
            bubbleColors = listOf(Color(0x5510B981), Color(0x4414B8A6), Color(0x4438BDF8))
        )
        AppThemePalette.SUNSET_ORANGE -> VyloPaletteColors(
            primary = Color(0xFFF97316),
            secondary = Color(0xFFEC4899),
            tertiary = Color(0xFFFACC15),
            indigo = Color(0xFFFB7185),
            background = Color(0xFF1A0E0B),
            surface = Color(0xFF2B1813),
            surfaceVariant = Color(0xFF3D221B),
            glassFill = Color(0x8C311B16),
            glassBorder = Color(0x4DFDBA74),
            onBackground = Color(0xFFFFF7ED),
            onSurfaceMuted = Color(0xFFD9B4A3),
            isDark = true,
            bubbleColors = listOf(Color(0x55F97316), Color(0x44EC4899), Color(0x3DFACC15))
        )
        AppThemePalette.AURORA_GRADIENT -> VyloPaletteColors(
            primary = Color(0xFF6366F1),
            secondary = Color(0xFF22D3EE),
            tertiary = Color(0xFFEC4899),
            indigo = Color(0xFF8B5CF6),
            background = Color(0xFF0A1124),
            surface = Color(0xFF131D3A),
            surfaceVariant = Color(0xFF1D2C54),
            glassFill = Color(0x8C152142),
            glassBorder = Color(0x4DA5B4FC),
            onBackground = Color(0xFFF5F8FF),
            onSurfaceMuted = Color(0xFFAEBBE0),
            isDark = true,
            bubbleColors = listOf(Color(0x556366F1), Color(0x5022D3EE), Color(0x48EC4899), Color(0x4010B981))
        )
        AppThemePalette.AMOLED_BLACK -> VyloPaletteColors(
            primary = Color(0xFF8B5CF6),
            secondary = Color(0xFFEC4899),
            tertiary = Color(0xFF22D3EE),
            indigo = Color(0xFF6366F1),
            background = Color(0xFF000000),
            surface = Color(0xFF0C0B12),
            surfaceVariant = Color(0xFF161421),
            glassFill = Color(0xA6100E1A),
            glassBorder = Color(0x40FFFFFF),
            onBackground = Color(0xFFFFFFFF),
            onSurfaceMuted = Color(0xFF9F9CB8),
            isDark = true,
            bubbleColors = listOf(Color(0x308B5CF6), Color(0x28EC4899), Color(0x2822D3EE))
        )
        AppThemePalette.PURE_LIGHT -> paletteColorsFor(AppThemePalette.MIDNIGHT_PURPLE, dark = false)
    }
}

val LocalVyloColors = staticCompositionLocalOf {
    paletteColorsFor(AppThemePalette.MIDNIGHT_PURPLE, dark = true)
}

val LocalVyloVisualPrefs = staticCompositionLocalOf { VyloVisualPrefs() }

private val VyloTypography = Typography(
    displayLarge = TextStyle(fontSize = 36.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-1.0).sp),
    headlineLarge = TextStyle(fontSize = 28.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.5).sp),
    headlineMedium = TextStyle(fontSize = 22.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.3).sp),
    titleLarge = TextStyle(fontSize = 18.sp, fontWeight = FontWeight.SemiBold),
    titleMedium = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.SemiBold),
    bodyLarge = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.Normal, lineHeight = 22.sp),
    bodyMedium = TextStyle(fontSize = 13.5.sp, fontWeight = FontWeight.Normal, lineHeight = 20.sp),
    labelLarge = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.1.sp),
    labelMedium = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.Medium),
    labelSmall = TextStyle(fontSize = 10.5.sp, fontWeight = FontWeight.Medium, letterSpacing = 0.3.sp)
)

@Composable
fun VyloTheme(
    settings: UserSettings,
    content: @Composable () -> Unit
) {
    val systemDark = isSystemInDarkTheme()
    val useDark = when {
        settings.themePalette == AppThemePalette.PURE_LIGHT -> false
        settings.themePalette == AppThemePalette.AMOLED_BLACK -> true
        settings.themeMode == ThemeMode.DARK -> true
        settings.themeMode == ThemeMode.LIGHT -> false
        else -> systemDark
    }

    val target = paletteColorsFor(settings.themePalette, useDark)
    val dur = if (settings.reducedMotion) 0 else 360

    val animated = VyloPaletteColors(
        primary = animateColorAsState(target.primary, tween(dur), label = "primary").value,
        secondary = animateColorAsState(target.secondary, tween(dur), label = "secondary").value,
        tertiary = animateColorAsState(target.tertiary, tween(dur), label = "tertiary").value,
        indigo = animateColorAsState(target.indigo, tween(dur), label = "indigo").value,
        background = animateColorAsState(target.background, tween(dur), label = "bg").value,
        surface = animateColorAsState(target.surface, tween(dur), label = "surface").value,
        surfaceVariant = animateColorAsState(target.surfaceVariant, tween(dur), label = "surfaceVar").value,
        glassFill = animateColorAsState(target.glassFill, tween(dur), label = "glassFill").value,
        glassBorder = animateColorAsState(target.glassBorder, tween(dur), label = "glassBorder").value,
        onBackground = animateColorAsState(target.onBackground, tween(dur), label = "onBg").value,
        onSurfaceMuted = animateColorAsState(target.onSurfaceMuted, tween(dur), label = "onMuted").value,
        isDark = target.isDark,
        bubbleColors = target.bubbleColors
    )

    val colorScheme = if (useDark) {
        darkColorScheme(
            primary = animated.primary,
            secondary = animated.secondary,
            tertiary = animated.tertiary,
            background = animated.background,
            surface = animated.surface,
            surfaceVariant = animated.surfaceVariant,
            onPrimary = Color.White,
            onSecondary = Color.White,
            onBackground = animated.onBackground,
            onSurface = animated.onBackground,
            onSurfaceVariant = animated.onSurfaceMuted,
            error = animated.error
        )
    } else {
        lightColorScheme(
            primary = animated.primary,
            secondary = animated.secondary,
            tertiary = animated.tertiary,
            background = animated.background,
            surface = animated.surface,
            surfaceVariant = animated.surfaceVariant,
            onPrimary = Color.White,
            onSecondary = Color.White,
            onBackground = animated.onBackground,
            onSurface = animated.onBackground,
            onSurfaceVariant = animated.onSurfaceMuted,
            error = animated.error
        )
    }

    val visualPrefs = VyloVisualPrefs(
        bubblesEnabled = settings.bubblesEnabled,
        glassEffectsEnabled = settings.glassEffectsEnabled,
        reducedMotion = settings.reducedMotion,
        hapticsEnabled = settings.hapticsEnabled,
        animationIntensity = settings.animationIntensity
    )

    CompositionLocalProvider(
        LocalVyloColors provides animated,
        LocalVyloVisualPrefs provides visualPrefs
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = VyloTypography,
            content = content
        )
    }
}
