package io.github.monosans.grafema.gestures

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.accessibilityservice.GestureDescription.StrokeDescription
import android.annotation.SuppressLint
import android.app.ActivityManager
import android.app.ActivityOptions
import android.app.KeyguardManager
import android.app.role.RoleManager
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.LauncherApps
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Insets
import android.graphics.Path
import android.graphics.Rect
import android.hardware.display.DisplayManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.Process
import android.os.SystemClock
import android.view.Display
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowInsets
import android.view.WindowManager
import android.view.WindowManager.LayoutParams
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityEvent.CONTENT_CHANGE_TYPE_PANE_APPEARED
import android.view.accessibility.AccessibilityEvent.CONTENT_CHANGE_TYPE_PANE_DISAPPEARED
import androidx.annotation.RequiresApi
import androidx.core.view.isVisible
import io.github.monosans.grafema.GrafemaApplication
import io.github.monosans.grafema.R
import io.github.monosans.grafema.data.XIAOMI_EDGE
import io.github.monosans.grafema.data.preferences
import io.github.monosans.grafema.ui.HomeActivity
import kotlin.concurrent.thread
import kotlin.math.hypot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/**
 * Navigation gestures for phones that have them only with their own home screen. Strips along the
 * edges of the screen catch swipes and turn them into going back, going home and recent apps. It
 * never asks the system for the contents of windows. Which app opens it learns only if the user
 * wants to switch apps along the bottom edge or has some of them open without gestures, and while
 * the phone is locked, to tell the lock screen from an app over it.
 */
@RequiresApi(Build.VERSION_CODES.R)
class GestureService : AccessibilityService() {
    private val windows by lazy { getSystemService(WindowManager::class.java) }
    private val keyguard by lazy { getSystemService(KeyguardManager::class.java) }
    private val roles by lazy { getSystemService(RoleManager::class.java) }
    private val power by lazy { getSystemService(PowerManager::class.java) }
    private val activities by lazy { getSystemService(ActivityManager::class.java) }
    private val displays by lazy { getSystemService(DisplayManager::class.java) }
    private val launcherApps by lazy { getSystemService(LauncherApps::class.java) }
    private val launcher by lazy { (application as GrafemaApplication).launcher }
    private val link get() = launcher.gestures
    private val handler = Handler(Looper.getMainLooper())
    private val scope = MainScope()
    private val strips = mutableMapOf<Edge, View>()
    private var hint: SwipeHint? = null
    private var line: GestureLine? = null

    private var touch: EdgeTouch? = null
    private val speed = VelocityTracker.obtain()

    /** What the finger from the bottom edge is going to open, if anything. */
    private var pull: BottomPull? = null

    /** Whether the swipe began over an app and not over the home screen. */
    private var isOverApp = false

    /** What the swipe has opened already, before the finger lets go. */
    private var led: Int? = null

    /** Since when, or zero if it hasn't. */
    private var ledAt = 0L

    /** Undoes the way home, once the home screen is there to be left. */
    private val returnToApp = Runnable {
        link.leaveHome?.let { leave ->
            led = null
            leave()
        }
    }

    /** Whether another finger is on the screen too. */
    private var isShared = false
    private var lastTrace = emptyList<Float>()
    private var letters = emptySet<Edge>()
    private var edgeWidth = XIAOMI_EDGE
    private val recentApps get() = link.recentApps
    private var switchesApps = false
    private var showsLine = false
    private var asksInFullScreen = true

    /** Packages of the apps to be opened without the gestures. */
    private var unwanted = emptySet<String>()

    /** The app on the screen, or null for the home screen, the lock screen and while nobody asks. */
    private var front: String? = null
        set(value) {
            field = value
            isCovered = false
        }

    /** Whether the lock screen or the notifications are over [front] while the phone is locked. */
    private var isCovered = false
    private var events = NOTHING
    private var buttons = Insets.NONE
    private var hasButtons = true

    /** While a touch is given back to the app under the strips, they let it through. */
    private var isGivingBack = false

    private var isFullScreen = false
    private var isRisky = false
    private var hasKeyboard = false
    private var askedAt = -CONFIRMATION

    /** Until when the line shows in full screen, to say that the bottom edge has asked. */
    private var lineUntil = 0L
    private var outsideAt = 0L

    /** Where and when the finger last moved for real. */
    private var restingX = 0f
    private var restingY = 0f
    private var movedAt = 0L

    private val fit = Runnable(::fitStrips)
    private val onQuiet = Runnable {
        dropTouch()
        fitStrips()
    }
    private val onGivenBack = Runnable {
        isGivingBack = false
        fitStrips()
    }
    private val onHeld = Runnable {
        val held = touch ?: return@Runnable
        val isConfirmed = led != null || isConfirmed(held)
        endTouch()
        fitStrips()
        if (!isConfirmed) return@Runnable
        strips[held.edge]?.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
        if (led != GLOBAL_ACTION_RECENTS) performGlobalAction(GLOBAL_ACTION_RECENTS)
    }

    private val screen =
        object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                if (intent.action == Intent.ACTION_SCREEN_OFF) {
                    dropTouch()
                    if (keyguard.isKeyguardLocked) front = null
                }
                fitStrips()
            }
        }

    /** Turned upside down, the screen keeps its configuration, but the buttons change sides. */
    private val turns =
        object : DisplayManager.DisplayListener {
            private var rotation = 0

            override fun onDisplayChanged(displayId: Int) {
                if (displayId != Display.DEFAULT_DISPLAY) return
                val current = displays.getDisplay(displayId)?.rotation ?: return
                if (current == rotation) return
                rotation = current
                fitSoon()
            }

            override fun onDisplayAdded(displayId: Int) = Unit

            override fun onDisplayRemoved(displayId: Int) = Unit
        }

    public override fun onServiceConnected() {
        for (edge in Edge.entries) {
            val strip = stripView(edge)
            strips[edge] = strip
            windows.addView(strip, stripParams())
        }
        hint = SwipeHint(this).also { windows.addView(it, it.params) }
        line = GestureLine(this).also { windows.addView(it, it.params) }
        val filter =
            IntentFilter().apply {
                addAction(Intent.ACTION_SCREEN_OFF)
                addAction(Intent.ACTION_SCREEN_ON)
                addAction(Intent.ACTION_USER_PRESENT)
            }
        registerReceiver(screen, filter)
        displays.registerDisplayListener(turns, handler)
        // Whoever reads the file keeps it locked until its thread is free, and the main one may be
        // waiting to write.
        val settings = preferences.data.flowOn(Dispatchers.Default)
        scope.launch {
            link.letters.collect {
                letters = it
                fitStrips()
            }
        }
        scope.launch {
            settings.map { it.backEdge }.distinctUntilChanged().collect {
                edgeWidth = it
                fitStrips()
            }
        }
        scope.launch {
            settings.map { it.gestureLine }.distinctUntilChanged().collect {
                showsLine = it
                fitStrips()
            }
        }
        scope.launch { settings.collect { asksInFullScreen = it.asksInFullScreen } }
        scope.launch {
            settings
                .map { it.switchesApps to it.withoutGestures }
                .distinctUntilChanged()
                .collect { (switches, without) ->
                    switchesApps = switches
                    unwanted = without.mapTo(mutableSetOf()) { it.substringBefore('/') }
                    if (!switches) recentApps.clear()
                    fitStrips()
                }
        }
        // An app that is open without the gestures needs the bottom edge once the buttons are gone.
        scope.launch { buttonChanges.collect { fitSoon() } }
        scope.launch { link.pause.collect { disableSelf() } }
        scope.launch {
            link.stop.collect {
                disableSelf()
                offerGestures(false)
            }
        }
        scope.launch {
            settings.map { it.hidesButtons }.distinctUntilChanged().let {
                keepButtonsHidden(it, homeShown = link.letters) {
                    roles.isRoleHeld(RoleManager.ROLE_HOME)
                }
            }
        }
        scope.launch {
            keepSystemLine(settings.map { it.gestureLine }.distinctUntilChanged())
        }
        // The line of the system comes and goes with it.
        scope.launch { lineChanges.collect { fitSoon() } }
        link.isRunning.value = true
    }

    override fun onUnbind(intent: Intent): Boolean {
        link.isRunning.value = false
        if (strips.isNotEmpty()) {
            unregisterReceiver(screen)
            displays.unregisterDisplayListener(turns)
            strips.values.forEach(windows::removeViewImmediate)
            strips.clear()
            hint?.let(windows::removeViewImmediate)
            hint = null
            line?.let(windows::removeViewImmediate)
            line = null
        }
        handler.removeCallbacksAndMessages(null)
        scope.cancel()
        // With neither gestures nor buttons there would be no way out of an app. Other home screens
        // see to it themselves.
        val hidesButtons = launcher.catalog.value?.preferences?.hidesButtons == true
        if (hidesButtons && roles.isRoleHeld(RoleManager.ROLE_HOME)) {
            thread { switchButtons(hidden = false) }
        }
        return false
    }

    /** Before the phone is locked, it goes dark. */
    private fun listen(isLocked: Boolean) {
        val needsApps = switchesApps || unwanted.isNotEmpty() || isLocked || !power.isInteractive
        val needed = if (needsApps) OPENED else NOTHING
        if (needed == events) return
        serviceInfo = serviceInfo?.apply { eventTypes = needed } ?: return
        events = needed
        front = null
    }

    /** Only [OPENED] comes here, and it is an app if there is such an activity. */
    override fun onAccessibilityEvent(event: AccessibilityEvent) {
        val app = event.packageName?.toString() ?: return
        val name = ComponentName(app, event.className?.toString() ?: return)
        if (name.className == HomeActivity::class.java.name) {
            recentApps.onHome()
            return onFront(null)
        }
        try {
            packageManager.getActivityInfo(name, 0)
        } catch (_: PackageManager.NameNotFoundException) {
            // An app of the work profile alone. It can't be switched to, as this service only opens
            // those of its own user.
            if (isOfOtherProfile(app)) {
                recentApps.onHome()
                if (app in unwanted && launcher.canPauseGestures) launcher.pauseGestures()
                return onFront(app)
            }
            if (!keyguard.isKeyguardLocked) return
            // Dialogs and the keyboard are smaller. An app without an icon, such as the one for calls,
            // fills the screen, but can't be looked up.
            if (app == SYSTEM) {
                onPane(event.contentChangeTypes)
            } else if (event.isFullScreen) {
                onFront(app)
            }
            return
        }
        if (app in unwanted && launcher.canPauseGestures) launcher.pauseGestures()
        if (switchesApps) recentApps.onFront(app)
        onFront(app)
    }

    private fun isOfOtherProfile(app: String): Boolean {
        val own = Process.myUserHandle()
        return launcherApps.getActivityList(app, own).isEmpty() &&
            launcherApps.profiles.any {
                it != own && launcherApps.getActivityList(app, it).isNotEmpty()
            }
    }

    private fun onFront(app: String?) {
        if (app == front && !isCovered) return
        front = app
        fitStrips()
    }

    /**
     * The lock screen and the notifications are panes, unlike the volume or the dot that tells of the
     * camera, which leave the app in front.
     * Android calls the panes unimportant, so they only come here with the flag for such views.
     */
    private fun onPane(changes: Int) {
        isCovered =
            when {
                changes and CONTENT_CHANGE_TYPE_PANE_APPEARED != 0 -> true
                changes and CONTENT_CHANGE_TYPE_PANE_DISAPPEARED != 0 -> false
                else -> return
            }
        fitStrips()
    }

    private fun switchApp(back: Boolean) {
        while (true) {
            val app = recentApps.switch(back) ?: return
            val intent = packageManager.getLaunchIntentForPackage(app)
            if (intent == null) {
                recentApps.forget(app)
                continue
            }
            val (enter, exit) =
                if (back) {
                    R.anim.enter_from_right to R.anim.leave_to_left
                } else {
                    R.anim.enter_from_left to R.anim.leave_to_right
                }
            val options = ActivityOptions.makeCustomAnimation(this, enter, exit)
            return startActivity(intent, options.toBundle())
        }
    }

    override fun onInterrupt() = Unit

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        dropTouch()
        fitStrips()
        fitSoon()
    }

    private fun stripView(edge: Edge) = object : View(this) {
        init {
            importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
        }

        override fun dispatchTouchEvent(event: MotionEvent): Boolean {
            when (event.actionMasked) {
                MotionEvent.ACTION_OUTSIDE -> onOutside(event)
                MotionEvent.ACTION_DOWN -> onDown(edge, event)
                MotionEvent.ACTION_POINTER_DOWN -> onSecondFinger(edge)
                MotionEvent.ACTION_MOVE -> onMove(edge, event)
                MotionEvent.ACTION_UP -> onUp(edge, event)
                MotionEvent.ACTION_CANCEL -> onCancel(edge)
            }
            return true
        }
    }

    /** Every strip hears of a touch elsewhere. */
    private fun onOutside(event: MotionEvent) {
        if (event.eventTime == outsideAt) return
        outsideAt = event.eventTime
        fitStrips()
        fitSoon()
    }

    private fun onDown(edge: Edge, event: MotionEvent) {
        // A hand that holds the phone may rest on another edge, even if it has slid there.
        if (touch?.isSwipe == true && event.eventTime - movedAt < RESTING) return
        if (touch != null) dropTouch()
        fitStrips()
        val density = resources.displayMetrics.density
        restingX = event.rawX
        restingY = event.rawY
        movedAt = event.eventTime
        handler.removeCallbacks(returnToApp)
        isOverApp = link.leaveHome == null
        led = null
        ledAt = 0
        // The first finger on the screen gets the number 0, wherever it is.
        isShared = event.getPointerId(0) != 0
        lastTrace = event.trace()
        pull = link.bottomPull?.takeIf { edge == Edge.BOTTOM && it.isReady }
        speed.clear()
        speed.addMovement(event)
        touch =
            EdgeTouch(
                edge = edge,
                startX = event.rawX,
                startY = event.rawY,
                startTime = event.eventTime,
                slop = ViewConfiguration.get(this).scaledTouchSlop.toFloat(),
                reach = density * if (edge == Edge.BOTTOM) HOME_REACH else BACK_REACH,
                regret = density * REGRET,
                sideReach =
                    (density * SWITCH_REACH).takeIf {
                        edge == Edge.BOTTOM && switchesApps && !keyguard.isKeyguardLocked
                    }
            )
        expectMore()
    }

    /** Two fingers zoom or play, they don't navigate. */
    private fun onSecondFinger(edge: Edge) {
        if (touch?.edge == edge && touch?.isSwipe != true) dropTouch()
    }

    private fun onCancel(edge: Edge) {
        if (touch?.edge != edge) return
        dropTouch()
        fitStrips()
        fitSoon()
    }

    private fun onMove(edge: Edge, event: MotionEvent) {
        val touch = touch?.takeIf { it.edge == edge } ?: return
        expectMore()
        speed.addMovement(event)
        // The strip also hears when only a finger elsewhere has moved.
        val trace = event.trace()
        if (trace == lastTrace) isShared = true
        lastTrace = trace
        val wasFar = touch.isFar
        touch.moveTo(event.rawX, event.rawY, event.eventTime)
        if (touch.isSwipe != true) return
        if (edge != Edge.BOTTOM) hint?.show(touch, windows)
        follow(touch)
        if (touch.isFar != wasFar && pull == null) strips[edge]?.feelThreshold(touch.isFar)
        val moved = hypot(event.rawX - restingX, event.rawY - restingY)
        val isMoving = moved > resources.displayMetrics.density * STILL
        if (isMoving) {
            restingX = event.rawX
            restingY = event.rawY
            movedAt = event.eventTime
        }
        if (edge != Edge.BOTTOM || touch.side != 0) return
        if (pull == null && !lead(touch)) return
        if (isMoving || touch.isFar != wasFar) {
            handler.removeCallbacks(onHeld)
            if (touch.isFar) handler.postDelayed(onHeld, HOLD)
        }
    }

    /**
     * Opens something while the finger still moves, so that the app shrinks right under it. A fast
     * finger goes home, and the app comes back if it turns back. A slower one may be about to pause,
     * so it gets the recent apps, which are the first step of the way home too. Returns whether the
     * swipe goes on.
     */
    private fun lead(touch: EdgeTouch): Boolean {
        if (led != null) {
            // Until the home screen is there, the finger gets another try with each move.
            if (touch.isReturning && led == GLOBAL_ACTION_HOME && isOverApp) returnToApp.run()
            return true
        }
        speed.computeCurrentVelocity(1000)
        val isFast = isFasterThan(FAST)
        if (!touch.isFar && !isFast) return true
        if (!isConfirmed(touch)) return false
        if (isFast || !isOverApp || keyguard.isKeyguardLocked) {
            goHome()
        } else {
            performGlobalAction(GLOBAL_ACTION_RECENTS)
            led = GLOBAL_ACTION_RECENTS
        }
        ledAt = SystemClock.uptimeMillis()
        return true
    }

    /** The finger has let go of the bottom edge without a pause. */
    private fun finish(touch: EdgeTouch) {
        when (led) {
            GLOBAL_ACTION_HOME ->
                if (touch.isReturning && isOverApp) handler.postDelayed(returnToApp, APPEARING)

            GLOBAL_ACTION_RECENTS -> {
                // The phone forgets about the way home if it is still opening the recent apps.
                val rest = ledAt + OPENING - SystemClock.uptimeMillis()
                if (touch.isFar) handler.postDelayed(::goHome, rest.coerceAtLeast(0))
            }

            else -> if ((touch.isFar || isFasterThan(FLICK)) && isConfirmed(touch)) goHome()
        }
    }

    /** Whether the finger flies up. After turning back, the speed still tells of the way there. */
    private fun isFasterThan(limit: Int) =
        ledAt == 0L && -speed.yVelocity > resources.displayMetrics.density * limit

    /** Tells what there is over the home screen where the finger is. */
    private fun follow(touch: EdgeTouch) {
        val taken = pull ?: return
        if (touch.side == 0 && taken.follow(touch.distance)) return
        // The swipe does what it does everywhere else.
        taken.cancel()
        pull = null
    }

    private fun onUp(edge: Edge, event: MotionEvent) {
        val touch = touch?.takeIf { it.edge == edge } ?: return
        speed.addMovement(event)
        touch.moveTo(event.rawX, event.rawY, event.eventTime)
        speed.computeCurrentVelocity(1000)
        // A quick one may be told from a tap only now.
        if (touch.isSwipe == true) follow(touch)
        val pull = pull.takeIf { touch.isSwipe == true }
        if (pull != null) this.pull = null
        dropTouch()
        fitSoon()
        when {
            touch.isSwipe != true -> giveBack(touch, event)
            pull != null -> pull.release(speed.yVelocity)
            edge == Edge.BOTTOM && touch.side == 0 -> finish(touch)
            !touch.isFar || !isConfirmed(touch) -> Unit
            touch.side != 0 -> switchApp(back = touch.side < 0)
            else -> performGlobalAction(GLOBAL_ACTION_BACK)
        }
        // What has come to the front meanwhile may need other edges.
        if (led != null) fitStrips()
    }

    private fun goHome() {
        led = GLOBAL_ACTION_HOME
        performGlobalAction(GLOBAL_ACTION_HOME)
        // The lock screen mustn't wait for the system to tell of it.
        if (keyguard.isKeyguardLocked) onFront(null)
    }

    /** Some phones lose the end of a touch, which mustn't leave the strips waiting for it. */
    private fun expectMore() {
        handler.removeCallbacks(onQuiet)
        handler.postDelayed(onQuiet, QUIET)
    }

    private fun endTouch() {
        touch = null
        pull?.cancel()
        pull = null
        handler.removeCallbacks(onHeld)
        handler.removeCallbacks(onQuiet)
    }

    private fun dropTouch() {
        endTouch()
        hint?.hide()
    }

    /** All that changes when the finger itself does. */
    private fun MotionEvent.trace() =
        listOf(rawX, rawY, pressure, size, touchMajor, touchMinor, orientation)

    private fun View.feelThreshold(isFar: Boolean) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            performHapticFeedback(
                if (isFar) {
                    HapticFeedbackConstants.GESTURE_THRESHOLD_ACTIVATE
                } else {
                    HapticFeedbackConstants.GESTURE_THRESHOLD_DEACTIVATE
                }
            )
        } else if (isFar) {
            performHapticFeedback(HapticFeedbackConstants.GESTURE_START)
        }
    }

    /**
     * Where a swipe is risky, only the next one counts, and this one is over. Until then something
     * stays in sight.
     */
    private fun isConfirmed(touch: EdgeTouch): Boolean {
        val now = SystemClock.elapsedRealtime()
        if (!isRisky || !asksInFullScreen || now - askedAt <= CONFIRMATION) {
            hint?.hide()
            return true
        }
        askedAt = now
        endTouch()
        if (touch.edge == Edge.BOTTOM) {
            lineUntil = now + CONFIRMATION
            fitStrips()
            fitSoon(CONFIRMATION)
        } else {
            hint?.show(touch, windows)
            hint?.hide(delay = CONFIRMATION)
        }
        return false
    }

    /** Repeats a tap or a scroll that began on a strip for the app under it. */
    private fun giveBack(touch: EdgeTouch, event: MotionEvent) {
        // It would let go of everything else a player is holding. Nobody plays on a keyboard.
        if (isShared || (isFullScreen && !hasKeyboard)) return
        val endX = event.rawX.coerceAtLeast(0f)
        val endY = event.rawY.coerceAtLeast(0f)
        val path =
            Path().apply {
                moveTo(touch.startX.coerceAtLeast(0f), touch.startY.coerceAtLeast(0f))
                lineTo(endX, endY)
            }
        val time = event.eventTime - touch.startTime
        val isTap = touch.isSwipe == null && time < ViewConfiguration.getLongPressTimeout()
        val duration = time.coerceIn(1, if (isTap) TAP else LONGEST)
        val isFling =
            hypot(speed.xVelocity, speed.yVelocity) >
                ViewConfiguration.get(this).scaledMinimumFlingVelocity
        val stops = !isTap && !isFling
        val stroke = StrokeDescription(path, 0, duration, stops)
        isGivingBack = true
        fitStrips()
        handler.removeCallbacks(onGivenBack)
        handler.postDelayed(onGivenBack, STALLED)
        handler.postDelayed({
            repeat(stroke) {
                if (stops) {
                    // The finger had stopped before it let go, so the list mustn't roll on.
                    val end = Path().apply { moveTo(endX, endY) }
                    repeat(stroke.continueStroke(end, 0, STOP, false), onGivenBack::run)
                } else {
                    onGivenBack.run()
                }
            }
        }, SETTLING)
    }

    private fun repeat(stroke: StrokeDescription, onEnd: () -> Unit) {
        val callback =
            object : GestureResultCallback() {
                override fun onCompleted(gesture: GestureDescription) = onEnd()

                override fun onCancelled(gesture: GestureDescription) = onGivenBack.run()
            }
        val gesture = GestureDescription.Builder().addStroke(stroke).build()
        if (!dispatchGesture(gesture, callback, handler)) onGivenBack.run()
    }

    /** A touch may open or close the keyboard, which takes a moment, or an app in full screen. */
    private fun fitSoon(delay: Long = KEYBOARD) {
        handler.removeCallbacks(fit)
        handler.postDelayed(fit, delay)
        handler.postDelayed(fit, delay + START)
    }

    private fun fitStrips() {
        if (touch != null) return
        val metrics = windows.currentWindowMetrics
        val insets = metrics.windowInsets
        isFullScreen = metrics.isFullScreen
        isRisky = metrics.isRisky
        val keyboard = insets.getInsets(WindowInsets.Type.ime()).bottom
        hasKeyboard = keyboard > 0
        // A keyboard may have a row of its own where the hidden buttons were.
        if (keyboard == 0) {
            val type = WindowInsets.Type.tappableElement()
            buttons = insets.getInsets(type)
            hasButtons = insets.getInsetsIgnoringVisibility(type).withoutTop() != Insets.NONE
        }
        val surroundings =
            Surroundings(
                width = metrics.bounds.width(),
                height = metrics.bounds.height(),
                hasButtons = hasButtons,
                buttons = buttons,
                keyboard = keyboard,
                letters = letters
            )
        val isLocked = keyguard.isKeyguardLocked
        // The system tells of the unlocking up to two seconds late.
        if (isLocked && power.isInteractive) fitSoon(UNLOCKING)
        listen(isLocked)
        val isLockScreen = isLocked && (front == null || isCovered)
        val places =
            if (isLockScreen || !roles.isRoleHeld(RoleManager.ROLE_HOME)) {
                // Swipes unlock the phone there, and another home screen comes with its own gestures.
                emptyMap()
            } else {
                val density = resources.displayMetrics.density
                stripsIn(
                    surroundings,
                    sideWidth = (edgeWidth * density).toInt(),
                    bottomHeight = (BOTTOM_HEIGHT * density).toInt()
                )
                    // A pinned app can be left only by the gesture of the system.
                    .filterKeys { it != Edge.BOTTOM || !isPinned }
                    // Without buttons there has to be a way out of the app.
                    .filterKeys { front !in unwanted || (it == Edge.BOTTOM && !hasButtons) }
            }
        for ((edge, strip) in strips) place(strip, places[edge])
        val needsLine =
            if (isFullScreen) {
                SystemClock.elapsedRealtime() < lineUntil
            } else {
                showsLine && !hasButtons && !hasSystemLine(insets)
            }
        line?.isVisible = needsLine && Edge.BOTTOM in places
    }

    private fun hasSystemLine(insets: WindowInsets): Boolean {
        val bars = insets.getInsetsIgnoringVisibility(WindowInsets.Type.navigationBars())
        return bars.bottom > 0 && !isSystemLineHidden
    }

    private val isPinned
        get() = activities.lockTaskModeState != ActivityManager.LOCK_TASK_MODE_NONE

    /** The status bar counts as something to tap as well. */
    private fun Insets.withoutTop() = Insets.of(left, 0, right, bottom)

    private fun place(strip: View, rect: Rect?) {
        strip.visibility = if (rect == null) View.GONE else View.VISIBLE
        val params = strip.layoutParams as LayoutParams
        val place = rect ?: return
        val through = if (isGivingBack) LayoutParams.FLAG_NOT_TOUCHABLE else 0
        val flags = params.flags and LayoutParams.FLAG_NOT_TOUCHABLE.inv() or through
        val old = Rect(params.x, params.y, params.x + params.width, params.y + params.height)
        if (old == place && params.flags == flags) return
        params.x = place.left
        params.y = place.top
        params.width = place.width()
        params.height = place.height()
        params.flags = flags
        windows.updateViewLayout(strip, params)
    }

    // The edges of the screen are where they are in every language.
    @SuppressLint("RtlHardcoded")
    private fun stripParams() = overlayParams().apply {
        gravity = Gravity.TOP or Gravity.LEFT
        // Otherwise the places would count from the buttons when these are on the left.
        fitInsetsTypes = 0
        flags = flags or LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH
        width = 0
        height = 0
    }

    private companion object {
        const val NOTHING = 0
        const val OPENED = AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED

        /** The app that the lock screen belongs to. */
        const val SYSTEM = "com.android.systemui"

        /** In dp, like the distances below. */
        const val BOTTOM_HEIGHT = 16
        const val BACK_REACH = 16
        const val HOME_REACH = 36
        const val SWITCH_REACH = 48
        const val REGRET = 32
        const val STILL = 8

        /** The speed in a second from which a swipe goes home however short it is, as in Android. */
        const val FLICK = 500

        /** The speed in a second from which a pause is unlikely. The way home starts sooner. */
        const val FAST = 1000

        /** In milliseconds, like the rest. */
        const val HOLD = 150L
        const val OPENING = 100L
        const val APPEARING = 300L
        const val CONFIRMATION = 2000L
        const val KEYBOARD = 600L
        const val START = 2000L
        const val QUIET = 3000L

        /** A finger that has been still for this long isn't about to finish its swipe. */
        const val RESTING = 1000L
        const val UNLOCKING = 250L
        const val TAP = 50L
        const val STOP = 60L
        const val LONGEST = 2000L

        /** A busy phone may take this long to repeat a touch. */
        const val STALLED = 5000L

        /** How long the system takes to notice that the strips let touches through. */
        const val SETTLING = 50L
    }
}
