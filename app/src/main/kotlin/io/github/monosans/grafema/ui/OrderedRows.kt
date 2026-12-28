package io.github.monosans.grafema.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.monosans.grafema.R

/**
 * One of several things in an order the user can change.
 *
 * @param count Rows in the group. The last one is no such thing and stays there.
 * @param onMove Gets -1 to move up and 1 to move down.
 */
@Composable
fun EditRow(
    name: String,
    position: Int,
    count: Int,
    onMove: (Int) -> Unit,
    onRemove: () -> Unit,
    modifier: Modifier = Modifier,
    summary: String? = null
) = PlainRow(name, position, count, modifier, summary) {
    // A single one has nowhere to go.
    if (count > 2) {
        IconButton({ onMove(-1) }, enabled = position > 0) {
            Icon(painterResource(R.drawable.ic_up), stringResource(R.string.move_up))
        }
        IconButton({ onMove(1) }, enabled = position < count - 2) {
            Icon(painterResource(R.drawable.ic_down), stringResource(R.string.move_down))
        }
    }
    IconButton(onRemove) {
        Icon(painterResource(R.drawable.ic_close), stringResource(R.string.remove))
    }
}

/** A row among them that only tells something, with [buttons] at its end if there are any. */
@Composable
fun PlainRow(
    name: String,
    position: Int,
    count: Int,
    modifier: Modifier = Modifier,
    summary: String? = null,
    buttons: @Composable RowScope.() -> Unit = {}
) {
    Surface(
        modifier.fillMaxWidth(),
        shape = ListItemDefaults.segmentedShapes(position, count).shape,
        color = MaterialTheme.colorScheme.surfaceBright
    ) {
        Row(
            Modifier.heightIn(min = 64.dp).padding(16.dp, 8.dp, 4.dp, 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f).padding(end = 12.dp)) {
                Text(name, overflow = TextOverflow.Ellipsis, maxLines = 1)
                summary?.let {
                    Text(
                        it,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }
            buttons()
        }
    }
}
