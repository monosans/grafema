package io.github.monosans.grafema.ui

import android.content.Context
import android.content.pm.LauncherApps.ShortcutQuery
import android.content.pm.ShortcutInfo
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import io.github.monosans.grafema.R
import io.github.monosans.grafema.data.App
import io.github.monosans.grafema.data.AppFolder
import io.github.monosans.grafema.data.Catalog
import io.github.monosans.grafema.data.Folder
import io.github.monosans.grafema.data.InstalledApp
import io.github.monosans.grafema.data.Launcher
import io.github.monosans.grafema.data.PinnedShortcut
import io.github.monosans.grafema.data.iconOf
import io.github.monosans.grafema.gestures.areGesturesOn
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** @property isSheet Whether it needs the keyboard, so that it comes from the bottom. */
private enum class AppPage(val isSheet: Boolean = false) {
    MENU,
    FOLDERS,
    DELETE,
    NAME(isSheet = true),
    NEW_FOLDER(isSheet = true)
}

private class OpenMenu(
    val app: App,
    val page: AppPage,
    val shortcuts: List<Shortcut>,
    val isOnHome: Boolean
)

/**
 * The menu of an app and, one step further, its folders or its icon, name and letters.
 *
 * @param app The app whose menu is open, or null when none is.
 * @param isOnHome Whether it is open on the home screen, which a new folder then goes to.
 * @param onEditFolder Opens the choice of apps for the folder.
 * @param onMove Lets the user move the app on the home screen.
 */
@Composable
fun AppMenu(
    app: App?,
    catalog: Catalog,
    launcher: Launcher,
    finger: Finger,
    isOnHome: Boolean,
    onEditFolder: (Folder) -> Unit,
    onMove: (App) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var page by rememberSaveable(app?.key) { mutableStateOf(AppPage.MENU) }
    // The menu waits for them, or they would push away what the finger is about to tap.
    val shortcuts by produceState<List<Shortcut>?>(null, app) {
        value = null
        val installed = app?.installed ?: return@produceState
        value =
            if (installed is InstalledApp) {
                withContext(Dispatchers.IO) { context.shortcutsOf(installed) }
            } else {
                emptyList()
            }
    }
    val hasFolders = remember(catalog) { catalog.apps.any { it.installed is AppFolder } }
    // On its way out the menu still offers what was chosen, not what that has led to.
    val last = remember(app == null) { catalog }
    val menuCatalog = if (app == null) last else catalog
    val editFolder = { folder: Folder ->
        onDismiss()
        onEditFolder(folder)
    }
    FingerMenu(
        item =
            app
                ?.takeUnless { page.isSheet }
                ?.let { shortcuts?.let { found -> OpenMenu(it, page, found, isOnHome) } },
        keyOf = { it.app.key },
        titleOf = { it.app.name },
        finger = finger,
        onDismiss = onDismiss,
        footer = {
            if (it.page == AppPage.FOLDERS) {
                FingerMenuItem(R.string.folder_new, R.drawable.ic_new_folder) {
                    page = AppPage.NEW_FOLDER
                }
            }
        }
    ) { menu ->
        when (menu.page) {
            AppPage.FOLDERS -> Folders(menu.app, menuCatalog, launcher)

            AppPage.DELETE -> Delete(menu.app, launcher, onDismiss)

            else -> {
                Shortcuts(menu.shortcuts, onDismiss)
                Actions(
                    menu.app,
                    menuCatalog,
                    launcher,
                    menu.isOnHome,
                    onMove,
                    editFolder,
                    onDismiss
                ) {
                    page = if (it == AppPage.FOLDERS && !hasFolders) AppPage.NEW_FOLDER else it
                }
            }
        }
    }
    when {
        app == null -> Unit

        page == AppPage.NAME -> AppSheet(app, catalog, launcher, onDismiss)

        page == AppPage.NEW_FOLDER ->
            NewFolderSheet(
                onCreate = { editFolder(launcher.createFolder(it, app, isOnHome)) },
                onDismiss = onDismiss
            )
    }
}

@Composable
private fun Shortcuts(shortcuts: List<Shortcut>, onDismiss: () -> Unit) {
    val context = LocalContext.current
    for (shortcut in shortcuts) {
        FingerMenuItem(
            text = shortcut.label,
            icon = { shortcut.icon?.let { Image(it, null, Modifier.size(SHORTCUT_ICON)) } }
        ) {
            context.tryOpen { context.launcherApps.startShortcut(shortcut.info, null, null) }
            onDismiss()
        }
    }
    if (shortcuts.isNotEmpty()) HorizontalDivider(Modifier.padding(vertical = 8.dp))
}

/**
 * What can be done to [app] where the finger holds it. The home screen has what is seen on it, and
 * the list the rest. Something that isn't in the list has all of it on the home screen.
 */
@Composable
private fun Actions(
    app: App,
    catalog: Catalog,
    launcher: Launcher,
    isOnHome: Boolean,
    onMove: (App) -> Unit,
    onEditFolder: (Folder) -> Unit,
    onDismiss: () -> Unit,
    onPage: (AppPage) -> Unit
) {
    val context = LocalContext.current
    val isFavorite = catalog.favorites.any { it.key == app.key }
    val isListed =
        remember(catalog, app.key) {
            catalog.sections.any { section -> section.apps.any { it.key == app.key } }
        }
    val hasListActions = !isOnHome || !isListed
    if (isOnHome || !isFavorite) {
        val home = if (isFavorite) R.string.remove_from_home else R.string.add_to_home
        val icon = if (isFavorite) R.drawable.ic_close else R.drawable.ic_add_home
        FingerMenuItem(home, icon) {
            launcher.setFavorite(app.key, !isFavorite)
            onDismiss()
        }
    }
    if (isOnHome && isFavorite && catalog.favorites.size > 1) {
        FingerMenuItem(R.string.move, R.drawable.ic_move) { onMove(app) }
    }
    if (app.installed !is AppFolder) {
        FingerMenuItem(R.string.add_to_folder, R.drawable.ic_folder) { onPage(AppPage.FOLDERS) }
    }
    FingerMenuItem(R.string.name_and_letters, R.drawable.ic_letters) { onPage(AppPage.NAME) }
    when (val installed = app.installed) {
        is InstalledApp -> {
            val isWithout = app.key in catalog.preferences.withoutGestures
            if (isWithout || remember { context.areGesturesOn }) {
                val change = if (isWithout) R.string.gestures_with else R.string.gestures_without
                val withoutDone =
                    if (hasButtons() || remember { launcher.canPauseGestures }) {
                        R.string.gestures_without_done
                    } else {
                        R.string.gestures_without_bottom
                    }
                FingerMenuItem(change, R.drawable.ic_swipe) {
                    launcher.setWithoutGestures(app, !isWithout)
                    if (!isWithout) {
                        Toast.makeText(context, withoutDone, Toast.LENGTH_LONG).show()
                    }
                    onDismiss()
                }
            }
            if (hasListActions) {
                FingerMenuItem(R.string.hide, R.drawable.ic_hide) {
                    launcher.setHidden(app, true)
                    Toast.makeText(context, R.string.hide_done, Toast.LENGTH_LONG).show()
                    onDismiss()
                }
            }
            FingerMenuItem(R.string.app_info, R.drawable.ic_info) {
                context.openInfo(installed)
                onDismiss()
            }
            if (context.canUninstall(installed)) {
                FingerMenuItem(R.string.uninstall, R.drawable.ic_delete) {
                    context.uninstall(installed)
                    onDismiss()
                }
            }
        }

        is PinnedShortcut -> if (hasListActions) {
            if (isFavorite) {
                val isKept = app.key !in catalog.preferences.onlyOnHome
                val change = if (isKept) R.string.remove_from_list else R.string.return_to_list
                val icon = if (isKept) R.drawable.ic_close else R.drawable.ic_list
                FingerMenuItem(change, icon) {
                    launcher.setListed(app.key, !isKept)
                    onDismiss()
                }
            }
            FingerMenuItem(R.string.delete_shortcut, R.drawable.ic_delete) {
                onPage(AppPage.DELETE)
            }
        }

        is AppFolder -> {
            FingerMenuItem(R.string.edit_folder, R.drawable.ic_edit) {
                onEditFolder(installed.folder)
            }
            FingerMenuItem(R.string.delete_folder, R.drawable.ic_delete) { onPage(AppPage.DELETE) }
        }
    }
}

/** Asks once more before a folder or a shortcut is gone. */
@Composable
private fun ColumnScope.Delete(app: App, launcher: Launcher, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val installed = app.installed
    val isFolder = installed is AppFolder
    Text(
        stringResource(
            if (isFolder) R.string.delete_folder_summary else R.string.delete_shortcut_summary
        ),
        Modifier.padding(horizontal = 12.dp),
        style = MaterialTheme.typography.bodyMedium
    )
    Row(Modifier.fillMaxWidth().padding(8.dp, 8.dp, 8.dp, 0.dp), Arrangement.End) {
        TextButton(onDismiss) { Text(stringResource(R.string.cancel)) }
        TextButton({
            if (installed is AppFolder) launcher.deleteFolder(installed.folder)
            if (installed is PinnedShortcut) {
                context.tryOpen { launcher.removeShortcut(app, installed) }
            }
            onDismiss()
        }) {
            Text(stringResource(if (isFolder) R.string.delete_folder else R.string.delete_shortcut))
        }
    }
}

/** The folders with a mark on those [app] is in. */
@Composable
private fun ColumnScope.Folders(app: App, catalog: Catalog, launcher: Launcher) {
    for (item in catalog.apps) {
        val folder = (item.installed as? AppFolder)?.folder ?: continue
        val isIn = app.key in folder.apps
        DropdownMenuItem(
            text = { Text(item.name) },
            onClick = { launcher.setInFolder(folder, app, !isIn) },
            modifier =
                Modifier.semantics {
                    role = Role.Checkbox
                    toggleableState = ToggleableState(isIn)
                },
            leadingIcon = { AppIcon(item, catalog.icons, Modifier.size(SHORTCUT_ICON)) },
            trailingIcon = { Checkbox(isIn, onCheckedChange = null) }
        )
    }
}

private class Shortcut(val info: ShortcutInfo, val label: String, val icon: ImageBitmap?)

/** Android shows shortcuts only to the default home app. */
private fun Context.shortcutsOf(app: InstalledApp): List<Shortcut> {
    if (!launcherApps.hasShortcutHostPermission()) return emptyList()
    val info = app.info
    val query =
        ShortcutQuery()
            .setActivity(info.componentName)
            .setPackage(info.componentName.packageName)
            .setQueryFlags(ShortcutQuery.FLAG_MATCH_DYNAMIC or ShortcutQuery.FLAG_MATCH_MANIFEST)
    val density = resources.displayMetrics.densityDpi
    val size = (SHORTCUT_ICON.value * resources.displayMetrics.density).roundToInt()
    // A locked or paused profile has no shortcuts to give.
    val shortcuts =
        try {
            launcherApps.getShortcuts(query, info.user).orEmpty()
        } catch (_: IllegalStateException) {
            emptyList()
        }
    return shortcuts
        .filter(ShortcutInfo::isEnabled)
        .sortedWith(compareBy({ !it.isDeclaredInManifest }, ShortcutInfo::getRank))
        .take(MAX_SHORTCUTS)
        .map {
            val icon = launcherApps.iconOf(it, density)
            Shortcut(it, it.shortLabel.toString(), icon?.toBitmap(size, size)?.asImageBitmap())
        }
}

private val SHORTCUT_ICON = 35.dp
private const val MAX_SHORTCUTS = 5
