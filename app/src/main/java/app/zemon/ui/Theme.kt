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

class ThemePreset(
    val id: String, val name: String, val light: Boolean,
    val bg: Long, val surface: Long, val surfaceHigh: Long,
    val text: Long, val textDim: Long, val accent: Int,
)

val ThemePresets = listOf(
    ThemePreset("midnight", "Midnight", false, 0xFF0E0E13, 0xFF16161D, 0xFF1F1F29, 0xFFEDEDF2, 0xFFB5B5C3, 0xFF8B5CF6.toInt()),
    ThemePreset("sakura", "Sakura", false, 0xFF1A0F14, 0xFF26151D, 0xFF331C27, 0xFFFFE9F0, 0xFFD9A9BA, 0xFFFF8FB1.toInt()),
    ThemePreset("desert", "Desert", false, 0xFF18130C, 0xFF231C12, 0xFF30261A, 0xFFF5E9D3, 0xFFC9B48E, 0xFFE0A458.toInt()),
    ThemePreset("snow", "Snow", true, 0xFFF4F7FB, 0xFFFFFFFF, 0xFFE6ECF4, 0xFF161B24, 0xFF5B6678, 0xFF3B82F6.toInt()),
    ThemePreset("forest", "Forest", false, 0xFF0B130F, 0xFF121D17, 0xFF1A2A21, 0xFFE4F2E8, 0xFF9DB8A5, 0xFF4ADE80.toInt()),
    ThemePreset("ocean", "Ocean", false, 0xFF0A1118, 0xFF101B26, 0xFF182A3A, 0xFFE3F0FA, 0xFF9AB6CC, 0xFF38BDF8.toInt()),
    ThemePreset("mocha", "Mocha", false, 0xFF15100E, 0xFF1F1816, 0xFF2B2220, 0xFFF1E6E0, 0xFFC0A99D, 0xFFD2956B.toInt()),
    ThemePreset("lavender", "Lavender", true, 0xFFF7F4FC, 0xFFFFFFFF, 0xFFECE6F7, 0xFF1F1A2B, 0xFF6A5F82, 0xFF8B5CF6.toInt()),
)

fun themeById(id: String) = ThemePresets.firstOrNull { it.id == id } ?: ThemePresets[0]

@Composable
fun ZemonTheme(accent: Int, amoled: Boolean, lang: String, themeId: String = "midnight", fontScale: Float = 1f, content: @Composable () -> Unit) {
    val p = themeById(themeId)
    val primary = Color(accent)
    val onPrimary = if (primary.luminance() > 0.5f) Color.Black else Color.White
    val black = amoled && !p.light
    val bg = if (black) Color.Black else Color(p.bg)
    val surface = if (black) Color(0xFF0A0A0A) else Color(p.surface)
    val surfaceHigh = if (black) Color(0xFF151515) else Color(p.surfaceHigh)
    val text = Color(p.text)
    val dim = Color(p.textDim)
    val onContainer = if (p.light) Color(0xFF111111) else Color.White
    val outline = if (p.light) Color(0x22000000) else Color(0x22FFFFFF)
    val scheme = (if (p.light) androidx.compose.material3.lightColorScheme() else androidx.compose.material3.darkColorScheme()).copy(
        primary = primary,
        onPrimary = onPrimary,
        primaryContainer = primary.copy(alpha = 0.25f),
        onPrimaryContainer = onContainer,
        secondary = primary,
        onSecondary = onPrimary,
        secondaryContainer = primary.copy(alpha = 0.22f),
        onSecondaryContainer = onContainer,
        background = bg,
        onBackground = text,
        surface = surface,
        onSurface = text,
        surfaceVariant = surfaceHigh,
        onSurfaceVariant = dim,
        surfaceContainer = surface,
        surfaceContainerHigh = surfaceHigh,
        surfaceContainerHighest = surfaceHigh,
        outlineVariant = outline,
    )
    val dens = androidx.compose.ui.platform.LocalDensity.current
    androidx.compose.runtime.CompositionLocalProvider(
        androidx.compose.material3.LocalContentColor provides text,
        androidx.compose.ui.platform.LocalDensity provides androidx.compose.ui.unit.Density(dens.density, dens.fontScale * fontScale),
        LocalLang provides lang,
        androidx.compose.ui.platform.LocalLayoutDirection provides
            if (lang == "ar") androidx.compose.ui.unit.LayoutDirection.Rtl else androidx.compose.ui.unit.LayoutDirection.Ltr,
    ) {
        MaterialTheme(colorScheme = scheme, content = content)
    }
}
