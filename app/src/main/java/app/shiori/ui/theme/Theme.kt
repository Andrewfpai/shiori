package app.shiori.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import app.shiori.R

val Literata = FontFamily(
    Font(R.font.literata, FontWeight.Normal),
    Font(R.font.literata, FontWeight.Medium),
    Font(R.font.literata, FontWeight.SemiBold),
    Font(R.font.literata, FontWeight.Bold),
    Font(R.font.literata_italic, FontWeight.Normal, FontStyle.Italic),
)

val ZenKaku = FontFamily(
    Font(R.font.zen_kaku_regular, FontWeight.Normal),
    Font(R.font.zen_kaku_medium, FontWeight.Medium),
    Font(R.font.zen_kaku_bold, FontWeight.Bold),
)

/** Book cover tones: indigo, matcha, gold, wisteria, clay. Used for covers and folder colors. */
val Tones = listOf(
    Color(0xFF33465E), Color(0xFF56653F), Color(0xFF8E6A23), Color(0xFF5F5278), Color(0xFF7A4A3A),
)
val ToneNames = listOf("Indigo", "Green", "Gold", "Wisteria", "Clay")
val CoverInk = Color(0xFFF4F1EA)
val Ribbon = Color(0xFFA3262F)
val HighlightNames = listOf("Yellow", "Green", "Blue", "Pink")

@Immutable
data class ShioriColors(
    val isDark: Boolean,
    val bg: Color,
    val ink: Color,
    val muted: Color,
    val faint: Color,
    val track: Color,
    val hairline: Color,
    val progressTrack: Color,
    val shelf: Color,
    val shelfShine: Color,
    val pill: Color,
    val pillSelected: Color,
    val pillInactive: Color,
    val onPill: Color,
    val pageCover: Color,
    val pageCoverLine: Color,
    val sheet: Color,
    val field: Color,
    val highlights: List<Color>,
)

val LightColors = ShioriColors(
    isDark = false,
    bg = Color(0xFFF1F0EC), ink = Color(0xFF1E1E1C), muted = Color(0xFF5F5E59), faint = Color(0xFF8A8881),
    track = Color(0xFFE3E1DB), hairline = Color(0xFFDEDCD5), progressTrack = Color(0xFFD8D6CF),
    shelf = Color(0xFFDCD9D1), shelfShine = Color(0x99FFFFFF),
    pill = Color(0xFF1E1E1C), pillSelected = Color(0xFFF1F0EC), pillInactive = Color(0xFFD9D7D0), onPill = Color(0xFFFFFFFF),
    pageCover = Color(0xFFFFFFFF), pageCoverLine = Color(0xFFDEDDD8),
    sheet = Color(0xFFF8F7F4), field = Color(0xFFFFFFFF),
    highlights = listOf(Color(0xFFF2DC8E), Color(0xFFD3E2B4), Color(0xFFCCDDEA), Color(0xFFF1CEC6)),
)

val DarkColors = ShioriColors(
    isDark = true,
    bg = Color(0xFF171715), ink = Color(0xFFECEAE4), muted = Color(0xFFA3A19A), faint = Color(0xFF7C7A74),
    track = Color(0xFF262522), hairline = Color(0xFF2E2D2A), progressTrack = Color(0xFF3A3935),
    shelf = Color(0xFF2A2926), shelfShine = Color(0x0DFFFFFF),
    pill = Color(0xFFECEAE4), pillSelected = Color(0xFF171715), pillInactive = Color(0xFF5A5853), onPill = Color(0xFF171715),
    pageCover = Color(0xFF2A2926), pageCoverLine = Color(0xFF3E3D39),
    sheet = Color(0xFF201F1D), field = Color(0xFF242320),
    highlights = listOf(Color(0xFF5A4A1C), Color(0xFF3E4A2A), Color(0xFF2E4050), Color(0xFF5A3530)),
)

val LocalColors = staticCompositionLocalOf { LightColors }

/** The reader's own page colors, separate from the app's light or dark mode. */
@Immutable
data class ReaderTheme(
    val id: String,
    val label: String,
    val bg: Color,
    val ink: Color,
    val muted: Color,
    val sheet: Color,
    val pillBg: Color,
    val pillFg: Color,
    val select: Color,
    val highlights: List<Color>,
)

val ReaderThemes = listOf(
    ReaderTheme(
        "warm", "Warm", Color(0xFFF4ECD8), Color(0xFF3A3024), Color(0xFF74644F), Color(0xFFEADFC4),
        Color(0xFF3A3024), Color(0xFFF4ECD8), Color(0xFFD9C6A0),
        listOf(Color(0xFFEDD58C), Color(0xFFCFDCAE), Color(0xFFC6D7E4), Color(0xFFEEC4BC)),
    ),
    ReaderTheme(
        "paper", "Paper", Color(0xFFFAF9F5), Color(0xFF26251F), Color(0xFF6A6862), Color(0xFFEEECE6),
        Color(0xFF26251F), Color(0xFFFAF9F5), Color(0xFFD5DDE8),
        listOf(Color(0xFFF6E39A), Color(0xFFD6E6B8), Color(0xFFCDE0EE), Color(0xFFF3CFC8)),
    ),
    ReaderTheme(
        "night", "Night", Color(0xFF1C1814), Color(0xFFCBBDA4), Color(0xFF94866F), Color(0xFF2B241C),
        Color(0xFFCBBDA4), Color(0xFF1C1814), Color(0xFF4A3E2E),
        listOf(Color(0xFF5A4A1C), Color(0xFF3E4A2A), Color(0xFF2E4050), Color(0xFF5A3530)),
    ),
)

fun readerTheme(id: String): ReaderTheme = ReaderThemes.firstOrNull { it.id == id } ?: ReaderThemes[0]

@Composable
fun isDarkFor(mode: String): Boolean = when (mode) {
    "light" -> false
    "dark" -> true
    else -> isSystemInDarkTheme()
}

@Composable
fun ShioriTheme(dark: Boolean, content: @Composable () -> Unit) {
    val c = if (dark) DarkColors else LightColors
    val scheme = if (dark) {
        darkColorScheme(
            primary = c.ink, onPrimary = c.bg, secondary = c.muted, onSecondary = c.bg,
            background = c.bg, onBackground = c.ink, surface = c.sheet, onSurface = c.ink,
            surfaceVariant = c.track, onSurfaceVariant = c.muted, outline = c.progressTrack,
            surfaceContainerHigh = c.sheet, surfaceContainerHighest = c.field, error = Color(0xFFE39A92),
        )
    } else {
        lightColorScheme(
            primary = c.ink, onPrimary = c.bg, secondary = c.muted, onSecondary = c.bg,
            background = c.bg, onBackground = c.ink, surface = c.sheet, onSurface = c.ink,
            surfaceVariant = c.track, onSurfaceVariant = c.muted, outline = Color(0xFFCFCDC6),
            surfaceContainerHigh = c.sheet, surfaceContainerHighest = c.field, error = Color(0xFFA3262F),
        )
    }
    val base = Typography()
    fun TextStyle.zen() = copy(fontFamily = ZenKaku)
    val type = Typography(
        displayLarge = base.displayLarge.copy(fontFamily = Literata),
        displayMedium = base.displayMedium.copy(fontFamily = Literata),
        displaySmall = base.displaySmall.copy(fontFamily = Literata),
        headlineLarge = base.headlineLarge.copy(fontFamily = Literata),
        headlineMedium = base.headlineMedium.copy(fontFamily = Literata),
        headlineSmall = base.headlineSmall.copy(fontFamily = Literata, fontWeight = FontWeight.SemiBold),
        titleLarge = base.titleLarge.copy(fontFamily = Literata, fontWeight = FontWeight.SemiBold),
        titleMedium = base.titleMedium.zen(),
        titleSmall = base.titleSmall.zen(),
        bodyLarge = base.bodyLarge.zen(),
        bodyMedium = base.bodyMedium.zen(),
        bodySmall = base.bodySmall.zen(),
        labelLarge = base.labelLarge.zen(),
        labelMedium = base.labelMedium.zen(),
        labelSmall = base.labelSmall.zen(),
    )
    CompositionLocalProvider(LocalColors provides c) {
        MaterialTheme(colorScheme = scheme, typography = type, content = content)
    }
}
