package io.github.monosans.grafema.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.dp
import io.github.monosans.grafema.R
import io.github.monosans.grafema.data.App
import io.github.monosans.grafema.data.AppFolder
import io.github.monosans.grafema.data.Catalog
import io.github.monosans.grafema.data.ListLayoutChoice
import kotlin.math.ceil
import kotlin.math.sqrt

/**
 * What is in a folder, right under the finger that has opened it.
 *
 * @param folder The open one, or null when none is.
 */
@Composable
fun FolderCard(
    folder: AppFolder?,
    catalog: Catalog,
    finger: Finger,
    onOpen: (App) -> Unit,
    onMenu: (App) -> Unit,
    onEdit: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) = FingerCard(
    item = folder,
    keyOf = AppFolder::key,
    titleOf = AppFolder::label,
    finger = finger,
    place = ::placeUnder,
    shape = MaterialTheme.shapes.extraLarge,
    color = MaterialTheme.colorScheme.surfaceContainerLow,
    onDismiss = onDismiss,
    modifier = modifier,
    scrim = SCRIM
) { shown, room -> FolderContent(shown, catalog, room, onOpen, onMenu, onEdit) }

/** The name is below the apps, as on Android's own home screen, so that they come first. */
@Composable
private fun FolderContent(
    folder: AppFolder,
    catalog: Catalog,
    room: IntRect,
    onOpen: (App) -> Unit,
    onMenu: (App) -> Unit,
    onEdit: () -> Unit
) {
    val (maxWidth, maxHeight) =
        with(LocalDensity.current) { room.width.toDp() - PADDING * 2 to room.height.toDp() }
    val isGrid = catalog.preferences.listLayout != ListLayoutChoice.LIST
    val iconSize = catalog.icons.size.dp
    val minWidth = minTileWidth(iconSize)
    val rows = ((maxHeight - FOOTER) / tileHeight(iconSize)).toInt()
    val most = (maxWidth / minWidth).toInt()
    // An open card that loses an app stays as wide as it is, and nothing jumps under the finger.
    val columns =
        remember(folder.key, isGrid, most, rows) {
            if (isGrid) folderColumns(folder.content.size, most, rows) else 1
        }
    val appWidth = minOf(if (isGrid) minWidth * WIDER else ROW_WIDTH, maxWidth / columns)
    val color = MaterialTheme.colorScheme.onSurface
    val scroll = rememberScrollState()
    Column(Modifier.heightIn(max = maxHeight).padding(horizontal = PADDING)) {
        Column(
            Modifier
                .weight(1f, fill = false)
                .showsMore(scroll, MaterialTheme.colorScheme.onSurfaceVariant)
                .verticalScroll(scroll)
                .padding(top = PADDING)
        ) {
            val height = if (isGrid) tileHeight(iconSize) else rowHeight(catalog.icons)
            val cells = AppCells(columns, appWidth * columns, height, side = 0.dp)
            GlidingApps(folder.content, cells, shrink = isGrid) { app, isGone, cell ->
                val open = { onOpen(app) }.takeUnless { isGone }
                val hold = { onMenu(app) }
                if (isGrid) {
                    AppTile(app, catalog.icons, iconSize, color, open, hold, cell)
                } else {
                    AppRow(app, catalog.icons, color, open, hold, cell)
                }
            }
        }
        Row(
            Modifier
                .width(appWidth * columns)
                .padding(start = if (isGrid) 12.dp else SIDE_PADDING, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                folder.label,
                Modifier.weight(1f).semantics { heading() },
                overflow = TextOverflow.Ellipsis,
                maxLines = 1,
                style = MaterialTheme.typography.titleMedium
            )
            IconButton(onEdit) {
                Icon(painterResource(R.drawable.ic_edit), stringResource(R.string.edit_folder))
            }
        }
    }
}

/**
 * As many columns as rows or one more. If the card has no space for that many [rows], there are more
 * columns, at most [max].
 */
fun folderColumns(count: Int, max: Int, rows: Int): Int {
    val most = max.coerceAtLeast(2)
    val even = ceil(sqrt(count.toFloat())).toInt().coerceIn(2, most)
    return (even..most).firstOrNull { count <= it * rows } ?: most
}

private val PADDING = 8.dp

/** The name of the folder below its apps, with the space around them. */
private val FOOTER = 60.dp

/** That of an app when they stand one below the other. */
private val ROW_WIDTH = 280.dp

/** How much wider than it has to be an app gets, for the longer names. */
private const val WIDER = 1.25f

private const val SCRIM = 0.32f
