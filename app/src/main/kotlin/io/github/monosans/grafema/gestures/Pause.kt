package io.github.monosans.grafema.gestures

import android.content.ComponentName
import android.content.Context
import android.provider.Settings
import android.view.accessibility.AccessibilityManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/** Whether the gestures are on and could turn themselves back on. */
val Context.canPauseGestures: Boolean
    get() = canHaveGestures && areGesturesOn && canWriteSettings

/** Emits at once and whenever the user or an app turns the gestures or another such service on or off. */
fun Context.gestureSwitches(): Flow<Unit> =
    settingChanges(Settings.Secure.getUriFor(Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES))

/** Some apps look for such services as they start, so this waits until the system has taken note. */
suspend fun Context.pauseGestures(link: GestureLink) {
    link.pause.tryEmit(Unit)
    withTimeoutOrNull(PATIENCE) { gestureSwitches().first { !areGesturesOn } }
}

/** Returns whether the gestures are on again. */
suspend fun Context.resumeGestures(): Boolean {
    if (areGesturesOn) return true
    // After a restart of the launcher the connection to Shizuku takes a moment.
    withTimeoutOrNull(PATIENCE) {
        shizukuChanges.first { canWriteSettings }
    } ?: return false
    // The system crosses out services it hasn't heard of, such as one that has just been offered.
    withTimeoutOrNull(PATIENCE) { while (!areGesturesListed) delay(LOOK_AGAIN) }
    val setting = Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
    val others = Settings.Secure.getString(contentResolver, setting).orEmpty()
    val services = listOf(others, gestureService.flattenToString()).filter(String::isNotEmpty)
    val settings =
        listOf(
            SystemSetting(SystemSetting.Table.SECURE, setting, services.joinToString(":")),
            SystemSetting(SystemSetting.Table.SECURE, Settings.Secure.ACCESSIBILITY_ENABLED, "1")
        )
    return withContext(Dispatchers.IO) { write(settings) } == null
}

private val Context.areGesturesListed: Boolean
    get() =
        getSystemService(AccessibilityManager::class.java)
            .installedAccessibilityServiceList
            .any { ComponentName.unflattenFromString(it.id) == gestureService }

/** In milliseconds. */
private const val PATIENCE = 2000L
private const val LOOK_AGAIN = 50L
