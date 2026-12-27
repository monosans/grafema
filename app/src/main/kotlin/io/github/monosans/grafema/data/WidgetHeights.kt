package io.github.monosans.grafema.data

import android.appwidget.AppWidgetHostView
import android.appwidget.AppWidgetProviderInfo
import android.content.Context
import android.os.Build
import kotlin.math.ceil

/**
 * How high a widget can be, in dp.
 *
 * Widgets ask for much less than they need, because they count on Android's own home screen, which
 * rounds everything up to whole rows. So this goes by the same rows.
 *
 * @property initial The height it gets at first.
 * @property range What the user can choose from. Any lower, and the widget would be cut off.
 */
data class WidgetHeights(val initial: Int, val range: IntRange) {
    constructor(least: Int, initial: Int, most: Int) : this(
        initial = heightOf(initial),
        range = heightOf(minOf(least, initial))..heightOf(maxOf(most, initial))
    )

    companion object {
        /** One row on a typical phone and the gap between two, from Android's guide to widgets. */
        private const val ROW = 102
        private const val GAP = 16

        /** As many rows as a large tablet has. */
        private const val MOST_ROWS = 8

        private fun heightOf(rows: Int) = (ROW + GAP) * rows - GAP

        /** How many rows it takes for something of this [height] in dp. */
        fun rowsFor(height: Float): Int =
            ceil((height + GAP) / (ROW + GAP)).toInt().coerceAtLeast(1)

        fun of(info: AppWidgetProviderInfo, context: Context): WidgetHeights {
            val padding = AppWidgetHostView.getDefaultPaddingForWidget(context, info.provider, null)
            val density = context.resources.displayMetrics.density

            fun rowsFor(pixels: Int) = rowsFor((pixels + padding.top + padding.bottom) / density)

            val isRecent = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
            val target = if (isRecent) info.targetCellHeight else 0
            val initial = if (target > 0) target else rowsFor(info.minHeight)
            if (info.resizeMode and AppWidgetProviderInfo.RESIZE_VERTICAL == 0) {
                return WidgetHeights(initial, initial, initial)
            }
            val most = if (isRecent) info.maxResizeHeight else 0
            return WidgetHeights(
                least = rowsFor(info.minResizeHeight),
                initial = initial,
                most = if (most > 0) rowsFor(most) else MOST_ROWS
            )
        }
    }
}
