package io.github.monosans.grafema.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.animateRectAsState
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.round
import io.github.monosans.grafema.R
import io.github.monosans.grafema.data.Catalog
import io.github.monosans.grafema.data.HomePlace
import io.github.monosans.grafema.data.Launcher
import io.github.monosans.grafema.data.Widget
import io.github.monosans.grafema.data.WidgetSizes
import kotlin.math.roundToInt

/**
 * A frame around the open widget with handles to pull, as on other home screens, and the same as
 * buttons for those who find that hard.
 */
@Composable
fun WidgetResizer(
    catalog: Catalog,
    launcher: Launcher,
    state: HomeState,
    color: Color,
    modifier: Modifier = Modifier
) {
    val open = state.menuWidget?.takeIf { state.isResizing }
    BackHandler(open != null, state::closeWidgetMenu)
    Crossfade(open, modifier) { id ->
        val widget = catalog.preferences.widgets.find { it.id == id } ?: return@Crossfade
        val sizes =
            remember(id, catalog.apps) { launcher.widgets.sizesOf(widget.id) } ?: return@Crossfade
        val (neighbors, places) = placesOf(widget, catalog, state)
        val neighborSizes = rememberSizes(neighbors, launcher.widgets, catalog)
        val index = neighbors.indexOfFirst { it.id == id }
        val row = places.flatten().find { index in it }.orEmpty().filter { it in neighbors.indices }
        val columns = sizes.columnsOf(widget)
        val rows = sizes.rowsOf(widget)
        // More than fits would change nothing, but one that is too high already can get lower.
        val room = (if (widget.isAside) state.asideWidgets else state.homeWidgets).room
        val rowChoices = sizes.rows.choices.run {
            first..maxOf(WidgetSizes.rowsIn(room.value), rows).coerceIn(this)
        }
        val place =
            placeOf(row, neighbors)
                ?: if (widget.isAside) HomePlace.START else homeLayout(catalog.preferences).top
        val isRowFull =
            row.sumOf { neighborSizes[it].columnsOf(neighbors[it]) } == WidgetSizes.COLUMNS
        val onColumns = { chosen: Int -> launcher.changeWidget(widget) { copy(columns = chosen) } }
        val onRows = { chosen: Int ->
            launcher.changeWidget(widget) { copy(height = WidgetSizes.heightOf(chosen)) }
        }
        Box(
            Modifier.fillMaxSize().pointerInput(state) {
                detectTapGestures { state.closeWidgetMenu() }
            }
        ) {
            state.widgetBounds?.let { bounds ->
                // They grow away from the edge they stand at, the same way for the whole drag.
                val isLow =
                    remember(widget.id) {
                        !widget.isAside && catalog.preferences.widgetsLow && state.hasSpareHeight
                    }
                Frame(bounds, color) { frame ->
                    if (sizes.columns.hasChoice) {
                        val isLtr = LocalLayoutDirection.current == LayoutDirection.Ltr
                        val isRight = (place != HomePlace.END || row.size > 1) == isLtr
                        // In the middle it grows to both sides.
                        val growth = if (place == HomePlace.CENTER && row.size == 1) 2 else 1
                        Handle(
                            at = if (isRight) frame.centerRight else frame.centerLeft,
                            color = color,
                            cells = columns,
                            choices = sizes.columns.choices,
                            cellsIn = {
                                val cell = bounds.width / columns
                                (if (isRight) it.x else -it.x) * growth / cell
                            },
                            onChoose = onColumns
                        )
                    }
                    if (rowChoices.first < rowChoices.last) {
                        Handle(
                            at = if (isLow) frame.topCenter else frame.bottomCenter,
                            color = color,
                            cells = rows,
                            choices = rowChoices,
                            cellsIn = {
                                val cell = bounds.height / rows
                                (if (isLow) -it.y else it.y) / cell
                            },
                            onChoose = onRows
                        )
                    }
                }
            }
            Surface(
                Modifier
                    .align(Alignment.BottomCenter)
                    .windowInsetsPadding(screenInsets)
                    .padding(12.dp)
                    .widthIn(max = MAX_ROW)
                    .fillMaxWidth()
                    // A tap beside the buttons is no tap beside the widget.
                    .pointerInput(Unit) { detectTapGestures {} },
                MaterialTheme.shapes.extraLarge,
                MaterialTheme.colorScheme.surfaceContainerHigh
            ) {
                Column(Modifier.padding(16.dp, 12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            cellsText(columns, rows),
                            Modifier.weight(1f),
                            style = MaterialTheme.typography.titleLarge
                        )
                        Button(state::closeWidgetMenu) { Text(stringResource(R.string.done)) }
                    }
                    CellChoice(R.string.width, columns, sizes.columns.choices, onColumns)
                    CellChoice(R.string.height, rows, rowChoices, onRows)
                    val limits =
                        listOfNotNull(
                            R.string.widget_one_width.takeUnless { sizes.columns.hasChoice },
                            when {
                                !sizes.rows.hasChoice -> R.string.widget_one_height

                                rows == rowChoices.last && rows < sizes.rows.choices.last ->
                                    R.string.widget_full

                                else -> null
                            }
                        )
                    if (limits.isNotEmpty()) {
                        Text(
                            limits.map { stringResource(it) }.joinToString("\n"),
                            Modifier.padding(top = 8.dp),
                            MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                    if (!isRowFull) {
                        Choice(R.string.rail_position, placeNames(), place) { chosen ->
                            launcher.changeWidgets(row.map(neighbors::get)) { copy(place = chosen) }
                        }
                    }
                }
            }
        }
    }
}

/** A size the way other home screens name it. */
@Composable
fun cellsText(columns: Int, rows: Int): String = stringResource(R.string.cells, columns, rows)

@Composable
private fun CellChoice(title: Int, cells: Int, choices: IntRange, onChoose: (Int) -> Unit) {
    if (choices.first < choices.last) {
        Choice(title, choices.map { it to "$it" }, cells, onChoose)
    }
}

@Composable
private fun <T> Choice(
    title: Int,
    choices: List<Pair<T, String>>,
    chosen: T,
    onChoose: (T) -> Unit
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            stringResource(title),
            Modifier.weight(1f).padding(top = 8.dp, end = 8.dp),
            style = MaterialTheme.typography.bodyMedium
        )
        Segments(choices, chosen, onChoose, Modifier.weight(2.5f))
    }
}

/** @param handles Get the frame on its way, in pixels. */
@Composable
private fun Frame(bounds: Rect, color: Color, handles: @Composable (Rect) -> Unit) {
    val frame by animateRectAsState(bounds)
    Spacer(
        Modifier.fillMaxSize().drawBehind {
            val around = frame.inflate(FRAME_GAP.toPx())
            val radius = CornerRadius(FRAME_CORNER.toPx())
            drawRoundRect(
                color,
                around.topLeft,
                around.size,
                radius,
                Stroke(FRAME_WIDTH.toPx())
            )
        }
    )
    handles(frame)
}

/**
 * @param cells How many the widget takes now.
 * @param cellsIn How many cells a finger has moved the edge outwards that has gone this far.
 */
@Composable
private fun Handle(
    at: Offset,
    color: Color,
    cells: Int,
    choices: IntRange,
    cellsIn: (Offset) -> Float,
    onChoose: (Int) -> Unit
) {
    val haptics = LocalHapticFeedback.current
    val current by rememberUpdatedState(cells)
    val measure by rememberUpdatedState(cellsIn)
    val choose by rememberUpdatedState(onChoose)
    val limits by rememberUpdatedState(choices)
    Spacer(
        Modifier
            .offset {
                val half = (HANDLE_TARGET / 2).roundToPx()
                at.round() - IntOffset(half, half)
            }.size(HANDLE_TARGET)
            // At the edge of the screen a finger would go back.
            .systemGestureExclusion()
            .pointerInput(Unit) {
                var first = 0
                var chosen = 0
                var way = Offset.Zero
                var measureFromStart = measure
                detectDragGestures(
                    onDragStart = {
                        first = current
                        chosen = current
                        way = Offset.Zero
                        measureFromStart = measure
                    }
                ) { change, moved ->
                    change.consume()
                    way += moved
                    val wanted =
                        (first + measureFromStart(way).roundToInt()).coerceIn(limits)
                    if (wanted != chosen) {
                        chosen = wanted
                        haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                        choose(wanted)
                    }
                }
            }.drawBehind {
                drawCircle(shadowFor(color).color, HANDLE.toPx() + 1.dp.toPx(), alpha = 0.3f)
                drawCircle(color, HANDLE.toPx())
            }
    )
}

private val FRAME_GAP = 4.dp
private val FRAME_WIDTH = 2.dp
private val FRAME_CORNER = 28.dp

/** The radius, and the size of the place to touch. */
private val HANDLE = 8.dp
private val HANDLE_TARGET = 48.dp
