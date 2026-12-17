package app.zemon.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance

val AccentPresets = listOf(
    0xFF8B5CF6.toInt(), // violet
    0xFFEF4444.toInt(), // red
    0xFFF97316.toInt(), // orange
    0xFFEAB308.toInt(), // yellow
    0xFF22C55E.toInt(), // green
    0xFF14B8A6.toInt(), // teal
    0xFF3B82F6.toInt(), // blue
    0xFFEC4899.toInt(), // pink
)

@Composable
fun ZemonTheme(accent: Int, amoled: Boolean, lang: String, content: @Composable () -> Unit) {
    val primary = Color(accent)
    val onPrimary = if (primary.luminance() > 0.5f) Color.Black else Color.White
    val bg = if (amoled) Color.Black else Color(0xFF0E0E13)
    val surface = if (amoled) Color(0xFF0A0A0A) else Color(0xFF16161D)
    val surfaceHigh = if (amoled) Color(0xFF151515) else Color(0xFF1F1F29)
    val scheme = darkColorScheme(
        primary = primary,
        onPrimary = onPrimary,
        primaryContainer = primary.copy(alpha = 0.25f),
        onPrimaryContainer = Color.White,
        secondary = primary,
        onSecondary = onPrimary,
        secondaryContainer = primary.copy(alpha = 0.22f),
        onSecondaryContainer = Color.White,
        background = bg,
        onBackground = Color(0xFFEDEDF2),
        surface = surface,
        onSurface = Color(0xFFEDEDF2),
        surfaceVariant = surfaceHigh,
        onSurfaceVariant = Color(0xFFB5B5C3),
        surfaceContainer = surface,
        surfaceContainerHigh = surfaceHigh,
        surfaceContainerHighest = surfaceHigh,
        outlineVariant = Color(0x22FFFFFF),
    )
    androidx.compose.runtime.CompositionLocalProvider(
        LocalLang provides lang,
        androidx.compose.ui.platform.LocalLayoutDirection provides
            if (lang == "ar") androidx.compose.ui.unit.LayoutDirection.Rtl else androidx.compose.ui.unit.LayoutDirection.Ltr,
    ) {
        MaterialTheme(colorScheme = scheme, content = content)
    }
}
