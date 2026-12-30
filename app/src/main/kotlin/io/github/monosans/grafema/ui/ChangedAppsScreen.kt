package io.github.monosans.grafema.ui

import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import io.github.monosans.grafema.R
import io.github.monosans.grafema.data.App
import io.github.monosans.grafema.data.Catalog
import io.github.monosans.grafema.data.Launcher

/**
 * The apps with an icon, a name or letters of the user's own and those that open without gestures,
 * the removed apps included.
 */
@Composable
fun ChangedAppsScreen(
    catalog: Catalog,
    launcher: Launcher,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    var edited by rememberSaveable { mutableStateOf<String?>(null) }
    var resetting by rememberSaveable { mutableStateOf(false) }
    val changed = catalog.preferences.changedApps
    val installed = (catalog.apps + catalog.hidden).filter { it.key in changed }
    val rows: List<Pair<String, App?>> =
        installed.map { it.key to it } +
            (changed - installed.map(App::key).toSet()).map { it to null }
    LazyPage(stringResource(R.string.changed_apps), onBack, modifier) {
        itemsIndexed(rows, { _, (key) -> key }) { index, (key, app) ->
            ChangedApp(
                key = key,
                app = app,
                catalog = catalog,
                onEdit = { edited = key },
                onReset = { launcher.resetApp(key) },
                modifier = Modifier.animateItem(),
                position = index,
                count = rows.size
            )
        }
        item {
            Note(stringResource(R.string.changed_apps_summary))
            if (rows.size > 1) {
                TextButton({ resetting = true }) { Text(stringResource(R.string.reset_all)) }
            }
        }
    }
    installed.find { it.key == edited }?.let {
        AppSheet(it, catalog, launcher, { edited = null })
    }
    if (resetting) {
        AlertDialog(
            onDismissRequest = { resetting = false },
            confirmButton = {
                TextButton({
                    launcher.resetApps()
                    resetting = false
                }) { Text(stringResource(R.string.reset)) }
            },
            dismissButton = {
                TextButton({ resetting = false }) { Text(stringResource(R.string.cancel)) }
            },
            title = { Text(stringResource(R.string.reset_all_title)) },
            text = { Text(stringResource(R.string.reset_all_summary)) }
        )
    }
}

/** @param app Null if it is no longer installed. */
@Composable
private fun ChangedApp(
    key: String,
    app: App?,
    catalog: Catalog,
    onEdit: () -> Unit,
    onReset: () -> Unit,
    position: Int,
    count: Int,
    modifier: Modifier = Modifier
) {
    val customization = catalog.preferences.customizations[key]
    val details =
        if (app == null) {
            listOf(stringResource(R.string.not_installed))
        } else {
            val chosen = customization?.letters.orEmpty()
            val letters =
                catalog.indexes
                    .map { index ->
                        val letters = catalog.lettersOf(app.name, chosen, index)
                        index.letters.filter(letters::contains).joinToString()
                    }.filter(String::isNotEmpty)
            listOfNotNull(
                stringResource(R.string.icon_changed).takeIf { customization?.icon != null },
                stringResource(R.string.original_name, app.installed.label)
                    .takeIf { customization?.name != null },
                if (letters.isEmpty()) {
                    stringResource(R.string.letters_none)
                } else {
                    stringResource(R.string.letters_are, letters.joinToString(" · "))
                }.takeIf { chosen.isNotEmpty() },
                stringResource(R.string.gestures_without)
                    .takeIf { key in catalog.preferences.withoutGestures }
            )
        }
    SegmentedListItem(
        onClick = onEdit,
        enabled = app != null,
        shapes = ListItemDefaults.segmentedShapes(position, count),
        modifier = modifier,
        leadingContent = app?.let { { AppIcon(it, catalog.icons) } },
        supportingContent = { Text(details.joinToString("\n")) },
        trailingContent = {
            IconButton(onReset) {
                Icon(
                    painterResource(R.drawable.ic_close),
                    stringResource(R.string.reset),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        colors = itemColors()
    ) { Text(app?.name ?: customization?.name ?: key.substringBefore('/')) }
}
