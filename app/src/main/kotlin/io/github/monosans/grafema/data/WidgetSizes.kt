package io.github.monosans.grafema.data

import android.appwidget.AppWidgetHostView
import android.appwidget.AppWidgetProviderInfo
import android.content.Context
import android.os.Build
import kotlin.math.ceil

/**
 * The sizes a widget can have, in cells of the grid that Android's own home screen has.
 *
 * Widgets ask for much less than they need, because they count on that grid, where everything is
 * rounded up to whole cells. So this goes by the same cells.
 */
data class WidgetSizes(val columns: CellRange, val rows: CellRange) {
    /** Whether there is nothing to choose, not even a place in a row. */
    val isFixed: Boolean get() = columns.choices.first == COLUMNS && !rows.hasChoice

    fun columnsOf(widget: Widget): Int = widget.columns.coerceIn(columns.choices)

    fun rowsOf(widget: Widget): Int = widget.rows.coerceIn(rows.choices)

    companion object {
        /** How many columns the screen has. */
        const val COLUMNS = 4

        /** One cell on a typical phone and the gap between two, from Android's guide to widgets. */
        private const val COLUMN = 57
        private const val ROW = 102
        private const val GAP = 16

        /** As many rows as a large tablet has. */
        private const val MOST_ROWS = 8

        /** How many columns it takes for something of this [width] in dp. */
        fun columnsFor(width: Float): Int = cellsFor(width, COLUMN).coerceAtMost(COLUMNS)

        /** How many rows it takes for something of this [height] in dp. */
        fun rowsFor(height: Float): Int = cellsFor(height, ROW)

        private fun cellsFor(size: Float, cell: Int): Int =
            ceil((size + GAP) / (cell + GAP)).toInt().coerceAtLeast(1)

        /** How high that many [rows] are, in dp. */
        fun heightOf(rows: Int): Int = (ROW + GAP) * rows - GAP

        /** How many whole rows fit into this [height] in dp. */
        fun rowsIn(height: Float): Int = ((height + GAP) / (ROW + GAP)).toInt()

        fun of(info: AppWidgetProviderInfo, context: Context): WidgetSizes {
            val padding = AppWidgetHostView.getDefaultPaddingForWidget(context, info.provider, null)
            val density = context.resources.displayMetrics.density
            val isRecent = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

            fun columnsFor(pixels: Int) = columnsFor(pixels / density)

            fun rowsFor(pixels: Int) = rowsFor((pixels + padding.top + padding.bottom) / density)

            fun canResize(direction: Int) = info.resizeMode and direction != 0

            val initialColumns = (if (isRecent) info.targetCellWidth else 0).coerceAtMost(COLUMNS)
            val initialRows = if (isRecent) info.targetCellHeight else 0
            val mostWidth = if (isRecent) info.maxResizeWidth else 0
            val mostHeight = if (isRecent) info.maxResizeHeight else 0
            return WidgetSizes(
                columns =
                    CellRange.of(
                        initial = initialColumns.takeIf { it > 0 } ?: columnsFor(info.minWidth),
                        least = columnsFor(info.minResizeWidth),
                        most = if (mostWidth > 0) columnsFor(mostWidth) else COLUMNS,
                        canChange = canResize(AppWidgetProviderInfo.RESIZE_HORIZONTAL)
                    ),
                rows =
                    CellRange.of(
                        initial = initialRows.takeIf { it > 0 } ?: rowsFor(info.minHeight),
                        least = rowsFor(info.minResizeHeight),
                        most = if (mostHeight > 0) rowsFor(mostHeight) else MOST_ROWS,
                        canChange = canResize(AppWidgetProviderInfo.RESIZE_VERTICAL)
                    )
            )
        }
    }
}

/**
 * How many cells a widget can take in one direction.
 *
 * @property initial How many it gets at first.
 * @property choices What the user can choose from. Any fewer, and the widget would be cut off.
 */
data class CellRange(val initial: Int, val choices: IntRange) {
    val hasChoice: Boolean get() = choices.first < choices.last

    companion object {
        fun of(initial: Int, least: Int, most: Int, canChange: Boolean): CellRange = CellRange(
            initial,
            if (canChange) minOf(least, initial)..maxOf(most, initial) else initial..initial
        )
    }
}
