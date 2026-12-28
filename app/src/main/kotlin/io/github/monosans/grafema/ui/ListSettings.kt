package io.github.monosans.grafema.ui

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ListItemDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.res.stringResource
import io.github.monosans.grafema.R
import io.github.monosans.grafema.data.Catalog
import io.github.monosans.grafema.data.Launcher
import io.github.monosans.grafema.data.ListLayoutChoice

/** How the apps stand in the list, and which of them are changed or not there. */
@Composable
fun ListSettings(
    catalog: Catalog,
    launcher: Launcher,
    onOpen: (SettingsPage) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val preferences = catalog.preferences
    val previewState = rememberPreviewState(preferences)
    Page(
        title = stringResource(R.string.app_list),
        onBack = onBack,
        modifier = modifier,
        preview = {
            ScreenPreview(preferences, previewState) {
                ListMiniature(catalog, launcher, it)
            }
        },
        previewState = previewState,
        onResize = launcher::setPreviewSize
    ) {
        Header(stringResource(R.string.list_layout))
        val layouts =
            listOf(
                ListLayoutChoice.LIST to stringResource(R.string.layout_list),
                ListLayoutChoice.AUTO to stringResource(R.string.layout_mixed),
                ListLayoutChoice.GRID to stringResource(R.string.layout_grid)
            )
        Segments(layouts, preferences.listLayout, launcher::setListLayout)
        Note(stringResource(R.string.list_layout_summary))
        ListRows(catalog, launcher, onShow = { previewState.isSideways = it })
        Header(stringResource(R.string.list_place))
        Segments(sideNames(), preferences.listSide, launcher::setListSide)
        Note(stringResource(R.string.list_place_summary))
        AppSettings(catalog, launcher, onOpen)
    }
}

/**
 * How many apps are in a row of a list and of a grid, whichever of them there are.
 *
 * @param onShow Gets whether the choice was for a device held sideways.
 */
@Composable
private fun ColumnScope.ListRows(catalog: Catalog, launcher: Launcher, onShow: (Boolean) -> Unit) {
    val preferences = catalog.preferences
    val layout = preferences.listLayout
    val isMixed = layout == ListLayoutChoice.AUTO
    val turns = turnsHome(preferences)
    Header(stringResource(R.string.columns))
    for (isSideways in listOf(false, true)) {
        val isChangeable = turns || !isSideways
        val lists = listColumnsOn(preferences, isSideways)
        // An upright phone has space for one app with its name beside it: nothing to choose.
        val hasLists = layout != ListLayoutChoice.GRID && lists.last > 1
        if (hasLists) {
            RowsOf(isSideways, stringResource(R.string.layout_list).takeIf { isMixed })
            RowChoices(
                numbers = lists,
                chosen = listColumns(preferences, isSideways),
                suited = suitedListColumns(preferences, isSideways),
                notes = emptyList(),
                onChoose = {
                    launcher.setFit(isSideways) { copy(listColumns = it) }
                    onShow(isSideways)
                },
                enabled = isChangeable
            )
        }
        if (layout != ListLayoutChoice.LIST) {
            RowsOf(isSideways, stringResource(R.string.layout_grid).takeIf { isMixed })
            GridRows(catalog, isSideways, isChangeable) {
                launcher.setFit(isSideways) { copy(listGridColumns = it) }
                onShow(isSideways)
            }
        }
        if (isSideways) {
            TurnOffer(
                isNeeded = !isChangeable,
                onTurn = {
                    launcher.setRotate(true)
                    onShow(true)
                }
            )
        }
    }
    StarNote()
}

@Composable
private fun RowsOf(isSideways: Boolean, kind: String?) {
    Caption(listOfNotNull(wayName(isSideways), kind).joinToString(" · "))
}

@Composable
private fun ColumnScope.GridRows(
    catalog: Catalog,
    isSideways: Boolean,
    enabled: Boolean,
    onChoose: (Int?) -> Unit
) {
    val preferences = catalog.preferences
    val columns = listGridColumns(catalog, isSideways)
    val suited = suitedListGridColumns(catalog, isSideways)
    val icon = iconSize(preferences)
    val room = listIconRoom(preferences, columns, isSideways)
    val notes =
        listOfNotNull(
            stringResource(R.string.row_scrolls).takeIf {
                columns < suited && !isInReach(catalog, columns, isSideways)
            },
            stringResource(R.string.row_icons, icon.value.toInt(), room.value.toInt())
                .takeIf { room < icon },
            stringResource(R.string.row_names).takeIf {
                columns > suited && !hasListNameRoom(preferences, columns, isSideways)
            }
        )
    RowChoices(
        numbers = listGridColumnsOn(preferences, isSideways),
        chosen = columns,
        suited = suited,
        notes = notes,
        onChoose = onChoose,
        enabled = enabled
    )
}

@Composable
private fun ColumnScope.AppSettings(
    catalog: Catalog,
    launcher: Launcher,
    onOpen: (SettingsPage) -> Unit
) {
    // Only the default home screen gets to know of it, and one that hides must not show up here.
    val hasPrivateSpace = catalog.privateSpace?.isSecret == false
    val count = if (hasPrivateSpace) 3 else 2
    Header(stringResource(R.string.apps))
    LinkRow(
        title = stringResource(R.string.changed_apps),
        summary =
            stringResource(R.string.changed_apps_count, catalog.preferences.customizations.size),
        shapes = ListItemDefaults.segmentedShapes(0, count),
        onClick = { onOpen(SettingsPage.CHANGED_APPS) }
    )
    LinkRow(
        title = stringResource(R.string.hidden_apps),
        summary = stringResource(R.string.hidden_apps_count, catalog.hidden.size),
        shapes = ListItemDefaults.segmentedShapes(1, count),
        onClick = { onOpen(SettingsPage.HIDDEN_APPS) }
    )
    if (hasPrivateSpace) {
        Toggle(
            title = stringResource(R.string.private_space),
            summary = stringResource(R.string.private_space_summary),
            checked = catalog.preferences.privateSpace,
            onChange = launcher::setPrivateSpace,
            shapes = ListItemDefaults.segmentedShapes(2, count)
        )
    }
}
