package com.alphaved.dailymicrojournal.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.LocalRippleConfiguration
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import com.alphaved.dailymicrojournal.data.ColorTheme

/** Accent shades that Material's colour scheme has no slot for. [deep] is dark in light and dark mode alike. */
class ThemeShades(val line: Color, val deep: Color)

val LocalThemeShades = staticCompositionLocalOf { ThemeShades(AccentLine, DeepMoss) }

/** A theme's little picture in the picker, in its light colours whatever the app is showing. */
class ThemeSample(val panel: Color, val bar: Color, val title: Color, val text: Color)

val ColorTheme.sample: ThemeSample
    get() = when (this) {
        ColorTheme.WARM_CREAM -> ThemeSample(Color(0xFFF7F4ED), Color(0xFF9FB097), Color(0xFF32312C), Color(0xFFADA090))
        ColorTheme.SOFT_SAGE -> ThemeSample(Color(0xFFE1F5D7), Color(0xFF42513C), Color(0xFF232E20), Color(0xFF9FB097))
        ColorTheme.BLUSH_PINK -> ThemeSample(Color(0xFFFEEBE7), Color(0xFFD7B2AD), Color(0xFF392624), Color(0xFFD7B2AD))
        ColorTheme.LAVENDER -> ThemeSample(Color(0xFFF4EBFE), Color(0xFFC1B7D3), Color(0xFF2D2838), Color(0xFFC1B7D3))
    }

private class Look(val light: ColorScheme, val dark: ColorScheme, val shades: ThemeShades)

private fun light(
    primary: Color,
    soft: Color,
    deep: Color,
    text: Color,
    page: Color,
    linen: Color,
    edge: Color,
) = lightColorScheme(
    primary = primary, onPrimary = White,
    primaryContainer = soft, onPrimaryContainer = deep,
    secondary = primary, onSecondary = White, tertiary = primary,
    secondaryContainer = soft, onSecondaryContainer = deep,
    background = page, onBackground = text,
    surface = page, onSurface = text,
    surfaceVariant = linen, onSurfaceVariant = Stone,
    surfaceContainerLowest = White, surfaceContainerLow = White,
    surfaceContainer = linen, surfaceContainerHigh = linen, surfaceContainerHighest = linen,
    outline = Pebble, outlineVariant = edge,
    error = Brick, onError = White,
)

private fun dark(
    primary: Color,
    onPrimary: Color,
    soft: Color,
    page: Color,
    card: Color,
    high: Color,
    edge: Color,
) = darkColorScheme(
    primary = primary, onPrimary = onPrimary,
    primaryContainer = soft, onPrimaryContainer = Snow,
    secondary = primary, onSecondary = onPrimary, tertiary = primary,
    secondaryContainer = soft, onSecondaryContainer = Snow,
    background = page, onBackground = Snow,
    surface = page, onSurface = Snow,
    surfaceVariant = high, onSurfaceVariant = SnowDim,
    surfaceContainerLowest = card, surfaceContainerLow = card,
    surfaceContainer = card, surfaceContainerHigh = high, surfaceContainerHighest = high,
    outline = SnowDim, outlineVariant = edge,
    error = Coral, onError = Night,
)

private val Looks = mapOf(
    ColorTheme.WARM_CREAM to Look(
        light(Olive, SageMist, DeepMoss, Ink, Cream, Linen, Sand),
        dark(PaleSage, DeepMoss, DeepSage, Night, NightCard, NightHigh, NightLine),
        ThemeShades(AccentLine, DeepMoss),
    ),
    ColorTheme.SOFT_SAGE to Look(
        light(
            Color(0xFF42513C), Color(0xFFE1F5D7), Color(0xFF232E20), Color(0xFF232E20),
            Color(0xFFF3F9EF), Color(0xFFEBF4E6), Color(0xFFDFEBD8),
        ),
        dark(
            Color(0xFFB9D6AC), Color(0xFF1C2B17), Color(0xFF2C3D26),
            Color(0xFF10140F), Color(0xFF1A2117), Color(0xFF242D20), Color(0xFF313D2C),
        ),
        ThemeShades(Color(0xFF9FB097), Color(0xFF232E20)),
    ),
    ColorTheme.BLUSH_PINK to Look(
        light(
            // Deeper than the sample's pink, so that white text reads on it.
            Color(0xFF8C5852), Color(0xFFFEEBE7), Color(0xFF392624), Color(0xFF392624),
            Color(0xFFFEF6F4), Color(0xFFFAEEEB), Color(0xFFF3E2DF),
        ),
        dark(
            Color(0xFFE8BAB4), Color(0xFF45241F), Color(0xFF49302D),
            Color(0xFF161111), Color(0xFF211A19), Color(0xFF2D2322), Color(0xFF3D302E),
        ),
        ThemeShades(Color(0xFFD7B2AD), Color(0xFF392624)),
    ),
    ColorTheme.LAVENDER to Look(
        light(
            Color(0xFF625580), Color(0xFFF4EBFE), Color(0xFF2D2838), Color(0xFF2D2838),
            Color(0xFFFAF7FE), Color(0xFFF3EFF9), Color(0xFFE9E3F2),
        ),
        dark(
            Color(0xFFC9BCE6), Color(0xFF2F2647), Color(0xFF3A3250),
            Color(0xFF121016), Color(0xFF1C1A23), Color(0xFF27242F), Color(0xFF363240),
        ),
        ThemeShades(Color(0xFFC1B7D3), Color(0xFF2D2838)),
    ),
)

@Composable
fun DailyMicroJournalTheme(darkTheme: Boolean, colorTheme: ColorTheme, content: @Composable () -> Unit) {
    val look = Looks.getValue(colorTheme)
    // No ripple: nothing in the app darkens or shades when it is pressed.
    CompositionLocalProvider(LocalThemeShades provides look.shades, LocalRippleConfiguration provides null) {
        MaterialTheme(colorScheme = if (darkTheme) look.dark else look.light, typography = Typography, content = content)
    }
}
