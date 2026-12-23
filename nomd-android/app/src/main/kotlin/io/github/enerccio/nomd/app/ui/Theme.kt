package io.github.enerccio.nomd.app.ui

import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.core.view.WindowCompat

private val light = lightColorScheme(
    primary = Color(0xFF1E7F4B), onPrimary = Color.White, primaryContainer = Color(0xFFC9EBD6), onPrimaryContainer = Color(0xFF06331B),
    secondary = Color(0xFF4E6355), onSecondary = Color.White, secondaryContainer = Color(0xFFD5EADB), onSecondaryContainer = Color(0xFF0C1F14),
    tertiary = Color(0xFF7A5900), onTertiary = Color.White, tertiaryContainer = Color(0xFFFFDEA1), onTertiaryContainer = Color(0xFF261900),
    background = Color(0xFFF2F5F1), onBackground = Color(0xFF191D1A), surface = Color(0xFFF2F5F1), onSurface = Color(0xFF191D1A),
    surfaceVariant = Color(0xFFDDE5DD), onSurfaceVariant = Color(0xFF505A53), outline = Color(0xFF78827B), outlineVariant = Color(0xFFCBD4CC),
    surfaceContainerLowest = Color.White, surfaceContainerLow = Color(0xFFFBFDFA), surfaceContainer = Color(0xFFE9EEE8),
    surfaceContainerHigh = Color(0xFFF7FAF6), surfaceContainerHighest = Color(0xFFE1E7E1), surfaceTint = Color(0xFF1E7F4B),
)

private val dark = darkColorScheme(
    primary = Color(0xFF6FD69A), onPrimary = Color(0xFF00391D), primaryContainer = Color(0xFF14532F), onPrimaryContainer = Color(0xFFC3F0D3),
    secondary = Color(0xFFB7CCBC), onSecondary = Color(0xFF223529), secondaryContainer = Color(0xFF384B3E), onSecondaryContainer = Color(0xFFD3E8D8),
    tertiary = Color(0xFFF3BF48), onTertiary = Color(0xFF402D00), tertiaryContainer = Color(0xFF5C4200), onTertiaryContainer = Color(0xFFFFDEA1),
    background = Color(0xFF0F1310), onBackground = Color(0xFFE0E4DF), surface = Color(0xFF0F1310), onSurface = Color(0xFFE0E4DF),
    surfaceVariant = Color(0xFF404943), onSurfaceVariant = Color(0xFFB4BEB6), outline = Color(0xFF8A938C), outlineVariant = Color(0xFF3A433D),
    surfaceContainerLowest = Color(0xFF1C211D), surfaceContainerLow = Color(0xFF191E1A), surfaceContainer = Color(0xFF181D19),
    surfaceContainerHigh = Color(0xFF252B26), surfaceContainerHighest = Color(0xFF313731), surfaceTint = Color(0xFF6FD69A),
)

/** The colors that mean something besides Material's own. */
@Immutable
class Meaning(val good: Color, val warning: Color, val water: Color, val tile: Color)

private val lightMeaning = Meaning(good = Color(0xFF1E7F4B), warning = Color(0xFFAD5300), water = Color(0xFF00798C), tile = Color.White)
private val darkMeaning = Meaning(good = Color(0xFF6FD69A), warning = Color(0xFFFFB077), water = Color(0xFF5CD0E3), tile = Color(0xFF1C211D))

val LocalMeaning = staticCompositionLocalOf { lightMeaning }

@Composable
fun NomdTheme(content: @Composable () -> Unit) {
    val isDark = isSystemInDarkTheme()
    val colors = if (isDark) dark else light
    // the activity stays when the system turns dark or light: its bars' icons follow
    val window = LocalActivity.current?.window
    if (window != null) SideEffect {
        WindowCompat.getInsetsController(window, window.decorView).run {
            isAppearanceLightStatusBars = !isDark
            isAppearanceLightNavigationBars = !isDark
        }
    }
    MaterialTheme(colors) {
        CompositionLocalProvider(LocalMeaning provides if (isDark) darkMeaning else lightMeaning, LocalContentColor provides colors.onBackground, content = content)
    }
}
