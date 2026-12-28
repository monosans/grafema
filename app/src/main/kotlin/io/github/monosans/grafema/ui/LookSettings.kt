package io.github.monosans.grafema.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import io.github.monosans.grafema.R
import io.github.monosans.grafema.data.Catalog
import io.github.monosans.grafema.data.LOGO_HUE
import io.github.monosans.grafema.data.Launcher
import io.github.monosans.grafema.data.Palette
import io.github.monosans.grafema.data.Preferences
import io.github.monosans.grafema.data.Theme
import io.github.monosans.grafema.data.primaryTones

@Composable
fun LookSettings(
    catalog: Catalog,
    launcher: Launcher,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val preferences = catalog.preferences
    val previewState = rememberPreviewState(preferences)
    // The page shows the color under the finger before it is chosen.
    val hue = rememberSliderState(preferences.hue, HUES)
    GrafemaTheme(preferences.copy(hue = hue.number)) {
        Page(
            title = stringResource(R.string.look),
            onBack = onBack,
            modifier = modifier,
            preview = {
                ScreenPreview(preferences, previewState) {
                    ListMiniature(catalog, launcher, it)
                }
            },
            previewState = previewState,
            onResize = launcher::setPreviewSize
        ) {
            Header(stringResource(R.string.theme))
            Segments(
                listOf(
                    Theme.SYSTEM to stringResource(R.string.as_in_system),
                    Theme.LIGHT to stringResource(R.string.theme_light),
                    Theme.DARK to stringResource(R.string.theme_dark)
                ),
                preferences.theme,
                launcher::setTheme
            )
            Colors(preferences, launcher, hue)
        }
    }
}

@Composable
private fun ColumnScope.Colors(preferences: Preferences, launcher: Launcher, hue: SliderState) {
    Header(stringResource(R.string.colors))
    val palettes =
        buildList {
            if (hasWallpaperColors) {
                add(Palette.WALLPAPER to stringResource(R.string.wallpaper_colors))
            }
            add(Palette.OWN to stringResource(R.string.own_colors))
            add(Palette.NEUTRAL to stringResource(R.string.no_colors))
        }
    val palette = preferences.palette.takeIf { it != Palette.WALLPAPER || hasWallpaperColors }
    Choices(palettes, palette ?: Palette.OWN, launcher::setPalette)
    if (palette == null || palette == Palette.OWN) {
        HueSlider(hue, isDark(preferences.theme), launcher::setHue)
    }
    Toggle(
        title = stringResource(R.string.black),
        summary = stringResource(R.string.black_summary),
        checked = preferences.black,
        onChange = launcher::setBlack,
        modifier = Modifier.padding(top = 8.dp)
    )
}

@Composable
private fun HueSlider(state: SliderState, dark: Boolean, onChoose: (Int) -> Unit) {
    val tone = if (dark) 80 else 40
    val isLtr = LocalLayoutDirection.current == LayoutDirection.Ltr
    val rainbow =
        remember(tone, isLtr) {
            val colors = (HUES step 15).map { primaryTones(it)[tone] }
            Brush.horizontalGradient(if (isLtr) colors else colors.reversed())
        }
    val description = stringResource(R.string.own_colors)
    val focus = LocalFocusManager.current
    Row(
        Modifier.padding(16.dp, 8.dp),
        Arrangement.spacedBy(16.dp),
        Alignment.CenterVertically
    ) {
        Slider(
            state = state,
            onValueChange = {
                focus.clearFocus()
                state.value = it
            },
            modifier =
                Modifier.weight(1f).semantics {
                    contentDescription = description
                    stateDescription = "${state.number}°"
                },
            onValueChangeFinished = { onChoose(state.number) },
            thumb = {
                Spacer(
                    Modifier
                        .size(32.dp)
                        .background(MaterialTheme.colorScheme.onSurface, CircleShape)
                        .padding(3.dp)
                        .background(primaryTones(state.number)[tone], CircleShape)
                )
            },
            track = {
                Spacer(Modifier.fillMaxWidth().height(16.dp).background(rainbow, CircleShape))
            }
        )
        NumberField(
            title = description,
            value = state.number,
            range = HUES,
            unit = "°",
            onChoose = onChoose
        )
    }
    Marks(
        listOf(Mark(LOGO_HUE, stringResource(R.string.app_name))),
        state.number,
        onChoose,
        Modifier.padding(horizontal = 16.dp)
    )
}

private val HUES = 0..360
