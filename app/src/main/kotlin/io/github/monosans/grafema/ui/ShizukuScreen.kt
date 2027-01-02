package io.github.monosans.grafema.ui

import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.text.BidiFormatter
import android.text.TextDirectionHeuristics
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import io.github.monosans.grafema.R
import io.github.monosans.grafema.data.PhoneNames
import io.github.monosans.grafema.data.SettingsItem
import io.github.monosans.grafema.gestures.CAN_OWN_SETTINGS
import io.github.monosans.grafema.gestures.ShizukuState
import io.github.monosans.grafema.gestures.areGesturesOn
import io.github.monosans.grafema.gestures.grantCommand
import io.github.monosans.grafema.gestures.ownsSettings
import io.github.monosans.grafema.gestures.shizukuChanges
import io.github.monosans.grafema.gestures.shizukuPackage
import io.github.monosans.grafema.gestures.shizukuState
import io.github.monosans.grafema.gestures.takeSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import rikka.shizuku.Shizuku

/** Without the right to keep, a command from a computer would last only until a restart. */
val setupTitle = if (CAN_OWN_SETTINGS) R.string.settings_title else R.string.shizuku_title

/** How to hide the navigation buttons on a phone that keeps them, for those who dare. */
@Composable
fun ShizukuScreen(
    hidesButtons: Boolean,
    onHidesButtonsChange: suspend (Boolean) -> String?,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val state = rememberShizukuState()
    val isOn = areGesturesOn()
    val isHome = rememberHomeRole().isHeld
    val hasButtons = hasButtons()
    val isRunning = state >= ShizukuState.NOT_ALLOWED
    val isReady = state == ShizukuState.READY
    val hasDeveloperOptions = hasDeveloperOptions()
    var refusal by remember { mutableStateOf<String?>(null) }
    var isIgnored by remember { mutableStateOf(false) }
    var ownsSettings by remember { mutableStateOf(context.ownsSettings) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(lifecycle, isReady) {
        if (!CAN_OWN_SETTINGS) return@LaunchedEffect
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            if (isReady && !context.ownsSettings) {
                refusal = withContext(Dispatchers.IO) { context.takeSettings() }
            }
            // A computer may give it at any time, and the system tells no one.
            while (!context.ownsSettings) delay(LOOK_AGAIN)
            ownsSettings = true
        }
    }
    val canWrite = ownsSettings || isReady
    LaunchedEffect(isOn, isHome, hidesButtons, hasButtons, canWrite) {
        isIgnored = false
        if (!isOn || !isHome || !hidesButtons || !hasButtons || !canWrite) return@LaunchedEffect
        delay(PATIENCE)
        isIgnored = true
    }
    val names = rememberPhoneNames()
    val source = context.shizukuSource
    val isFork = context.isShizukuNext ?: (source == ShizukuSource.NEXT)
    val unlock =
        Step(
            R.string.shizuku_unlock,
            stringResource(
                R.string.shizuku_unlock_text,
                names[SettingsItem.ABOUT_PHONE],
                names[SettingsItem.OS_VERSION]
            ),
            hasDeveloperOptions
        ) { context.tryStart(Intent(Settings.ACTION_DEVICE_INFO_SETTINGS)) }
    val shizukuSteps =
        listOf(
            Step(
                title = R.string.shizuku_install,
                text = stringResource(source.text),
                isDone = state != ShizukuState.MISSING
            ) { context.openPage(source.page) },
            unlock,
            Step(
                title = R.string.shizuku_debugging,
                text =
                    howToDebug(
                        names,
                        SettingsItem.USB_DEBUGGING,
                        SettingsItem.USB_DEBUGGING_SECURITY,
                        SettingsItem.WIRELESS_DEBUGGING
                    ),
                isDone = isRunning,
                isPossible = hasDeveloperOptions
            ) { context.tryStart(Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS)) },
            Step(
                title = R.string.shizuku_pair,
                text = howToPair(names, isFork),
                isDone = isRunning,
                isPossible = state != ShizukuState.MISSING && hasDeveloperOptions,
                open = context::openShizuku
            ),
            Step(
                title = R.string.shizuku_start,
                text =
                    stringResource(
                        R.string.shizuku_start_text,
                        names[R.string.shizuku_name_start]
                    ),
                isDone = isRunning,
                isPossible = state != ShizukuState.MISSING,
                open = context::openShizuku
            ),
            Step(
                title = R.string.shizuku_allow,
                text =
                    stringResource(
                        if (CAN_OWN_SETTINGS) {
                            R.string.shizuku_allow_once
                        } else {
                            R.string.shizuku_allow_text
                        }
                    ),
                isDone = isReady,
                isPossible = isRunning,
                open = context::askShizuku
            )
        )
    // Fresh from the archive, adb isn't on the path, and most shells then want the folder too.
    val command = "./adb shell ${context.grantCommand}"
    val computerSteps =
        listOf(
            Step(
                R.string.settings_adb,
                stringResource(R.string.settings_adb_text, leftToRight(ADB_PAGE))
            ) { context.shareText(ADB_PAGE) },
            unlock,
            Step(
                title = R.string.shizuku_debugging,
                text =
                    howToDebug(
                        names,
                        SettingsItem.USB_DEBUGGING,
                        SettingsItem.USB_DEBUGGING_SECURITY
                    ),
                isPossible = hasDeveloperOptions
            ) { context.tryStart(Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS)) },
            Step(
                R.string.settings_command,
                stringResource(R.string.settings_command_text, leftToRight(command))
            ) { context.shareText(command) }
        )
    var usesComputer by rememberSaveable { mutableStateOf(false) }
    val title = if (ownsSettings) R.string.gestures_buttons else setupTitle
    Page(stringResource(title), onBack, modifier) {
        if (ownsSettings) {
            Note(stringResource(R.string.settings_owned))
        } else {
            if (CAN_OWN_SETTINGS) {
                val ways = listOf(false to "Shizuku", true to "adb")
                Segments(ways, usesComputer, { usesComputer = it })
            }
            if (usesComputer) {
                Note(stringResource(R.string.settings_computer))
                Steps(computerSteps)
            } else {
                Note(stringResource(R.string.shizuku_text))
                Note(stringResource(R.string.shizuku_root))
                Steps(shizukuSteps)
            }
        }
        // Hidden from here, they can't be brought back now.
        val isStuck = hidesButtons && !hasButtons && !canWrite
        Toggle(
            title = stringResource(R.string.shizuku_hide),
            checked = hidesButtons,
            onChange = { hide -> scope.launch { refusal = onHidesButtonsChange(hide) } },
            modifier = Modifier.padding(top = 16.dp),
            summary =
                stringResource(
                    when {
                        isStuck -> R.string.shizuku_needed
                        !isOn -> R.string.shizuku_needs_gestures
                        !isHome -> R.string.shizuku_needs_home
                        ownsSettings -> R.string.settings_hide_text
                        else -> R.string.shizuku_hide_text
                    }
                ),
            enabled = if (hidesButtons) !isStuck else isOn && isHome && canWrite
        )
        val problem =
            refusal?.let {
                val setting = names[SettingsItem.USB_DEBUGGING_SECURITY]
                stringResource(R.string.shizuku_refused, it, setting)
            }
                ?: stringResource(R.string.shizuku_ignored).takeIf { isIgnored }
        problem?.let { Note(it, color = MaterialTheme.colorScheme.error) }
        if (!CAN_OWN_SETTINGS) {
            Note(stringResource(R.string.shizuku_boot, names[R.string.shizuku_name_boot]))
        }
        Note(stringResource(R.string.shizuku_rescue))
    }
}

@Composable
private fun rememberShizukuState(): ShizukuState {
    val context = LocalContext.current
    var state by remember { mutableStateOf(context.shizukuState) }
    LaunchedEffect(context) { shizukuChanges.collect { state = context.shizukuState } }
    // It may have been installed in the meantime.
    LifecycleResumeEffect(context) {
        state = context.shizukuState
        onPauseOrDispose {}
    }
    return state
}

@Composable
@ReadOnlyComposable
private fun howToDebug(names: PhoneNames, vararg switches: SettingsItem): String = stringResource(
    R.string.shizuku_debugging_text,
    names[SettingsItem.DEVELOPER_OPTIONS],
    switches.joinToString("\n") { "• ${names[it]}" }
)

@Composable
@ReadOnlyComposable
private fun howToPair(names: PhoneNames, isFork: Boolean): String {
    val steps =
        stringResource(
            R.string.shizuku_pair_text,
            names[R.string.shizuku_name_pairing],
            names[SettingsItem.DEVELOPER_OPTIONS],
            names[SettingsItem.WIRELESS_DEBUGGING],
            names[SettingsItem.PAIR_WITH_CODE],
            names[SettingsItem.NOTIFICATION_STYLE]
        )
    if (!isFork) return steps
    val start =
        stringResource(
            R.string.shizuku_pair_fork,
            names[SettingsItem.WIRELESS_DEBUGGING],
            names[R.string.shizuku_name_manual]
        )
    return "$start\n$steps"
}

/** Otherwise Arabic and the like move the dots and slashes of [text] to its other end. */
private fun leftToRight(text: String): String =
    BidiFormatter.getInstance().unicodeWrap(text, TextDirectionHeuristics.LTR)

/** Until the user has unlocked them, they are nowhere to be opened. */
@Composable
private fun hasDeveloperOptions(): Boolean {
    val resolver = LocalContext.current.contentResolver
    val setting = Settings.Global.DEVELOPMENT_SETTINGS_ENABLED
    var isUnlocked by remember { mutableStateOf(false) }
    LifecycleResumeEffect(resolver) {
        isUnlocked = Settings.Global.getInt(resolver, setting, 0) == 1
        onPauseOrDispose {}
    }
    return isUnlocked
}

private fun Context.openShizuku() {
    val intent = shizukuPackage?.let(packageManager::getLaunchIntentForPackage)
    if (intent == null) showCannotOpen() else tryStart(intent)
}

private fun Context.askShizuku() {
    val isRefusedForGood =
        try {
            Shizuku.shouldShowRequestPermissionRationale().also { refused ->
                if (!refused) Shizuku.requestPermission(0)
            }
        } catch (_: RuntimeException) {
            // It has just stopped.
            true
        }
    if (isRefusedForGood) openShizuku()
}

/** How long the buttons may take to go, in milliseconds. */
private const val PATIENCE = 3000L

private const val LOOK_AGAIN = 1000L

private const val ADB_PAGE = "https://developer.android.com/tools/releases/platform-tools"
