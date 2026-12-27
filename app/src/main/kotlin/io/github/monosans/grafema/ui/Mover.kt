package io.github.monosans.grafema.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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

/** @param key That of the app to move, or null if none is. */
@Composable
fun rememberMover(
    catalog: Catalog,
    launcher: Launcher,
    key: String?,
    onPick: (String) -> Unit
): Mover? {
    val favorites = catalog.favorites
    // Ahead of the preferences, which take a moment to save. An app may go away in the meantime.
    var apps by remember(key == null, favorites.size) { mutableStateOf(favorites) }
    if (key == null || apps.none { it.key == key }) return null
    return Mover(
        apps = apps,
        key = key,
        onPick = { onPick(it.key) },
        onMove = { index ->
            val (moving, others) = apps.partition { it.key == key }
            apps = others.take(index) + moving + others.drop(index)
        },
        onSave = { launcher.arrangeFavorites(apps.map(App::key)) }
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
    val last = mover.apps.lastIndex
    val index = mover.index
    val isLtr = LocalLayoutDirection.current == LayoutDirection.Ltr
    val left = if (isLtr) index - 1 else index + 1
    val right = if (isLtr) index + 1 else index - 1
    // The last row may be shorter than the others.
    val below = (index + columns).takeIf { index / columns < last / columns }
    val move = { to: Int ->
        mover.onMove(to)
        mover.onSave()
    }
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
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (columns > 1) {
                    // The row is mirrored along with the text, and the left one stays on the left.
                    for (isLeft in listOf(isLtr, !isLtr)) {
                        if (isLeft) {
                            Arrow(R.string.move_left, -90f, left in 0..last) { move(left) }
                        } else {
                            Arrow(R.string.move_right, 90f, right in 0..last) { move(right) }
                        }
                    }
                }
                Arrow(R.string.move_up, 0f, index >= columns) { move(index - columns) }
                Arrow(R.string.move_down, 180f, below != null) {
                    move(minOf(below ?: index, last))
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

/** @param turn Degrees from pointing up. */
@Composable
private fun RowScope.Arrow(name: Int, turn: Float, enabled: Boolean, onClick: () -> Unit) {
    FilledTonalIconButton(onClick, Modifier.weight(1f).height(48.dp), enabled) {
        Icon(painterResource(R.drawable.ic_up), stringResource(name), Modifier.rotate(turn))
    }
}
