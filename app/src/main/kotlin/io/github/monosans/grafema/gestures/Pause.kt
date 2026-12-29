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
fun Context.gestureSwitches(): Flow<Unit> = settingChanges(Settings.Secure.getUriFor(SERVICES))

/** Some apps look for such services as they start, so this waits until the system has taken note. */
suspend fun Context.pauseGestures(link: GestureLink) {
    link.pause.tryEmit(Unit)
    withTimeoutOrNull(PATIENCE) { gestureSwitches().first { !areGesturesOn } }
}

/** Turns the gestures on or gets them to work again. Returns whether they are on. */
suspend fun Context.turnOnGestures(link: GestureLink): Boolean =
    if (areGesturesOn && !link.isRunning.value) restartGestures(link) else resumeGestures()

/**
 * A phone that frees memory may end the launcher and refuse to start its service again. The system
 * then takes the service for a broken one and leaves it alone until it is turned off and on.
 */
private suspend fun Context.restartGestures(link: GestureLink): Boolean {
    if (!awaitRight()) return false
    for (gap in GAPS) {
        val error =
            withContext(Dispatchers.IO) {
                val others = enabledServices.filterNot(::isGestureService).joinToString(":")
                write(listOf(SystemSetting(SystemSetting.Table.SECURE, SERVICES, others)))
            }
        if (error != null) return false
        // Sooner, the system would see no change.
        delay(gap)
        if (!resumeGestures()) return false
        if (link.awaitRunning()) return true
    }
    return false
}

/** Along with the launcher the system starts the service, which takes a moment. */
suspend fun GestureLink.awaitRunning(): Boolean =
    withTimeoutOrNull(STARTING) { isRunning.first { it } } == true

/** How long the gestures may be on without working, in milliseconds. */
val Context.timeToRestart: Long
    get() = if (canWriteSettings) RESTARTING else STARTING

/** After a restart of the launcher the connection to Shizuku takes a moment. */
suspend fun Context.awaitRight(): Boolean =
    withTimeoutOrNull(PATIENCE) { shizukuChanges.first { canWriteSettings } } != null

/** Returns whether the gestures are on again. */
suspend fun Context.resumeGestures(): Boolean {
    if (areGesturesOn) return true
    if (!awaitRight()) return false
    // The system crosses out services it hasn't heard of, such as one that has just been offered.
    withTimeoutOrNull(PATIENCE) { while (!areGesturesListed) delay(LOOK_AGAIN) }
    return withContext(Dispatchers.IO) {
        val services = (enabledServices + gestureService.flattenToString()).joinToString(":")
        write(
            listOf(
                SystemSetting(SystemSetting.Table.SECURE, SERVICES, services),
                SystemSetting(
                    SystemSetting.Table.SECURE,
                    Settings.Secure.ACCESSIBILITY_ENABLED,
                    "1"
                )
            )
        )
    } == null
}

private val Context.areGesturesListed: Boolean
    get() =
        getSystemService(AccessibilityManager::class.java)
            .installedAccessibilityServiceList
            .any { ComponentName.unflattenFromString(it.id) == gestureService }

private const val SERVICES = Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES

/** In milliseconds. */
private const val PATIENCE = 2000L
private const val STARTING = 1000L
private const val RESTARTING = 6000L
private val GAPS = listOf(300L, 1000L)
private const val LOOK_AGAIN = 50L
