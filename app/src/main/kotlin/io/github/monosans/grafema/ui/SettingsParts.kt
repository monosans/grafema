package io.github.monosans.grafema.ui

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.add
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.plus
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
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.monosans.grafema.R

/** Values to choose one of, with the names they go by. */
@Composable
fun <T> Choices(
    choices: List<Pair<T, String>>,
    chosen: T,
    onChoose: (T) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier, Arrangement.spacedBy(ListItemDefaults.SegmentedGap)) {
        choices.forEachIndexed { index, (value, name) ->
            SegmentedListItem(
                selected = value == chosen,
                onClick = { onChoose(value) },
                shapes = ListItemDefaults.segmentedShapes(index, choices.size),
                leadingContent = { RadioButton(value == chosen, onClick = null) },
                colors = itemColors()
            ) { Text(name) }
        }
    }
}

/** The same in one row, for a few short names. */
@Composable
fun <T> Segments(
    choices: List<Pair<T, String>>,
    chosen: T,
    onChoose: (T) -> Unit,
    modifier: Modifier = Modifier
) {
    SingleChoiceSegmentedButtonRow(modifier.fillMaxWidth().padding(top = 8.dp)) {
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
                colors =
                    SegmentedButtonDefaults.colors(
                        activeContainerColor = container,
                        activeContentColor = content,
                        inactiveContainerColor = container,
                        inactiveContentColor = content
                    ),
                // The mark would take the space of the longer names.
                icon = {}
            ) {
                val size = LocalTextStyle.current.fontSize
                Text(
                    name,
                    autoSize = TextAutoSize.StepBased(SMALLEST_LABEL, size),
                    maxLines = 1
                )
            }
        }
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
    onChoose: (Int?) -> Unit
) {
    Segments(
        numbers.map { it to "$it" },
        chosen,
        { number -> onChoose(number.takeIf { it != suited }) }
    )
    val lines = listOf(stringResource(R.string.recommended_number, suited)) + notes
    Note(lines.joinToString("\n"), Modifier.animateContentSize())
}

/** For which way of holding the device the choices below are. */
@Composable
fun WayName(isSideways: Boolean, modifier: Modifier = Modifier) {
    Caption(
        stringResource(if (isSideways) R.string.held_sideways else R.string.held_upright),
        modifier
    )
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

/** @param preview What the choices on the page come to. It stays in sight while they scroll. */
@Composable
fun Page(
    title: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    preview: @Composable (ColumnScope.() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val scroll = rememberScrollState()
    // A phone on its side has no height to spare.
    val isLow = LocalWindowInfo.current.containerDpSize.height < LOW_WINDOW
    PageFrame(title, onBack, modifier) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .consumeWindowInsets(padding)
                .padding(bottom = LINE_MARGIN)
        ) {
            if (preview != null && !isLow) Preview(Modifier.padding(sidePadding()), preview)
            Column(
                Modifier
                    .weight(1f)
                    .showsMore(scroll, MaterialTheme.colorScheme.onSurfaceVariant)
                    .verticalScroll(scroll)
                    .padding(pagePadding()),
                Arrangement.spacedBy(ListItemDefaults.SegmentedGap)
            ) {
                if (preview != null && isLow) Preview(content = preview)
                content()
            }
        }
    }
}

@Composable
private fun Preview(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Surface(
        modifier.fillMaxWidth().padding(bottom = 8.dp).testTag(PREVIEW),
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
    PageFrame(title, onBack, modifier) { padding ->
        LazyColumn(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .consumeWindowInsets(padding)
                .padding(bottom = LINE_MARGIN)
                .showsMore(list, MaterialTheme.colorScheme.onSurfaceVariant),
            list,
            contentPadding = pagePadding(),
            verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap),
            content = content
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PageFrame(
    title: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable (PaddingValues) -> Unit
) {
    val scroll = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    val background = MaterialTheme.colorScheme.surfaceContainer
    SystemBarsFor(MaterialTheme.colorScheme.onSurface)
    Scaffold(
        modifier.nestedScroll(scroll.nestedScrollConnection),
        topBar = {
            LargeTopAppBar(
                title = { Text(title) },
                navigationIcon = {
                    IconButton(onBack) {
                        Icon(painterResource(R.drawable.ic_back), stringResource(R.string.back))
                    }
                },
                colors =
                    TopAppBarDefaults.topAppBarColors(
                        containerColor = background,
                        scrolledContainerColor = background
                    ),
                windowInsets =
                    TopAppBarDefaults.windowInsets.add(WindowInsets(left = margin, right = margin)),
                scrollBehavior = scroll
            )
        },
        containerColor = background,
        content = content
    )
}

/** What a page leaves empty on each side of a wide screen, where long rows are hard to follow. */
private val margin: Dp
    @Composable @ReadOnlyComposable
    get() = ((LocalWindowInfo.current.containerDpSize.width - MAX_PAGE) / 2).coerceAtLeast(0.dp)

@Composable
@ReadOnlyComposable
private fun sidePadding() = PaddingValues(horizontal = margin + 16.dp)

@Composable
@ReadOnlyComposable
private fun pagePadding() = sidePadding() + PaddingValues(bottom = 24.dp)

private val MAX_PAGE = 640.dp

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
