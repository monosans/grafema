package io.github.monosans.grafema.ui

import android.content.Intent
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.monosans.grafema.R
import io.github.monosans.grafema.data.App
import io.github.monosans.grafema.data.Catalog
import io.github.monosans.grafema.data.HomePlace
import io.github.monosans.grafema.data.Launcher
import io.github.monosans.grafema.data.Preferences
import io.github.monosans.grafema.data.isTablet

/** The clock and the widgets at the top, the apps at the bottom, where a thumb reaches them. */
@Composable
fun Home(
    catalog: Catalog,
    launcher: Launcher,
    state: HomeState,
    edges: LetterEdges,
    color: Color,
    onOpen: (App) -> Unit,
    pull: ListPull,
    modifier: Modifier = Modifier
) {
    val mover = rememberMover(catalog, launcher, state.moving) { state.moving = it }
    // The app that was being moved is gone.
    LaunchedEffect(mover == null) { if (mover == null) state.moving = null }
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
        val widgets = catalog.preferences.widgets
        val layout = homeLayout(catalog.preferences)
        val isTablet = LocalConfiguration.current.isTablet
        val topAlignment = rememberGlidingAlignment(layout.top)
        val appsAlignment = rememberGlidingAlignment(layout.apps)
        val centering = if (layout.isSideBySide) Modifier else Modifier.padding(edges.centering)
        val isTopCentered = layout.top == HomePlace.CENTER
        val favorites =
            @Composable { modifier: Modifier ->
                Column(
                    modifier.fillMaxWidth().padding(bottom = BOTTOM_PADDING),
                    horizontalAlignment = appsAlignment
                ) {
                    // A grid takes nearly all of the width.
                    val isCentered =
                        isTablet &&
                            layout.apps == HomePlace.CENTER &&
                            !catalog.preferences.grid
                    Column(
                        Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .scrollIfNeeded(color, state.homePresses)
                            .graphicsLayer {
                                // They go up with the finger, as if they had more to scroll.
                                translationY = state.shiftFrom(0f) * PULL_DISTANCE.toPx()
                            }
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
                            mover = mover
                        )
                    }
                    mover?.let {
                        MovePanel(
                            mover = it,
                            columns = columnsIn(catalog, homeAppsWidth(catalog.preferences)),
                            onDone = { state.moving = null },
                            modifier = Modifier.widthIn(
                                max = MAX_ROW
                            ).padding(12.dp, 8.dp, 12.dp, 0.dp)
                        )
                    }
                }
            }
        val top =
            @Composable { modifier: Modifier, lack: Dp ->
                Column(
                    modifier.then(if (isTopCentered && isTablet) centering else Modifier),
                    horizontalAlignment = topAlignment
                ) {
                    GesturesNotice(
                        preferences = catalog.preferences,
                        state = state,
                        onButtonsHidden = launcher::setButtonsHidden,
                        modifier = Modifier.widthIn(max = MAX_ROW).padding(12.dp, 8.dp)
                    )
                    HomeClock(
                        clock = catalog.preferences.clock,
                        color = color,
                        // The widgets of a phone need all of the width.
                        modifier =
                            (if (isTopCentered && !isTablet) centering else Modifier)
                                .padding(SIDE_PADDING, 32.dp, SIDE_PADDING, 24.dp),
                        alignment = topAlignment,
                        // A full screen may have no other spot to hold.
                        onHold = { state.menuOpen = true }.takeIf { mover == null }
                    )
                    // The arrows need their space.
                    if (mover == null) {
                        WidgetPages(
                            catalog = catalog,
                            widgets = launcher.widgets,
                            state = state,
                            color = color,
                            lack = lack,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                    }
                }
            }
        val area =
            Modifier
                .fillMaxSize()
                .windowInsetsPadding(screenInsets)
                .padding(edges.padding)
        if (layout.isSideBySide) {
            Row(area) {
                if (layout.appsComeFirst) favorites(Modifier.weight(1f).fillMaxHeight())
                // Next to a clock alone the apps can come closer.
                val fill = widgets.isNotEmpty() || layout.top != HomePlace.START
                top(Modifier.weight(1f, fill).fillMaxHeight(), 0.dp)
                if (!layout.appsComeFirst) favorites(Modifier.weight(1f).fillMaxHeight())
            }
        } else {
            BoxWithConstraints(area) {
                val height = maxHeight
                val count = catalog.favorites.size.coerceAtLeast(2)
                val rows = appsHeight(count, catalog, maxWidth) + BOTTOM_PADDING
                // However high the widgets are, that much is left for the apps: two rows on a phone.
                val least = minOf(rows, height * 0.3f)
                Column {
                    top(Modifier.fillMaxWidth().heightIn(max = height - least), rows - least)
                    favorites(Modifier.weight(1f))
                }
            }
        }
    }
}

/** How much of the width the apps have there. */
@Composable
fun homeAppsWidth(preferences: Preferences): Dp {
    val width = widthBesideLetters(preferences)
    return if (homeLayout(preferences).isSideBySide) width / 2 else width
}

/** What the system bars and the letters on the edges leave of the width. */
@Composable
fun widthBesideLetters(preferences: Preferences): Dp {
    val edges = edgePadding(preferences)
    val bars = WindowInsets.safeDrawing.asPaddingValues()
    val direction = LocalLayoutDirection.current
    val taken =
        listOf(edges, bars).fold(0.dp) { sum, padding ->
            sum + padding.calculateStartPadding(direction) + padding.calculateEndPadding(direction)
        }
    return LocalWindowInfo.current.containerDpSize.width - taken
}

/**
 * Begins at the bottom, next to the thumb, and goes back there with each of the [homePresses].
 * Without the check a column that fits would still stretch under a finger.
 */
@Composable
private fun Modifier.scrollIfNeeded(color: Color, homePresses: Int): Modifier {
    val scroll = rememberScrollState()
    LaunchedEffect(homePresses) { scroll.animateScrollTo(0) }
    return showsMore(scroll, color, isReversed = true).verticalScroll(
        scroll,
        enabled = scroll.canScrollForward || scroll.canScrollBackward,
        reverseScrolling = true
    )
}

/** The menu of the home screen itself. */
@Composable
fun HomeMenu(
    isOpen: Boolean,
    finger: Finger,
    onOpenPrivateSpace: (() -> Unit)?,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val items =
        listOf(
            R.string.wallpaper to context.wallpaperChooser(),
            R.string.add_widget to Intent(context, WidgetsActivity::class.java),
            R.string.edit_home to SettingsActivity.intent(context, SettingsPage.HOME),
            R.string.settings to Intent(context, SettingsActivity::class.java)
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
        for ((name, intent) in items) {
            FingerMenuItem(stringResource(name)) {
                onDismiss()
                context.tryStart(intent)
            }
        }
        if (!home.isHeld) {
            FingerMenuItem(stringResource(R.string.set_as_default)) {
                onDismiss()
                home.request()
            }
        }
        onOpenPrivateSpace?.let {
            FingerMenuItem(stringResource(R.string.private_space)) {
                onDismiss()
                it()
            }
        }
    }
}

val MAX_ROW = 420.dp
private val BOTTOM_PADDING = 16.dp
