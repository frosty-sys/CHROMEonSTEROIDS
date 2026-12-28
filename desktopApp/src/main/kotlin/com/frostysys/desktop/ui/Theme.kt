package com.frostysys.desktop.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

/**
 * Chrome Desktop dark purple/slate palette matched directly from the user's screenshots.
 * Local-first design — intentionally no profile avatar/sync styling.
 */
object CosDesktopPalette {
    val WindowFrame = Color(0xFF1F1E26)
    val TabBarBg = Color(0xFF191820)
    val ActiveTabBg = Color(0xFF353143)
    val ToolbarBg = Color(0xFF2B2A33)
    val OmniboxBg = Color(0xFF1C1B22)
    val CardBg = Color(0xFF25242E)
    val CardBorder = Color(0xFF3A3648)
    val PopupBg = Color(0xFF24222D)
    val Divider = Color(0xFF3D394C)
    val AccentLavender = Color(0xFFC7B8FF)
    val AccentLavenderDim = Color(0xFF453B63)
    val TextPrimary = Color(0xFFE8E6EE)
    val TextSecondary = Color(0xFFA7A4B5)
    val TextMuted = Color(0xFF7B778B)
    val Danger = Color(0xFFFF7B7B)
    val Success = Color(0xFF69DBA2)
}

private val DarkColors = darkColorScheme(
    primary = CosDesktopPalette.AccentLavender,
    onPrimary = Color(0xFF1B1530),
    primaryContainer = CosDesktopPalette.AccentLavenderDim,
    onPrimaryContainer = CosDesktopPalette.TextPrimary,
    secondary = Color(0xFFB5B0CC),
    background = CosDesktopPalette.WindowFrame,
    onBackground = CosDesktopPalette.TextPrimary,
    surface = CosDesktopPalette.ToolbarBg,
    onSurface = CosDesktopPalette.TextPrimary,
    surfaceVariant = CosDesktopPalette.CardBg,
    onSurfaceVariant = CosDesktopPalette.TextSecondary,
    outline = CosDesktopPalette.CardBorder
)

private val LightColors = lightColorScheme(
    primary = Color(0xFF5A45C2),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE9E2FF),
    onPrimaryContainer = Color(0xFF1D1348),
    background = Color(0xFFF6F5FA),
    onBackground = Color(0xFF1C1B22),
    surface = Color.White,
    onSurface = Color(0xFF1C1B22),
    surfaceVariant = Color(0xFFEDEBF4),
    onSurfaceVariant = Color(0xFF524F61),
    outline = Color(0xFFD6D2E3)
)

@Composable
fun ChromeOnSteroidsDesktopTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        content = content
    )
}
