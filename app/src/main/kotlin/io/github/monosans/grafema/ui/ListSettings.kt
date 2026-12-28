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
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.add
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import io.github.monosans.grafema.R
import io.github.monosans.grafema.data.Catalog
import io.github.monosans.grafema.data.Fit
import io.github.monosans.grafema.data.Launcher
import io.github.monosans.grafema.data.ListLayoutChoice
import io.github.monosans.grafema.data.Preferences
import io.github.monosans.grafema.data.RailSide
import java.util.Locale
import kotlin.math.ceil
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
    var isPreviewed by remember { mutableStateOf(false) }
    var isSideways by remember { mutableStateOf(false) }
    Box(modifier) {
        Contents(
            catalog = catalog,
            launcher = launcher,
            onPreview = { preview = it },
            onAdjust = { way, isActive ->
                if (isActive) {
                    isSideways = way
                    isPreviewed = true
                } else if (way == isSideways) {
                    isPreviewed = false
                }
            },
            onOpen = onOpen,
            onBack = onBack
        )
        EdgePreview(isPreviewed, catalog, preview, isSideways)
    }
}

@Composable
private fun Contents(
    catalog: Catalog,
    launcher: Launcher,
    onPreview: (Preferences) -> Unit,
    onAdjust: (isSideways: Boolean, isActive: Boolean) -> Unit,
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
                ListLayoutChoice.AUTO to stringResource(R.string.layout_mixed),
                ListLayoutChoice.GRID to stringResource(R.string.layout_grid)
            )
        Segments(layouts, catalog.preferences.listLayout, launcher::setListLayout)
        Note(stringResource(R.string.list_layout_summary))
        ListRows(catalog, launcher)
        Header(stringResource(R.string.list_place))
        Segments(sideNames(), catalog.preferences.listSide, launcher::setListSide)
        Note(stringResource(R.string.list_place_summary))
        Header(stringResource(R.string.rail))
        RailSides(catalog, launcher)
        val window = LocalWindowInfo.current.containerDpSize
        // A phone held sideways is too low to leave a choice.
        val isLow = minOf(window.width, window.height) < LOW_WINDOW
        val ways = if (isLow) listOf(false) else waysToHold(catalog.preferences)
        for (isSideways in ways) {
            if (ways.size > 1) WayName(isSideways)
            RailPlaceSettings(
                catalog = catalog,
                isSideways = isSideways,
                launcher = launcher,
                onPreview = onPreview,
                onAdjust = { onAdjust(isSideways, it) }
            )
        }
    }
}

/** How many apps are in a row of a list and of a grid, whichever of them there are. */
@Composable
private fun ColumnScope.ListRows(catalog: Catalog, launcher: Launcher) {
    val preferences = catalog.preferences
    val layout = preferences.listLayout
    val ways = waysToHold(preferences)
    // An upright phone has space for one app with its name beside it, so there is nothing to choose.
    val lists =
        ways.filter { layout != ListLayoutChoice.GRID && listColumnsOn(preferences, it).last > 1 }
    val grids = if (layout == ListLayoutChoice.LIST) emptyList() else ways
    if (lists.isEmpty() && grids.isEmpty()) return
    Header(stringResource(R.string.columns))
    for (isSideways in ways) {
        val way =
            stringResource(if (isSideways) R.string.held_sideways else R.string.held_upright)
                .takeIf { ways.size > 1 }
        if (isSideways in lists) {
            val kind =
                stringResource(R.string.layout_list).takeIf { layout == ListLayoutChoice.AUTO }
            RowsOf(way, kind)
            RowChoices(
                numbers = listColumnsOn(preferences, isSideways),
                chosen = listColumns(preferences, isSideways),
                suited = suitedListColumns(preferences, isSideways),
                notes = emptyList(),
                onChoose = { launcher.setFit(isSideways) { copy(listColumns = it) } }
            )
        }
        if (isSideways in grids) {
            val kind =
                stringResource(R.string.layout_grid).takeIf { layout == ListLayoutChoice.AUTO }
            RowsOf(way, kind)
            GridRows(catalog, isSideways) {
                launcher.setFit(isSideways) { copy(listGridColumns = it) }
            }
        }
    }
}

@Composable
private fun RowsOf(way: String?, kind: String?) {
    val names = listOfNotNull(way, kind)
    if (names.isNotEmpty()) Caption(names.joinToString(" · "))
}

@Composable
private fun ColumnScope.GridRows(catalog: Catalog, isSideways: Boolean, onChoose: (Int?) -> Unit) {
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
        onChoose = onChoose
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

/** Which hand picks the letters. */
@Composable
fun RailSideChoices(
    chosen: List<RailSide>,
    onChoose: (Set<RailSide>) -> Unit,
    modifier: Modifier = Modifier
) {
    val both = RailSide.entries.toSet() to stringResource(R.string.rail_both)
    val sides = sideNames().map { (side, name) -> setOf(side) to name } + both
    Segments(sides, chosen.toSet(), onChoose, modifier)
}

/** In the order they are on the screen. */
@Composable
private fun sideNames(): List<Pair<RailSide, String>> {
    val left = stringResource(R.string.rail_left)
    val right = stringResource(R.string.rail_right)
    val isLtr = LocalLayoutDirection.current == LayoutDirection.Ltr
    return listOf(
        RailSide.START to if (isLtr) left else right,
        RailSide.END to if (isLtr) right else left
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
            val first = catalog.alphabet.toLanguageTag()
            LanguageChoices(
                catalog = catalog,
                chosen = second ?: first,
                // The same as on the other side goes on following it.
                onChoose = { tag -> launcher.setSecondLanguage(tag.takeIf { it != first }) }
            )
        }
    }
}

/** @param onAdjust Gets whether the user is at one of the numbers right now. */
@Composable
private fun RailPlaceSettings(
    catalog: Catalog,
    isSideways: Boolean,
    launcher: Launcher,
    onPreview: (Preferences) -> Unit,
    onAdjust: (Boolean) -> Unit
) {
    val interactions = remember { MutableInteractionSource() }
    val isSliding by interactions.collectIsDraggedAsState()
    var isTyping by remember { mutableStateOf(false) }
    val adjust by rememberUpdatedState(onAdjust)
    LaunchedEffect(isSliding || isTyping) { adjust(isSliding || isTyping) }
    val preferences = catalog.preferences
    val fit = preferences.fitOn(isSideways)
    val place = railPlace(preferences, isSideways)
    val suited = railPlace(preferences.withFit(isSideways, Fit()), isSideways)
    val heights = railHeights(preferences, isSideways)
    val height = rememberSliderState(place.height, heights)
    Column(
        Modifier.padding(top = 16.dp).onFocusChanged { isTyping = it.hasFocus },
        Arrangement.spacedBy(ListItemDefaults.SegmentedGap)
    ) {
        NumberSlider(
            title = stringResource(R.string.height),
            state = height,
            range = heights,
            // What is recommended goes on following the screen.
            onChoose = { chosen ->
                launcher.setFit(isSideways) {
                    copy(railHeight = chosen.takeIf { it != suited.height })
                }
            },
            summary = stringResource(R.string.rail_height_summary),
            marks = listOf(Mark(suited.height)),
            shape = ListItemDefaults.segmentedShapes(0, 2).shape,
            interactions = interactions,
            onSlide = { onPreview(preferences.withFit(isSideways, fit.copy(railHeight = it))) },
            notes = { LetterSizeNote(catalog, height.number, isSideways) }
        )
        // Letters as high as the screen have nowhere to go.
        val canMove = place.height < heights.last
        NumberSlider(
            title = stringResource(R.string.rail_position),
            state = rememberSliderState(place.position, RAIL_POSITIONS),
            range = RAIL_POSITIONS,
            onChoose = { position ->
                launcher.setFit(isSideways) {
                    copy(railPosition = position.takeIf { it != suited.position })
                }
            },
            summary =
                stringResource(
                    if (canMove) {
                        R.string.rail_position_summary
                    } else {
                        R.string.rail_position_none
                    }
                ),
            marks = listOf(Mark(suited.position)),
            shape = ListItemDefaults.segmentedShapes(1, 2).shape,
            interactions = interactions,
            enabled = canMove,
            onSlide = { onPreview(preferences.withFit(isSideways, fit.copy(railPosition = it))) }
        )
    }
}

/** What becomes of the letters when they take that much of the [height]. */
@Composable
private fun LetterSizeNote(catalog: Catalog, height: Int, isSideways: Boolean) {
    val count = maxOf(catalog.sections.size, catalog.secondSections?.size ?: 0)
    val growth = growthOf(count, catalog.preferences, isSideways)
    val (least, most) = growth.run { ceil(start).toInt() to ceil(endInclusive).toInt() }
    when {
        height < least && least <= 100 -> SliderNote(stringResource(R.string.rail_dots, least))
        height > most -> SliderNote(stringResource(R.string.rail_full, most))
    }
}

private val RAIL_POSITIONS = 0..100

/** The letters where they will be on the home screen. */
@Composable
private fun BoxScope.EdgePreview(
    visible: Boolean,
    catalog: Catalog,
    preferences: Preferences,
    isSideways: Boolean
) {
    if (catalog.sections.isEmpty()) return
    AnimatedVisibility(visible, Modifier.matchParentSize(), enter = fadeIn(), exit = fadeOut()) {
        val height = homeWindow(preferences, isSideways).height
        val insets =
            if (isSideways == isHeldSideways()) {
                screenInsets
            } else {
                screenInsets
                    .only(WindowInsetsSides.Horizontal)
                    .add(WindowInsets(bottom = homeBars(isSideways).height))
            }
        Box(Modifier.fillMaxSize().asHighAs(height)) {
            val color = MaterialTheme.colorScheme.onSurface
            val background = Modifier.background(MaterialTheme.colorScheme.surfaceContainer)
            val hold = remember { RailHold() }
            for (side in preferences.sides) {
                Edge(
                    side = side,
                    place = railPlace(preferences, isSideways),
                    color = { color },
                    onSearch = {},
                    modifier = background,
                    insets = insets
                ) { place ->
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

/** The languages the apps are named in. */
@Composable
fun AlphabetChoices(catalog: Catalog, onChoose: (String) -> Unit, modifier: Modifier = Modifier) {
    LanguageChoices(catalog, catalog.alphabet.toLanguageTag(), onChoose, modifier)
}

@Composable
private fun LanguageChoices(
    catalog: Catalog,
    chosen: String,
    onChoose: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    // Those in use stay on the list even if their last app is gone.
    val inUse = listOf(catalog.alphabet.toLanguageTag(), chosen)
    val languages = (catalog.languages.map(Locale::toLanguageTag) + inUse).distinct()
    Choices(languages.map { it to languageName(it) }, chosen, onChoose, modifier)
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

/**
 * Gives the content that [height] whatever there is, for a device held the other way. What is too
 * high gets smaller as a whole.
 */
private fun Modifier.asHighAs(height: Dp) = layout { measurable, constraints ->
    val space = IntSize(constraints.maxWidth, constraints.maxHeight)
    val full = height.roundToPx()
    val scale = minOf(1f, space.height / full.toFloat())
    val content = measurable.measure(Constraints.fixed((space.width / scale).roundToInt(), full))
    layout(space.width, space.height) {
        content.placeWithLayer(
            (space.width - content.width) / 2,
            (space.height - content.height) / 2
        ) {
            scaleX = scale
            scaleY = scale
        }
    }
}
