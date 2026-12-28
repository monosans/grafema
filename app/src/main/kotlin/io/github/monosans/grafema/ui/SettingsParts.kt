package io.github.monosans.grafema.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.add
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.plus
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.ListItemShapes
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.monosans.grafema.R
import io.github.monosans.grafema.data.PREVIEW_SIZES

/** Values to choose one of, with the names they go by and more about some of them. */
@Composable
fun <T> Choices(
    choices: List<Pair<T, String>>,
    chosen: T,
    onChoose: (T) -> Unit,
    modifier: Modifier = Modifier,
    summaries: Map<T, String> = emptyMap()
) {
    Column(modifier, Arrangement.spacedBy(ListItemDefaults.SegmentedGap)) {
        choices.forEachIndexed { index, (value, name) ->
            SegmentedListItem(
                selected = value == chosen,
                onClick = { onChoose(value) },
                shapes = ListItemDefaults.segmentedShapes(index, choices.size),
                leadingContent = { RadioButton(value == chosen, onClick = null) },
                supportingContent = summaries[value]?.let { { Text(it) } },
                colors = itemColors()
            ) { Text(name) }
        }
    }
}

/**
 * The same in one row, for a few short names.
 *
 * @param recommended Gets a star.
 */
@Composable
fun <T> Segments(
    choices: List<Pair<T, String>>,
    chosen: T,
    onChoose: (T) -> Unit,
    modifier: Modifier = Modifier,
    recommended: T? = null,
    enabled: Boolean = true
) {
    val alpha by animateFloatAsState(if (enabled) 1f else DISABLED)
    SingleChoiceSegmentedButtonRow(
        modifier.fillMaxWidth().padding(top = 8.dp).graphicsLayer { this.alpha = alpha }
    ) {
        val colors = SegmentedButtonDefaults.colors()
        choices.forEachIndexed { index, (value, name) ->
            // The button itself would change its colors at once.
            val share by animateFloatAsState(if (value == chosen) 1f else 0f)
            val container = colors.activeContainerColor.copy(alpha = share)
            val content = lerp(colors.inactiveContentColor, colors.activeContentColor, share)
            SegmentedButton(
                selected = value == chosen,
                onClick = { onChoose(value) },
                shape = SegmentedButtonDefaults.itemShape(index, choices.size),
                enabled = enabled,
                colors =
                    SegmentedButtonDefaults.colors(
                        activeContainerColor = container,
                        activeContentColor = content,
                        inactiveContainerColor = container,
                        inactiveContentColor = content,
                        disabledActiveContainerColor = container,
                        disabledActiveContentColor = content,
                        disabledInactiveContainerColor = container,
                        disabledInactiveContentColor = content
                    ),
                // The mark would take the space of the longer names.
                icon = {}
            ) {
                val size = LocalTextStyle.current.fontSize
                Text(
                    name,
                    if (value == recommended) Modifier.starred(name) else Modifier,
                    autoSize = TextAutoSize.StepBased(SMALLEST_LABEL, size),
                    maxLines = 1
                )
            }
        }
    }
}

/** Puts the star over a short text. A button has that space to spare. */
@Composable
private fun Modifier.starred(name: String): Modifier {
    val star = painterResource(R.drawable.ic_star)
    val color = LocalContentColor.current
    val description = stringResource(R.string.recommended_value, name)
    return semantics { contentDescription = description }.drawBehind {
        val side = STAR.toPx()
        translate((size.width - side) / 2, -side) {
            with(star) { draw(Size(side, side), colorFilter = ColorFilter.tint(color)) }
        }
    }
}

/** What the star stands for. Once on a page is enough. */
@Composable
fun StarNote(modifier: Modifier = Modifier) {
    val color = MaterialTheme.colorScheme.onSurfaceVariant
    Row(
        modifier.padding(16.dp, 8.dp),
        Arrangement.spacedBy(8.dp),
        Alignment.CenterVertically
    ) {
        Icon(painterResource(R.drawable.ic_star), null, Modifier.size(14.dp), color)
        Text(
            stringResource(R.string.recommended),
            color = color,
            style = MaterialTheme.typography.bodyMedium
        )
    }
}

/**
 * How many apps are in a row.
 *
 * @param notes What else that changes, a line each.
 * @param onChoose Gets null for the [suited] number, which goes on following the screen.
 */
@Composable
fun ColumnScope.RowChoices(
    numbers: IntRange,
    chosen: Int,
    suited: Int,
    notes: List<String>,
    onChoose: (Int?) -> Unit,
    enabled: Boolean = true
) {
    Segments(
        numbers.map { it to "$it" },
        chosen,
        { number -> onChoose(number.takeIf { it != suited }) },
        recommended = suited,
        enabled = enabled
    )
    AnimatedVisibility(enabled && notes.isNotEmpty()) {
        // On their way out they still say what they did.
        var shown by remember { mutableStateOf(notes) }
        if (notes.isNotEmpty()) shown = notes
        Note(shown.joinToString("\n"), Modifier.animateContentSize())
    }
}

/** For which way of holding the device the choices below are. */
@Composable
fun wayName(isSideways: Boolean): String =
    stringResource(if (isSideways) R.string.held_sideways else R.string.held_upright)

/** Says why the choices above for a device held sideways have to wait, and what to do about it. */
@Composable
fun ColumnScope.TurnOffer(isNeeded: Boolean, onTurn: () -> Unit, modifier: Modifier = Modifier) {
    AnimatedVisibility(isNeeded, modifier) {
        Row(Modifier.padding(start = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(R.string.rotate_needed),
                Modifier.weight(1f).padding(vertical = 8.dp),
                MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodyMedium
            )
            TextButton(onTurn) { Text(stringResource(R.string.rotate_on)) }
        }
    }
}

/** What the choices below are for, where a [Header] has several. */
@Composable
fun Caption(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        modifier.padding(16.dp, 16.dp, 16.dp, 0.dp),
        MaterialTheme.colorScheme.onSurface,
        style = MaterialTheme.typography.bodyLarge
    )
}

@Composable
fun Toggle(
    title: String,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    summary: String? = null,
    shapes: ListItemShapes = ListItemDefaults.segmentedShapes(0, 1),
    enabled: Boolean = true,
    icon: @Composable (() -> Unit)? = null
) {
    SegmentedListItem(
        checked = checked,
        onCheckedChange = onChange,
        shapes = shapes,
        enabled = enabled,
        modifier = modifier.semantics { role = Role.Switch },
        leadingContent = icon,
        trailingContent = { Switch(checked, onCheckedChange = null, enabled = enabled) },
        supportingContent = summary?.let { { Text(it) } },
        colors = itemColors()
    ) { Text(title) }
}

/**
 * @param preview What the choices on the page come to. It stays in sight while they scroll: above
 * them, or next to them on a screen that is wider than high.
 * @param previewState Lets the user resize the preview, unless it is null.
 * @param onResize Gets one of the [PREVIEW_SIZES].
 */
@Composable
fun Page(
    title: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    preview: @Composable (() -> Unit)? = null,
    previewState: PreviewState? = null,
    onResize: (Int) -> Unit = {},
    content: @Composable ColumnScope.() -> Unit
) {
    val scroll = rememberScrollState()
    val window = LocalWindowInfo.current.containerDpSize
    val isBeside = preview != null && isPreviewBeside()
    val size = previewState?.size ?: 0f
    val margin = marginFor(if (isBeside) MAX_PAGE * 2 else MAX_PAGE)
    // Neither a preview nor a phone on its side leaves height for a large title.
    val isCompact = preview != null || window.height < LOW_WINDOW
    PageFrame(title, onBack, margin, isCompact, modifier) { padding ->
        val choices =
            @Composable { modifier: Modifier ->
                Column(
                    modifier
                        // The preview has to know of the bars.
                        .consumeWindowInsets(padding)
                        .showsMore(scroll, MaterialTheme.colorScheme.onSurfaceVariant)
                        .verticalScroll(scroll)
                        .padding(start = 16.dp, end = 16.dp, bottom = 24.dp),
                    Arrangement.spacedBy(ListItemDefaults.SegmentedGap),
                    content = content
                )
            }
        val area =
            Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(start = margin, end = margin, bottom = LINE_MARGIN)
        if (isBeside) {
            Row(area) {
                val point = (window.width - margin * 2) * WIDTH_POINT
                val share = 0.5f + size * WIDTH_POINT
                Box(
                    Modifier
                        .weight(share)
                        .fillMaxHeight()
                        .padding(start = 16.dp, bottom = 16.dp)
                        .testTag(PREVIEW),
                    Alignment.Center
                ) { preview() }
                previewState?.let {
                    PreviewHandle(it, true, point, onResize, Modifier.width(HANDLE).fillMaxHeight())
                }
                choices(Modifier.weight(1 - share).fillMaxHeight())
            }
        } else {
            Column(area) {
                if (preview != null) {
                    val usual = minOf(window.height * PREVIEW_SHARE, MAX_PREVIEW)
                    val point = usual / (PREVIEW_SHARE * 100)
                    val bars = padding.run { calculateTopPadding() + calculateBottomPadding() }
                    val room = window.height - bars - LINE_MARGIN - HANDLE - LEAST_CHOICES
                    // In a low window the choices need the space more.
                    val largest =
                        ((room - usual) / point).coerceIn(LEAST_SIZE, LARGEST_SIZE)
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .heightIn(max = usual + point * size.coerceAtMost(largest))
                            .padding(horizontal = 16.dp)
                            .testTag(PREVIEW)
                    ) { preview() }
                    if (previewState == null) {
                        Spacer(Modifier.height(8.dp))
                    } else {
                        PreviewHandle(
                            state = previewState,
                            isBeside = false,
                            point = point,
                            onResize = onResize,
                            modifier = Modifier.fillMaxWidth().height(HANDLE),
                            largest = largest
                        )
                    }
                }
                choices(Modifier.weight(1f))
            }
        }
    }
}

/** Whether the preview of a page is next to the choices rather than above them. */
@Composable
@ReadOnlyComposable
fun isPreviewBeside(): Boolean = LocalWindowInfo.current.containerDpSize.run { width > height }

/** For a preview that isn't a whole screen. */
@Composable
fun PreviewCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Surface(
        modifier.fillMaxWidth(),
        MaterialTheme.shapes.large,
        MaterialTheme.colorScheme.surfaceBright
    ) { Column(Modifier.padding(16.dp), content = content) }
}

/** A page with more rows than are worth composing at once. */
@Composable
fun LazyPage(
    title: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    content: LazyListScope.() -> Unit
) {
    val list = rememberLazyListState()
    val margin = marginFor(MAX_PAGE)
    val isCompact = LocalWindowInfo.current.containerDpSize.height < LOW_WINDOW
    PageFrame(title, onBack, margin, isCompact, modifier) { padding ->
        LazyColumn(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .consumeWindowInsets(padding)
                .padding(bottom = LINE_MARGIN)
                .showsMore(list, MaterialTheme.colorScheme.onSurfaceVariant),
            list,
            contentPadding = PaddingValues(margin + 16.dp, 0.dp, margin + 16.dp, 24.dp),
            verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap),
            content = content
        )
    }
}

/** @param margin What it leaves empty on each side. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PageFrame(
    title: String,
    onBack: () -> Unit,
    margin: Dp,
    isCompact: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable (PaddingValues) -> Unit
) {
    val scroll =
        if (isCompact) {
            TopAppBarDefaults.pinnedScrollBehavior()
        } else {
            TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
        }
    val background = MaterialTheme.colorScheme.surfaceContainer
    val name = @Composable { Text(title) }
    val backButton =
        @Composable {
            IconButton(onBack) {
                Icon(painterResource(R.drawable.ic_back), stringResource(R.string.back))
            }
        }
    val colors =
        TopAppBarDefaults.topAppBarColors(
            containerColor = background,
            scrolledContainerColor = background
        )
    val insets = TopAppBarDefaults.windowInsets.add(WindowInsets(left = margin, right = margin))
    SystemBarsFor(MaterialTheme.colorScheme.onSurface)
    Scaffold(
        modifier.nestedScroll(scroll.nestedScrollConnection),
        topBar = {
            if (isCompact) {
                TopAppBar(
                    title = name,
                    navigationIcon = backButton,
                    colors = colors,
                    windowInsets = insets,
                    scrollBehavior = scroll
                )
            } else {
                LargeTopAppBar(
                    title = name,
                    navigationIcon = backButton,
                    colors = colors,
                    windowInsets = insets,
                    scrollBehavior = scroll
                )
            }
        },
        containerColor = background,
        content = content
    )
}

/**
 * What a page as wide as [most] leaves empty on each side of a wide screen, where long rows are hard
 * to follow.
 */
@Composable
@ReadOnlyComposable
private fun marginFor(most: Dp): Dp =
    ((LocalWindowInfo.current.containerDpSize.width - most) / 2).coerceAtLeast(0.dp)

private val MAX_PAGE = 640.dp

/** How much of a screen that is higher than wide the preview takes. */
private const val PREVIEW_SHARE = 0.38f
private val MAX_PREVIEW = 420.dp

/** How much of the width of a page one of the [PREVIEW_SIZES] adds to it. */
private const val WIDTH_POINT = 0.0075f

/** How much of the choices always stays in sight below a preview. */
private val LEAST_CHOICES = 120.dp

/** The space of a [PreviewHandle]. */
private val HANDLE = 24.dp

/** Keeps the arrow that points at more clear of a line for gestures over the page. */
private val LINE_MARGIN = 8.dp

/** A row that opens something. */
@Composable
fun LinkRow(
    title: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    summary: String? = null,
    shapes: ListItemShapes = ListItemDefaults.segmentedShapes(0, 1),
    enabled: Boolean = true,
    icon: @Composable (() -> Unit)? = null
) {
    SegmentedListItem(
        onClick = onClick,
        shapes = shapes,
        modifier = modifier,
        enabled = enabled,
        leadingContent = icon,
        supportingContent = summary?.let { { Text(it) } },
        colors = itemColors()
    ) { Text(title) }
}

/** The cards stand out from the page in every theme, the black one included. */
@Composable
fun itemColors() = ListItemDefaults.segmentedColors(
    containerColor = MaterialTheme.colorScheme.surfaceBright,
    contentColor = MaterialTheme.colorScheme.onSurface
)

@Composable
fun Header(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        modifier.padding(16.dp, 24.dp, 16.dp, 8.dp).semantics { heading() },
        MaterialTheme.colorScheme.primary,
        style = MaterialTheme.typography.titleSmall
    )
}

@Composable
fun Note(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.onSurfaceVariant
) {
    Text(text, modifier.padding(16.dp, 8.dp), color, style = MaterialTheme.typography.bodyMedium)
}

/** What tests find the preview of a page by. */
const val PREVIEW = "preview"
private val SMALLEST_LABEL = 8.sp
private val STAR = 8.dp

/** The opacity that Material gives to what can't be chosen. */
private const val DISABLED = 0.38f
