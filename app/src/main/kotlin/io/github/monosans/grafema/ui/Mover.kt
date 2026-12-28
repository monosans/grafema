package io.github.monosans.grafema.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Button
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import io.github.monosans.grafema.R
import io.github.monosans.grafema.data.App
import io.github.monosans.grafema.data.Catalog
import io.github.monosans.grafema.data.Launcher

/**
 * Moves an app on the home screen while the user watches.
 *
 * @property apps All apps there in their order so far.
 * @property key That of the app that moves.
 * @property onPick Goes on with another app.
 * @property onMove Gets the new index of the app.
 */
class Mover(
    val apps: List<App>,
    val key: String,
    val onPick: (App) -> Unit,
    val onMove: (Int) -> Unit,
    val onSave: () -> Unit
) {
    val index = apps.indexOfFirst { it.key == key }
}

/**
 * @param key That of the app to move, or null if none is.
 * @param added An app that isn't on the home screen yet and may be the one to move.
 */
@Composable
fun rememberMover(
    catalog: Catalog,
    launcher: Launcher,
    key: String?,
    added: App? = null,
    onPick: (String) -> Unit
): Mover? {
    val new = added?.takeIf { app -> catalog.favorites.none { it.key == app.key } }
    val favorites = catalog.favorites + listOfNotNull(new)
    // Ahead of the preferences, which take a moment to save. An app may go away in the meantime.
    var apps by remember(key == null, favorites.size, new?.key) { mutableStateOf(favorites) }
    if (key == null || apps.none { it.key == key }) return null
    return Mover(
        apps = apps,
        key = key,
        onPick = { onPick(it.key) },
        onMove = { index ->
            val (moving, others) = apps.partition { it.key == key }
            apps = others.take(index) + moving + others.drop(index)
        },
        onSave = { launcher.arrangeFavorites(apps.map(App::key), new?.key) }
    )
}

/**
 * The buttons that move an app.
 *
 * @param columns How many apps are in a row.
 * @param onRemove Takes the app off the home screen. Null for no such button.
 */
@Composable
fun MovePanel(
    mover: Mover,
    columns: Int,
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
    onRemove: (() -> Unit)? = null
) {
    val ways = mover.waysIn(columns)
    Surface(
        modifier.fillMaxWidth(),
        MaterialTheme.shapes.extraLarge,
        MaterialTheme.colorScheme.surfaceContainerHigh
    ) {
        Column(Modifier.padding(16.dp, 12.dp), Arrangement.spacedBy(8.dp)) {
            Text(
                stringResource(R.string.move_hint),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodyMedium
            )
            // In a grid they stand the way they do on a keyboard.
            val rows =
                if (ways.along.isEmpty()) {
                    listOf(listOf(ways.up, ways.down))
                } else {
                    listOf(
                        listOf(null, ways.up, null),
                        listOf(ways.along.first(), ways.down, ways.along.last())
                    )
                }
            for (row in rows) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (way in row) {
                        val modifier = Modifier.weight(1f).height(48.dp)
                        if (way == null) {
                            Spacer(modifier)
                        } else {
                            FilledTonalIconButton({ mover.go(way) }, modifier, way.to != null) {
                                Arrow(way)
                            }
                        }
                    }
                }
            }
            Button(onDone, Modifier.fillMaxWidth()) { Text(stringResource(R.string.done)) }
            onRemove?.let {
                TextButton(it, Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.remove_from_home))
                }
            }
        }
    }
}

/**
 * The same buttons one below the other. They fit where the letters are at other times, so that
 * everything on the home screen stays where it is.
 */
@Composable
fun MoveStrip(mover: Mover, columns: Int, onDone: () -> Unit, modifier: Modifier = Modifier) {
    val ways = mover.waysIn(columns)
    Surface(
        modifier.width(RAIL_WIDTH),
        MaterialTheme.shapes.extraLarge,
        MaterialTheme.colorScheme.surfaceContainerHigh
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            for (way in listOf(ways.up) + ways.along + ways.down) {
                IconButton({ mover.go(way) }, enabled = way.to != null) { Arrow(way) }
            }
            FilledIconButton(onDone) {
                Icon(painterResource(R.drawable.ic_check), stringResource(R.string.done))
            }
        }
    }
}

/**
 * Where an arrow leads.
 *
 * @property turn Degrees from pointing up.
 * @property to The new index of the app, or null if it can't go there.
 */
private class Way(val name: Int, val turn: Float, val to: Int?)

/** @property along Those within a row, in the order of the text. */
private class Ways(val up: Way, val down: Way, val along: List<Way>)

@Composable
@ReadOnlyComposable
private fun Mover.waysIn(columns: Int): Ways {
    val last = apps.lastIndex
    val isLtr = LocalLayoutDirection.current == LayoutDirection.Ltr
    // The last row may be shorter than the others.
    val below = minOf(index + columns, last).takeIf { index / columns < last / columns }
    val before = (index - 1).takeIf { it >= 0 }
    val after = (index + 1).takeIf { it <= last }
    val along =
        listOf(
            if (isLtr) {
                Way(
                    R.string.move_left,
                    -90f,
                    before
                )
            } else {
                Way(R.string.move_right, 90f, before)
            },
            if (isLtr) {
                Way(
                    R.string.move_right,
                    90f,
                    after
                )
            } else {
                Way(R.string.move_left, -90f, after)
            }
        )
    return Ways(
        up = Way(R.string.move_up, 0f, (index - columns).takeIf { it >= 0 }),
        down = Way(R.string.move_down, 180f, below),
        along = if (columns > 1) along else emptyList()
    )
}

private fun Mover.go(way: Way) {
    onMove(way.to ?: return)
    onSave()
}

@Composable
private fun Arrow(way: Way) {
    Icon(painterResource(R.drawable.ic_up), stringResource(way.name), Modifier.rotate(way.turn))
}
