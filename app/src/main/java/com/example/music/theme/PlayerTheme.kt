package com.example.music.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import com.example.ui.theme.BalamShapes
import com.example.ui.theme.BalamTypography

enum class PlayerThemePreset(
    val displayName: String,
    val background: Color,
    val surface: Color,
    val card: Color,
    val elevated: Color,
    val border: Color,
    val defaultPrimary: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val isLight: Boolean = false,
) {
    MORADO_NOCTURNO(
        displayName = "Morado nocturno",
        background = Color(0xFF0A0A0F),
        surface = Color(0xFF101018),
        card = Color(0xFF161522),
        elevated = Color(0xFF1E1C2E),
        border = Color(0xFF2D2847),
        defaultPrimary = Color(0xFF8B5CF6),
        textPrimary = Color(0xFFF3F0FF),
        textSecondary = Color(0xFFB4AED0),
    ),
    NEGRO_ELEGANTE(
        displayName = "Negro elegante",
        background = Color(0xFF000000),
        surface = Color(0xFF0A0A0C),
        card = Color(0xFF121215),
        elevated = Color(0xFF1B1B20),
        border = Color(0xFF2B2B33),
        defaultPrimary = Color(0xFFD4D4D8),
        textPrimary = Color(0xFFFAFAFA),
        textSecondary = Color(0xFFA1A1AA),
    ),
    AZUL_ELECTRICO(
        displayName = "Azul eléctrico",
        background = Color(0xFF060B16),
        surface = Color(0xFF0B1224),
        card = Color(0xFF111B33),
        elevated = Color(0xFF182545),
        border = Color(0xFF243866),
        defaultPrimary = Color(0xFF3B82F6),
        textPrimary = Color(0xFFEFF6FF),
        textSecondary = Color(0xFF93C5FD),
    ),
    VERDE_ESMERALDA(
        displayName = "Verde esmeralda",
        background = Color(0xFF05120D),
        surface = Color(0xFF091B14),
        card = Color(0xFF0F261D),
        elevated = Color(0xFF153428),
        border = Color(0xFF204D3B),
        defaultPrimary = Color(0xFF10B981),
        textPrimary = Color(0xFFECFDF5),
        textSecondary = Color(0xFF86EFAC),
    ),
    ROJO_OSCURO(
        displayName = "Rojo oscuro",
        background = Color(0xFF120608),
        surface = Color(0xFF1A0A0D),
        card = Color(0xFF240F14),
        elevated = Color(0xFF31151B),
        border = Color(0xFF4F202A),
        defaultPrimary = Color(0xFFEF4444),
        textPrimary = Color(0xFFFFF1F2),
        textSecondary = Color(0xFFFCA5A5),
    ),
    BLANCO_MINIMALISTA(
        displayName = "Blanco minimalista",
        background = Color(0xFFF6F6F9),
        surface = Color(0xFFFFFFFF),
        card = Color(0xFFFFFFFF),
        elevated = Color(0xFFECECF2),
        border = Color(0xFFDADAE5),
        defaultPrimary = Color(0xFF6D28D9),
        textPrimary = Color(0xFF14131D),
        textSecondary = Color(0xFF5A5670),
        isLight = true,
    ),
}

fun buildPlayerColorScheme(
    preset: PlayerThemePreset,
    customPrimaryArgb: Int? = null,
): ColorScheme {
    val primary = if (customPrimaryArgb != null) Color(customPrimaryArgb) else preset.defaultPrimary
    val onPrimary = if (primary.luminance() > 0.5f) Color(0xFF111118) else Color(0xFFFFFFFF)
    val primaryContainer = if (preset.isLight) {
        primary.copy(alpha = 0.16f)
    } else {
        blendColors(preset.card, primary, 0.28f)
    }
    val secondary = blendColors(primary, preset.textPrimary, 0.35f)

    return if (preset.isLight) {
        lightColorScheme(
            primary = primary,
            onPrimary = onPrimary,
            primaryContainer = primaryContainer,
            onPrimaryContainer = primary,
            secondary = secondary,
            onSecondary = Color(0xFF14131D),
            secondaryContainer = preset.elevated,
            onSecondaryContainer = preset.textPrimary,
            background = preset.background,
            onBackground = preset.textPrimary,
            surface = preset.surface,
            onSurface = preset.textPrimary,
            surfaceVariant = preset.card,
            onSurfaceVariant = preset.textSecondary,
            surfaceContainerLowest = preset.surface,
            surfaceContainerLow = preset.background,
            surfaceContainer = preset.card,
            surfaceContainerHigh = preset.elevated,
            surfaceContainerHighest = blendColors(preset.elevated, primary, 0.12f),
            outline = preset.border,
            outlineVariant = preset.border.copy(alpha = 0.6f),
            error = Color(0xFFDC2626),
            onError = Color.White,
        )
    } else {
        darkColorScheme(
            primary = primary,
            onPrimary = onPrimary,
            primaryContainer = primaryContainer,
            onPrimaryContainer = preset.textPrimary,
            secondary = secondary,
            onSecondary = preset.background,
            secondaryContainer = blendColors(preset.elevated, primary, 0.22f),
            onSecondaryContainer = preset.textPrimary,
            background = preset.background,
            onBackground = preset.textPrimary,
            surface = preset.surface,
            onSurface = preset.textPrimary,
            surfaceVariant = preset.card,
            onSurfaceVariant = preset.textSecondary,
            surfaceContainerLowest = preset.background,
            surfaceContainerLow = preset.surface,
            surfaceContainer = preset.card,
            surfaceContainerHigh = preset.elevated,
            surfaceContainerHighest = blendColors(preset.elevated, primary, 0.25f),
            outline = preset.border,
            outlineVariant = preset.border.copy(alpha = 0.55f),
            error = Color(0xFFF87171),
            onError = Color(0xFF3B151A),
        )
    }
}

private fun blendColors(base: Color, accent: Color, fraction: Float): Color {
    val f = fraction.coerceIn(0f, 1f)
    return Color(
        red = base.red * (1f - f) + accent.red * f,
        green = base.green * (1f - f) + accent.green * f,
        blue = base.blue * (1f - f) + accent.blue * f,
        alpha = 1f,
    )
}

@Composable
fun MusicPlayerTheme(
    preset: PlayerThemePreset,
    customPrimaryArgb: Int? = null,
    content: @Composable () -> Unit,
) {
    val scheme = buildPlayerColorScheme(preset, customPrimaryArgb)
    MaterialTheme(
        colorScheme = scheme,
        typography = BalamTypography,
        shapes = BalamShapes,
        content = content,
    )
}

fun hsvToColorArgb(hue: Float, saturation: Float, value: Float): Int {
    return android.graphics.Color.HSVToColor(
        floatArrayOf(hue.coerceIn(0f, 360f), saturation.coerceIn(0f, 1f), value.coerceIn(0f, 1f)),
    )
}

fun colorToHex(colorArgb: Int): String {
    return String.format("#%06X", 0xFFFFFF and colorArgb)
}

fun Color.toHex(): String = colorToHex(this.toArgb())
