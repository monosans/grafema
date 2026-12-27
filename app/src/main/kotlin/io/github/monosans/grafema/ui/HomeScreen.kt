package io.github.monosans.grafema.ui

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.ReportDrawn
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.changedToDownIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import io.github.monosans.grafema.data.App
import io.github.monosans.grafema.data.AppFolder
import io.github.monosans.grafema.data.Catalog
import io.github.monosans.grafema.data.Icons
import io.github.monosans.grafema.data.Launcher
import io.github.monosans.grafema.data.RailSide
import io.github.monosans.grafema.gestures.Edge
import io.github.monosans.grafema.gestures.GestureLink
import kotlin.math.ceil

@Composable
fun HomeScreen(
    catalog: Catalog,
    launcher: Launcher,
    state: HomeState,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val rails = remember { mutableStateMapOf<RailSide, Rect>() }
    val sides = catalog.preferences.sides
    val edges = rememberLetterEdges(sides)
    // Both sides are equally high. One that is gone has left its last place behind.
    val reach = sides.firstNotNullOfOrNull(rails::get)?.top ?: 0f
    val finger = remember(state, reach) { Finger({ state.touch }, reach) { state.touch = it } }
    val room = listRoom(catalog, reach)
    val main = remember(catalog, room) { ListItems(catalog.sections, room) }
    val second = remember(catalog, room) { catalog.secondSections?.let { ListItems(it, room) } }
    val items =
        RailSide.entries.associateWith { if (it == RailSide.START) second ?: main else main }
    val layouts =
        sides.associateWith { side ->
            key(side) {
                rails[side]?.let { rememberListLayout(items.getValue(side), it, catalog.icons) }
            }
        }
    val shown = state.side.takeIf { it in sides } ?: sides.last()
    val layout = layouts[shown]
    val onWallpaper = rememberWallpaperContentColor()
    LaunchedEffect(state, state.settling) { state.settle() }
    // On the way both are there, from before it begins until after it ends.
    val showsHome by
        remember(state) {
            derivedStateOf { state.openness < 1f || state.isPulled || !state.listOpen }
        }
    val showsList by
        remember(state) {
            derivedStateOf { state.openness > 0f || state.isPulled || state.listOpen }
        }
    val isOnList by remember(state) { derivedStateOf { state.openness > 0.5f } }
    val content = if (isOnList) MaterialTheme.colorScheme.onSurface else onWallpaper
    val animatedContent = animateColorAsState(content)
    SystemBarsFor(content)

    ReportDrawn()
    val isSearching by
        remember(state) { derivedStateOf { state.query != null && state.openness == 1f } }
    val hasLetters = !isSearching && state.moving == null && main.letters.isNotEmpty()
    LettersKeepTheirEdges(launcher.gestures, if (hasLetters) sides else emptyList())

    // Going back from the home screen would only close it and open it again.
    BackHandler(state.listOpen || state.moving != null || state.isAside || rememberIsHome()) {
        state.goBack()
    }

    // The list stays as it is for the way back from the app.
    val open = { app: App ->
        if (app.installed is AppFolder) {
            state.folder = OpenFolder(app.key, isEditing = app.installed.content.isEmpty())
        } else {
            launcher.prepareFor(app) { context.open(app) }
        }
    }
    val openList = { layout?.let { state.openList(0, it, shown) } ?: Unit }
    val pull =
        rememberListPull(state, onPullDown = context::openNotifications) {
            layout?.let { state.startPull(it, shown) }
            layout != null
        }
    Box(modifier.fillMaxSize().noteTouches(state)) {
        if (showsHome) {
            Home(
                catalog = catalog,
                launcher = launcher,
                state = state,
                edges = edges,
                color = onWallpaper,
                onOpen = open,
                pull = pull,
                modifier =
                    Modifier.graphicsLayer { alpha = 1f - shareOf(state.openness, 0f, HANDOVER) }
            )
        }
        if (showsList) {
            AppList(
                catalog = catalog,
                items = items.getValue(shown),
                layout = layout,
                launcher = launcher,
                state = state,
                onOpen = open,
                pull = pull,
                modifier =
                    Modifier.graphicsLayer { alpha = shareOf(state.openness, HANDOVER / 2, 1f) }
            )
        }
        // Under the letters, so that the picked one stays in sight.
        Tour(catalog, launcher, state, edges, openList)
        if (hasLetters) {
            val current by remember(layout, state) {
                derivedStateOf {
                    layout?.takeIf { showsList && state.query == null }?.let(state::sectionInSight)
                }
            }
            val isShowing =
                state.tourStep == TourStep.LETTERS && !state.listOpen && !state.picking
            val sweep = if (isShowing) rememberSweep(items.getValue(shown).letters.size) else null
            for (side in edges.sides) {
                key(side) {
                    val isShown = items[side] === items[shown]
                    Edge(
                        side = side,
                        place = railPlace(catalog.preferences),
                        color = animatedContent::value,
                        onSearch = state::openSearch,
                        modifier =
                            Modifier.slidesOver(side, edges).graphicsLayer {
                                // The search leaves no space for them.
                                if (state.query != null) {
                                    alpha = 1f - shareOf(state.openness, 0f, HANDOVER)
                                }
                            }
                    ) { place ->
                        LetterRail(
                            letters = items.getValue(side).letters,
                            current = { if (isShown) sweep?.value ?: current else null },
                            pressed = side == shown && (state.picking || isShowing),
                            side = side,
                            hold = state.hold,
                            color = animatedContent::value,
                            share = { if (sweep == null) state.openness else 1f },
                            onLetter = { section ->
                                layouts[side]?.let { state.openList(section, it, side, isShown) }
                            },
                            modifier = place.onPlaced { rails[side] = it.boundsInRoot() }
                        )
                    }
                }
            }
        }
        OpenedFolder(catalog, launcher, state, finger, open)
        WidgetResizer(catalog, launcher, state, onWallpaper)
    }
    AppMenu(
        app = state.menuApp,
        catalog = catalog,
        launcher = launcher,
        finger = finger,
        isOnHome = !state.listOpen,
        onEditFolder = { folder -> state.folder = OpenFolder(folder.key, isEditing = true) },
        onMove = {
            state.goHome()
            state.moving = it.key
        },
        onDismiss = { state.menuApp = null }
    )
    WidgetMenu(catalog, launcher, state, finger)
    HomeMenu(
        isOpen = state.menuOpen,
        finger = finger,
        isAside = state.isAside,
        // Someone who keeps the private space secret finds it through the search.
        onOpenPrivateSpace = { state.privateSpaceOpen = true }.takeIf {
            catalog.shownPrivateSpace?.isSecret == false
        },
        onDismiss = { state.menuOpen = false }
    )
    if (state.privateSpaceOpen) {
        val dismiss = { state.privateSpaceOpen = false }
        catalog.shownPrivateSpace?.let { PrivateSpaceSheet(it, catalog, dismiss) }
    }
}

@Composable
private fun OpenedFolder(
    catalog: Catalog,
    launcher: Launcher,
    state: HomeState,
    finger: Finger,
    onOpen: (App) -> Unit
) {
    val opened = state.folder
    val folder = catalog.apps.find { it.key == opened?.key }?.installed as? AppFolder
    val isEditing = opened?.isEditing == true
    FolderCard(
        folder = folder.takeUnless { isEditing },
        catalog = catalog,
        finger = finger,
        onOpen = {
            state.folder = null
            onOpen(it)
        },
        onMenu = { state.menuApp = it },
        onEdit = { state.folder = folder?.let { OpenFolder(it.key, isEditing = true) } },
        onDismiss = { state.folder = null }
    )
    if (folder == null || !isEditing) return
    FolderSheet(
        folder = folder,
        catalog = catalog,
        launcher = launcher,
        onDone = { state.folder = OpenFolder(folder.key).takeIf { folder.content.isNotEmpty() } },
        onDismiss = { state.folder = null }
    )
}

/** For what opens under the finger. Another one may rest on the letters meanwhile. */
private fun Modifier.noteTouches(state: HomeState) = pointerInput(state) {
    awaitPointerEventScope {
        while (true) {
            awaitPointerEvent(PointerEventPass.Initial)
                .changes
                .find { it.changedToDownIgnoreConsumed() }
                ?.let { state.touch = it.position }
        }
    }
}

/** Otherwise a finger on the letters would go back. */
@Composable
private fun LettersKeepTheirEdges(gestures: GestureLink, sides: List<RailSide>) {
    val isLtr = LocalLayoutDirection.current == LayoutDirection.Ltr
    LifecycleResumeEffect(gestures, sides, isLtr) {
        gestures.letters.value =
            sides.mapTo(mutableSetOf()) {
                if ((it == RailSide.START) == isLtr) Edge.LEFT else Edge.RIGHT
            }
        onPauseOrDispose { gestures.letters.value = emptySet() }
    }
}

/** Whether the system has opened this as the home screen. The introduction opens it as any other. */
@Composable
private fun rememberIsHome(): Boolean {
    val activity = LocalActivity.current
    return remember(activity) { activity?.intent?.hasCategory(Intent.CATEGORY_HOME) == true }
}

/** @param top Where the letters on the edge begin, in pixels. */
@Composable
private fun listRoom(catalog: Catalog, top: Float): ListRoom {
    val density = LocalDensity.current
    val window = LocalWindowInfo.current
    val bottom = window.containerSize.height - WindowInsets.navigationBars.getBottom(density)
    val height = bottom - top
    val iconSize = catalog.icons.gridSize.dp
    val width = widthBesideLetters(catalog.preferences) - LETTER_MARGIN
    val maxGridColumns = width / minTileWidth(iconSize)
    return with(density) {
        ListRoom(
            columns = (window.containerDpSize.width / MIN_COLUMN).toInt().coerceAtLeast(1),
            rows = (height / rowHeight(catalog.icons).roundToPx()).toInt(),
            gridColumns = ceil(maxGridColumns / ROOMY).toInt()..maxGridColumns.toInt(),
            gridRows = (height / tileHeight(iconSize).roundToPx()).toInt(),
            layout = catalog.preferences.listLayout
        )
    }
}

/** Null when there is nothing to lay out. */
@Composable
private fun rememberListLayout(items: ListItems, rail: Rect, icons: Icons): ListLayout? {
    val density = LocalDensity.current
    val height = LocalWindowInfo.current.containerSize.height
    val bottom = height - WindowInsets.navigationBars.getBottom(density)
    val rowHeight = rowHeight(icons)
    val tileHeight = tileHeight(icons.gridSize.dp)
    return remember(items, rail, density, height, bottom, rowHeight, tileHeight) {
        if (items.letters.isEmpty()) return@remember null
        val cells = RailCells(items.letters.size, rail.height, density)
        ListLayout(
            // A row takes whole pixels on the screen.
            rows =
                with(density) {
                    items.heights(
                        rowHeight.roundToPx().toFloat(),
                        tileHeight.roundToPx().toFloat()
                    )
                },
            gap = with(density) { SECTION_GAP.roundToPx().toFloat() },
            height = height.toFloat(),
            top = rail.top,
            bottom = bottom.toFloat(),
            letterAt = { rail.top + cells.centerOf(it.toFloat()) }
        )
    }
}

/** Dark icons on a light background and the other way around. */
@Composable
fun SystemBarsFor(content: Color) {
    val window = LocalActivity.current?.window ?: return
    val lightBackground = content.luminance() < 0.5f
    SideEffect {
        WindowCompat.getInsetsController(window, window.decorView).run {
            isAppearanceLightStatusBars = lightBackground
            isAppearanceLightNavigationBars = lightBackground
        }
    }
}

val SIDE_PADDING = 24.dp

/** How far [value] is on its way from [start] to [end]. */
private fun shareOf(value: Float, start: Float, end: Float): Float =
    ((value - start) / (end - start)).coerceIn(0f, 1f)

/** Where a pulled list has taken over from the home screen, so that the two are hardly mixed. */
private const val HANDOVER = 0.4f

/** How much wider than it has to be a name gets at most. Nearly all fit into that. */
private const val ROOMY = 1.5f

/** The narrowest a column of apps gets. */
private val MIN_COLUMN = 360.dp
