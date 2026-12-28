package io.github.monosans.grafema.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import io.github.monosans.grafema.R
import io.github.monosans.grafema.data.ClockWeight
import io.github.monosans.grafema.data.LOCK_SCREEN_CLOCK
import io.github.monosans.grafema.data.Launcher
import io.github.monosans.grafema.data.Preferences
import io.github.monosans.grafema.data.clockSizesOn
import io.github.monosans.grafema.data.isTablet
import io.github.monosans.grafema.data.suitedClockSize

/** The clock, which stays in sight, and the place it shares with the widgets. */
@Composable
fun ClockSettings(
    preferences: Preferences,
    launcher: Launcher,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val clock = preferences.clock
    val place = homeLayout(preferences).top
    val isTablet = LocalConfiguration.current.isTablet
    val all = clockSizesOn(isTablet)
    val room = digitRoom(clockWidth(preferences))
    val sizes = if (room < all.last) minOf(all.first, room / 2)..room else all
    val suited = suitedClockSize(isTablet).coerceIn(sizes)
    val size = rememberSliderState(clock.digits?.coerceIn(sizes) ?: suited, sizes)
    val preview =
        @Composable { _: ColumnScope ->
            Box(contentAlignment = Alignment.Center) {
                val alignment = rememberGlidingAlignment(place)
                val fill = Modifier.fillMaxWidth().wrapContentWidth(alignment)
                val color = MaterialTheme.colorScheme.onSurface
                // As high as it can get, or the slider would move away from the finger.
                HomeClock(
                    clock.copy(digits = sizes.last),
                    color,
                    fill.alpha(0f).clearAndSetSemantics {}
                )
                HomeClock(clock.copy(digits = size.number), color, fill, alignment)
            }
        }
    Page(
        title = stringResource(R.string.clock),
        onBack = onBack,
        modifier = modifier,
        preview = preview.takeIf { clock.time || clock.date }
    ) {
        Toggle(
            title = stringResource(R.string.show_time),
            checked = clock.time,
            onChange = { launcher.setClock { copy(time = it) } },
            shapes = ListItemDefaults.segmentedShapes(0, 2)
        )
        Toggle(
            title = stringResource(R.string.show_date),
            checked = clock.date,
            onChange = { launcher.setClock { copy(date = it) } },
            shapes = ListItemDefaults.segmentedShapes(1, 2)
        )
        if (clock.time) {
            NumberSlider(
                title = stringResource(R.string.digit_size),
                state = size,
                range = sizes,
                onChoose = { chosen ->
                    launcher.setClock {
                        copy(
                            digits = chosen.takeIf {
                                it !=
                                    suited
                            }
                        )
                    }
                },
                modifier = Modifier.padding(top = 8.dp),
                unit = " sp",
                marks =
                    listOfNotNull(
                        Mark(64, stringResource(R.string.mark_clock_app)),
                        Mark(LOCK_SCREEN_CLOCK, stringResource(R.string.mark_lock_screen)),
                        Mark(suited, stringResource(R.string.recommended))
                            .takeIf { it.value != LOCK_SCREEN_CLOCK }
                    ).filter { it.value in sizes },
                notes = {
                    if (sizes.last < all.last && size.number == sizes.last) {
                        SliderNote(stringResource(R.string.clock_limit))
                    }
                }
            )
        }
        if (clock.time || clock.date) {
            val weights =
                listOf(
                    ClockWeight.LIGHT to stringResource(R.string.weight_light),
                    ClockWeight.MEDIUM to stringResource(R.string.weight_medium),
                    ClockWeight.BOLD to stringResource(R.string.weight_bold)
                )
            Segments(weights, clock.weight, { launcher.setClock { copy(weight = it) } })
        }
        PlaceChoices(stringResource(R.string.place_top), place, launcher::setTopPlace)
    }
}
