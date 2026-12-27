package io.github.monosans.grafema.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.monosans.grafema.R
import io.github.monosans.grafema.data.App
import io.github.monosans.grafema.data.AppFolder
import io.github.monosans.grafema.data.Catalog
import io.github.monosans.grafema.data.Icons
import io.github.monosans.grafema.data.Launcher
import io.github.monosans.grafema.data.Placement
import kotlinx.coroutines.launch

/** The choice of what is in a folder. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FolderSheet(
    folder: AppFolder,
    catalog: Catalog,
    launcher: Launcher,
    onDone: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val scope = rememberCoroutineScope()
    val currentOnDone by rememberUpdatedState(onDone)
    val sheet =
        rememberBottomSheetState(SheetValue.Hidden, setOf(SheetValue.Hidden, SheetValue.Expanded))
    ModalBottomSheet(onDismiss, modifier, sheet) {
        Text(
            folder.label,
            Modifier.padding(SIDE_PADDING, 0.dp, SIDE_PADDING, 8.dp).semantics { heading() },
            style = MaterialTheme.typography.titleLarge
        )
        FolderEditor(folder, catalog, launcher, Modifier.weight(1f, fill = false))
        // Next to the thumb, however many apps there are.
        Button(
            onClick = {
                scope.launch {
                    sheet.hide()
                    currentOnDone()
                }
            },
            modifier = Modifier.fillMaxWidth().padding(SIDE_PADDING, 8.dp, SIDE_PADDING, 16.dp)
        ) { Text(stringResource(R.string.done)) }
    }
}

@Composable
private fun FolderEditor(
    folder: AppFolder,
    catalog: Catalog,
    launcher: Launcher,
    modifier: Modifier = Modifier
) {
    // Those already in it come first and, so that nothing jumps under the finger, stay there.
    val first = remember { folder.folder.apps }
    val apps =
        remember(catalog, first) {
            catalog.apps.filter {
                it.installed !is AppFolder
            }.sortedByDescending { it.key in first }
        }
    val others = catalog.preferences.folders.filter { it.key != folder.key }
    val list = rememberLazyListState()
    LazyColumn(modifier.showsMore(list, MaterialTheme.colorScheme.onSurfaceVariant), list) {
        item {
            Column(Modifier.padding(16.dp, 0.dp, 16.dp, 8.dp)) {
                val placement = catalog.preferences.placementOf(folder.key)
                Text(
                    stringResource(R.string.folder_place),
                    Modifier.padding(start = 8.dp),
                    style = MaterialTheme.typography.titleSmall
                )
                Segments(
                    listOf(
                        Placement.HOME to stringResource(R.string.home_screen),
                        Placement.LIST to stringResource(R.string.layout_list),
                        Placement.BOTH to stringResource(R.string.place_both)
                    ),
                    placement,
                    { launcher.setPlacement(folder.key, it) }
                )
                if (placement != Placement.HOME) {
                    Toggle(
                        title = stringResource(R.string.folder_off_list),
                        summary = stringResource(R.string.folder_off_list_summary),
                        checked = folder.folder.isExclusive,
                        onChange = { launcher.setExclusive(folder.folder, it) },
                        modifier = Modifier.padding(top = 8.dp)
                    )
                }
            }
        }
        items(apps, App::key) { app ->
            val elsewhere = others.filter { app.key in it.apps }.joinToString { it.name }
            CheckRow(
                app = app,
                icons = catalog.icons,
                checked = app.key in folder.folder.apps,
                onChange = { launcher.setInFolder(folder.folder, app, it) },
                summary =
                    elsewhere
                        .takeIf(String::isNotEmpty)
                        ?.let { stringResource(R.string.in_folders, it) }
            )
        }
    }
}

@Composable
fun CheckRow(
    app: App,
    icons: Icons,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    summary: String? = null
) {
    Row(
        modifier
            .fillMaxWidth()
            .toggleable(checked, role = Role.Checkbox, onValueChange = onChange)
            .padding(SIDE_PADDING, 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        AppIcon(app, icons)
        Column(Modifier.weight(1f).padding(horizontal = 16.dp)) {
            Text(
                app.name,
                overflow = TextOverflow.Ellipsis,
                maxLines = 1,
                style = MaterialTheme.typography.bodyLarge
            )
            summary?.let {
                Text(
                    it,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    overflow = TextOverflow.Ellipsis,
                    maxLines = 1,
                    style = MaterialTheme.typography.bodyMedium
                )
            }
        }
        Checkbox(checked, onCheckedChange = null)
    }
}
