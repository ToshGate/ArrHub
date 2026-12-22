package com.arrhub.app.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Tema "media center": uma paleta escura e uma clara com a mesma estrutura. Muda só a cor
 * de destaque, conforme a secção (Radarr âmbar, Sonarr ciano, qBittorrent verde, resto índigo).
 */
private class Palette(
    val background: Color,
    val surfaceLowest: Color,
    val surfaceLow: Color,
    val surfaceContainer: Color,
    val surfaceHigh: Color,
    val surfaceHighest: Color,
    val onSurface: Color,
    val onSurfaceVariant: Color,
    val outline: Color,
    val outlineVariant: Color,
    val error: Color,
    val warning: Color,
)

private val DarkPalette = Palette(
    background = Color(0xFF090B0F),
    surfaceLowest = Color(0xFF06070A),
    surfaceLow = Color(0xFF101319),
    surfaceContainer = Color(0xFF171B23),
    surfaceHigh = Color(0xFF1D222C),
    surfaceHighest = Color(0xFF252B37),
    onSurface = Color(0xFFECEEF3),
    onSurfaceVariant = Color(0xFF9BA3B4),
    outline = Color(0xFF3B4352),
    outlineVariant = Color(0xFF272D39),
    error = Color(0xFFFF5D6E),
    warning = Color(0xFFFFA94D),
)

private val LightPalette = Palette(
    background = Color(0xFFF5F6F9),
    surfaceLowest = Color(0xFFFFFFFF),
    surfaceLow = Color(0xFFFFFFFF),
    surfaceContainer = Color(0xFFFFFFFF),
    surfaceHigh = Color(0xFFECEFF4),
    surfaceHighest = Color(0xFFE1E5EC),
    onSurface = Color(0xFF12151B),
    onSurfaceVariant = Color(0xFF5A6374),
    outline = Color(0xFFB3BBC8),
    outlineVariant = Color(0xFFE0E4EB),
    error = Color(0xFFD92D3F),
    warning = Color(0xFFC96A00),
)

private val DarkSuccess = Color(0xFF4ADE80)
private val LightSuccess = Color(0xFF16A34A)

enum class Accent(
    val color: Color,
    val onColor: Color,
    /** Versão mais escura para o modo claro (contraste sobre fundo branco). */
    val lightColor: Color,
) {
    RADARR(Color(0xFFFFC23D), Color(0xFF1F1600), Color(0xFFB37400)),
    SONARR(Color(0xFF3CCBF4), Color(0xFF00202B), Color(0xFF0A86B3)),
    QBIT(Color(0xFF5BE49B), Color(0xFF00210F), Color(0xFF148A4A)),
    SEERR(Color(0xFFFF7AB8), Color(0xFF3D0021), Color(0xFFC2185B)),
    FILES(Color(0xFFC08BFF), Color(0xFF250A45), Color(0xFF7E3FD1)),
    NEUTRAL(Color(0xFF8E9BFF), Color(0xFF0E1440), Color(0xFF4F5BD5)),
}

/** O tema atual é escuro? (fornecido pelo [ArrHubTheme]) */
val LocalDarkTheme = staticCompositionLocalOf { true }

/** Cor de destaque adequada ao modo atual (claro/escuro). */
@Composable
@ReadOnlyComposable
fun Accent.tint(): Color = if (LocalDarkTheme.current) color else lightColor

/** Verde de "sucesso/descarregado", ajustado ao modo atual. */
val ColorScheme.success: Color
    get() = if (background.luminance() < 0.5f) DarkSuccess else LightSuccess

private fun scheme(accent: Accent, dark: Boolean): ColorScheme {
    val p = if (dark) DarkPalette else LightPalette
    val a = if (dark) accent.color else accent.lightColor
    val onA = if (dark) accent.onColor else Color.White
    val tintMix = if (dark) 0.22f else 0.14f
    val containerText = if (dark) lerp(a, Color.White, 0.35f) else lerp(a, Color.Black, 0.35f)
    val base = if (dark) darkColorScheme() else lightColorScheme()
    return base.copy(
        primary = a,
        onPrimary = onA,
        primaryContainer = lerp(p.surfaceHigh, a, tintMix),
        onPrimaryContainer = containerText,
        inversePrimary = lerp(a, if (dark) Color.Black else Color.White, 0.3f),
        secondary = lerp(a, p.onSurface, 0.45f),
        onSecondary = onA,
        secondaryContainer = p.surfaceHighest,
        onSecondaryContainer = p.onSurface,
        tertiary = p.warning,
        onTertiary = if (dark) Color(0xFF2B1600) else Color.White,
        tertiaryContainer = lerp(p.surfaceHigh, p.warning, tintMix),
        onTertiaryContainer = if (dark) lerp(p.warning, Color.White, 0.4f) else lerp(p.warning, Color.Black, 0.35f),
        error = p.error,
        onError = if (dark) Color(0xFF2D0006) else Color.White,
        errorContainer = lerp(p.surfaceHigh, p.error, tintMix),
        onErrorContainer = if (dark) lerp(p.error, Color.White, 0.45f) else lerp(p.error, Color.Black, 0.35f),
        background = p.background,
        onBackground = p.onSurface,
        surface = p.background,
        onSurface = p.onSurface,
        surfaceVariant = p.surfaceHigh,
        onSurfaceVariant = p.onSurfaceVariant,
        surfaceTint = a,
        inverseSurface = p.onSurface,
        inverseOnSurface = p.background,
        outline = p.outline,
        outlineVariant = p.outlineVariant,
        scrim = Color.Black,
        surfaceBright = if (dark) p.surfaceHighest else p.surfaceLowest,
        surfaceDim = if (dark) p.surfaceLowest else p.surfaceHighest,
        surfaceContainerLowest = p.surfaceLowest,
        surfaceContainerLow = p.surfaceLow,
        surfaceContainer = p.surfaceContainer,
        surfaceContainerHigh = p.surfaceHigh,
        surfaceContainerHighest = p.surfaceHighest,
    )
}

private val BaseTypography = Typography()

private val AppTypography = Typography(
    displaySmall = BaseTypography.displaySmall.copy(fontWeight = FontWeight.Bold),
    headlineLarge = BaseTypography.headlineLarge.copy(fontWeight = FontWeight.Bold),
    headlineMedium = BaseTypography.headlineMedium.copy(fontWeight = FontWeight.Bold),
    headlineSmall = BaseTypography.headlineSmall.copy(fontWeight = FontWeight.Bold, letterSpacing = (-0.2).sp),
    titleLarge = BaseTypography.titleLarge.copy(fontWeight = FontWeight.Bold),
    titleMedium = BaseTypography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
    titleSmall = BaseTypography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
    bodyLarge = BaseTypography.bodyLarge,
    bodyMedium = BaseTypography.bodyMedium,
    bodySmall = BaseTypography.bodySmall,
    labelLarge = BaseTypography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
    labelMedium = BaseTypography.labelMedium.copy(fontWeight = FontWeight.Medium),
    labelSmall = BaseTypography.labelSmall.copy(fontWeight = FontWeight.Medium),
)

private val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

/**
 * [darkTheme] por omissão herda do tema exterior, por isso os temas aninhados (com outra
 * cor de destaque) mantêm o modo claro/escuro escolhido.
 */
@Composable
fun ArrHubTheme(
    accent: Accent = Accent.NEUTRAL,
    darkTheme: Boolean = LocalDarkTheme.current,
    content: @Composable () -> Unit,
) {
    val colors = remember(accent, darkTheme) { scheme(accent, darkTheme) }
    CompositionLocalProvider(LocalDarkTheme provides darkTheme) {
        MaterialTheme(colorScheme = colors, typography = AppTypography, shapes = AppShapes, content = content)
    }
}
