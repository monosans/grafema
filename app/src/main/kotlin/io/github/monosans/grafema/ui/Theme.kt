package io.github.monosans.grafema.ui

import android.os.Build
import androidx.annotation.ChecksSdkIntAtLeast
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import io.github.monosans.grafema.data.Palette
import io.github.monosans.grafema.data.Preferences
import io.github.monosans.grafema.data.Theme
import io.github.monosans.grafema.data.Tones
import io.github.monosans.grafema.data.primaryTones
import io.github.monosans.grafema.data.secondaryTones

/** Android has taken colors from the wallpaper since 12. */
@get:ChecksSdkIntAtLeast(api = Build.VERSION_CODES.S)
val hasWallpaperColors get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

@Composable
@ReadOnlyComposable
fun isDark(theme: Theme): Boolean = when (theme) {
    Theme.SYSTEM -> isSystemInDarkTheme()
    Theme.LIGHT -> false
    Theme.DARK -> true
}

@Composable
fun GrafemaTheme(preferences: Preferences, content: @Composable () -> Unit) {
    val context = LocalContext.current
    val dark = isDark(preferences.theme)
    val colors =
        when {
            preferences.palette == Palette.NEUTRAL -> if (dark) DarkGrays else LightGrays

            preferences.palette == Palette.OWN || !hasWallpaperColors ->
                remember(preferences.hue, dark) { colorsOf(preferences.hue, dark) }

            dark -> dynamicDarkColorScheme(context)

            else -> dynamicLightColorScheme(context)
        }
    MaterialTheme(if (dark && preferences.black) colors.onBlack() else colors, content = content)
}

/** The tones that Android's own home screen takes. */
val ColorScheme.notificationDot: Color
    get() = if (surface.luminance() < 0.5f) tertiaryFixed else tertiaryFixedDim

private fun ColorScheme.onBlack(): ColorScheme = copy(
    background = Color.Black,
    surface = Color.Black,
    surfaceBright = Color(0xFF1C1C1F),
    surfaceDim = Color.Black,
    surfaceContainerLowest = Color.Black,
    surfaceContainerLow = Color(0xFF0C0C0E),
    surfaceContainer = Color.Black,
    surfaceContainerHigh = Color(0xFF17171A),
    surfaceContainerHighest = Color(0xFF1E1E22)
)

/** The roles get the tones that Material 3 gives them. */
private fun colorsOf(hue: Int, dark: Boolean): ColorScheme {
    val primary = primaryTones(hue)
    val secondary = secondaryTones(hue)
    val tertiary = Tones(hue + 55, 0.07f)
    val neutral = Tones(hue, 0.016f)
    val variant = Tones(hue, 0.025f)

    fun Tones.at(light: Int, night: Int) = this[if (dark) night else light]
    val base = if (dark) darkColorScheme() else lightColorScheme()
    return base.copy(
        primary = primary.at(40, 80),
        onPrimary = primary.at(100, 20),
        primaryContainer = primary.at(90, 30),
        onPrimaryContainer = primary.at(30, 90),
        inversePrimary = primary.at(80, 40),
        secondary = secondary.at(40, 80),
        onSecondary = secondary.at(100, 20),
        secondaryContainer = secondary.at(90, 30),
        onSecondaryContainer = secondary.at(30, 90),
        tertiary = tertiary.at(40, 80),
        onTertiary = tertiary.at(100, 20),
        tertiaryContainer = tertiary.at(90, 30),
        onTertiaryContainer = tertiary.at(30, 90),
        tertiaryFixed = tertiary[90],
        tertiaryFixedDim = tertiary[80],
        background = neutral.at(98, 6),
        onBackground = neutral.at(10, 90),
        surface = neutral.at(98, 6),
        onSurface = neutral.at(10, 90),
        surfaceVariant = variant.at(90, 30),
        onSurfaceVariant = variant.at(30, 80),
        surfaceTint = primary.at(40, 80),
        inverseSurface = neutral.at(20, 90),
        inverseOnSurface = neutral.at(95, 20),
        outline = variant.at(50, 60),
        outlineVariant = variant.at(80, 30),
        surfaceBright = neutral.at(98, 24),
        surfaceDim = neutral.at(87, 6),
        surfaceContainer = neutral.at(94, 12),
        surfaceContainerHigh = neutral.at(92, 17),
        surfaceContainerHighest = neutral.at(90, 22),
        surfaceContainerLow = neutral.at(96, 10),
        surfaceContainerLowest = neutral.at(100, 4)
    )
}

private val LightGrays =
    lightColorScheme(
        primary = Color(0xFF303030),
        onPrimary = Color(0xFFFFFFFF),
        primaryContainer = Color(0xFFDADADA),
        onPrimaryContainer = Color(0xFF1B1B1B),
        inversePrimary = Color(0xFFC6C6C6),
        secondary = Color(0xFF5E5E5E),
        onSecondary = Color(0xFFFFFFFF),
        secondaryContainer = Color(0xFFE2E2E2),
        onSecondaryContainer = Color(0xFF303030),
        tertiary = Color(0xFF474747),
        onTertiary = Color(0xFFFFFFFF),
        tertiaryContainer = Color(0xFFDADADA),
        onTertiaryContainer = Color(0xFF303030),
        tertiaryFixed = Color(0xFFE2E2E2),
        tertiaryFixedDim = Color(0xFFC6C6C6),
        background = Color(0xFFF9F9F9),
        onBackground = Color(0xFF1B1B1B),
        surface = Color(0xFFF9F9F9),
        onSurface = Color(0xFF1B1B1B),
        surfaceVariant = Color(0xFFE2E2E2),
        onSurfaceVariant = Color(0xFF474747),
        surfaceTint = Color(0xFF303030),
        inverseSurface = Color(0xFF303030),
        inverseOnSurface = Color(0xFFF1F1F1),
        outline = Color(0xFF777777),
        outlineVariant = Color(0xFFC6C6C6),
        surfaceBright = Color(0xFFF9F9F9),
        surfaceDim = Color(0xFFDADADA),
        surfaceContainer = Color(0xFFEEEEEE),
        surfaceContainerHigh = Color(0xFFE8E8E8),
        surfaceContainerHighest = Color(0xFFE2E2E2),
        surfaceContainerLow = Color(0xFFF3F3F3),
        surfaceContainerLowest = Color(0xFFFFFFFF)
    )

private val DarkGrays =
    darkColorScheme(
        primary = Color(0xFFE2E2E2),
        onPrimary = Color(0xFF1B1B1B),
        primaryContainer = Color(0xFF474747),
        onPrimaryContainer = Color(0xFFE2E2E2),
        inversePrimary = Color(0xFF5E5E5E),
        secondary = Color(0xFFC6C6C6),
        onSecondary = Color(0xFF303030),
        secondaryContainer = Color(0xFF474747),
        onSecondaryContainer = Color(0xFFE2E2E2),
        tertiary = Color(0xFFDADADA),
        onTertiary = Color(0xFF1B1B1B),
        tertiaryContainer = Color(0xFF474747),
        onTertiaryContainer = Color(0xFFE2E2E2),
        tertiaryFixed = Color(0xFFE2E2E2),
        tertiaryFixedDim = Color(0xFFC6C6C6),
        background = Color(0xFF131313),
        onBackground = Color(0xFFE2E2E2),
        surface = Color(0xFF131313),
        onSurface = Color(0xFFE2E2E2),
        surfaceVariant = Color(0xFF474747),
        onSurfaceVariant = Color(0xFFC6C6C6),
        surfaceTint = Color(0xFFE2E2E2),
        inverseSurface = Color(0xFFE2E2E2),
        inverseOnSurface = Color(0xFF303030),
        outline = Color(0xFF919191),
        outlineVariant = Color(0xFF474747),
        surfaceBright = Color(0xFF393939),
        surfaceDim = Color(0xFF131313),
        surfaceContainer = Color(0xFF1F1F1F),
        surfaceContainerHigh = Color(0xFF2A2A2A),
        surfaceContainerHighest = Color(0xFF353535),
        surfaceContainerLow = Color(0xFF1B1B1B),
        surfaceContainerLowest = Color(0xFF0E0E0E)
    )
