package io.github.monosans.grafema.ui

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.monosans.grafema.R
import io.github.monosans.grafema.data.App
import io.github.monosans.grafema.data.AppFolder
import io.github.monosans.grafema.data.AppOwner
import io.github.monosans.grafema.data.Catalog
import io.github.monosans.grafema.data.Icons
import io.github.monosans.grafema.data.InstalledApp
import io.github.monosans.grafema.data.Launcher
import io.github.monosans.grafema.data.ListLayoutChoice
import io.github.monosans.grafema.data.PinnedShortcut
import io.github.monosans.grafema.data.RailSide
import io.github.monosans.grafema.data.TABLET_WIDTH_DP
import kotlin.math.roundToInt

@Composable
fun AppList(
    catalog: Catalog,
    items: ListItems,
    layout: ListLayout?,
    launcher: Launcher,
    state: HomeState,
    onOpen: (App) -> Unit,
    pull: ListPull,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    Box(
        modifier.fillMaxSize().background(
            colors.surface.copy(alpha = if (catalog.preferences.black) 1f else 0.94f)
        )
    ) {
        val query = state.query
        when {
            query != null -> Search(query, catalog, launcher, state, onOpen)
            layout != null -> Letters(items, layout, catalog, state, onOpen, pull)
        }
    }
}

@Composable
private fun Letters(
    items: ListItems,
    layout: ListLayout,
    catalog: Catalog,
    state: HomeState,
    onOpen: (App) -> Unit,
    pull: ListPull
) {
    val padding =
        with(LocalDensity.current) {
            edgePadding(
                catalog.preferences,
                top = layout.paddingTop.toDp(),
                bottom = layout.paddingBottom.toDp()
            )
        }
    val rowHeight = rowHeight(catalog.icons)
    val iconSize = listIconSize(catalog)
    val iconMargin = listIconMargin(catalog)
    val tileHeight = tileHeight(iconSize)
    val picking by animateFloatAsState(if (state.picking) 1f else 0f)
    LaunchedEffect(state, layout, state.target) { state.glide(layout) }
    // Only the sides are kept clear: rows scroll under the status and navigation bars.
    val sides = screenInsets.only(WindowInsetsSides.Horizontal)
    val side = catalog.preferences.listSide
    val isAtEnd = side == RailSide.END
    // The alphabet of the other side has an order of its own.
    val rearrangement = key(state.side) { rememberRearrangement(items, isAtEnd) }
    val isNarrow = LocalWindowInfo.current.containerDpSize.width < TABLET_WIDTH_DP.dp
    // The letter that comes out from under the finger would cover a part of a grid. So the one in the
    // list stands on that side, and the other takes its place. On a wide screen it would be too far
    // from its apps.
    val isLetterLast =
        if (catalog.preferences.listLayout == ListLayoutChoice.GRID && isNarrow) {
            state.side == RailSide.END
        } else {
            isAtEnd
        }
    val isCovered = isLetterLast == (state.side == RailSide.END)
    LazyColumn(
        Modifier
            .fillMaxSize()
            .nestedScroll(pull)
            .fadeUnderStatusBar()
            .windowInsetsPadding(sides),
        state.list,
        padding
    ) {
        items(items.items, ListItem::key, { it.isFirst to it.isGrid }) { item ->
            Row(
                Modifier
                    // The apps of a row that others fill up have moved or fade on their own.
                    .animateItem(
                        fadeOutSpec = FADE.takeIf { item.isFirst || item.columns == 1 }
                    )
                    .fillMaxWidth()
                    .padding(top = if (item.isFirst) SECTION_GAP else 0.dp)
                    .height(if (item.isGrid) tileHeight else rowHeight)
                    .graphicsLayer {
                        // Moving the whole list would confuse the finger that pulls it.
                        translationY = state.shiftFrom(1f) * PULL_DISTANCE.toPx()
                        // A finger on a letter leaves only its apps in sight.
                        if (picking > 0f) {
                            alpha = lerp(1f, state.visibilityOf(item.section, layout), picking)
                        }
                        compositingStrategy = CompositingStrategy.ModulateAlpha
                    },
                horizontalArrangement = Arrangement.aligned(side.alignment),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // The letter is level with the icons, which in a grid aren't in the middle.
                val level = if (item.isGrid) Modifier.align(Alignment.Top) else Modifier
                val height = if (item.isGrid) iconSize + TILE_GAP else rowHeight
                val letter =
                    @Composable {
                        Box(
                            level.size(LETTER_MARGIN, height).padding(start = LETTER_PADDING),
                            Alignment.Center
                        ) {
                            // Large text may be higher than the icon.
                            val looks =
                                Modifier
                                    .wrapContentHeight(unbounded = true)
                                    .graphicsLayer { if (isCovered) alpha = 1f - picking }
                            if (item.isFirst) Initial(item.letter, looks)
                        }
                    }
                val cellWidth = maxCellWidth(item.isGrid, iconSize)
                val cell =
                    @Composable { app: App, isGone: Boolean, modifier: Modifier ->
                        val color = MaterialTheme.colorScheme.onSurface
                        val open = { onOpen(app) }.takeUnless { isGone }
                        val hold = { state.menuApp = app }
                        if (item.isGrid) {
                            AppTile(app, catalog.icons, iconSize, color, open, hold, modifier)
                        } else {
                            // Icons of two sizes in one list would look like a mistake.
                            val isMixed = catalog.preferences.listLayout == ListLayoutChoice.AUTO
                            AppRow(
                                app = app,
                                icons = catalog.icons,
                                color = color,
                                onClick = open,
                                onLongClick = hold,
                                modifier = modifier,
                                side = side,
                                iconSize = if (isMixed) iconSize else catalog.icons.size.dp,
                                iconMargin = iconMargin
                            )
                        }
                    }
                if (!isLetterLast) letter()
                // Those without an app keep the others in line to the pixel.
                for (column in 0 until item.columns) {
                    val cellHeight = if (item.isGrid) tileHeight else rowHeight
                    Box(
                        Modifier.weight(1f, fill = false).width(cellWidth),
                        propagateMinConstraints = true
                    ) {
                        for (gone in rearrangement.goneFrom(item.spotAt(column))) {
                            val fading =
                                Modifier
                                    .glides(gone.way, cellHeight) { 1f }
                                    .fades({ rearrangement.presenceOf(gone) }, item.isGrid)
                            key(gone.app.key) { cell(gone.app, true, fading) }
                        }
                        item.appAt(column, isAtEnd)?.let {
                            val gliding =
                                Modifier.glides(
                                    rearrangement.wayOf(item.letter, it),
                                    cellHeight,
                                    rearrangement::rest
                                )
                            key(it.key) { cell(it, false, gliding) }
                        }
                    }
                }
                if (isLetterLast) letter()
            }
        }
    }
}

private val RailSide.alignment: Alignment.Horizontal
    get() = if (this == RailSide.START) Alignment.Start else Alignment.End

/**
 * On the way to a place in a grid.
 *
 * @param way How many columns and rows it is long.
 * @param rest What is left of it, from 1 to 0.
 */
@Composable
@ReadOnlyComposable
private fun Modifier.glides(way: Offset, rowHeight: Dp, rest: () -> Float): Modifier {
    if (way == Offset.Zero) return this
    val isLtr = LocalLayoutDirection.current == LayoutDirection.Ltr
    return graphicsLayer {
        translationX = way.x * rest() * (if (isLtr) size.width else -size.width)
        translationY = way.y * rest() * rowHeight.toPx()
    }
}

/** Enough for the icon, the name and the initial at the font size of the system. */
@Composable
@ReadOnlyComposable
fun rowHeight(icons: Icons): Dp {
    val name = MaterialTheme.typography.titleMedium.lineHeight
    val initial = MaterialTheme.typography.headlineLarge.lineHeight
    return with(LocalDensity.current) {
        maxOf(icons.size.dp, name.toDp(), initial.toDp()) + ROW_GAP
    }
}

/** Keeps the time and the status icons readable while rows scroll behind them. */
@Composable
private fun Modifier.fadeUnderStatusBar(): Modifier {
    val background = MaterialTheme.colorScheme.surface
    val statusBar = screenInsets
    return drawWithCache {
        val height = statusBar.getTop(this) * 1.5f
        val fade =
            Brush.verticalGradient(0.6f to background, 1f to Color.Transparent, endY = height)
        onDrawWithContent {
            drawContent()
            drawRect(fade, size = size.copy(height = height))
        }
    }
}

/** A letter the way a book index sets it: large, in the margin of its first entry. */
@Composable
private fun Initial(letter: String, modifier: Modifier = Modifier) {
    Text(
        letter,
        modifier.semantics { heading() },
        MaterialTheme.colorScheme.primary,
        maxLines = 1,
        style = MaterialTheme.typography.headlineLarge
    )
}

@Composable
private fun Search(
    query: String,
    catalog: Catalog,
    launcher: Launcher,
    state: HomeState,
    onOpen: (App) -> Unit
) {
    val index by launcher.searchIndex.collectAsStateWithLifecycle()
    val found = remember(index, query) { index?.search(query).orEmpty() }
    val privateSpace = stringResource(R.string.private_space)
    val asksForPrivateSpace =
        catalog.shownPrivateSpace != null && query.trim().equals(privateSpace, ignoreCase = true)
    Column(Modifier.fillMaxSize().safeDrawingPadding()) {
        // It would stay at the app it has shown first, with better ones out of sight below.
        val list = remember(query) { LazyListState() }
        DisposableEffect(list, found) {
            if (!list.canScrollBackward) list.requestScrollToItem(0)
            onDispose {}
        }
        LazyColumn(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .showsMore(list, MaterialTheme.colorScheme.onSurfaceVariant, isReversed = true),
            list,
            // The best match is next to the search field.
            reverseLayout = true
        ) {
            if (asksForPrivateSpace) {
                item {
                    Text(
                        privateSpace,
                        Modifier
                            .fillMaxWidth()
                            .clickable { state.privateSpaceOpen = true }
                            .padding(SIDE_PADDING, 14.dp),
                        MaterialTheme.colorScheme.onSurface
                    )
                }
            }
            items(found, key = App::key, contentType = { 0 }) { app ->
                AppRow(
                    app = app,
                    icons = catalog.icons,
                    color = MaterialTheme.colorScheme.onSurface,
                    onClick = { onOpen(app) },
                    onLongClick = { state.menuApp = app },
                    // Letters typed are to show what they find at once.
                    modifier = Modifier.animateItem(fadeInSpec = null, fadeOutSpec = FADE),
                    side = catalog.preferences.listSide
                )
            }
            if (found.isEmpty() && !asksForPrivateSpace && index != null && query.isNotBlank()) {
                item {
                    Text(
                        stringResource(R.string.nothing_found),
                        Modifier.padding(SIDE_PADDING),
                        MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
        SearchField(
            query = query,
            isOpen = state.listOpen,
            onQueryChange = { state.query = it },
            onSubmit = {
                if (asksForPrivateSpace) {
                    state.privateSpaceOpen = true
                } else {
                    found.firstOrNull()?.let(onOpen)
                }
            },
            onClose = state::goBack
        )
    }
}

@Composable
private fun SearchField(
    query: String,
    isOpen: Boolean,
    onQueryChange: (String) -> Unit,
    onSubmit: () -> Unit,
    onClose: () -> Unit
) {
    val focus = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    // The keyboard goes down along with the list.
    LaunchedEffect(isOpen) {
        if (isOpen) focus.requestFocus() else focusManager.clearFocus()
    }
    TextField(
        value = query,
        onValueChange = onQueryChange,
        modifier =
            Modifier
                .widthIn(max = MAX_FIELD)
                .fillMaxWidth()
                .padding(16.dp, 8.dp)
                .focusRequester(focus),
        placeholder = { Text(stringResource(R.string.search)) },
        trailingIcon = {
            IconButton({ if (query.isEmpty()) onClose() else onQueryChange("") }) {
                Icon(
                    painterResource(R.drawable.ic_close),
                    stringResource(if (query.isEmpty()) R.string.back else R.string.clear)
                )
            }
        },
        keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, imeAction = ImeAction.Go),
        keyboardActions = KeyboardActions(onGo = { onSubmit() }),
        singleLine = true,
        shape = CircleShape,
        colors =
            TextFieldDefaults.colors(
                focusedIndicatorColor = Color.Transparent,
                unfocusedIndicatorColor = Color.Transparent
            )
    )
}

/**
 * @param side Where the icon is, so that those of several rows are in line.
 * @param iconMargin How far it is from there.
 * @param onIconPlaced Gets to know where the icon is whenever that changes.
 * @param onClick Null for one that can't be touched.
 */
@Composable
fun AppRow(
    app: App,
    icons: Icons,
    color: Color,
    onClick: (() -> Unit)?,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
    side: RailSide = RailSide.START,
    iconSize: Dp = icons.size.dp,
    iconMargin: Dp = ROW_PADDING,
    onIconPlaced: ((LayoutCoordinates) -> Unit)? = null
) {
    val isFirst = side == RailSide.START
    val iconModifier = onIconPlaced?.let(Modifier::onGloballyPositioned) ?: Modifier
    Row(
        modifier
            .fillMaxWidth()
            .pressable(onClick, onLongClick)
            .padding(
                start = if (isFirst) iconMargin else ROW_PADDING,
                top = ROW_GAP / 2,
                end = if (isFirst) ROW_PADDING else iconMargin,
                bottom = ROW_GAP / 2
            ),
        horizontalArrangement = Arrangement.spacedBy(ICON_GAP, side.alignment),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (isFirst) AppIcon(app, icons, iconModifier, iconSize)
        Text(
            app.name,
            Modifier.weight(1f, fill = false),
            color,
            overflow = TextOverflow.Ellipsis,
            maxLines = 1,
            style = MaterialTheme.typography.titleMedium.copy(shadow = shadowFor(color))
        )
        if (!isFirst) AppIcon(app, icons, iconModifier, iconSize)
    }
}

/** How wide a row with such an icon and a name is. */
fun rowWidth(iconSize: Dp, name: Dp): Dp = ROW_PADDING * 2 + iconSize + ICON_GAP + name

@Composable
fun AppIcon(app: App, icons: Icons, modifier: Modifier = Modifier, size: Dp = icons.size.dp) {
    val icon by produceState(icons.cached(app), icons, app.iconKey) {
        value = icons.load(app)
    }
    val notified by icons.notified.collectAsStateWithLifecycle()
    val hasDot = app.owners.any(notified::contains)
    val description = stringResource(R.string.has_notifications)
    val dot = MaterialTheme.colorScheme.notificationDot
    Spacer(
        modifier
            .size(size)
            .semantics { if (hasDot) contentDescription = description }
            .drawBehind {
                icon?.let {
                    val side = this.size.width.roundToInt()
                    drawImage(it, dstSize = IntSize(side, side))
                }
                if (hasDot) {
                    // On the outline of the icon, but not beyond its square.
                    val x = minOf(icons.corner, 1f - DOT)
                    val isLtr = layoutDirection == LayoutDirection.Ltr
                    val center =
                        Offset(if (isLtr) x else 1f - x, 1f - x) * this.size.width
                    val radius = this.size.width * DOT
                    drawCircle(dotShadow(center, radius * DOT_SHADOW), radius * DOT_SHADOW, center)
                    drawCircle(dot, radius, center)
                }
            }
    )
}

/** Sets the dot off from an icon of the same color. */
private fun dotShadow(center: Offset, radius: Float): Brush = Brush.radialGradient(
    1f / DOT_SHADOW to Color.Black.copy(alpha = 0.35f),
    1f to Color.Transparent,
    center = center,
    radius = radius
)

/** The apps whose notifications it stands for. */
private val App.owners: List<AppOwner>
    get() = when (val installed = installed) {
        is InstalledApp -> listOf(installed.owner)
        is PinnedShortcut -> emptyList()
        is AppFolder -> installed.content.flatMap { it.owners }
    }

val ROW_PADDING = 24.dp

/** Faster than the others close the gap. */
private val FADE = spring<Float>(stiffness = Spring.StiffnessMedium)
private val ICON_GAP = 16.dp
private val MAX_FIELD = 640.dp

/** Radius of the mark on an app that has notifications, as a share of the icon. Android's own. */
private const val DOT = 0.114f

/** Radius of its shadow, as a share of its own. */
private const val DOT_SHADOW = 1.4f
private val ROW_GAP = 16.dp
private val LETTER_PADDING = 12.dp
private val LETTER_WIDTH = 48.dp

/** What the letters in the list take from the width. */
val LETTER_MARGIN = LETTER_PADDING + LETTER_WIDTH
val SECTION_GAP = 16.dp
