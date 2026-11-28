package dev.cellularmonitor.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import java.util.Locale

/** Colours outside the Material scheme: panels, hairlines and the five signal grades. */
@Immutable
internal class Palette(
    val panel: Color,
    val hairline: Color,
    val track: Color,
    /** From very weak (0) to excellent (4). */
    val grades: List<Color>,
)

private val lightPalette = Palette(
    panel = Color.White,
    hairline = Color(0x1f0e1a17),
    track = Color(0x140e1a17),
    grades = listOf(0xffc8372d, 0xffc4640a, 0xff9a7400, 0xff2b8746, 0xff1e6fc2).map { Color(it) },
)

private val darkPalette = Palette(
    panel = Color(0xff151c1a),
    hairline = Color(0x24dde4e1),
    track = Color(0x1fdde4e1),
    grades = listOf(0xffff8b80, 0xffffaf68, 0xffe9c85c, 0xff7ed994, 0xff8bc3ff).map { Color(it) },
)

private val lightScheme = lightColorScheme(
    primary = Color(0xff006b60), onPrimary = Color.White,
    primaryContainer = Color(0xffa0f2e1), onPrimaryContainer = Color(0xff00201c),
    secondary = Color(0xff4a635e), onSecondary = Color.White,
    secondaryContainer = Color(0xffcde8e1), onSecondaryContainer = Color(0xff06201b),
    tertiary = Color(0xff456179), onTertiary = Color.White,
    tertiaryContainer = Color(0xffcce5ff), onTertiaryContainer = Color(0xff001e31),
    background = Color(0xfff2f5f4), onBackground = Color(0xff161d1b),
    surface = Color(0xfff2f5f4), onSurface = Color(0xff161d1b),
    surfaceVariant = Color(0xffdae5e1), onSurfaceVariant = Color(0xff59625f),
    surfaceContainerLowest = Color.White, surfaceContainerLow = Color(0xffecf1ef),
    surfaceContainer = Color(0xffe6ecea), surfaceContainerHigh = Color(0xffe0e6e4),
    surfaceContainerHighest = Color(0xffdae1de),
    outline = Color(0xff6f7976), outlineVariant = Color(0xffbec9c5),
    error = Color(0xffba1a1a), onError = Color.White,
    errorContainer = Color(0xffffdad6), onErrorContainer = Color(0xff410002),
)

private val darkScheme = darkColorScheme(
    primary = Color(0xff84d6c5), onPrimary = Color(0xff003731),
    primaryContainer = Color(0xff005048), onPrimaryContainer = Color(0xffa0f2e1),
    secondary = Color(0xffb1ccc5), onSecondary = Color(0xff1c3530),
    secondaryContainer = Color(0xff2b403c), onSecondaryContainer = Color(0xffcde8e1),
    tertiary = Color(0xffadcae5), onTertiary = Color(0xff153349),
    tertiaryContainer = Color(0xff2d4960), onTertiaryContainer = Color(0xffcce5ff),
    background = Color(0xff0b1110), onBackground = Color(0xffdde4e1),
    surface = Color(0xff0b1110), onSurface = Color(0xffdde4e1),
    surfaceVariant = Color(0xff3f4946), onSurfaceVariant = Color(0xffa3adaa),
    surfaceContainerLowest = Color(0xff070c0b), surfaceContainerLow = Color(0xff121917),
    surfaceContainer = Color(0xff171e1c), surfaceContainerHigh = Color(0xff212826),
    surfaceContainerHighest = Color(0xff2c3331),
    outline = Color(0xff899390), outlineVariant = Color(0xff3f4946),
    error = Color(0xffffb4ab), onError = Color(0xff690005),
    errorContainer = Color(0xff4f1a16), onErrorContainer = Color(0xffffdad6),
)

private val base = Typography()
private val typography = base.copy(
    headlineSmall = base.headlineSmall.copy(fontWeight = FontWeight.SemiBold),
    titleLarge = base.titleLarge.copy(fontWeight = FontWeight.Medium),
    titleMedium = base.titleMedium.copy(fontWeight = FontWeight.Medium),
)

private val LocalPalette = staticCompositionLocalOf { lightPalette }

internal object AppTheme {
    val palette: Palette
        @Composable @ReadOnlyComposable get() = LocalPalette.current
}

@Composable
internal fun AppTheme(dark: Boolean, content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalPalette provides if (dark) darkPalette else lightPalette) {
        MaterialTheme(
            colorScheme = if (dark) darkScheme else lightScheme,
            typography = typography,
            content = content
        )
    }
}

/** Fixed-width digits, so live readings do not shift sideways as they update. */
internal fun TextStyle.tabular() = merge(TextStyle(fontFeatureSettings = "tnum"))

internal val HeroNumber = TextStyle(
    fontSize = 60.sp, lineHeight = 64.sp, fontWeight = FontWeight.Light,
    letterSpacing = (-1.5).sp, fontFeatureSettings = "tnum"
)

/** Signal readings with a typographic minus, or an em dash when there is no reading. */
internal fun formatSignal(value: Double?, decimals: Int = 1): String =
    value?.takeIf { it.isFinite() }
        ?.let { String.format(Locale.ROOT, "%.${decimals}f", it).replace('-', '−') }
        ?: "—"

internal fun radioTitle(radio: String) = when (radio) {
    "NR" -> "5G NR"
    "LTE" -> "4G LTE"
    else -> radio
}
