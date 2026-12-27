package io.github.monosans.grafema.ui

import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import io.github.monosans.grafema.R
import io.github.monosans.grafema.data.Catalog
import io.github.monosans.grafema.data.Launcher

/** The only place with the hidden apps, where they can be opened and brought back. */
@Composable
fun HiddenAppsScreen(
    catalog: Catalog,
    launcher: Launcher,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    LazyPage(stringResource(R.string.hidden_apps), onBack, modifier) {
        itemsIndexed(catalog.hidden, { _, app -> app.key }) { index, app ->
            SegmentedListItem(
                onClick = { launcher.prepareFor(app) { context.open(app) } },
                shapes = ListItemDefaults.segmentedShapes(index, catalog.hidden.size),
                modifier = Modifier.animateItem(),
                leadingContent = { AppIcon(app, catalog.icons) },
                trailingContent = {
                    TextButton({ launcher.setHidden(app, false) }) {
                        Text(stringResource(R.string.show))
                    }
                },
                colors = itemColors()
            ) { Text(app.name) }
        }
        item { Note(stringResource(R.string.hidden_apps_summary)) }
    }
}
