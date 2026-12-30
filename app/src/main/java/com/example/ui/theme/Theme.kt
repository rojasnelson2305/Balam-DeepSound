package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val BalamDarkColorScheme = darkColorScheme(
    primary = ElectricViolet,
    onPrimary = PureMist,
    primaryContainer = DeepAmethyst,
    onPrimaryContainer = SoftLavender,
    secondary = SoftLavender,
    onSecondary = NightPlum,
    secondaryContainer = IrisTint,
    onSecondaryContainer = PureMist,
    tertiary = IntegrityTeal,
    onTertiary = IntegrityTealDark,
    tertiaryContainer = IntegrityTealDark,
    onTertiaryContainer = IntegrityTeal,
    background = ObsidianVoid,
    onBackground = PureMist,
    surface = CharcoalBase,
    onSurface = PureMist,
    surfaceVariant = CharcoalSurface,
    onSurfaceVariant = SilverHaze,
    surfaceContainerLowest = ObsidianVoid,
    surfaceContainerLow = CharcoalBase,
    surfaceContainer = CharcoalSurface,
    surfaceContainerHigh = CharcoalElevated,
    surfaceContainerHighest = IrisTint,
    outline = CharcoalBorder,
    outlineVariant = ColorAlpha.OutlineSoft,
    error = ErrorCrimson,
    onError = ErrorCrimsonDark,
    errorContainer = ErrorCrimsonDark,
    onErrorContainer = ErrorCrimson,
)

private object ColorAlpha {
    val OutlineSoft = androidx.compose.ui.graphics.Color(0xFF231F36)
}

val BalamShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun BalamDeepSoundTheme(
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = BalamDarkColorScheme,
        typography = BalamTypography,
        shapes = BalamShapes,
        content = content,
    )
}
