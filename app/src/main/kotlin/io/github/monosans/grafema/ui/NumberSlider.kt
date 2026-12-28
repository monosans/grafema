package io.github.monosans.grafema.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animate
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.SliderState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import io.github.monosans.grafema.R
import kotlin.math.roundToInt

/**
 * A value worth pointing out on a slider.
 *
 * @property origin Where people know it from, or null for the recommended value, which gets a star.
 */
class Mark(val value: Int, val origin: String? = null)

/** Follows the finger, and glides to a [value] chosen in another way. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun rememberSliderState(value: Int, range: IntRange): SliderState {
    val state =
        remember(range) {
            SliderState(
                value.toFloat(),
                trackRange = range.first.toFloat()..range.last.toFloat()
            )
        }
    LaunchedEffect(state, value) {
        if (state.number != value) {
            var last = state.value
            animate(last, value.toFloat()) { now, _ ->
                // Any other value is from a finger, which goes first.
                if (state.value == last) {
                    state.value = now
                    last = state.value
                }
            }
        }
    }
    return state
}

@OptIn(ExperimentalMaterial3Api::class)
val SliderState.number: Int get() = value.roundToInt()

/**
 * A slider with its number to type and the [marks] on it.
 *
 * @param state From [rememberSliderState], for a preview of what is under the finger.
 * @param onSlide Gets every value under the finger on the way to the chosen one.
 * @param notes What else the value changes or what limits it, see [SliderNote].
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NumberSlider(
    title: String,
    state: SliderState,
    range: IntRange,
    onChoose: (Int) -> Unit,
    modifier: Modifier = Modifier,
    summary: String? = null,
    unit: String = "%",
    marks: List<Mark> = emptyList(),
    shape: Shape = MaterialTheme.shapes.large,
    interactions: MutableInteractionSource = remember { MutableInteractionSource() },
    enabled: Boolean = true,
    onSlide: (Int) -> Unit = {},
    notes: @Composable ColumnScope.() -> Unit = {}
) {
    val focus = LocalFocusManager.current
    Surface(modifier, shape, MaterialTheme.colorScheme.surfaceBright) {
        Column(Modifier.fillMaxWidth().padding(16.dp, 12.dp)) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text(title)
                    if (summary != null) {
                        Text(
                            summary,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }
                NumberField(
                    title = title,
                    value = state.number,
                    range = range,
                    unit = unit,
                    onChoose = onChoose,
                    // Clear of the letters that show up at the edge.
                    modifier = Modifier.padding(end = 24.dp),
                    enabled = enabled
                )
            }
            val colors = SliderDefaults.colors()
            val star = painterResource(R.drawable.ic_star)
            Slider(
                state = state,
                onValueChange = {
                    focus.clearFocus()
                    state.value = it
                    onSlide(it.roundToInt())
                },
                modifier =
                    Modifier.padding(horizontal = 24.dp).semantics {
                        contentDescription = title
                        stateDescription = "${state.number}$unit"
                    },
                enabled = enabled,
                onValueChangeFinished = { onChoose(state.number) },
                colors = colors,
                interactionSource = interactions,
                track = {
                    SliderDefaults.Track(
                        it,
                        Modifier.drawWithContent {
                            drawContent()
                            for (mark in marks) {
                                val share =
                                    (mark.value - range.first).toFloat() /
                                        (range.last - range.first)
                                val x = if (layoutDirection == LayoutDirection.Ltr) {
                                    size.width * share
                                } else {
                                    size.width * (1 - share)
                                }
                                val color =
                                    if (mark.value <= state.value) {
                                        colors.activeTickColor
                                    } else {
                                        colors.inactiveTickColor
                                    }
                                if (mark.origin == null) {
                                    val side = STAR_ON_TRACK.toPx()
                                    translate(x - side / 2, (size.height - side) / 2) {
                                        val tint = ColorFilter.tint(color)
                                        with(star) { draw(Size(side, side), colorFilter = tint) }
                                    }
                                } else {
                                    drawCircle(
                                        color,
                                        MARK_RADIUS.toPx(),
                                        Offset(x, size.height / 2)
                                    )
                                }
                            }
                        },
                        enabled,
                        colors,
                        // It would look like one more mark.
                        drawStopIndicator = null
                    )
                }
            )
            if (enabled && marks.isNotEmpty()) {
                Marks(marks, state.number, onChoose)
            }
            // Below everything a finger might be on.
            Column(Modifier.fillMaxWidth().animateContentSize(), content = notes)
        }
    }
}

@Composable
fun SliderNote(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        modifier.padding(top = 8.dp),
        MaterialTheme.colorScheme.onSurfaceVariant,
        style = MaterialTheme.typography.bodyMedium
    )
}

/** The [marks] to tap, since a finger rarely stops a slider at an exact number. */
@Composable
fun Marks(marks: List<Mark>, value: Int, onChoose: (Int) -> Unit, modifier: Modifier = Modifier) {
    val focus = LocalFocusManager.current
    // The names start level with the text above, their ripple a bit earlier.
    Row(modifier.offset(x = -MARK_PADDING).selectableGroup()) {
        for (mark in marks) {
            val isChosen = mark.value == value
            val name = listOfNotNull(mark.origin, mark.value).joinToString(" ")
            val description =
                if (mark.origin == null) {
                    stringResource(R.string.recommended_value, name)
                } else {
                    name
                }
            val color by animateColorAsState(
                if (isChosen) {
                    MaterialTheme.colorScheme.onSurfaceVariant
                } else {
                    MaterialTheme.colorScheme.primary
                }
            )
            Row(
                Modifier
                    // Side by side however long the names are, one with a star included.
                    .weight(maxOf(name.length, 5).toFloat(), fill = false)
                    .clip(MaterialTheme.shapes.small)
                    .selectable(isChosen, role = Role.RadioButton) {
                        focus.clearFocus()
                        onChoose(mark.value)
                    }.semantics { contentDescription = description }
                    .heightIn(min = 48.dp)
                    .padding(horizontal = MARK_PADDING),
                Arrangement.spacedBy(4.dp),
                Alignment.CenterVertically
            ) {
                if (mark.origin == null) {
                    Icon(painterResource(R.drawable.ic_star), null, Modifier.size(14.dp), color)
                }
                Text(name, color = color, style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

private val MARK_PADDING = 8.dp
private val MARK_RADIUS = 2.dp
private val STAR_ON_TRACK = 12.dp
