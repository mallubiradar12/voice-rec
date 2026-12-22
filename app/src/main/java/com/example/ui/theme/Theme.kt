package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val VoxProDarkColorScheme = darkColorScheme(
    primary = ElectricBlue,
    onPrimary = Color(0xFF061029),
    primaryContainer = Color(0xFF1A2852),
    onPrimaryContainer = Color(0xFFDCE6FF),
    secondary = StudioViolet,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFF2B1E52),
    onSecondaryContainer = Color(0xFFE7DCFF),
    tertiary = CyanWave,
    onTertiary = Color(0xFF042230),
    error = RecordCrimson,
    onError = Color.White,
    errorContainer = RecordCrimsonDim,
    onErrorContainer = Color(0xFFFFD8DC),
    background = ObsidianBg,
    onBackground = TextPrimaryDark,
    surface = CharcoalSurface,
    onSurface = TextPrimaryDark,
    surfaceVariant = SurfaceElevated,
    onSurfaceVariant = TextSecondaryDark,
    surfaceContainerLowest = Color(0xFF07080E),
    surfaceContainerLow = CharcoalSurface,
    surfaceContainer = SurfaceElevated,
    surfaceContainerHigh = SurfaceHigh,
    surfaceContainerHighest = Color(0xFF292F48),
    outline = StrokeSubtle,
    outlineVariant = Color(0xFF1E2336)
)

private val VoxProLightColorScheme = lightColorScheme(
    primary = ElectricBlueDeep,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFDDE6FF),
    onPrimaryContainer = Color(0xFF0D235C),
    secondary = StudioVioletDeep,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFEDE4FF),
    onSecondaryContainer = Color(0xFF2A0F6B),
    tertiary = Color(0xFF0284C7),
    onTertiary = Color.White,
    error = Color(0xFFD92D3F),
    onError = Color.White,
    errorContainer = Color(0xFFFFE4E6),
    onErrorContainer = Color(0xFF680D19),
    background = DaylightBg,
    onBackground = TextPrimaryLight,
    surface = DaylightSurface,
    onSurface = TextPrimaryLight,
    surfaceVariant = DaylightSurfaceVar,
    onSurfaceVariant = TextSecondaryLight,
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFF9FAFE),
    surfaceContainer = Color(0xFFF0F3FA),
    surfaceContainerHigh = DaylightSurfaceVar,
    surfaceContainerHighest = Color(0xFFDFE5F4),
    outline = DaylightOutline,
    outlineVariant = Color(0xFFE4E9F6)
)

val VoxProShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp)
)

@Composable
fun VoxProTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) VoxProDarkColorScheme else VoxProLightColorScheme
    MaterialTheme(
        colorScheme = colorScheme,
        typography = VoxProTypography,
        shapes = VoxProShapes,
        content = content
    )
}
