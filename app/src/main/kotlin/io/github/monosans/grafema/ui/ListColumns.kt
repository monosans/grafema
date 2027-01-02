package io.github.monosans.grafema.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.monosans.grafema.data.Catalog
import io.github.monosans.grafema.data.ListLayoutChoice
import io.github.monosans.grafema.data.Preferences
import kotlin.math.ceil

/** How the apps stand under the letters, the way the home screen is held now. */
@Composable
fun listRoom(catalog: Catalog): ListRoom = ListRoom(
    columns = listColumns(catalog.preferences),
    rows = (railReach(catalog.preferences) / rowHeight(catalog.icons)).toInt(),
    gridColumns = listGridColumns(catalog),
    layout = catalog.preferences.listLayout
)

/** How many apps stand side by side where their names are beside the icons. */
@Composable
fun listColumns(preferences: Preferences, isSideways: Boolean = isSideways(preferences)): Int {
    val chosen = preferences.fitOn(isSideways).listColumns
    return chosen?.coerceIn(listColumnsOn(preferences, isSideways))
        ?: suitedListColumns(preferences, isSideways)
}

@Composable
@ReadOnlyComposable
fun suitedListColumns(preferences: Preferences, isSideways: Boolean): Int =
    (homeWindow(preferences, isSideways).width / SUITED_ROW).toInt().coerceAtLeast(1)

/** The numbers to choose from. A name has at least as much space as below an icon. */
@Composable
fun listColumnsOn(preferences: Preferences, isSideways: Boolean): IntRange {
    val row = rowWidth(iconSize(preferences), minNameWidth())
    val most = (widthBesideLetter(preferences, isSideways) / row).toInt()
    return 1..maxOf(most, suitedListColumns(preferences, isSideways))
}

/** How many apps stand side by side in a grid under a letter. */
@Composable
fun listGridColumns(catalog: Catalog, isSideways: Boolean = isSideways(catalog.preferences)): Int {
    val chosen = catalog.preferences.fitOn(isSideways).listGridColumns
    return chosen?.coerceIn(listGridColumnsOn(catalog.preferences, isSideways))
        ?: suitedListGridColumns(catalog, isSideways)
}

/** As few as keep the letter with the most apps within reach, for the names. */
@Composable
fun suitedListGridColumns(catalog: Catalog, isSideways: Boolean): Int {
    val columns = suitedOn(catalog.preferences, isSideways)
    val suited = columns.firstOrNull { isInReach(catalog, it, isSideways) } ?: columns.last
    return suited.coerceIn(listGridColumnsOn(catalog.preferences, isSideways))
}

/** The numbers to choose from. Beside a list only those that take less height than it does. */
@Composable
fun listGridColumnsOn(preferences: Preferences, isSideways: Boolean): IntRange {
    val suited = suitedOn(preferences, isSideways)
    val all = columnsOn(widthBesideLetter(preferences, isSideways))
    val most = maxOf(all.last, suited.last)
    val least =
        when (preferences.listLayout) {
            ListLayoutChoice.AUTO -> listColumns(preferences, isSideways) + 1
            else -> 1
        }
    return minOf(all.first, suited.first).coerceAtLeast(least).coerceAtMost(most)..most
}

/** Whether all apps of any letter fit between the first letter and the bottom of the screen. */
@Composable
fun isInReach(catalog: Catalog, columns: Int, isSideways: Boolean): Boolean {
    val sections = catalog.sections + catalog.secondSections.orEmpty()
    val most = sections.maxOfOrNull { it.apps.size } ?: 0
    val icon = listIconSize(catalog.preferences, columns, isSideways)
    val rows = (railReach(catalog.preferences, isSideways) / tileHeight(icon)).toInt()
    return most <= columns * rows
}

/** That of the icons in a grid under a letter. */
@Composable
fun listIconSize(catalog: Catalog): Dp = catalog.preferences.let {
    listIconSize(it, listGridColumns(catalog), isSideways(it))
}

/**
 * The grid is there to keep the apps within reach, so a large icon gets smaller rather than takes
 * the place of a column.
 */
@Composable
private fun listIconSize(preferences: Preferences, columns: Int, isSideways: Boolean): Dp =
    minOf(iconSize(preferences), listIconRoom(preferences, columns, isSideways))

/**
 * How far from the edge of its row an icon in the list stands: in line with the grids where there
 * are both.
 */
@Composable
fun listIconMargin(catalog: Catalog): Dp {
    val preferences = catalog.preferences
    if (preferences.listLayout != ListLayoutChoice.AUTO) return ROW_PADDING
    val icon = listIconSize(catalog)
    val way = isSideways(preferences)
    val cell = widthBesideLetter(preferences, way) / listGridColumns(catalog, way)
    return (minOf(cell, maxCellWidth(isGrid = true, icon)) - icon) / 2
}

/** The largest icon with space in such a grid. */
@Composable
fun listIconRoom(preferences: Preferences, columns: Int, isSideways: Boolean): Dp =
    widthBesideLetter(preferences, isSideways) / columns - TILE_PADDING * 2

/** Whether the names in such a grid have as much space as they need. */
@Composable
fun hasListNameRoom(preferences: Preferences, columns: Int, isSideways: Boolean): Boolean =
    widthBesideLetter(preferences, isSideways) / columns >= minNameWidth()

/** The most an app gets of the width, so that a few of them stay together. */
@Composable
@ReadOnlyComposable
fun maxCellWidth(isGrid: Boolean, iconSize: Dp): Dp =
    if (isGrid) maxOf(minNameWidth() * ROOMY, iconSize + TILE_GAP) else MAX_LIST

@Composable
private fun suitedOn(preferences: Preferences, isSideways: Boolean): IntRange =
    suitedOn(widthBesideLetter(preferences, isSideways) / minNameWidth())

/**
 * How many icons suit a row where [fitting] names have room, a part of one included: with fewer the
 * names would gain nothing, with more too little of them would be left. Two save too little height,
 * so three stand a bit closer if they have to.
 */
fun suitedOn(fitting: Float): IntRange {
    val most = maxOf(fitting, minOf(3f, fitting * TIGHT)).toInt().coerceAtLeast(1)
    return ceil(fitting / ROOMY).toInt().coerceAtLeast(3).coerceAtMost(most)..most
}

/** What a letter in the list leaves of the width for its apps. */
@Composable
private fun widthBesideLetter(preferences: Preferences, isSideways: Boolean): Dp =
    widthBesideLetters(preferences, isSideways) - LETTER_MARGIN

/** How much of the screen's width suits a row with one app. */
private val SUITED_ROW = 360.dp

/** How much wider than it has to be a name gets at most. Nearly all fit into that. */
private const val ROOMY = 1.5f

/** What still leaves a name about nine letters on a phone. */
private const val TIGHT = 1.2f
