package io.github.monosans.grafema.ui

import android.app.WallpaperColors
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.WindowInfo
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import io.github.monosans.grafema.R
import io.github.monosans.grafema.data.Catalog
import io.github.monosans.grafema.data.Launcher
import io.github.monosans.grafema.data.Preferences
import io.github.monosans.grafema.data.RailSide
import kotlin.math.roundToInt

/**
 * Which way of holding the device a page shows: the one the user has changed something for last, and
 * at first the one it is held.
 */
@Stable
class ShownWay(isSideways: Boolean) {
    var isSideways by mutableStateOf(isSideways)

    companion object {
        val Saver = Saver<ShownWay, Boolean>({ it.isSideways }, ::ShownWay)
    }
}

@Composable
fun rememberShownWay(preferences: Preferences): ShownWay {
    val isNow = isSideways(preferences)
    return rememberSaveable(isNow, saver = ShownWay.Saver) { ShownWay(isNow) }
}

/**
 * What a page of the settings changes, as large as there is space for.
 *
 * @param shownWay From [rememberShownWay]. It can be turned as well.
 */
@Composable
fun ScreenPreview(
    preferences: Preferences,
    shownWay: ShownWay,
    modifier: Modifier = Modifier,
    miniature: @Composable (isSideways: Boolean) -> Unit
) {
    val turns = turnsHome(preferences)
    Box(modifier.fillMaxSize()) {
        Crossfade(shownWay.isSideways && turns) { isSideways ->
            Box(Modifier.fillMaxSize(), Alignment.Center) { miniature(isSideways) }
        }
        if (turns) {
            IconButton(
                { shownWay.isSideways = !shownWay.isSideways },
                Modifier.align(Alignment.BottomEnd)
            ) {
                Icon(painterResource(R.drawable.ic_rotate), stringResource(R.string.turn_preview))
            }
        }
    }
}

/** The home screen the way it is with the preferences of the [catalog]. */
@Composable
fun HomeMiniature(
    catalog: Catalog,
    launcher: Launcher,
    isSideways: Boolean,
    modifier: Modifier = Modifier
) {
    val wallpaper = rememberWallpaperColors()
    val color = contentColorOn(wallpaper)
    Miniature(catalog.preferences, isSideways, modifier.background(brushOf(wallpaper))) {
        val state = remember { HomeState() }
        ShowChangedPage(catalog.preferences, state.pages)
        val edges = rememberLetterEdges(catalog.preferences.sides)
        Home(
            catalog = catalog,
            launcher = launcher,
            state = state,
            edges = edges,
            color = color,
            onOpen = {},
            pull = rememberListPull(state, onPullDown = {}, onStart = { false })
        )
        Edges(catalog, edges.sides, color, modifierOn = { Modifier.slidesOver(it, edges) })
    }
}

/** Turns to the widget page when something changes there, and back when it does elsewhere. */
@Composable
private fun ShowChangedPage(preferences: Preferences, pages: HomePages) {
    var known by remember { mutableStateOf(preferences) }
    LaunchedEffect(preferences) {
        val hasChangedAside = preferences.asideWidgets != known.asideWidgets
        val hasChanged = preferences != known
        // The next change may come before the page has turned.
        known = preferences
        if (hasChanged) pages.turnTo(if (hasChangedAside) 1 else 0)
    }
}

/** The list of all apps the way it is with the preferences of the [catalog]. */
@Composable
fun ListMiniature(
    catalog: Catalog,
    launcher: Launcher,
    isSideways: Boolean,
    modifier: Modifier = Modifier
) {
    Miniature(catalog.preferences, isSideways, modifier) {
        val state = remember { HomeState() }
        val side = catalog.preferences.sides.last()
        val sections = catalog.sectionsOn(side)
        val room = listRoom(catalog)
        val items = remember(sections, room) { ListItems(sections, room) }
        val rails = remember { mutableStateMapOf<RailSide, Rect>() }
        val layout = rails[side]?.let { rememberListLayout(items, it, catalog) }
        // The letter with the most apps shows best what the choices come to.
        val largest = sections.indices.maxByOrNull { sections[it].apps.size }
        DisposableEffect(state, layout, largest, side) {
            if (layout != null && largest != null) {
                state.goHome(animated = false)
                state.openList(largest, layout, side)
            }
            onDispose {}
        }
        AppList(
            catalog = catalog,
            items = items,
            layout = layout,
            launcher = launcher,
            state = state,
            onOpen = {},
            pull = rememberListPull(state, onPullDown = {}, onStart = { false })
        )
        val currentLayout by rememberUpdatedState(layout)
        val current by remember(state) {
            derivedStateOf { currentLayout?.let(state::sectionInSight) }
        }
        Edges(
            catalog = catalog,
            sides = catalog.preferences.sides,
            color = MaterialTheme.colorScheme.onSurface,
            current = { edge -> current.takeIf { edge == side } },
            onPlace = { edge, bounds -> rails[edge] = bounds }
        )
    }
}

/**
 * The letters on the edges of the screen, only to look at.
 *
 * @param current Index of the letter to highlight on a side.
 * @param onPlace Gets where in the box the letters are.
 */
@Composable
fun BoxScope.Edges(
    catalog: Catalog,
    sides: List<RailSide>,
    color: Color,
    modifier: Modifier = Modifier,
    modifierOn: @Composable (RailSide) -> Modifier = { Modifier },
    current: (RailSide) -> Int? = { null },
    onPlace: (RailSide, Rect) -> Unit = { _, _ -> }
) {
    if (catalog.sections.isEmpty()) return
    val hold = remember { RailHold() }
    val screen = remember { Screen() }
    Box(modifier.matchParentSize().onPlaced { screen.coordinates = it }) {
        for (side in sides) {
            key(side) {
                Edge(
                    side = side,
                    place = railPlace(catalog.preferences),
                    color = { color },
                    onSearch = {},
                    modifier = modifierOn(side)
                ) { place ->
                    LetterRail(
                        letters = catalog.sectionsOn(side).map { it.letter },
                        current = { current(side) },
                        pressed = false,
                        side = side,
                        hold = hold,
                        color = { color },
                        onLetter = {},
                        modifier =
                            place.onPlaced {
                                screen.coordinates?.run { onPlace(side, localBoundingBoxOf(it)) }
                            }
                    )
                }
            }
        }
    }
}

private class Screen {
    var coordinates: LayoutCoordinates? = null
}

/**
 * A screen of the device made smaller as a whole, with everything on it as it is there. Nothing in
 * it reacts to a finger.
 */
@Composable
private fun Miniature(
    preferences: Preferences,
    isSideways: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    val size = homeWindow(preferences, isSideways)
    val held = LocalWindowInfo.current.containerSize
    val pixels =
        if (isSideways == isHeldSideways()) held else IntSize(held.height, held.width)
    val insets = homeInsets(isSideways)
    val window = remember(size, pixels, insets) { MiniatureWindow(size, pixels, insets) }
    CompositionLocalProvider(LocalWindowInfo provides window) {
        val shape = RoundedCornerShape(12.dp)
        Box(
            Modifier
                .clip(shape)
                .then(modifier)
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape)
                .clearAndSetSemantics {}
                .focusProperties { canFocus = false }
                .pointerInput(Unit) {
                    awaitPointerEventScope {
                        while (true) {
                            awaitPointerEvent(PointerEventPass.Initial)
                                .changes
                                .forEach { it.consume() }
                        }
                    }
                }.shrunkFrom(pixels),
            content = content
        )
    }
}

/**
 * What a [Miniature] gives everything in it for the window.
 *
 * @property insets What the screen it shows stays clear of.
 */
class MiniatureWindow(
    override val containerDpSize: DpSize,
    override val containerSize: IntSize,
    val insets: WindowInsets
) : WindowInfo {
    override val isWindowFocused = true
}

/** Lays the content out in that [size] whatever space there is, and then makes it fit. */
private fun Modifier.shrunkFrom(size: IntSize) = layout { measurable, constraints ->
    val scale =
        minOf(
            1f,
            constraints.maxWidth / size.width.toFloat(),
            constraints.maxHeight / size.height.toFloat()
        )
    val content = measurable.measure(Constraints.fixed(size.width, size.height))
    layout((size.width * scale).roundToInt(), (size.height * scale).roundToInt()) {
        content.placeWithLayer(0, 0) {
            scaleX = scale
            scaleY = scale
            transformOrigin = TransformOrigin(0f, 0f)
        }
    }
}

/** No app gets to see the wallpaper itself, only the colors that stand out in it. */
private fun brushOf(wallpaper: WallpaperColors?): Brush {
    val first = wallpaper?.primaryColor?.let { Color(it.toArgb()) } ?: Color.DarkGray
    val second = wallpaper?.secondaryColor?.let { Color(it.toArgb()) } ?: first
    return Brush.verticalGradient(listOf(first, second))
}
