package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

@Immutable
data class ForgeSyntaxColors(
    val codeBackground: Color,
    val codeBorder: Color,
    val xmlTag: Color,
    val xmlAttr: Color,
    val xmlValue: Color,
    val opcode: Color,
    val register: Color,
    val typeColor: Color,
    val comment: Color,
    val badgeDex: Color,
    val badgeManifest: Color,
    val badgeNative: Color,
    val badgeAsset: Color
)

private val DarkSyntaxColors = ForgeSyntaxColors(
    codeBackground = Color(0xFF05080F),
    codeBorder = Color(0xFF1D2A42),
    xmlTag = Color(0xFF38BDF8),
    xmlAttr = Color(0xFFA78BFA),
    xmlValue = Color(0xFF34D399),
    opcode = Color(0xFFF472B6),
    register = Color(0xFFFBBF24),
    typeColor = Color(0xFF22D3EE),
    comment = Color(0xFF64748B),
    badgeDex = Color(0xFF22D3EE),
    badgeManifest = Color(0xFFFBBF24),
    badgeNative = Color(0xFFA78BFA),
    badgeAsset = Color(0xFF34D399)
)

private val LightSyntaxColors = ForgeSyntaxColors(
    codeBackground = Color(0xFFF8FAFC),
    codeBorder = Color(0xFFCBD5E1),
    xmlTag = Color(0xFF0284C7),
    xmlAttr = Color(0xFF7C3AED),
    xmlValue = Color(0xFF059669),
    opcode = Color(0xFFDB2777),
    register = Color(0xFFD97706),
    typeColor = Color(0xFF0891B2),
    comment = Color(0xFF64748B),
    badgeDex = Color(0xFF0891B2),
    badgeManifest = Color(0xFFD97706),
    badgeNative = Color(0xFF7C3AED),
    badgeAsset = Color(0xFF059669)
)

val LocalForgeSyntaxColors = staticCompositionLocalOf { DarkSyntaxColors }

private val DarkColorScheme = darkColorScheme(
    primary = CyanPrimaryDark,
    onPrimary = OnCyanPrimaryDark,
    primaryContainer = CyanContainerDark,
    onPrimaryContainer = OnCyanContainerDark,
    secondary = EmeraldSecondaryDark,
    onSecondary = OnEmeraldSecondaryDark,
    secondaryContainer = EmeraldContainerDark,
    onSecondaryContainer = OnEmeraldContainerDark,
    tertiary = AmberTertiaryDark,
    onTertiary = OnAmberTertiaryDark,
    tertiaryContainer = AmberContainerDark,
    onTertiaryContainer = OnAmberContainerDark,
    background = ObsidianBg,
    onBackground = TextPrimaryDark,
    surface = ObsidianSurface,
    onSurface = TextPrimaryDark,
    surfaceVariant = ObsidianSurfaceHigh,
    onSurfaceVariant = TextSecondaryDark,
    surfaceContainerLowest = Color(0xFF04070D),
    surfaceContainerLow = ObsidianSurface,
    surfaceContainer = ObsidianSurfaceHigh,
    surfaceContainerHigh = ObsidianSurfaceHighest,
    outline = ObsidianOutline,
    outlineVariant = ObsidianOutlineVariant,
    error = ErrorDark,
    onError = OnErrorDark,
    errorContainer = ErrorContainerDark,
    onErrorContainer = OnErrorContainerDark
)

private val LightColorScheme = lightColorScheme(
    primary = CyanPrimaryLight,
    onPrimary = OnCyanPrimaryLight,
    primaryContainer = CyanContainerLight,
    onPrimaryContainer = OnCyanContainerLight,
    secondary = EmeraldSecondaryLight,
    onSecondary = OnEmeraldSecondaryLight,
    secondaryContainer = EmeraldContainerLight,
    onSecondaryContainer = OnEmeraldContainerLight,
    tertiary = AmberTertiaryLight,
    onTertiary = OnAmberTertiaryLight,
    tertiaryContainer = AmberContainerLight,
    onTertiaryContainer = OnAmberContainerLight,
    background = SlateBgLight,
    onBackground = TextPrimaryLight,
    surface = SlateSurfaceLight,
    onSurface = TextPrimaryLight,
    surfaceVariant = SlateSurfaceHighLight,
    onSurfaceVariant = TextSecondaryLight,
    surfaceContainerLowest = SlateSurfaceLight,
    surfaceContainerLow = SlateBgLight,
    surfaceContainer = SlateSurfaceHighLight,
    surfaceContainerHigh = SlateSurfaceHighestLight,
    outline = SlateOutlineLight,
    outlineVariant = SlateOutlineVariantLight,
    error = ErrorLight,
    onError = OnErrorLight,
    errorContainer = ErrorContainerLight,
    onErrorContainer = OnErrorContainerLight
)

val ForgeShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun ApkForgeTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    val syntaxColors = if (darkTheme) DarkSyntaxColors else LightSyntaxColors

    CompositionLocalProvider(LocalForgeSyntaxColors provides syntaxColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = Typography,
            shapes = ForgeShapes,
            content = content
        )
    }
}
