package io.github.monosans.grafema.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import io.github.monosans.grafema.R
import io.github.monosans.grafema.data.App
import io.github.monosans.grafema.data.Catalog
import io.github.monosans.grafema.data.Customization
import io.github.monosans.grafema.data.Launcher

/** The icon and the name of an app and the letters it is under. */
@Composable
fun AppSheet(
    app: App,
    catalog: Catalog,
    launcher: Launcher,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) = FullSheet(onDismiss, modifier) {
    AppEditor(app, catalog) {
        launcher.customize(app.key, it)
        onDismiss()
    }
}

/** Asks for the name of a new folder. */
@Composable
fun NewFolderSheet(
    onCreate: (String) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) = FullSheet(onDismiss, modifier) {
    var name by rememberSaveable { mutableStateOf("") }
    val create = { onCreate(name.trim()) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    OutlinedTextField(
        value = name,
        onValueChange = { name = it },
        modifier = Modifier.fillMaxWidth().padding(SIDE_PADDING, 8.dp).focusRequester(focus),
        label = { Text(stringResource(R.string.folder_new)) },
        keyboardOptions =
            KeyboardOptions(KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions { if (name.isNotBlank()) create() },
        singleLine = true
    )
    Button(
        onClick = create,
        modifier = Modifier.align(Alignment.End).padding(horizontal = SIDE_PADDING),
        enabled = name.isNotBlank()
    ) { Text(stringResource(R.string.folder_create)) }
}

/**
 * For what needs the keyboard or more space than there is next to the finger.
 *
 * @param isScrollable Whether all of the [content] scrolls together.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FullSheet(
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    isScrollable: Boolean = true,
    content: @Composable ColumnScope.() -> Unit
) {
    val sheet =
        rememberBottomSheetState(SheetValue.Hidden, setOf(SheetValue.Hidden, SheetValue.Expanded))
    val scroll = rememberScrollState()
    ModalBottomSheet(onDismiss, modifier, sheet) {
        val color = MaterialTheme.colorScheme.onSurfaceVariant
        val scrolling =
            if (isScrollable) {
                Modifier.showsMore(scroll, color).verticalScroll(scroll).padding(bottom = 16.dp)
            } else {
                Modifier
            }
        Column(scrolling, content = content)
    }
}

@Composable
private fun AppEditor(app: App, catalog: Catalog, onSave: (Customization) -> Unit) {
    val original = app.installed.label
    var name by rememberSaveable { mutableStateOf(app.name) }
    var chosen by rememberSaveable {
        mutableStateOf(catalog.preferences.customizations[app.key]?.letters.orEmpty())
    }
    var icon by rememberSaveable(stateSaver = IconChoiceSaver) {
        mutableStateOf(catalog.preferences.customizations[app.key]?.icon)
    }
    var isLookingForIcon by rememberSaveable { mutableStateOf(false) }
    val shownName = name.trim().ifEmpty { original }
    val letters =
        remember(shownName, chosen, catalog) {
            catalog.indexes.associateWith { catalog.lettersOf(shownName, chosen, it) }
        }

    Column(
        Modifier.padding(horizontal = SIDE_PADDING),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(stringResource(R.string.icon), style = MaterialTheme.typography.titleMedium)
        IconChoices(
            app = app,
            catalog = catalog,
            chosen = icon,
            onChoose = { icon = it },
            onMore = { isLookingForIcon = true }
        )
        OutlinedTextField(
            value = name,
            onValueChange = { name = it },
            modifier = Modifier.fillMaxWidth(),
            label = { Text(stringResource(R.string.name)) },
            placeholder = { Text(original) },
            singleLine = true
        )
        Text(
            stringResource(R.string.letters),
            Modifier.padding(top = 8.dp),
            style = MaterialTheme.typography.titleMedium
        )
        Text(
            stringResource(
                when {
                    chosen.isEmpty() -> R.string.letters_automatic
                    letters.values.all(Set<String>::isEmpty) -> R.string.letters_none
                    else -> R.string.letters_custom
                }
            ),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodyMedium
        )
        for ((index, selection) in letters) {
            if (letters.size > 1) {
                Text(
                    languageName(index.language),
                    Modifier.padding(top = 8.dp),
                    style = MaterialTheme.typography.titleSmall
                )
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                for (letter in index.letters) {
                    val selected = letter in selection
                    FilterChip(
                        selected = selected,
                        onClick = {
                            val change = if (selected) selection - letter else selection + letter
                            // Taken out first, so that the last chosen is at the end.
                            chosen = chosen - index.language + (index.language to change)
                        },
                        label = { Text(letter) }
                    )
                }
            }
        }
        Row(Modifier.align(Alignment.End), Arrangement.spacedBy(8.dp)) {
            TextButton(
                onClick = {
                    name = original
                    chosen = emptyMap()
                    icon = null
                },
                enabled = shownName != original || chosen.isNotEmpty() || icon != null
            ) { Text(stringResource(R.string.reset)) }
            Button({
                onSave(Customization(shownName.takeIf { it != original }, chosen, icon))
            }) { Text(stringResource(R.string.save)) }
        }
    }
    if (isLookingForIcon) {
        IconSheet(
            app = app,
            catalog = catalog,
            onChoose = {
                icon = it
                isLookingForIcon = false
            },
            onDismiss = { isLookingForIcon = false }
        )
    }
}
