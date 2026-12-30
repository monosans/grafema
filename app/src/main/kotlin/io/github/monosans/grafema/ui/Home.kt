package io.github.monosans.grafema.ui

import android.content.Intent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsetsSides.Companion.Horizontal
import androidx.compose.foundation.layout.WindowInsetsSides.Companion.Vertical
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Alignment.Companion.CenterHorizontally
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.monosans.grafema.R
import io.github.monosans.grafema.data.App
import io.github.monosans.grafema.data.Catalog
import io.github.monosans.grafema.data.Launcher
import io.github.monosans.grafema.data.Place
import io.github.monosans.grafema.data.Preferences
import io.github.monosans.grafema.data.RailSide
import io.github.monosans.grafema.data.isTablet
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * The home screen and, if the user has put widgets there, the page beside it.
 *
 * @param current What is saved. A finger that carries something is ahead of that.
 */
@Composable
fun Home(
    current: Catalog,
    launcher: Launcher,
    state: HomeState,
    edges: LetterEdges,
    color: Color,
    onOpen: (App) -> Unit,
    pull: ListPull,
    modifier: Modifier = Modifier
) {
    val order = state.widgetOrder
    val catalog =
        remember(current, order) {
            val arranged =
                order?.let { current.preferences.withArrangedWidgets(it.widgets, it.isLow) }
            arranged?.let(current::with) ?: current
        }
    val carried = state.carried
    val mover =
        rememberMover(catalog, launcher, state.moving, carried?.app) { state.moving = it }
    // The app that was being moved is gone.
    LaunchedEffect(mover == null) { if (mover == null) state.moving = null }
    CarriedLands(current, launcher, state, mover)
    val preferences = catalog.preferences
    WidgetsMakeWay(preferences, state)
    val hasAside = preferences.asideWidgets.isNotEmpty()
    val pages = state.pages
    SideEffect { pages.hasAside = hasAside }
    val movedAside = preferences.widgets.find { it.id == state.movedWidget }?.isAside
    LaunchedEffect(state.movedWidget, movedAside) {
        if (movedAside != null) pages.turnTo(if (movedAside) 1 else 0)
    }
    var knownPresses by remember { mutableIntStateOf(state.homePresses) }
    LaunchedEffect(state.homePresses, hasAside) {
        // A page of widgets that has just come is no reason to leave it.
        val isPressed = state.homePresses != knownPresses
        knownPresses = state.homePresses
        if (isPressed || !hasAside) pages.turnTo(0)
    }
    Box(
        modifier
            .fillMaxSize()
            .semantics {
                onLongClick {
                    state.menuOpen = true
                    true
                }
            }.pointerInput(mover == null) {
                if (mover == null) detectTapGestures(onLongPress = { state.menuOpen = true })
            }.pullsList(pull)
    ) {
        Column(Modifier.fillMaxSize().windowInsetsPadding(screenInsets.only(Vertical))) {
            val hasPages = pages.areTwo
            if (hasPages) {
                PageDots(
                    count = 2,
                    color = color,
                    distanceOf = pages::distanceOf,
                    onTurn = { pages.turnTo(if (pages.isAside) 0 else 1) },
                    modifier = Modifier.align(CenterHorizontally)
                )
            }
            val area =
                Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(screenInsets.only(Horizontal))
                    .padding(edges.padding)
            HomePager(
                pages = pages,
                // One page would still take a finger that goes up a little aslant.
                enabled = hasPages && mover == null,
                home = {
                    HomePage(
                        catalog = catalog,
                        launcher = launcher,
                        state = state,
                        edges = edges,
                        color = color,
                        onOpen = onOpen,
                        mover = mover,
                        clockSpace = if (hasPages) CLOCK_SPACE - DOTS_HEIGHT else CLOCK_SPACE,
                        modifier = area
                    )
                },
                aside = {
                    WidgetBoard(
                        catalog = catalog,
                        widgets = launcher.widgets,
                        shown = preferences.asideWidgets,
                        area = state.asideWidgets,
                        state = state,
                        color = color,
                        modifier = area.goesUp(state)
                    )
                },
                modifier = Modifier.weight(1f)
            )
        }
        PagesTurnFor(
            preferences,
            state,
            Modifier
                .fillMaxSize()
                .windowInsetsPadding(screenInsets.only(Horizontal))
                .padding(edges.padding)
        )
        if (mover != null && carried == null) {
            val isAtEnd = preferences.sides.last() == RailSide.END
            MoveStrip(
                ways = mover.waysIn(columnsIn(preferences, homeAppsWidth(preferences))).all,
                onDone = { state.moving = null },
                modifier =
                    Modifier
                        .align(if (isAtEnd) Alignment.BottomEnd else Alignment.BottomStart)
                        .windowInsetsPadding(screenInsets)
                        .padding(bottom = BOTTOM_PADDING)
            )
        }
    }
}

/** They go up with the finger that opens the list, as if they had more to scroll. */
private fun Modifier.goesUp(state: HomeState) = graphicsLayer {
    translationY = state.shiftFrom(0f) * PULL_DISTANCE.toPx()
}

/** The clock and the widgets at the top, the apps at the bottom, where a thumb reaches them. */
@Composable
private fun HomePage(
    catalog: Catalog,
    launcher: Launcher,
    state: HomeState,
    edges: LetterEdges,
    color: Color,
    onOpen: (App) -> Unit,
    mover: Mover?,
    clockSpace: Dp,
    modifier: Modifier = Modifier
) {
    val widgets = catalog.preferences.homeWidgets
    val layout = homeLayout(catalog.preferences)
    val isTablet = LocalConfiguration.current.isTablet
    val topAlignment = rememberGlidingAlignment(layout.top)
    val appsAlignment = rememberGlidingAlignment(layout.apps)
    val centering = if (layout.isSideBySide) Modifier else Modifier.padding(edges.centering)
    val isTopCentered = layout.top == Place.CENTER
    val favorites =
        @Composable { modifier: Modifier ->
            Column(
                modifier.fillMaxWidth().padding(bottom = BOTTOM_PADDING),
                horizontalAlignment = appsAlignment
            ) {
                // A grid takes nearly all of the width.
                val isCentered =
                    isTablet &&
                        layout.apps == Place.CENTER &&
                        !catalog.preferences.grid
                Column(
                    Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .scrollIfNeeded(color, state)
                        .goesUp(state)
                        .then(if (isCentered) centering else Modifier),
                    Arrangement.Bottom,
                    appsAlignment
                ) {
                    Apps(
                        apps = mover?.apps ?: catalog.favorites,
                        catalog = catalog,
                        color = color,
                        onOpen = onOpen,
                        onMenu = { state.menuApp = it },
                        mover = mover,
                        carried = state.carried?.takeIf { it.app != null },
                        isAtBottom = true
                    )
                }
            }
        }
    val header =
        @Composable {
            Column(
                Modifier.onGloballyPositioned {
                    state.homeWidgets.top = it.boundsWithoutClip().bottom
                },
                horizontalAlignment = topAlignment
            ) {
                if (LocalWindowInfo.current !is MiniatureWindow) {
                    CrashNotice(
                        launcher.crashes,
                        Modifier.widthIn(max = MAX_ROW).padding(12.dp, 8.dp)
                    )
                    GesturesNotice(
                        preferences = catalog.preferences,
                        state = state,
                        onButtonsHidden = launcher::setButtonsHidden,
                        modifier = Modifier.widthIn(max = MAX_ROW).padding(12.dp, 8.dp)
                    )
                }
                HomeClock(
                    clock = catalog.preferences.clock,
                    color = color,
                    // The widgets of a phone need all of the width.
                    modifier =
                        (if (isTopCentered && !isTablet) centering else Modifier)
                            .padding(SIDE_PADDING, clockSpace, SIDE_PADDING, 24.dp),
                    alignment = topAlignment,
                    // A full screen may have no other spot to hold.
                    onHold = { state.menuOpen = true }.takeIf { mover == null }
                )
            }
        }
    // How far the widgets are on the way from the clock to the apps.
    val lowness =
        animateFloatAsState(
            if (catalog.preferences.widgetsLow) 1f else 0f,
            // The default would end with a hop of a few pixels.
            visibilityThreshold = 0.001f
        )
    val arrangement = remember { Lowered(lowness::value) }
    val isLowered by remember { derivedStateOf { lowness.value > 0f } }
    val top =
        @Composable { modifier: Modifier, lack: Dp ->
            Column(
                modifier.then(if (isTopCentered && isTablet) centering else Modifier),
                arrangement,
                topAlignment
            ) {
                header()
                WidgetPages(
                    catalog = catalog,
                    widgets = launcher.widgets,
                    state = state,
                    color = color,
                    place = layout.top,
                    lack = lack,
                    modifier = Modifier.weight(1f, fill = false)
                )
            }
        }
    if (catalog.hasOnlyWidgets && mover == null) {
        WidgetBoard(
            catalog = catalog,
            widgets = launcher.widgets,
            shown = widgets,
            area = state.homeWidgets,
            state = state,
            color = color,
            modifier =
                modifier
                    .goesUp(state)
                    .then(if (isTopCentered && isTablet) centering else Modifier),
            columnPlace = layout.top,
            rowPlace = layout.top,
            arrangement = arrangement,
            header = header
        )
        return
    }
    BoxWithConstraints(modifier) {
        val height = maxHeight
        if (layout.isSideBySide) {
            Row {
                if (layout.appsComeFirst) favorites(Modifier.weight(1f).fillMaxHeight())
                // Next to a clock alone the apps can come closer.
                val fill = widgets.isNotEmpty() || layout.top != Place.START
                top(Modifier.weight(1f, fill).heightIn(min = if (isLowered) height else 0.dp), 0.dp)
                if (!layout.appsComeFirst) favorites(Modifier.weight(1f).fillMaxHeight())
            }
        } else {
            val count = (mover?.apps ?: catalog.favorites).size.coerceAtLeast(2)
            val rows = appsHeight(count, catalog, maxWidth) + BOTTOM_PADDING
            // However high the widgets are, that much is left for the apps: two rows on a phone.
            val least = minOf(rows, height * 0.3f)
            Column {
                val appsHeight = glidingAppsHeight(count, catalog, this@BoxWithConstraints.maxWidth)
                val isLow = isLowered
                top(
                    Modifier.fillMaxWidth().heightIn(max = height - least).heightAtLeast {
                        if (isLow) height - appsHeight() - BOTTOM_PADDING else 0.dp
                    },
                    rows - least
                )
                favorites(Modifier.weight(1f))
            }
        }
    }
}

/** How much of the width the apps have there. */
@Composable
fun homeAppsWidth(preferences: Preferences, isSideways: Boolean = isSideways(preferences)): Dp {
    val width = widthBesideLetters(preferences, isSideways)
    return if (homeLayout(preferences, isSideways).isSideBySide) width / 2 else width
}

/** How much of the width the digits of the clock can take. */
@Composable
fun clockWidth(catalog: Catalog): Dp {
    val preferences = catalog.preferences
    val layout = homeLayout(preferences)
    val isSideBySide = layout.isSideBySide && !catalog.hasOnlyWidgets
    val width = widthBesideLetters(preferences)
    // In the middle of the screen it has as much space on the side without letters.
    val isBesideLetters =
        layout.top == Place.CENTER && !isSideBySide && preferences.sides.size == 1
    val beside = if (isBesideLetters) RAIL_WIDTH else 0.dp
    return (if (isSideBySide) width / 2 else width) - beside - SIDE_PADDING * 2
}

/** What the system bars and the letters on the edges leave of the width. */
@Composable
fun widthBesideLetters(
    preferences: Preferences,
    isSideways: Boolean = isSideways(preferences)
): Dp {
    val letters = RAIL_WIDTH * preferences.sides.size
    return homeWindow(preferences, isSideways).width - homeBars(isSideways).width - letters
}

/**
 * Begins at the bottom, next to the thumb, and goes back there with each of the home presses.
 * Without the check a column that fits would still stretch under a finger.
 */
@Composable
private fun Modifier.scrollIfNeeded(color: Color, state: HomeState): Modifier {
    val scroll = rememberScrollState()
    LaunchedEffect(state.homePresses) { scroll.animateScrollTo(0) }
    return showsMore(scroll, color, isReversed = true)
        .scrollsFor(state.carried?.takeIf { it.app != null }, scroll, isReversed = true)
        .verticalScroll(
            scroll,
            enabled = scroll.canScrollForward || scroll.canScrollBackward,
            reverseScrolling = true
        )
}

/** Has what a finger has let go fly to its place and saves that. */
@Composable
private fun CarriedLands(catalog: Catalog, launcher: Launcher, state: HomeState, mover: Mover?) {
    val carried = state.carried?.takeIf(Carried::isDropped) ?: return
    val currentCatalog by rememberUpdatedState(catalog)
    val currentMover by rememberUpdatedState(mover)
    LaunchedEffect(carried) {
        if (carried.isTurning) {
            snapshotFlow { carried.isTurning }.first { !it }
            // The widgets on the new page still make way.
            repeat(2) { withFrameNanos {} }
        }
        carried.isLanding = true
        val apps = currentMover?.apps?.map(App::key).takeIf { carried.app != null }
        val order = state.widgetOrder
        if (apps != null) currentMover?.onSave()
        if (order != null) launcher.arrangeWidgets(order.widgets, order.isLow)
        // Its new place may be on another page.
        if (carried.slot == null) state.movedWidget = carried.widget
        coroutineScope {
            launch { if (carried.slot != null) carried.goTo(0f) }
            // Until the new order is saved, everything would go back to the old one.
            withTimeoutOrNull(SAVING) {
                snapshotFlow { currentCatalog }.first { saved ->
                    (apps == null || saved.favorites.map(App::key) == apps) &&
                        (order == null || saved.preferences.has(order))
                }
            }
        }
        state.letGo()
    }
}

private fun Preferences.has(order: WidgetOrder): Boolean =
    withArrangedWidgets(order.widgets, order.isLow) == this

private class HomeAction(val name: Int, val icon: Int, val intent: Intent)

/**
 * The menu of the home screen itself.
 *
 * @param isAside Whether it is open on the page beside it.
 */
@Composable
fun HomeMenu(
    isOpen: Boolean,
    finger: Finger,
    isAside: Boolean,
    onOpenPrivateSpace: (() -> Unit)?,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val items =
        listOf(
            HomeAction(
                R.string.wallpaper,
                R.drawable.ic_wallpaper,
                context.wallpaperChooser()
            ),
            HomeAction(
                R.string.add_widget,
                R.drawable.ic_widgets,
                WidgetsActivity.intent(context, isAside)
            ),
            HomeAction(
                R.string.edit_home,
                R.drawable.ic_edit,
                SettingsActivity.intent(context, SettingsPage.HOME)
            ),
            HomeAction(
                R.string.settings,
                R.drawable.ic_settings,
                Intent(context, SettingsActivity::class.java)
            )
        )
    val home = rememberHomeRole()
    val title = stringResource(R.string.home_screen)
    FingerMenu(
        item = title.takeIf { isOpen },
        keyOf = { it },
        titleOf = { it },
        finger = finger,
        onDismiss = onDismiss,
        hasHeading = false
    ) {
        for (item in items) {
            FingerMenuItem(item.name, item.icon) {
                onDismiss()
                context.tryStart(item.intent)
            }
        }
        if (!home.isHeld) {
            FingerMenuItem(R.string.set_as_default, R.drawable.ic_home) {
                onDismiss()
                home.request()
            }
        }
        onOpenPrivateSpace?.let {
            FingerMenuItem(R.string.private_space, R.drawable.ic_lock) {
                onDismiss()
                it()
            }
        }
    }
}

val MAX_ROW = 420.dp
val BOTTOM_PADDING = 16.dp

/** In milliseconds. More than enough unless there is no space left on the device. */
private const val SAVING = 1000L

/** Above the clock. */
private val CLOCK_SPACE = 32.dp
