package io.github.monosans.grafema.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import io.github.monosans.grafema.R
import io.github.monosans.grafema.data.App
import io.github.monosans.grafema.data.Catalog
import io.github.monosans.grafema.data.IconChoice
import io.github.monosans.grafema.data.Icons
import io.github.monosans.grafema.data.InstalledApp
import io.github.monosans.grafema.data.THEMED_ICONS
import io.github.monosans.grafema.data.readPicture
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Null stands for no choice. */
val IconChoiceSaver =
    listSaver<IconChoice?, String?>(
        save = { it?.run { listOf(pack, drawable, picture) }.orEmpty() },
        restore = { saved ->
            saved.takeIf { it.isNotEmpty() }?.let { (pack, drawable, picture) ->
                IconChoice(pack, drawable, picture)
            }
        }
    )

/**
 * The icons [app] can have: first those that are made for it, then everything else.
 *
 * @param chosen Null if it has the same kind of icon as the other apps.
 * @param onMore Opens everything in the icon packs.
 */
@Composable
fun IconChoices(
    app: App,
    catalog: Catalog,
    chosen: IconChoice?,
    onChoose: (IconChoice?) -> Unit,
    onMore: () -> Unit,
    modifier: Modifier = Modifier
) {
    val packs = catalog.iconPacks.associate { it.packageName to it.label }
    val inPacks by
        produceState(emptyList(), app, catalog.icons, packs) {
            val installed = app.installed as? InstalledApp ?: return@produceState
            val choices = catalog.icons.choicesFor(installed, packs.keys.toList())
            // One of them is the same as for the others.
            val isThemed =
                catalog.icons.coveredBy(THEMED_ICONS, listOf(installed)).isNotEmpty()
            val usual =
                catalog.preferences.iconSources
                    .takeWhile { it != THEMED_ICONS || !isThemed }
                    .firstNotNullOfOrNull { source -> choices.find { it.pack == source } }
            value = choices.filter { it != usual }
        }
    // With no icon pack in use this is what it has anyway.
    val own = IconChoice().takeIf {
        app.installed is InstalledApp &&
            catalog.preferences.iconPack != null
    }
    val picture = stringResource(R.string.icon_picture)
    val choices =
        buildMap {
            put(null, stringResource(R.string.icon_like_others))
            own?.let { put(it, stringResource(R.string.icon_of_app)) }
            for (choice in inPacks) put(choice, packs[choice.pack].orEmpty())
            if (chosen !in this) {
                put(chosen, chosen?.pack?.let { packs[it] ?: it } ?: picture)
            }
        }
    Column(modifier) {
        FlowRow(
            Modifier.fillMaxWidth().selectableGroup(),
            Arrangement.spacedBy(4.dp),
            Arrangement.spacedBy(4.dp)
        ) {
            for ((choice, name) in choices) {
                Choice(
                    App(app.installed, app.name, choice),
                    name,
                    catalog.icons,
                    choice == chosen
                ) {
                    onChoose(choice)
                }
            }
        }
        FlowRow {
            if (packs.isNotEmpty()) {
                TextButton(onMore) { Text(stringResource(R.string.icon_more)) }
            }
            PictureButton(picture, onChoose)
        }
    }
}

/** Goes without access to the pictures: the system shows them and hands over only the chosen one. */
@Composable
private fun PictureButton(text: String, onChoose: (IconChoice) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val picker =
        rememberLauncherForActivityResult(PickVisualMedia()) { uri ->
            if (uri == null) return@rememberLauncherForActivityResult
            scope.launch {
                val picture = context.readPicture(uri)
                if (picture == null) {
                    context.showCannotOpen()
                } else {
                    onChoose(IconChoice(picture = picture))
                }
            }
        }
    TextButton({
        context.tryOpen { picker.launch(PickVisualMediaRequest(PickVisualMedia.ImageOnly)) }
    }) { Text(text) }
}

@Composable
private fun Choice(app: App, name: String, icons: Icons, isChosen: Boolean, onChoose: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Column(
        Modifier
            .width(CHOICE_WIDTH)
            .clip(MaterialTheme.shapes.medium)
            .background(if (isChosen) colors.secondaryContainer else Color.Transparent)
            .selectable(isChosen, role = Role.RadioButton, onClick = onChoose)
            .padding(4.dp, 8.dp),
        Arrangement.spacedBy(8.dp),
        Alignment.CenterHorizontally
    ) {
        AppIcon(app, icons, size = CHOICE)
        Text(
            name,
            color = if (isChosen) colors.onSecondaryContainer else colors.onSurface,
            overflow = TextOverflow.Ellipsis,
            maxLines = 2,
            textAlign = TextAlign.Center,
            style = MaterialTheme.typography.labelMedium
        )
    }
}

/** Everything in the icon packs, what may suit [app] first. */
@Composable
fun IconSheet(
    app: App,
    catalog: Catalog,
    onChoose: (IconChoice) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) = FullSheet(onDismiss, modifier, isScrollable = false) {
    val packs = catalog.iconPacks
    var picked by rememberSaveable { mutableStateOf(catalog.preferences.iconPack) }
    // The one picked may have been removed.
    val name = (packs.find { it.packageName == picked } ?: packs.firstOrNull())?.packageName
    var query by rememberSaveable { mutableStateOf("") }
    val all by
        produceState<List<IconChoice>?>(null, name, catalog.icons) {
            value = null
            value =
                name?.let {
                    val choices = catalog.icons.choicesIn(it)
                    withContext(Dispatchers.Default) { suited(choices, app) }
                }
        }
    val found = remember(all, query) { all?.let { found(it, query) } }
    OutlinedTextField(
        value = query,
        onValueChange = { query = it },
        modifier = Modifier.fillMaxWidth().padding(horizontal = SIDE_PADDING),
        placeholder = { Text(stringResource(R.string.search)) },
        singleLine = true
    )
    if (packs.size > 1) {
        Row(
            Modifier.horizontalScroll(rememberScrollState()).padding(SIDE_PADDING, 4.dp),
            Arrangement.spacedBy(8.dp)
        ) {
            for (pack in packs) {
                FilterChip(
                    selected = pack.packageName == name,
                    onClick = { picked = pack.packageName },
                    label = { Text(pack.label) }
                )
            }
        }
    }
    if (found?.isEmpty() == true) {
        Text(
            stringResource(R.string.nothing_found),
            Modifier.padding(SIDE_PADDING),
            MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
    LazyVerticalGrid(
        GridCells.Adaptive(CHOICE + 16.dp),
        Modifier.fillMaxSize(),
        // Whatever else is looked for starts at the top.
        key(name, query) { rememberLazyGridState() },
        contentPadding = PaddingValues(SIDE_PADDING - 8.dp, 8.dp)
    ) {
        items(found.orEmpty(), { it.drawable.orEmpty() }) { choice ->
            Preview(choice, catalog.icons) { onChoose(choice) }
        }
    }
}

@Composable
private fun Preview(choice: IconChoice, icons: Icons, onClick: () -> Unit) {
    val image by produceState(icons.cachedPreview(choice), choice, icons) {
        value = icons.preview(choice)
    }
    val name = choice.drawable.orEmpty().replace('_', ' ')
    Spacer(
        Modifier
            .clip(MaterialTheme.shapes.medium)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = name }
            .padding(8.dp)
            .wrapContentWidth()
            .size(CHOICE)
            .drawBehind {
                val side = size.width.roundToInt()
                image?.let { drawImage(it, dstSize = IntSize(side, side)) }
            }
    )
}

/** Puts first the ones named like [app]. All there is to go by is the names of the drawables. */
fun suited(choices: List<IconChoice>, app: App): List<IconChoice> {
    val component = (app.installed as? InstalledApp)?.info?.componentName?.packageName.orEmpty()
    val words =
        (component.split('.') + app.installed.label.lowercase().split(' '))
            .filterTo(mutableSetOf()) { it.length > 2 && it !in COMMON_WORDS }
    return choices.sortedByDescending { choice ->
        words.count {
            it in
                choice.drawable.orEmpty().lowercase()
        }
    }
}

/** Those with every word of the [query] in their names. */
fun found(choices: List<IconChoice>, query: String): List<IconChoice> {
    val words = query.lowercase().split(' ', '_').filter(String::isNotEmpty)
    return choices.filter { choice -> words.all { it in choice.drawable.orEmpty().lowercase() } }
}

/** They are in the names of all kinds of apps. */
private val COMMON_WORDS = setOf("com", "org", "net", "app", "apps", "android", "mobile")
private val CHOICE = 56.dp
private val CHOICE_WIDTH = 88.dp
