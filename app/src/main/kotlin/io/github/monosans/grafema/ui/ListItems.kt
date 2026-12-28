package io.github.monosans.grafema.ui

import io.github.monosans.grafema.data.App
import io.github.monosans.grafema.data.ListLayoutChoice
import io.github.monosans.grafema.data.Section

/**
 * A row of apps under one letter: one app on a phone, several on a wide screen or in a grid.
 *
 * @property columns How many apps have room in it.
 * @property isGrid Whether the names stand below the icons.
 */
class ListItem(
    val section: Int,
    val letter: String,
    val isFirst: Boolean,
    val apps: List<App>,
    val columns: Int,
    val isGrid: Boolean
) {
    /** An app under several letters needs a key for each of them. */
    val key get() = "$letter/${apps.first().key}"
}

/** Sections laid out one after another, the letter standing next to its first app. */
class ListItems(sections: List<Section>, room: ListRoom) {
    val letters = sections.map { it.letter }
    private val rowsPerSection =
        sections.mapIndexed { position, section ->
            val gridColumns = room.gridColumnsFor(section.apps.size)
            val columns = gridColumns ?: room.columns
            section.apps.chunked(columns).mapIndexed { index, apps ->
                ListItem(position, section.letter, index == 0, apps, columns, gridColumns != null)
            }
        }
    val items = rowsPerSection.flatten()

    /** @param rowHeight That of a list. */
    fun heights(rowHeight: Float, tileHeight: Float): List<Rows> = rowsPerSection.map {
        Rows(it.size, if (it.first().isGrid) tileHeight else rowHeight)
    }
}

/**
 * How much of the list a thumb reaches: from the top of the letters on the edge, whose height the
 * user chooses, to the bottom of the screen. A letter with more apps than that shows them in a grid,
 * which brings them all together next to the finger, unless the user has chosen one for all letters.
 *
 * @property columns How many apps stand side by side in the list.
 * @property rows How many rows of the list are within reach.
 * @property gridColumns How many do in a grid. It is the same under all letters, so that the icons
 * line up.
 */
data class ListRoom(
    val columns: Int,
    val rows: Int,
    val gridColumns: Int,
    val layout: ListLayoutChoice = ListLayoutChoice.AUTO
) {
    /** Null where [count] apps make a list. */
    fun gridColumnsFor(count: Int): Int? = gridColumns.takeIf {
        when (layout) {
            ListLayoutChoice.LIST -> false
            ListLayoutChoice.AUTO -> it > columns && count > columns * rows
            ListLayoutChoice.GRID -> it > 1
        }
    }
}
