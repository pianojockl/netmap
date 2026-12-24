package org.pianojockl.netmap.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val LightColors = lightColorScheme(
    primary = Color(0xFF1E66F5),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFDCE7FF),
    onPrimaryContainer = Color(0xFF001A41),
    secondary = Color(0xFF40A02B),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFD7F5D0),
    onSecondaryContainer = Color(0xFF0B2A06),
    tertiary = Color(0xFF8839EF),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFEBDCFF),
    onTertiaryContainer = Color(0xFF2B0A54),
    background = Color(0xFFEFF1F5),
    onBackground = Color(0xFF4C4F69),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF4C4F69),
    surfaceVariant = Color(0xFFDCE0E8),
    onSurfaceVariant = Color(0xFF5C5F77),
    outline = Color(0xFF9CA0B0),
    error = Color(0xFFD20F39),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFFDAD6),
    onErrorContainer = Color(0xFF410002),
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF89B4FA),
    onPrimary = Color(0xFF11111B),
    primaryContainer = Color(0xFF1E3A5F),
    onPrimaryContainer = Color(0xFFCDE4FF),
    secondary = Color(0xFFA6E3A1),
    onSecondary = Color(0xFF0B2A06),
    secondaryContainer = Color(0xFF2E4A2A),
    onSecondaryContainer = Color(0xFFCDEBC7),
    tertiary = Color(0xFFCBA6F7),
    onTertiary = Color(0xFF1E1033),
    tertiaryContainer = Color(0xFF3D2A5C),
    onTertiaryContainer = Color(0xFFEBDCFF),
    background = Color(0xFF11111B),
    onBackground = Color(0xFFCDD6F4),
    surface = Color(0xFF181825),
    onSurface = Color(0xFFCDD6F4),
    surfaceVariant = Color(0xFF313244),
    onSurfaceVariant = Color(0xFFBAC2DE),
    outline = Color(0xFF6C7086),
    error = Color(0xFFF38BA8),
    onError = Color(0xFF3A0B14),
    errorContainer = Color(0xFF5A1E2B),
    onErrorContainer = Color(0xFFFFDAD6),
)

@Composable
fun NetMapTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        content = content,
    )
}
