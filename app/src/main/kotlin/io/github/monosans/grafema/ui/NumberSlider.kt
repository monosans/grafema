package io.github.monosans.grafema.ui

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animate
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.SliderState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

/**
 * A value worth pointing out on a slider.
 *
 * @property origin Where people know it from.
 */
class Mark(val value: Int, val origin: String)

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
 * A slider with its number to type and buttons for the [marks] on it.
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
            Slider(
                state = state,
                onValueChange = {
                    focus.clearFocus()
                    state.value = it
                    onSlide(it.roundToInt())
                },
                modifier =
                    Modifier.padding(horizontal = 24.dp).semantics { contentDescription = title },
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
                                val isPassed = mark.value <= state.value
                                drawCircle(
                                    if (isPassed) {
                                        colors.activeTickColor
                                    } else {
                                        colors.inactiveTickColor
                                    },
                                    MARK_RADIUS.toPx(),
                                    Offset(x, size.height / 2)
                                )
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
                Marks(
                    marks,
                    state.number,
                    unit,
                    onChoose,
                    Modifier.padding(top = 8.dp, bottom = 4.dp)
                )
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

/** The [marks] as buttons, since a finger rarely stops a slider at an exact number. */
@Composable
fun Marks(
    marks: List<Mark>,
    value: Int,
    unit: String,
    onChoose: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val focus = LocalFocusManager.current
    val isShared = marks.size > 1
    // Side by side however long the names are, and all as high as the one with the most lines.
    Row(modifier.height(IntrinsicSize.Min).selectableGroup(), Arrangement.spacedBy(8.dp)) {
        for (mark in marks) {
            FilterChip(
                selected = mark.value == value,
                onClick = {
                    focus.clearFocus()
                    onChoose(mark.value)
                },
                label = {
                    Text(
                        "${mark.value}$unit\n${mark.origin}",
                        Modifier.weight(1f, fill = isShared).padding(vertical = 8.dp),
                        textAlign = TextAlign.Center
                    )
                },
                modifier = Modifier.weight(1f, fill = isShared).fillMaxHeight()
            )
        }
    }
}

private val MARK_RADIUS = 2.dp
