package io.github.monosans.grafema.ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Process
import android.os.SystemClock
import android.provider.Settings
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.tappableElement
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import io.github.monosans.grafema.GrafemaApplication
import io.github.monosans.grafema.R
import io.github.monosans.grafema.data.ANDROID_EDGE
import io.github.monosans.grafema.data.EDGE_WIDTHS
import io.github.monosans.grafema.data.Launcher
import io.github.monosans.grafema.data.PhoneNames
import io.github.monosans.grafema.data.Preferences
import io.github.monosans.grafema.data.SettingsItem
import io.github.monosans.grafema.data.XIAOMI_EDGE
import io.github.monosans.grafema.gestures.areGesturesOffered
import io.github.monosans.grafema.gestures.areGesturesOn
import io.github.monosans.grafema.gestures.canHaveGestures
import io.github.monosans.grafema.gestures.canWriteSettings
import io.github.monosans.grafema.gestures.gestureSettings
import io.github.monosans.grafema.gestures.gestureSwitches
import io.github.monosans.grafema.gestures.mayBeRestricted
import io.github.monosans.grafema.gestures.offerGestures
import io.github.monosans.grafema.gestures.ownsSettings
import io.github.monosans.grafema.gestures.switchButtons
import io.github.monosans.grafema.gestures.timeToRestart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** How to get gestures on a phone where the system [losesGestures], and what is done already. */
@Composable
fun GesturesScreen(
    preferences: Preferences,
    launcher: Launcher,
    onOpenShizuku: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val names = rememberPhoneNames()
    // The menu that opens is in the language of the phone.
    val apps = names[SettingsItem.DOWNLOADED_APPS]
    val service = names[R.string.gestures_service]
    val whereToTurnOn = stringResource(R.string.gestures_where, apps, service)
    val scope = rememberCoroutineScope()
    val canWriteSettings = onResume(context::canWriteSettings)
    val ownsSettings = onResume(context::ownsSettings)
    val openSettings = {
        context.offerGestures(true)
        context.tryStart(context.gestureSettings())
        // Xiaomi keeps the services a page deeper and lets no app open it. The message stays in
        // sight over the settings.
        Toast.makeText(context, whereToTurnOn, Toast.LENGTH_LONG).show()
    }
    val turnOn = {
        scope.launch {
            context.offerGestures(true)
            if (!launcher.turnOnGestures()) openSettings()
        }
        Unit
    }
    val isOn = areGesturesOn()
    // The system tells no app whether the user has already allowed them.
    val hasStopped = !isOn && context.areGesturesOn
    val isRestricted = !isOn && !hasStopped && !canWriteSettings && context.mayBeRestricted
    val hasButtons = hasButtons()
    val steps =
        listOfNotNull(
            Step(
                R.string.gestures_allow,
                stringResource(
                    R.string.gestures_allow_text,
                    names[SettingsItem.ALLOW_RESTRICTED]
                )
            ) {
                val uri = Uri.fromParts("package", context.packageName, null)
                context.tryStart(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, uri))
            }.takeIf { isRestricted },
            Step(
                title = R.string.gestures_turn_on,
                text =
                    listOfNotNull(
                        whereToTurnOn,
                        stringResource(R.string.gestures_restart).takeIf { hasStopped }
                    ).joinToString("\n").takeUnless { canWriteSettings },
                isDone = isOn,
                open = if (canWriteSettings && !isOn) turnOn else openSettings
            ),
            // The phone tells no app whether it's done, so the step keeps its number.
            Step(
                title = R.string.gestures_autostart,
                text = stringResource(R.string.gestures_autostart_text)
            ) { context.tryStart(Intent(AUTOSTART)) }.takeIf { isXiaomi },
            Step(
                title = R.string.gestures_buttons,
                text =
                    stringResource(
                        R.string.gestures_buttons_text,
                        names[SettingsItem.GESTURE_NAVIGATION]
                    ),
                isDone = isOn && !hasButtons,
                // Without the gestures there would be no way back from an app.
                isPossible = isOn,
                open = context::openNavigationSettings
            ).takeUnless { keepsButtons || ownsSettings },
            Step(
                title = if (ownsSettings) R.string.gestures_buttons else setupTitle,
                text = stringResource(R.string.shizuku_summary).takeUnless { ownsSettings },
                isDone = isOn && !hasButtons,
                isPossible = isOn || !ownsSettings,
                open = onOpenShizuku
            )
        )
    val title = if (isOn) R.string.gestures_service else R.string.gestures_help
    val canPause = remember(isOn, canWriteSettings, preferences) { launcher.canPauseGestures }
    val edge = rememberSliderState(preferences.backEdge, EDGE_WIDTHS)
    val interactions = remember { MutableInteractionSource() }
    val isSliding by interactions.collectIsDraggedAsState()
    Box(modifier) {
        Page(stringResource(title), onBack) {
            Note(stringResource(R.string.gestures_warning))
            if (!canHaveGestures) return@Page
            Note(stringResource(R.string.gestures_privacy))
            Steps(steps)
            Note(stringResource(R.string.gestures_text))
            val withoutGestures = stringResource(R.string.gestures_without)
            if (canPause) {
                Note(stringResource(R.string.gestures_banks_pause, withoutGestures))
            } else {
                Note(stringResource(R.string.gestures_banks))
                Note(stringResource(R.string.gestures_games, withoutGestures))
            }
            if (isOn) {
                NumberSlider(
                    title = stringResource(R.string.gestures_edge),
                    state = edge,
                    range = EDGE_WIDTHS,
                    onChoose = launcher::setEdge,
                    modifier = Modifier.padding(top = 16.dp),
                    summary = stringResource(R.string.gestures_edge_text),
                    unit = " dp",
                    marks = listOf(Mark(XIAOMI_EDGE, "Xiaomi"), Mark(ANDROID_EDGE, "Android")),
                    interactions = interactions
                )
                Toggle(
                    title = stringResource(R.string.gestures_line),
                    checked = preferences.gestureLine,
                    onChange = launcher::setGestureLine,
                    modifier = Modifier.padding(top = 8.dp),
                    summary = stringResource(R.string.gestures_line_text),
                    shapes = ListItemDefaults.segmentedShapes(0, 3)
                )
                Toggle(
                    title = stringResource(R.string.gestures_full_screen),
                    checked = preferences.asksInFullScreen,
                    onChange = launcher::setAsksInFullScreen,
                    summary = stringResource(R.string.gestures_full_screen_text),
                    shapes = ListItemDefaults.segmentedShapes(1, 3)
                )
                Toggle(
                    title = stringResource(R.string.gestures_switch),
                    checked = preferences.switchesApps,
                    onChange = launcher::setSwitchesApps,
                    summary = stringResource(R.string.gestures_switch_text),
                    shapes = ListItemDefaults.segmentedShapes(2, 3)
                )
                // Along with the gestures, the service then brings back the buttons.
                val hidesButtons = preferences.hidesButtons
                val canStop = hasButtons || (hidesButtons && canWriteSettings)
                val obstacle =
                    if (hidesButtons) R.string.shizuku_needed else R.string.gestures_off_text
                LinkRow(
                    title = stringResource(R.string.gestures_off),
                    summary = stringResource(obstacle).takeUnless { canStop },
                    modifier = Modifier.padding(top = 8.dp),
                    onClick = {
                        if (canStop) {
                            launcher.gestures.stop.tryEmit(Unit)
                        } else if (hidesButtons) {
                            onOpenShizuku()
                        } else {
                            context.openNavigationSettings()
                        }
                    }
                )
            }
        }
        BackEdges(isSliding, edge.number.dp)
    }
}

/** Where a swipe back may start. */
@Composable
private fun BoxScope.BackEdges(visible: Boolean, width: Dp) {
    AnimatedVisibility(visible, Modifier.matchParentSize(), enter = fadeIn(), exit = fadeOut()) {
        // Buttons at the side of the screen push the edge inwards.
        val buttons = WindowInsets.tappableElement.only(WindowInsetsSides.Horizontal)
        Row(
            Modifier.fillMaxSize().windowInsetsPadding(buttons),
            Arrangement.SpaceBetween,
            Alignment.Bottom
        ) {
            val color = MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
            // The top quarter is left to the apps.
            repeat(2) { Spacer(Modifier.width(width).fillMaxHeight(0.75f).background(color)) }
        }
    }
}

/**
 * Tells on the home screen when the gestures have stopped, or when the phone has brought back the
 * buttons that the user had hidden.
 */
@Composable
fun GesturesNotice(
    preferences: Preferences,
    state: HomeState,
    onButtonsHidden: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var isOffered by remember { mutableStateOf(false) }
    LifecycleResumeEffect(context) {
        isOffered = context.areGesturesOffered && context.isDefaultHome
        onPauseOrDispose {}
    }
    val isOn = areGesturesOn()
    if (!isOffered) return
    val hasButtons = hasButtons()
    // Until then the screen doesn't know about the buttons.
    val isReady = WindowInsets.statusBars.getTop(LocalDensity.current) > 0
    val currentOnButtonsHidden by rememberUpdatedState(onButtonsHidden)
    val buttonsWereHidden = preferences.buttonsHidden
    val hidesButtons = preferences.hidesButtons
    val isPaused = preferences.gesturesPaused
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(isReady, isOn, hasButtons, buttonsWereHidden, hidesButtons, isPaused) {
        if (isOn && state.gesturesNotice == R.string.gestures_stopped) state.gesturesNotice = null
        if (!isReady) return@LaunchedEffect
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            delay(
                when {
                    isPaused && !isOn -> RESUMING
                    isOn && hidesButtons -> context.timeToHide()
                    else -> MOMENT
                }
            )
            if (!isOn && !hasButtons && hidesButtons) {
                withContext(Dispatchers.IO) { context.switchButtons(hidden = false) }
            }
            state.gesturesNotice =
                when {
                    isOn && hasButtons && buttonsWereHidden -> R.string.gestures_buttons_back

                    isOn -> null

                    isPaused || hidesButtons || !hasButtons || context.areGesturesOn ->
                        R.string.gestures_stopped

                    else -> null
                }
            if (isOn && !hasButtons && !buttonsWereHidden) currentOnButtonsHidden(true)
        }
    }
    val scope = rememberCoroutineScope()
    val launcher = launcher()
    val shown = state.gesturesNotice ?: return
    Surface(
        onClick = {
            if (shown == R.string.gestures_stopped) {
                scope.launch {
                    val isBack = context.canWriteSettings && launcher.turnOnGestures()
                    if (!isBack) {
                        context.tryStart(SettingsActivity.intent(context, SettingsPage.GESTURES))
                    }
                }
            } else if (hidesButtons || keepsButtons || context.ownsSettings) {
                context.tryStart(SettingsActivity.intent(context, SettingsPage.SHIZUKU))
            } else {
                context.openNavigationSettings()
            }
        },
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerHigh
    ) {
        val hasButton = shown == R.string.gestures_buttons_back
        Row(
            Modifier.padding(start = 16.dp, end = if (hasButton) 0.dp else 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                stringResource(shown),
                Modifier.weight(1f).padding(vertical = 12.dp),
                style = MaterialTheme.typography.bodyMedium
            )
            if (hasButton) {
                TextButton({
                    onButtonsHidden(false)
                }) { Text(stringResource(R.string.gestures_buttons_keep)) }
            }
        }
    }
}

/** @property open Where the user does it. */
class Step(
    val title: Int,
    val text: String?,
    val isDone: Boolean = false,
    val isPossible: Boolean = true,
    val open: () -> Unit
)

@Composable
fun ColumnScope.Steps(steps: List<Step>) {
    steps.forEachIndexed { index, step ->
        LinkRow(
            title = stringResource(step.title),
            summary = step.text,
            shapes = ListItemDefaults.segmentedShapes(index, steps.size),
            enabled = step.isPossible,
            icon = { StepMark(index + 1, step.isDone) },
            onClick = step.open
        )
    }
}

@Composable
private fun StepMark(number: Int, isDone: Boolean) {
    if (isDone) {
        Icon(
            painterResource(R.drawable.ic_check),
            stringResource(R.string.done),
            tint = MaterialTheme.colorScheme.primary
        )
    } else {
        // As wide as the icon, so that the titles stay in line.
        Text(
            number.toString(),
            Modifier.width(24.dp),
            textAlign = TextAlign.Center,
            style = MaterialTheme.typography.titleMedium
        )
    }
}

@Composable
fun rememberPhoneNames(): PhoneNames {
    val context = LocalContext.current
    return remember(context, LocalConfiguration.current) { PhoneNames(context) }
}

/** They are at the bottom, or at a side of a phone lying on its own. */
@Composable
fun hasButtons(): Boolean {
    val insets = WindowInsets.tappableElement
    val density = LocalDensity.current
    val direction = LocalLayoutDirection.current
    return insets.getBottom(density) +
        insets.getLeft(density, direction) +
        insets.getRight(density, direction) > 0
}

/** Whether the gestures are on and work, or are about to. */
@Composable
fun areGesturesOn(): Boolean {
    val context = LocalContext.current
    val link = launcher().gestures
    val isOn by produceState(context.areGesturesOn, context) {
        val switches = context.gestureSwitches().map { context.areGesturesOn }
        // Other services come and go in the same setting.
        combine(switches.distinctUntilChanged(), link.isRunning, ::Pair)
            .collectLatest { (isSwitchedOn, isRunning) ->
                value = isSwitchedOn
                if (!isSwitchedOn || isRunning) return@collectLatest
                delay(context.timeToRestart)
                value = false
            }
    }
    return isOn
}

@Composable
@ReadOnlyComposable
private fun launcher(): Launcher =
    (LocalContext.current.applicationContext as GrafemaApplication).launcher

/** What [look] finds, asked again each time the user comes back. */
@Composable
private fun <T> onResume(look: () -> T): T {
    var found by remember { mutableStateOf(look()) }
    LifecycleResumeEffect(Unit) {
        found = look()
        onPauseOrDispose {}
    }
    return found
}

/** The choice between gestures and buttons has no intent of its own that all phones know. */
fun Context.openNavigationSettings() {
    try {
        startActivity(Intent("com.android.settings.NAVIGATION_MODE_SETTINGS"))
    } catch (_: ActivityNotFoundException) {
        tryStart(Intent(Settings.ACTION_SETTINGS))
    } catch (_: SecurityException) {
        tryStart(Intent(Settings.ACTION_SETTINGS))
    }
}

/** Since HyperOS 4 that choice changes nothing with a home screen that isn't Xiaomi's. */
private val keepsButtons = Build.VERSION.SDK_INT >= Build.VERSION_CODES.CINNAMON_BUN

/** Opens Xiaomi's list of the apps that may start by themselves. */
private const val AUTOSTART = "miui.intent.action.OP_AUTO_START"

/** How long the service may take to hide the buttons, in milliseconds. */
private fun Context.timeToHide(): Long {
    if (ownsSettings) return HIDING
    // The home screen starts along with the phone.
    val running = SystemClock.elapsedRealtime() - Process.getStartElapsedRealtime()
    return (SHIZUKU_START - running).coerceAtLeast(HIDING)
}

/** After an app in full screen the buttons take a moment to come back. In milliseconds. */
private const val MOMENT = 1000L

private const val HIDING = 3000L

/** How long the launcher may take to turn the gestures back on. */
private const val RESUMING = 5000L

/** After a restart Shizuku takes a while to start, if it does so by itself. */
private const val SHIZUKU_START = 90_000L
