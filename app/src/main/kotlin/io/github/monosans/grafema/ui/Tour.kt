package io.github.monosans.grafema.ui

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.monosans.grafema.R
import io.github.monosans.grafema.data.Catalog
import io.github.monosans.grafema.data.Launcher
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.dropWhile
import kotlinx.coroutines.flow.first

/**
 * What the introduction asks to try, one thing after another.
 *
 * @property onList Whether it is about the app list rather than the home screen.
 */
enum class TourStep(val title: Int, val text: Int, val onList: Boolean) {
    LETTERS(R.string.tip_letters, R.string.tip_letters_text, onList = false),
    ALPHABET(R.string.intro_alphabet, R.string.intro_alphabet_text, onList = true),
    APPS(R.string.tip_hold, R.string.tip_hold_text, onList = true),
    HOME(R.string.tip_empty, R.string.tip_empty_menu, onList = false),
    READY(R.string.intro_tips, R.string.intro_tips_text, onList = false)
}

/**
 * The introduction. It lies on top of the home screen, which works as always, and goes on by itself
 * as soon as the user has done what it asks for.
 */
@Composable
fun Tour(
    catalog: Catalog,
    launcher: Launcher,
    state: HomeState,
    edges: LetterEdges,
    onOpenList: () -> Unit,
    modifier: Modifier = Modifier
) {
    LaunchedEffect(catalog.preferences.introduced) {
        if (!catalog.preferences.introduced) state.tourStep = TourStep.LETTERS
    }
    val step = state.tourStep ?: return
    // There is nothing to choose from when all apps are named in one language.
    val steps =
        TourStep.entries.filter { it != TourStep.ALPHABET || catalog.languages.size > 1 }

    fun show(next: TourStep) {
        if (!next.onList) {
            state.goHome()
        } else if (!state.listOpen) {
            onOpenList()
        }
        if (next == TourStep.READY) launcher.setIntroduced(true)
        state.tourStep = next
    }

    // References to a local function are all equal, even with another step inside, so not a function.
    val goOn = { show(steps[steps.indexOf(step) + 1]) }
    val goBack = { show(steps[steps.indexOf(step) - 1]) }

    WhenDone(step, catalog, state, goOn)
    // What it says about the list isn't true of the home screen.
    WhenListClosed(step, state) { show(TourStep.HOME) }
    BackHandler(step != steps.first() && state.query == null, goBack)
    AnimatedVisibility(
        visible = !state.picking && state.query == null,
        modifier = modifier,
        enter = fadeIn(),
        exit = fadeOut()
    ) {
        AnimatedContent(step, transitionSpec = { fadeIn() togetherWith fadeOut() }) { shown ->
            Box(
                Modifier
                    .fillMaxSize()
                    .safeDrawingPadding()
                    .padding(edges.padding)
                    .padding(12.dp),
                // Clear of the middle of the list, and of the clock and the apps on the home screen.
                if (shown.onList) Alignment.TopCenter else Alignment.Center
            ) {
                // A card that fades away still gets touches, and a second tap would go on from the next.
                val back = { if (shown == step) goBack() }
                val next = { if (shown == step) goOn() }
                TourCard(
                    step = shown,
                    footer = {
                        if (shown == TourStep.READY) {
                            LastButtons(back, onDone = { state.tourStep = null })
                        } else {
                            if (shown != steps.first()) {
                                TextButton(back) { Text(stringResource(R.string.back)) }
                            }
                            BoxWithConstraints(Modifier.weight(1f), Alignment.Center) {
                                // Large text leaves them no space.
                                val width = DOT * 3 + (DOT + DOT_GAP) * (steps.size - 1)
                                if (width <= maxWidth) PageDots(steps.indexOf(shown), steps.size)
                            }
                            Button(next) { Text(stringResource(R.string.next)) }
                        }
                    }
                ) {
                    // The rest of the settings can wait: only these can't be guessed and matter at once.
                    if (shown == TourStep.LETTERS) {
                        RailSideChoices(catalog.preferences.sides, launcher::setRails)
                    }
                    if (shown == TourStep.ALPHABET) AlphabetChoices(catalog, launcher::setLanguage)
                    if (shown == TourStep.READY) SettingsLinks()
                }
            }
        }
    }
}

/** Calls [onDone] once the user has done what [step] asks for. */
@Composable
private fun WhenDone(step: TourStep, catalog: Catalog, state: HomeState, onDone: () -> Unit) {
    val currentOnDone by rememberUpdatedState(onDone)
    val placed = catalog.favorites.size + catalog.preferences.folders.size
    val placedBefore = remember(step) { placed }
    var menuShown by remember(step) { mutableStateOf(false) }
    if (state.menuOpen) menuShown = true
    val isDone =
        when (step) {
            TourStep.LETTERS -> state.listOpen && state.query == null && !state.picking

            // A new folder is still open for more apps.
            TourStep.APPS -> placed > placedBefore && state.folder == null

            TourStep.HOME -> menuShown && !state.menuOpen

            TourStep.ALPHABET, TourStep.READY -> false
        }
    LaunchedEffect(step, isDone) { if (isDone) currentOnDone() }
}

/** Calls [onClosed] once the user has closed the list that [step] is about. */
@Composable
private fun WhenListClosed(step: TourStep, state: HomeState, onClosed: () -> Unit) {
    val currentOnClosed by rememberUpdatedState(onClosed)
    LaunchedEffect(step) {
        if (!step.onList) return@LaunchedEffect
        snapshotFlow { state.listOpen }.dropWhile { !it }.first { !it }
        // The buttons of the introduction close it too, on the way to another step.
        if (state.tourStep == step) currentOnClosed()
    }
}

@Composable
private fun TourCard(
    step: TourStep,
    footer: @Composable RowScope.() -> Unit,
    content: @Composable () -> Unit
) {
    val title = stringResource(step.title)
    val height = LocalWindowInfo.current.containerDpSize.height
    val scroll = rememberScrollState()
    Surface(
        Modifier
            .widthIn(max = MAX_CARD)
            // Leaves some of the list in sight. A phone lying on its side has no space to spare.
            .heightIn(max = if (step.onList) maxOf(height * 0.65f, MIN_CARD) else Dp.Unspecified)
            .semantics { paneTitle = title },
        MaterialTheme.shapes.extraLarge,
        MaterialTheme.colorScheme.surfaceContainerHigh,
        shadowElevation = 6.dp
    ) {
        Column(Modifier.padding(20.dp), Arrangement.spacedBy(16.dp)) {
            Column(
                Modifier
                    .weight(1f, fill = false)
                    .showsMore(scroll, MaterialTheme.colorScheme.onSurfaceVariant)
                    .verticalScroll(scroll),
                Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    title,
                    Modifier.semantics { heading() },
                    style = MaterialTheme.typography.titleLarge
                )
                Text(
                    stringResource(step.text),
                    // Letters on both sides leave less space, and it may need another line.
                    Modifier.fillMaxWidth().animateContentSize(),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodyLarge
                )
                content()
            }
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                content = footer
            )
        }
    }
}

@Composable
private fun SettingsLinks() {
    val context = LocalContext.current
    if (losesGestures) {
        LinkRow(
            title = stringResource(R.string.gestures_help),
            summary = stringResource(R.string.gestures_warning),
            onClick = {
                context.tryStart(SettingsActivity.intent(context, SettingsPage.GESTURES))
            }
        )
    }
    LinkRow(
        title = stringResource(R.string.settings),
        summary = stringResource(R.string.intro_settings, stringResource(R.string.own_settings)),
        onClick = { context.tryStart(SettingsActivity.intent(context, SettingsPage.MAIN)) }
    )
}

/** Offers to become the home screen, unless this is what the user is looking at. */
@Composable
private fun LastButtons(onBack: () -> Unit, onDone: () -> Unit) {
    val home = rememberHomeRole()
    val wasHeld = remember { home.isHeld }
    val activity = LocalActivity.current
    LaunchedEffect(home.isHeld) {
        if (wasHeld || !home.isHeld) return@LaunchedEffect
        onDone()
        // The system opens the home screen anew, so this one is of no more use.
        if (activity?.intent?.hasCategory(Intent.CATEGORY_HOME) == false) activity.finish()
    }
    Column(Modifier.fillMaxWidth()) {
        val wide = Modifier.fillMaxWidth()
        if (!home.isHeld) {
            Button(home::request, wide) {
                Text(stringResource(R.string.set_as_default), textAlign = TextAlign.Center)
            }
        }
        Row(wide, Arrangement.SpaceBetween) {
            TextButton(onBack) { Text(stringResource(R.string.back)) }
            if (home.isHeld) {
                Button(onDone) { Text(stringResource(R.string.start)) }
            } else {
                TextButton(onDone) { Text(stringResource(R.string.later)) }
            }
        }
    }
}

@Composable
private fun PageDots(page: Int, count: Int) {
    Row(Modifier.clearAndSetSemantics {}, Arrangement.spacedBy(DOT_GAP)) {
        repeat(count) {
            val width by animateDpAsState(if (it == page) DOT * 3 else DOT)
            val colors = MaterialTheme.colorScheme
            val color = if (it == page) colors.primary else colors.outlineVariant
            Spacer(Modifier.size(width, DOT).background(color, CircleShape))
        }
    }
}

/** Goes over the letters down and up again, the way a finger does. */
@Composable
fun rememberSweep(count: Int): State<Int> = produceState(0, count) {
    while (true) {
        for (index in (0..<count) + (count - 2 downTo 1)) {
            value = index
            delay(SWEEP_MILLIS / count)
        }
    }
}

/** From the first letter to the last one. */
private const val SWEEP_MILLIS = 4000L
private val DOT = 6.dp
private val DOT_GAP = 6.dp
private val MAX_CARD = 480.dp
private val MIN_CARD = 360.dp
