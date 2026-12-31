package io.github.monosans.grafema.gestures

import android.Manifest.permission.WRITE_SECURE_SETTINGS
import android.accessibilityservice.AccessibilityService
import android.app.ActivityManager
import android.app.KeyguardManager
import android.app.role.RoleManager
import android.content.ComponentName
import android.content.Intent
import android.content.pm.LauncherApps
import android.os.Looper
import android.os.Process
import android.os.SystemClock
import android.os.UserHandle
import android.os.UserManager
import android.provider.Settings
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import androidx.core.view.isVisible
import io.github.monosans.grafema.GrafemaApplication
import io.github.monosans.grafema.data.Launcher
import io.github.monosans.grafema.data.Preferences
import io.github.monosans.grafema.data.preferences
import io.github.monosans.grafema.launcherActivity
import io.github.monosans.grafema.ui.HomeActivity
import java.time.Duration
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadow.api.Shadow
import org.robolectric.shadows.ShadowRoleManager
import org.robolectric.shadows.ShadowWindowManagerImpl

@RunWith(RobolectricTestRunner::class)
class GestureServiceTest {
    private val controller = Robolectric.buildService(GestureService::class.java).create()
    private val service = controller.get()

    /** In the order of [Edge], and the hint and the line after them. */
    private val windows: List<View>
        get() = Shadow
            .extract<ShadowWindowManagerImpl>(service.getSystemService(WindowManager::class.java))
            .views

    /** The file with them stays open from one test to the next. */
    @Before
    fun resetPreferences() {
        runBlocking { service.preferences.updateData { Preferences() } }
    }

    @Before
    fun connect() {
        ShadowRoleManager.addRoleHolder(
            RoleManager.ROLE_HOME,
            service.packageName,
            Process.myUserHandle()
        )
        service.onServiceConnected()
        shadowOf(Looper.getMainLooper()).idle()
    }

    @After
    fun disconnect() {
        link.bottomPull = null
        link.leaveHome = null
        controller.unbind()
        assertTrue(windows.isEmpty())
    }

    @Test
    fun `a swipe from a side goes back`() {
        touch(Edge.LEFT, 5f to 1000f, 100f to 1010f, 400f to 1020f)
        assertEquals(listOf(AccessibilityService.GLOBAL_ACTION_BACK), actions)
        assertTrue(shadowOf(service).gesturesDispatched.isEmpty())
    }

    @Test
    fun `a swipe that returns to the edge does nothing`() {
        touch(Edge.LEFT, 5f to 1000f, 300f to 1010f, 8f to 1010f)
        assertEquals(emptyList<Int>(), actions)
        assertTrue(shadowOf(service).gesturesDispatched.isEmpty())
    }

    @Test
    fun `a fast swipe from the bottom goes home before it ends`() {
        val start = SystemClock.uptimeMillis()
        lead(start, from = 1000, to = 800, time = 60)
        assertEquals(listOf(AccessibilityService.GLOBAL_ACTION_HOME), actions)
        send(Edge.BOTTOM, MotionEvent.ACTION_UP, start, 200f to 800f)
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(1))
        assertEquals(listOf(AccessibilityService.GLOBAL_ACTION_HOME), actions)
    }

    @Test
    fun `a slower swipe opens the recent apps and goes home from there`() {
        val start = SystemClock.uptimeMillis()
        lead(start, from = 1000, to = 940, time = 60)
        assertEquals(listOf(AccessibilityService.GLOBAL_ACTION_RECENTS), actions)
        send(Edge.BOTTOM, MotionEvent.ACTION_UP, start, 200f to 940f)
        assertEquals(
            "They are still opening",
            listOf(AccessibilityService.GLOBAL_ACTION_RECENTS),
            actions
        )
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(1))
        assertEquals(
            listOf(
                AccessibilityService.GLOBAL_ACTION_RECENTS,
                AccessibilityService.GLOBAL_ACTION_HOME
            ),
            actions
        )
    }

    @Test
    fun `with a pause it stays in the recent apps`() {
        val start = SystemClock.uptimeMillis()
        lead(start, from = 1000, to = 900, time = 100)
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(1))
        send(Edge.BOTTOM, MotionEvent.ACTION_UP, start, 200f to 900f)
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(1))
        assertEquals(listOf(AccessibilityService.GLOBAL_ACTION_RECENTS), actions)
    }

    @Test
    fun `a finger that turns back brings the app back`() {
        var returns = 0
        val start = SystemClock.uptimeMillis()
        lead(start, from = 1000, to = 700, time = 60)
        link.leaveHome = { returns++ }
        send(Edge.BOTTOM, MotionEvent.ACTION_MOVE, start, 200f to 900f)
        assertEquals(1, returns)
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(20))
        send(Edge.BOTTOM, MotionEvent.ACTION_MOVE, start, 200f to 990f)
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(20))
        send(Edge.BOTTOM, MotionEvent.ACTION_UP, start, 200f to 1000f)
        assertEquals(listOf(AccessibilityService.GLOBAL_ACTION_HOME), actions)

        // The home screen was there from the beginning, so it stays.
        touch(Edge.BOTTOM, 200f to 1000f, 200f to 700f, 200f to 900f, 200f to 1000f)
        assertEquals(1, returns)
    }

    @Test
    fun `a short fast swipe can turn back too, even before the home screen is there`() {
        var returns = 0
        val density = service.resources.displayMetrics.density
        val start = SystemClock.uptimeMillis()
        lead(start, from = 1000, to = (1000 - 30 * density).toInt(), time = 20)
        assertEquals(listOf(AccessibilityService.GLOBAL_ACTION_HOME), actions)
        send(Edge.BOTTOM, MotionEvent.ACTION_MOVE, start, 200f to 998f)
        link.leaveHome = { returns++ }
        send(Edge.BOTTOM, MotionEvent.ACTION_MOVE, start, 200f to 999f)
        send(Edge.BOTTOM, MotionEvent.ACTION_MOVE, start, 200f to 1000f)
        send(Edge.BOTTOM, MotionEvent.ACTION_UP, start, 200f to 1000f)
        assertEquals(1, returns)
        assertEquals(listOf(AccessibilityService.GLOBAL_ACTION_HOME), actions)
    }

    @Test
    fun `a finger that lets go before the home screen is there still gets back`() {
        var returns = 0
        val start = SystemClock.uptimeMillis()
        lead(start, from = 1000, to = 700, time = 60)
        send(Edge.BOTTOM, MotionEvent.ACTION_MOVE, start, 200f to 990f)
        send(Edge.BOTTOM, MotionEvent.ACTION_UP, start, 200f to 990f)
        link.leaveHome = { returns++ }
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(1))
        assertEquals(1, returns)
        assertEquals(listOf(AccessibilityService.GLOBAL_ACTION_HOME), actions)
    }

    @Test
    fun `a quick swipe from the bottom goes home however short it is`() {
        swipeUp(distance = 24f, time = 300)
        assertEquals(emptyList<Int>(), actions)
        swipeUp(distance = 24f, time = 30)
        assertEquals(listOf(AccessibilityService.GLOBAL_ACTION_HOME), actions)
    }

    @Test
    fun `over the home screen a swipe from the bottom opens the list`() {
        val pull = Pull()
        link.bottomPull = pull
        swipeUp(distance = 100f, time = 100)
        assertEquals(emptyList<Int>(), actions)
        assertTrue(pull.distance in 80f..100f)
        assertTrue(pull.velocity!! < -500f)

        // The list is open now, so the next one goes home.
        pull.isReady = false
        swipeUp(distance = 200f, time = 100)
        assertEquals(listOf(AccessibilityService.GLOBAL_ACTION_HOME), actions)
        assertEquals(0, pull.cancels)
    }

    @Test
    fun `a swipe that ends as soon as it begins opens the list too`() {
        val pull = Pull()
        link.bottomPull = pull
        val start = SystemClock.uptimeMillis()
        send(Edge.BOTTOM, MotionEvent.ACTION_DOWN, start, 200f to 1000f)
        send(Edge.BOTTOM, MotionEvent.ACTION_UP, start, 200f to 800f)
        assertTrue(pull.distance > 0f)
        assertEquals(emptyList<Int>(), actions)
        assertNotNull(pull.velocity)
    }

    @Test
    fun `without a list a swipe from the bottom goes home`() {
        val pull = Pull(follows = false)
        link.bottomPull = pull
        swipeUp(distance = 200f, time = 100)
        assertEquals(listOf(AccessibilityService.GLOBAL_ACTION_HOME), actions)
        assertNull(pull.velocity)
    }

    @Test
    fun `a pause over the home screen leads to recent apps and leaves the list`() {
        val pull = Pull()
        link.bottomPull = pull
        val start = SystemClock.uptimeMillis()
        send(Edge.BOTTOM, MotionEvent.ACTION_DOWN, start, 200f to 1000f)
        send(Edge.BOTTOM, MotionEvent.ACTION_MOVE, start, 200f to 800f)
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(1))
        send(Edge.BOTTOM, MotionEvent.ACTION_UP, start, 200f to 800f)
        assertEquals(listOf(AccessibilityService.GLOBAL_ACTION_RECENTS), actions)
        assertEquals(1, pull.cancels)
        assertNull(pull.velocity)
    }

    @Test
    fun `a tap on the edge reaches the app`() {
        touch(Edge.LEFT, 5f to 1000f)
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(1))
        assertEquals(emptyList<Int>(), actions)
        assertEquals(1, shadowOf(service).gesturesDispatched.size)
    }

    @Test
    fun `a touch next to another finger isn't repeated`() {
        val start = SystemClock.uptimeMillis()
        // Hears of a move although its own finger is still: another one has moved.
        send(Edge.LEFT, MotionEvent.ACTION_DOWN, start, 5f to 1000f)
        send(Edge.LEFT, MotionEvent.ACTION_MOVE, start, 5f to 1000f)
        send(Edge.LEFT, MotionEvent.ACTION_UP, start, 5f to 1000f)
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(1))
        assertTrue(shadowOf(service).gesturesDispatched.isEmpty())
    }

    @Test
    fun `a finger resting on one edge leaves the others to work`() {
        val start = SystemClock.uptimeMillis()
        send(Edge.LEFT, MotionEvent.ACTION_DOWN, start, 5f to 1000f)
        swipeUp(distance = 200f, time = 100)
        send(Edge.LEFT, MotionEvent.ACTION_UP, start, 5f to 1000f)
        assertEquals(listOf(AccessibilityService.GLOBAL_ACTION_HOME), actions)
        assertTrue(shadowOf(service).gesturesDispatched.isEmpty())
    }

    @Test
    fun `a hand that has slid along one edge and rests there leaves the others to work`() {
        val start = SystemClock.uptimeMillis()
        send(Edge.LEFT, MotionEvent.ACTION_DOWN, start, 5f to 1000f)
        send(Edge.LEFT, MotionEvent.ACTION_MOVE, start, 60f to 1000f)
        swipeUp(distance = 200f, time = 100)
        assertEquals("It may still be a swipe", emptyList<Int>(), actions)
        // It is never quite still.
        for (step in 1..STEPS) {
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(300))
            send(Edge.LEFT, MotionEvent.ACTION_MOVE, start, 60f + step % 2 to 1000f)
        }
        swipeUp(distance = 200f, time = 100)
        send(Edge.LEFT, MotionEvent.ACTION_UP, start, 60f to 1000f)
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(1))
        assertEquals(AccessibilityService.GLOBAL_ACTION_HOME, actions.last())
    }

    @Test
    fun `a touch that never ends doesn't hold the edges`() {
        send(Edge.LEFT, MotionEvent.ACTION_DOWN, SystemClock.uptimeMillis(), 5f to 1000f)
        ShadowRoleManager.reset()
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(4))
        assertEquals(View.GONE, windows[Edge.LEFT.ordinal].visibility)
    }

    @Test
    fun `a pinned app keeps the bottom edge`() {
        val activities = service.getSystemService(ActivityManager::class.java)
        shadowOf(activities).setLockTaskModeState(ActivityManager.LOCK_TASK_MODE_PINNED)
        touch(Edge.LEFT, 5f to 1000f)
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(2))
        assertEquals(View.VISIBLE, windows[Edge.LEFT.ordinal].visibility)
        assertEquals(View.GONE, windows[Edge.BOTTOM.ordinal].visibility)
    }

    @Test
    fun `with another home screen the edges are free`() {
        assertEquals(View.VISIBLE, windows[Edge.BOTTOM.ordinal].visibility)
        ShadowRoleManager.reset()
        touch(Edge.BOTTOM, 200f to 1000f)
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(2))
        assertEquals(List(windows.size) { View.GONE }, windows.map(View::getVisibility))
    }

    @Test
    fun `a line shows the bottom edge unless it is turned off`() {
        val launcher = (service.application as GrafemaApplication).launcher
        await { windows.last().isVisible }
        launcher.setGestureLine(false)
        await { !windows.last().isVisible }
        launcher.setGestureLine(true)
        await { windows.last().isVisible }
    }

    @Test
    fun `the line of the phone goes and comes back along with ours`() {
        val application = service.application as GrafemaApplication
        shadowOf(application).grantPermissions(WRITE_SECURE_SETTINGS)
        assertNull(application.switchButtons(hidden = true))
        val launcher = application.launcher
        application.awaitPreferences { it.gestureLine }
        assertFalse(application.isSystemLineHidden)
        launcher.setGestureLine(false)
        await { application.isSystemLineHidden }
        launcher.setGestureLine(true)
        await { !application.isSystemLineHidden }
    }

    @Test
    fun `an app without gestures keeps its edges, apart from the way out`() {
        val preferences = Preferences(withoutGestures = setOf("com.example.game/.Main#0"))
        runBlocking { service.preferences.updateData { preferences } }
        install("com.example.game", "com.example.other")
        await {
            open("com.example.game")
            shownEdges == setOf(Edge.BOTTOM)
        }
        open("com.example.other")
        assertEquals(Edge.entries.toSet(), shownEdges)
    }

    @Test
    fun `an app of the work profile alone is an app too`() {
        val preferences = Preferences(withoutGestures = setOf("com.example.game/.Main#0"))
        runBlocking { service.preferences.updateData { preferences } }
        val work = UserHandle.getUserHandleForUid(WORK_USER * UIDS_PER_USER)
        shadowOf(service.getSystemService(UserManager::class.java))
            .addProfile(Process.myUserHandle().hashCode(), WORK_USER, "Work", 0)
        shadowOf(service.getSystemService(LauncherApps::class.java))
            .addActivity(work, launcherActivity("Report", work, "com.example.report"))
        install("com.example.game")
        await {
            open("com.example.game")
            shownEdges == setOf(Edge.BOTTOM)
        }
        open("com.example.keyboard")
        assertEquals(setOf(Edge.BOTTOM), shownEdges)
        open("com.example.report")
        assertEquals(Edge.entries.toSet(), shownEdges)
    }

    @Test
    fun `the lock screen has no gestures, but an app over it does`() {
        install("com.example.camera")
        shadowOf(service.getSystemService(KeyguardManager::class.java)).setKeyguardLocked(true)
        service.sendBroadcast(Intent(Intent.ACTION_SCREEN_OFF))
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(emptySet<Edge>(), shownEdges)
        open("com.example.camera")
        assertEquals(Edge.entries.toSet(), shownEdges)
        // Such as the dot that tells of the camera.
        changePane(0)
        assertEquals(Edge.entries.toSet(), shownEdges)
        changePane(AccessibilityEvent.CONTENT_CHANGE_TYPE_PANE_APPEARED)
        assertEquals(emptySet<Edge>(), shownEdges)
        changePane(AccessibilityEvent.CONTENT_CHANGE_TYPE_PANE_DISAPPEARED)
        assertEquals(Edge.entries.toSet(), shownEdges)
        changePane(AccessibilityEvent.CONTENT_CHANGE_TYPE_PANE_APPEARED)
        open("com.example.camera")
        assertEquals(Edge.entries.toSet(), shownEdges)
        changePane(AccessibilityEvent.CONTENT_CHANGE_TYPE_PANE_APPEARED)
        // Something small, and then an app that can't be looked up.
        open("com.example.calls")
        assertEquals(emptySet<Edge>(), shownEdges)
        open("com.example.calls", isFullScreen = true)
        assertEquals(Edge.entries.toSet(), shownEdges)
        // The home screen may show for a moment under the lock screen.
        open(service.packageName, HomeActivity::class.java.name)
        assertEquals(emptySet<Edge>(), shownEdges)
    }

    @Test
    fun `the settings turn it off`() {
        val application = RuntimeEnvironment.getApplication() as GrafemaApplication
        application.offerGestures(true)
        assertTrue(application.areGesturesOffered)
        application.launcher.gestures.stop.tryEmit(Unit)
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(false, application.areGesturesOffered)
    }

    @Test
    fun `without the gestures the buttons come back`() {
        val application = service.application as GrafemaApplication
        shadowOf(application).grantPermissions(WRITE_SECURE_SETTINGS)
        runBlocking { application.launcher.setHidesButtons(true) }
        application.awaitPreferences { it.hidesButtons }
        assertTrue(application.areButtonsOff)
        controller.unbind()
        await { !application.areButtonsOff }
        // Once more after the test, which must find nothing left to do.
        service.onServiceConnected()
    }

    @Test
    @Config(sdk = [Config.NEWEST_SDK])
    fun `the strips are at their new places at once`() {
        for (window in windows) {
            assertFalse((window.layoutParams as WindowManager.LayoutParams).canPlayMoveAnimation())
        }
    }

    @Test
    fun `gestures that the phone has stopped go off and on again`() {
        val application = service.application as GrafemaApplication
        shadowOf(application).grantPermissions(WRITE_SECURE_SETTINGS)
        val other = "com.example/com.example.Reader"
        Settings.Secure.putString(
            application.contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
            "$other:${application.gestureService.flattenToString()}"
        )
        application.awaitPreferences { !it.gesturesPaused }
        // While they work, there is nothing to do.
        application.launcher.onHomeShown()
        Thread.sleep(100)
        assertTrue(application.areGesturesOn)

        controller.unbind()
        application.launcher.onHomeShown()
        await { !application.areGesturesOn }
        assertEquals(listOf(other), application.enabledServices)
        await { application.areGesturesOn }
        assertTrue(other in application.enabledServices)
        service.onServiceConnected()
        application.awaitPreferences { !it.gesturesPaused }
    }

    @Test
    fun `gestures that are off for an app come back only on the home screen`() {
        val application = service.application as GrafemaApplication
        shadowOf(application).grantPermissions(WRITE_SECURE_SETTINGS)
        runBlocking { application.preferences.updateData { it.copy(gesturesPaused = true) } }
        val launcher = Launcher(application)
        Thread.sleep(300)
        assertFalse(application.areGesturesOn)
        launcher.onHomeShown()
        await { application.areGesturesOn }
        application.awaitPreferences { !it.gesturesPaused }
    }

    @Test
    fun `a restart goes on without the page that asked for it`() {
        val application = service.application as GrafemaApplication
        shadowOf(application).grantPermissions(WRITE_SECURE_SETTINGS)
        Settings.Secure.putString(
            application.contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
            application.gestureService.flattenToString()
        )
        controller.unbind()
        val page = CoroutineScope(Dispatchers.Default).launch {
            application.launcher.turnOnGestures()
        }
        await { !application.areGesturesOn }
        assertTrue(runBlocking { application.preferences.data.first() }.gesturesPaused)
        page.cancel()
        await { application.areGesturesOn }
        service.onServiceConnected()
        application.awaitPreferences { !it.gesturesPaused }
    }

    @Test
    fun `without the right to turn them on again they stay as they are`() {
        val application = service.application as GrafemaApplication
        Settings.Secure.putString(
            application.contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
            application.gestureService.flattenToString()
        )
        controller.unbind()
        assertFalse(runBlocking { application.turnOnGestures(link) })
        assertTrue(application.areGesturesOn)
        service.onServiceConnected()
    }

    @Test
    fun `the gestures pause only for apps that have the buttons then`() {
        val application = service.application as GrafemaApplication
        shadowOf(application).grantPermissions(WRITE_SECURE_SETTINGS)
        application.offerGestures(true)
        Settings.Secure.putString(
            application.contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
            application.gestureService.flattenToString()
        )
        val launcher = application.launcher
        application.awaitPreferences { !it.buttonsHidden }
        assertTrue(launcher.canPauseGestures)
        // Hidden in the settings of the system, they would stay so.
        launcher.setButtonsHidden(true)
        application.awaitPreferences { it.buttonsHidden }
        assertFalse(launcher.canPauseGestures)
        runBlocking { launcher.setHidesButtons(true) }
        application.awaitPreferences { it.hidesButtons }
        assertTrue(launcher.canPauseGestures)
    }

    private fun GrafemaApplication.awaitPreferences(expected: (Preferences) -> Boolean) =
        await { launcher.catalog.value?.preferences?.let(expected) == true }

    private fun await(condition: () -> Boolean) {
        val end = System.nanoTime() + Duration.ofSeconds(10).toNanos()
        while (!condition()) {
            assertTrue("Nothing has happened", System.nanoTime() < end)
            shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(10)
        }
    }

    private val shownEdges
        get() = Edge.entries.filterTo(mutableSetOf()) { windows[it.ordinal].isVisible }

    private fun install(vararg apps: String) {
        val packages = shadowOf(service.packageManager)
        for (app in apps) packages.addActivityIfNotPresent(ComponentName(app, "$app.Main"))
    }

    /** What the lock screen and the notifications tell of. */
    private fun changePane(changes: Int) =
        open("com.android.systemui", "android.widget.FrameLayout", changes)

    private fun open(
        app: String,
        name: String = "$app.Main",
        changes: Int = 0,
        isFullScreen: Boolean = false
    ) {
        val event = AccessibilityEvent(AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED)
        event.contentChangeTypes = changes
        event.isFullScreen = isFullScreen
        event.packageName = app
        event.className = name
        service.onAccessibilityEvent(event)
    }

    private val link get() = (service.application as GrafemaApplication).launcher.gestures

    /** Goes up by [distance] dp in [time] milliseconds. */
    private fun swipeUp(distance: Float, time: Long) {
        val pixels = distance * service.resources.displayMetrics.density
        val start = SystemClock.uptimeMillis()
        send(Edge.BOTTOM, MotionEvent.ACTION_DOWN, start, 200f to 1000f)
        for (step in 1..STEPS) {
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(time / STEPS))
            val point = 200f to 1000f - pixels * step / STEPS
            send(Edge.BOTTOM, MotionEvent.ACTION_MOVE, start, point)
        }
        send(Edge.BOTTOM, MotionEvent.ACTION_UP, start, 200f to 1000f - pixels)
    }

    private class Pull(private val follows: Boolean = true) : BottomPull {
        override var isReady = true
        var distance = 0f
        var velocity: Float? = null
        var cancels = 0

        override fun follow(distance: Float): Boolean {
            this.distance = distance
            return follows
        }

        override fun release(velocity: Float) {
            this.velocity = velocity
        }

        override fun cancel() {
            cancels++
        }
    }

    private val actions get() = shadowOf(service).globalActionsPerformed

    /** The first part of a swipe up, without letting go. */
    private fun lead(start: Long, from: Int, to: Int, time: Long) {
        send(Edge.BOTTOM, MotionEvent.ACTION_DOWN, start, 200f to from.toFloat())
        for (step in 1..STEPS) {
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(time / STEPS))
            val y = from + (to - from).toFloat() * step / STEPS
            send(Edge.BOTTOM, MotionEvent.ACTION_MOVE, start, 200f to y)
        }
    }

    private fun touch(edge: Edge, vararg points: Pair<Float, Float>) {
        val start = SystemClock.uptimeMillis()
        send(edge, MotionEvent.ACTION_DOWN, start, points.first())
        for (point in points.drop(1)) send(edge, MotionEvent.ACTION_MOVE, start, point)
        send(edge, MotionEvent.ACTION_UP, start, points.last())
    }

    private fun send(edge: Edge, action: Int, start: Long, point: Pair<Float, Float>) {
        val now = SystemClock.uptimeMillis()
        val event = MotionEvent.obtain(start, now, action, point.first, point.second, 0)
        windows[edge.ordinal].dispatchTouchEvent(event)
        event.recycle()
    }

    private companion object {
        const val STEPS = 5
        const val WORK_USER = 10
        const val UIDS_PER_USER = 100_000
    }
}
