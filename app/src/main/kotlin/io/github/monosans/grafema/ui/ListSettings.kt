package io.github.monosans.grafema.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import io.github.monosans.grafema.R
import io.github.monosans.grafema.data.Catalog
import io.github.monosans.grafema.data.Launcher
import io.github.monosans.grafema.data.ListLayoutChoice
import io.github.monosans.grafema.data.Preferences
import io.github.monosans.grafema.data.RAIL_HEIGHTS
import io.github.monosans.grafema.data.RailSide
import java.util.Locale
import kotlin.math.roundToInt

/** Which letters there are, and what is listed under them. */
@Composable
fun ListSettings(
    catalog: Catalog,
    launcher: Launcher,
    onOpen: (SettingsPage) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val preferences = catalog.preferences
    var preview by remember(preferences) { mutableStateOf(preferences) }
    val slider = remember { MutableInteractionSource() }
    val isSliding by slider.collectIsDraggedAsState()
    var isTyping by remember { mutableStateOf(false) }
    Box(modifier) {
        Contents(
            catalog = catalog,
            launcher = launcher,
            slider = slider,
            onPreview = { preview = it },
            onType = { isTyping = it },
            onOpen = onOpen,
            onBack = onBack
        )
        EdgePreview(isSliding || isTyping, catalog, preview)
    }
}

@Composable
private fun Contents(
    catalog: Catalog,
    launcher: Launcher,
    slider: MutableInteractionSource,
    onPreview: (Preferences) -> Unit,
    onType: (Boolean) -> Unit,
    onOpen: (SettingsPage) -> Unit,
    onBack: () -> Unit
) {
    Page(stringResource(R.string.app_list), onBack) {
        Header(stringResource(R.string.alphabet))
        AlphabetChoices(catalog, launcher::setLanguage)
        Note(stringResource(R.string.alphabet_summary))
        Toggle(
            title = stringResource(R.string.every_word),
            summary = stringResource(R.string.every_word_summary),
            checked = catalog.preferences.everyWord,
            onChange = launcher::setEveryWord
        )
        AppSettings(catalog, launcher, onOpen)
        Header(stringResource(R.string.list_layout))
        val layouts =
            listOf(
                ListLayoutChoice.LIST to stringResource(R.string.layout_list),
                ListLayoutChoice.AUTO to stringResource(R.string.columns_auto),
                ListLayoutChoice.GRID to stringResource(R.string.layout_grid)
            )
        Segments(layouts, catalog.preferences.listLayout, launcher::setListLayout)
        Note(stringResource(R.string.list_layout_summary))
        Header(stringResource(R.string.rail))
        RailSides(catalog, launcher)
        RailPlaceSettings(
            preferences = catalog.preferences,
            launcher = launcher,
            interactions = slider,
            onPreview = onPreview,
            modifier = Modifier.onFocusChanged { onType(it.hasFocus) }
        )
    }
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

/** Which hand picks the letters. */
@Composable
fun RailSideChoices(
    chosen: List<RailSide>,
    onChoose: (Set<RailSide>) -> Unit,
    modifier: Modifier = Modifier
) {
    val left = stringResource(R.string.rail_left)
    val right = stringResource(R.string.rail_right)
    val isLtr = LocalLayoutDirection.current == LayoutDirection.Ltr
    Segments(
        // In the order they are on the screen.
        listOf(
            setOf(RailSide.START) to if (isLtr) left else right,
            setOf(RailSide.END) to if (isLtr) right else left,
            RailSide.entries.toSet() to stringResource(R.string.rail_both)
        ),
        chosen.toSet(),
        onChoose,
        modifier
    )
}

@Composable
private fun ColumnScope.RailSides(catalog: Catalog, launcher: Launcher) {
    val isLtr = LocalLayoutDirection.current == LayoutDirection.Ltr
    val sides = catalog.preferences.sides
    RailSideChoices(sides, launcher::setRails)
    val second = catalog.preferences.secondLanguage
    // One chosen earlier can still be taken back, even if no app is named in it any more.
    AnimatedVisibility(sides.size > 1 && (catalog.languages.size > 1 || second != null)) {
        Column {
            Header(stringResource(if (isLtr) R.string.alphabet_left else R.string.alphabet_right))
            LanguageChoices(
                catalog = catalog,
                chosen = second,
                default = stringResource(R.string.alphabet_same),
                onChoose = launcher::setSecondLanguage
            )
        }
    }
}

@Composable
private fun RailPlaceSettings(
    preferences: Preferences,
    launcher: Launcher,
    interactions: MutableInteractionSource,
    onPreview: (Preferences) -> Unit,
    modifier: Modifier = Modifier
) {
    val place = railPlace(preferences)
    val isChanged = preferences.railHeight != null || preferences.railPosition != null
    val count = if (isChanged) 3 else 2
    Column(modifier.padding(top = 16.dp), Arrangement.spacedBy(ListItemDefaults.SegmentedGap)) {
        Percent(
            title = stringResource(R.string.height),
            summary = stringResource(R.string.rail_height_summary),
            value = place.height,
            range = RAIL_HEIGHTS,
            shape = ListItemDefaults.segmentedShapes(0, count).shape,
            interactions = interactions,
            onSlide = { onPreview(preferences.copy(railHeight = it)) },
            onChoose = launcher::setRailHeight
        )
        Percent(
            title = stringResource(R.string.rail_position),
            summary = stringResource(R.string.rail_position_summary),
            value = place.position,
            range = 0..100,
            shape = ListItemDefaults.segmentedShapes(1, count).shape,
            interactions = interactions,
            onSlide = { onPreview(preferences.copy(railPosition = it)) },
            onChoose = launcher::setRailPosition,
            // Letters as high as the screen have nowhere to go.
            enabled = place.height < RAIL_HEIGHTS.last
        )
        if (isChanged) {
            LinkRow(
                title = stringResource(R.string.rail_reset),
                summary = stringResource(R.string.rail_reset_summary),
                shapes = ListItemDefaults.segmentedShapes(2, count),
                onClick = {
                    launcher.setRailHeight(null)
                    launcher.setRailPosition(null)
                }
            )
        }
    }
}

/** @param onSlide Gets every value on the way to the chosen one. */
@Composable
private fun Percent(
    title: String,
    summary: String,
    value: Int,
    range: IntRange,
    shape: Shape,
    interactions: MutableInteractionSource,
    onSlide: (Int) -> Unit,
    onChoose: (Int) -> Unit,
    enabled: Boolean = true
) {
    val state =
        remember(value, range) {
            SliderState(
                value.toFloat(),
                trackRange = range.first.toFloat()..range.last.toFloat()
            )
        }
    val focus = LocalFocusManager.current
    Surface(shape = shape, color = MaterialTheme.colorScheme.surfaceBright) {
        Column(Modifier.fillMaxWidth().padding(16.dp, 12.dp)) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text(title)
                    Text(
                        summary,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
                NumberField(
                    title = title,
                    value = state.value.roundToInt(),
                    range = range,
                    unit = "%",
                    onChoose = onChoose,
                    // Clear of the letters that show up at the edge.
                    modifier = Modifier.padding(end = 24.dp),
                    enabled = enabled
                )
            }
            Slider(
                state = state,
                onValueChange = {
                    focus.clearFocus()
                    state.value = it
                    onSlide(it.roundToInt())
                },
                modifier =
                    Modifier.padding(horizontal = 24.dp).semantics { contentDescription = title },
                enabled = enabled,
                onValueChangeFinished = { onChoose(state.value.roundToInt()) },
                interactionSource = interactions
            )
        }
    }
}

/** The letters where they will be on the home screen. */
@Composable
private fun BoxScope.EdgePreview(visible: Boolean, catalog: Catalog, preferences: Preferences) {
    if (catalog.sections.isEmpty()) return
    AnimatedVisibility(visible, Modifier.matchParentSize(), enter = fadeIn(), exit = fadeOut()) {
        Box(Modifier.fillMaxSize()) {
            val color = MaterialTheme.colorScheme.onSurface
            val background = Modifier.background(MaterialTheme.colorScheme.surfaceContainer)
            val hold = remember { RailHold() }
            for (side in preferences.sides) {
                Edge(side, railPlace(preferences), { color }, onSearch = {}, background) { place ->
                    val second = catalog.secondSections?.takeIf { side == RailSide.START }
                    LetterRail(
                        letters = (second ?: catalog.sections).map { it.letter },
                        current = { null },
                        pressed = false,
                        side = side,
                        hold = hold,
                        color = { color },
                        onLetter = {},
                        modifier = place
                    )
                }
            }
        }
    }
}

/** The languages the apps are named in, and the automatic choice between them. */
@Composable
fun AlphabetChoices(catalog: Catalog, onChoose: (String?) -> Unit, modifier: Modifier = Modifier) {
    val automatic = nameInText(catalog.automaticLanguage.toLanguageTag())
    LanguageChoices(
        catalog = catalog,
        chosen = catalog.preferences.language,
        default = stringResource(R.string.alphabet_automatic, automatic),
        onChoose = onChoose,
        modifier = modifier
    )
}

/** @param default The name of the choice that stands for null. */
@Composable
private fun LanguageChoices(
    catalog: Catalog,
    chosen: String?,
    default: String,
    onChoose: (String?) -> Unit,
    modifier: Modifier = Modifier
) {
    // The chosen language stays on the list even if its last app is gone.
    val languages =
        (catalog.languages.map(Locale::toLanguageTag) + listOfNotNull(chosen)).distinct()
    val choices = listOf(null to default) + languages.map { it to languageName(it) }
    Choices(choices, chosen, onChoose, modifier)
}

@Composable
@ReadOnlyComposable
internal fun languageName(tag: String): String {
    val displayLocale = LocalConfiguration.current.locales[0]
    return nameInText(tag).replaceFirstChar { it.titlecase(displayLocale) }
}

/** Many languages write it in lower case there. */
@Composable
@ReadOnlyComposable
private fun nameInText(tag: String): String =
    Locale.forLanguageTag(tag).getDisplayName(LocalConfiguration.current.locales[0])
