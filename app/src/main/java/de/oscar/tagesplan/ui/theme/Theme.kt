package de.oscar.tagesplan.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

// Eine einzige Akzentfarbe, sonst nur ruhige Neutraltöne.
private val AccentLight = Color(0xFF2E7D6F)
private val AccentDark = Color(0xFF7CC9B8)

private val LightColors = lightColorScheme(
    primary = AccentLight,
    onPrimary = Color.White,
    background = Color(0xFFFAFAF8),
    onBackground = Color(0xFF1A1C1B),
    surface = Color(0xFFFAFAF8),
    onSurface = Color(0xFF1A1C1B),
    surfaceVariant = Color(0xFFF0F1EF),
    onSurfaceVariant = Color(0xFF5F6361),
    outlineVariant = Color(0xFFDDE0DE),
)

private val DarkColors = darkColorScheme(
    primary = AccentDark,
    onPrimary = Color(0xFF0B1F1B),
    background = Color(0xFF121413),
    onBackground = Color(0xFFE3E5E3),
    surface = Color(0xFF121413),
    onSurface = Color(0xFFE3E5E3),
    surfaceVariant = Color(0xFF1D201F),
    onSurfaceVariant = Color(0xFFA5AAA8),
    outlineVariant = Color(0xFF333836),
)

@Composable
fun TagesplanTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        content = content,
    )
}
