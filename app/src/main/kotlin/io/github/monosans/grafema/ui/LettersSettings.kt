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
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import io.github.monosans.grafema.R
import io.github.monosans.grafema.data.Catalog
import io.github.monosans.grafema.data.Fit
import io.github.monosans.grafema.data.Launcher
import io.github.monosans.grafema.data.Preferences
import io.github.monosans.grafema.data.RailSide
import java.util.Locale
import kotlin.math.ceil

/** Which letters there are, and where on the edge of the screen. */
@Composable
fun LettersSettings(
    catalog: Catalog,
    launcher: Launcher,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val preferences = catalog.preferences
    // What is under the finger, before it is chosen.
    var adjusted by remember(preferences) { mutableStateOf(preferences) }
    var isAdjusting by remember { mutableStateOf(false) }
    val previewState = rememberPreviewState(preferences)
    val isHeldSideways = isHeldSideways()
    val shown = remember(catalog, adjusted) { catalog.with(adjusted) }
    Box(modifier) {
        Page(
            title = stringResource(R.string.letters),
            onBack = onBack,
            preview = {
                ScreenPreview(preferences, previewState) {
                    ListMiniature(shown, launcher, it)
                }
            },
            previewState = previewState,
            onResize = launcher::setPreviewSize
        ) {
            Header(stringResource(R.string.alphabet))
            AlphabetChoices(catalog, launcher::setLanguage)
            Note(stringResource(R.string.alphabet_summary))
            Toggle(
                title = stringResource(R.string.every_word),
                summary = stringResource(R.string.every_word_summary),
                checked = preferences.everyWord,
                onChange = launcher::setEveryWord
            )
            Header(stringResource(R.string.rail))
            RailSides(catalog, launcher)
            val turns = turnsHome(preferences)
            for (isSideways in listOf(false, true)) {
                val isChangeable = turns || !isSideways
                Caption(wayName(isSideways))
                RailPlaceSettings(
                    catalog = catalog,
                    isSideways = isSideways,
                    launcher = launcher,
                    onPreview = { adjusted = it },
                    onAdjust = { isActive ->
                        if (isActive) previewState.isSideways = isSideways
                        // Only what is on the edge now can be shown there as large as it is.
                        if (isSideways == isHeldSideways) isAdjusting = isActive
                    },
                    enabled = isChangeable
                )
                if (isSideways) {
                    TurnOffer(
                        isNeeded = !isChangeable,
                        onTurn = {
                            launcher.setRotate(true)
                            previewState.isSideways = true
                        }
                    )
                }
            }
            StarNote()
        }
        EdgePreview(isAdjusting, shown)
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
@ReadOnlyComposable
fun sideNames(): List<Pair<RailSide, String>> {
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
    onAdjust: (Boolean) -> Unit,
    enabled: Boolean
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
            enabled = enabled,
            onSlide = { onPreview(preferences.withFit(isSideways, fit.copy(railHeight = it))) },
            notes = { if (enabled) LetterSizeNote(catalog, height.number, isSideways) }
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
            enabled = enabled && canMove,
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

/** The letters where they will be on the home screen, as large as there. */
@Composable
private fun BoxScope.EdgePreview(visible: Boolean, catalog: Catalog) {
    AnimatedVisibility(visible, Modifier.matchParentSize(), enter = fadeIn(), exit = fadeOut()) {
        Box(Modifier.fillMaxSize()) {
            val colors = MaterialTheme.colorScheme
            Edges(
                catalog = catalog,
                sides = catalog.preferences.sides,
                color = colors.onSurface,
                modifierOn = { Modifier.background(colors.surfaceContainer) }
            )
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
