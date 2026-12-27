package io.github.monosans.grafema.ui

import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.pager.PagerState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.unit.dp
import io.github.monosans.grafema.data.App
import io.github.monosans.grafema.data.RailSide
import io.github.monosans.grafema.data.WidgetView
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

/** @property isEditing Whether it opens with the choice of its apps. */
class OpenFolder(val key: String, val isEditing: Boolean = false)

/** @property end The openness of the list to go to, at first at the [speed] the finger had. */
class Settling(val end: Float, val speed: Float)

/** What is open on top of the home screen. */
@Stable
class HomeState {
    val list = LazyListState()

    var listOpen by mutableStateOf(false)
        private set

    /** How much of the list shows, from 0 to 1. The home screen makes way for it. */
    var openness by mutableFloatStateOf(0f)
        private set

    /** Whether a finger takes the list along. */
    var isPulled by mutableStateOf(false)
        private set

    /** Whether there is more to see than one of the two screens. */
    val isBetween get() = isPulled || (openness > 0f && openness < 1f)

    /** Where the list goes by itself. */
    var settling by mutableStateOf<Settling?>(null)
        private set

    /** Whether the screens move as they do under a finger. Otherwise they only fade. */
    private var slides by mutableStateOf(false)

    /** The side of the letters that were touched last. The list goes by their alphabet. */
    var side by mutableStateOf(RailSide.END)
        private set

    val hold = RailHold()

    /** Whether a finger is on the letters. */
    val picking get() = hold.side != null

    /** Where a finger last touched the screen. */
    var touch: Offset? = null

    /** The section the list is on its way to. */
    var target by mutableStateOf<Int?>(null)
        private set

    /**
     * Null while the list shows letters, the text so far while it shows search results. These stay
     * until the list is out of sight.
     */
    var query by mutableStateOf<String?>(null)

    /** Whether the way back from the search leads to the list. */
    private var isSearchOverList = false

    /** Whether the menu of the home screen is open. */
    var menuOpen by mutableStateOf(false)

    /** How often the user went back to the start of the home screen from another part of it. */
    var homePresses by mutableIntStateOf(0)
        private set

    /** Whether there are widgets on the page beside the home screen. */
    var hasAside by mutableStateOf(false)

    /** The home screen and the page beside it. That one is there until it is out of sight. */
    val pager: PagerState = PagerState { if (hasAside || isLeavingAside) 2 else 1 }

    private val isLeavingAside get() = isAside || pager.isScrollInProgress

    /** Whether the user has turned to the page beside the home screen. */
    val isAside get() = pager.currentPage > 0

    val asideScroll = ScrollState(0)

    /** The key of the app on the home screen that is being moved. */
    var moving by mutableStateOf<String?>(null)

    /** The app whose menu is open. */
    var menuApp by mutableStateOf<App?>(null)

    /** The folder that is open. */
    var folder by mutableStateOf<OpenFolder?>(null)

    /** The number of the widget whose menu is open. */
    var menuWidget by mutableStateOf<Int?>(null)
        private set

    /** Whether the user is choosing the size of that widget instead. */
    var isResizing by mutableStateOf(false)

    /** The number of the widget that has just changed places, to be followed there. */
    var movedWidget by mutableStateOf<Int?>(null)

    /** Where the widget is whose menu is open. */
    var widgetBounds by mutableStateOf<Rect?>(null)

    /** How high a widget can be before the apps have too little space left. */
    var widgetRoom by mutableStateOf(0.dp)

    /** How the widgets on the home screen stand. */
    var widgetPages by mutableStateOf<WidgetPlaces>(emptyList())

    /** As much as fits on the screen beside the home screen. */
    var asideRoom by mutableStateOf(0.dp)

    /** How the widgets there stand, in columns instead of pages. */
    var asideColumns by mutableStateOf<WidgetPlaces>(emptyList())

    /** Whether the private space is open. */
    var privateSpaceOpen by mutableStateOf(false)

    /** What the home screen says about the gestures. It has to stay while the list covers it. */
    var gesturesNotice by mutableStateOf<Int?>(null)

    /** What the introduction shows, or null when it is over. */
    var tourStep by mutableStateOf<TourStep?>(null)

    /** Kept while the list covers them: making a widget anew takes time and shows. */
    val widgetViews = mutableMapOf<Int, WidgetView>()

    /** The page of widgets the user has turned to. */
    var widgetPage = 0

    private var velocity = 0f

    /** The only section to show on the way to a far one. The others would just flash by. */
    private var destination by mutableStateOf<Int?>(null)

    /**
     * Opens the list of [side] at [section]. A list that is already open glides there.
     *
     * @param isShared Whether the other side has the same list.
     */
    fun openList(section: Int, layout: ListLayout, side: RailSide, isShared: Boolean = false) {
        if (listOpen && query == null && (isShared || side == this.side)) {
            this.side = side
            target = section
        } else {
            prepareList(section, layout, side)
            showList()
        }
    }

    private fun prepareList(section: Int, layout: ListLayout, side: RailSide) {
        this.side = side
        query = null
        target = null
        velocity = 0f
        destination = null
        jump(section, layout, 0f)
    }

    /** Has the list follow a finger, on its way to open at the first letter or to close. */
    fun startPull(layout: ListLayout, side: RailSide) {
        if (isPulled) return
        if (!isBetween) {
            if (!listOpen) prepareList(0, layout, side)
            slides = true
        }
        settling = null
        isPulled = true
    }

    fun pull(share: Float) {
        openness = (openness + share).coerceIn(0f, 1f)
    }

    /** Takes the list the rest of the way, going on at [speed]. */
    fun endPull(opens: Boolean, speed: Float) {
        if (opens) showList(speed) else goHome(speed = speed)
    }

    /** Takes the list to where [settling] says. */
    suspend fun settle() {
        val way = settling ?: return
        animate(openness, way.end, way.speed, spring(stiffness = STIFFNESS)) { value, _ ->
            openness = value.coerceIn(0f, 1f)
        }
        if (way.end == 0f) query = null
    }

    /** How far the screen that is at its place at an openness of [rest] is from there. */
    fun shiftFrom(rest: Float): Float = if (slides) rest - openness else 0f

    /**
     * Takes the list to [target]. When the target changes on the way, the next call picks up the
     * speed of this one, so a finger sliding along the letters gives one smooth movement.
     */
    suspend fun glide(layout: ListLayout) {
        val section = target ?: return
        val end = layout.scrollOf(section)
        val current = scroll(layout)
        val nearby = layout.scrollOf(section - 1)..layout.scrollOf(section + 1)
        destination = section.takeUnless { current in nearby }
        // Far sections go by too fast to see. The way starts one screen before the target or, while
        // a finger keeps the other sections hidden, halfway from the one next to it.
        var position =
            when {
                !picking -> current.coerceIn(end - layout.height, end + layout.height)
                current in nearby -> current
                else -> (current.coerceIn(nearby) + end) / 2
            }
        if (position != current) jump(section, layout, position - end)
        try {
            list.scroll {
                animate(position, end, velocity, spring(stiffness = STIFFNESS)) { value, speed ->
                    velocity = speed
                    position += scrollBy(value - position)
                }
            }
        } catch (_: CancellationException) {
            // Either the target has changed or the user has started to scroll the list.
            currentCoroutineContext().ensureActive()
        }
        velocity = 0f
        target = null
    }

    fun sectionInSight(layout: ListLayout): Int = target ?: layout.sectionAt(scroll(layout))

    fun openWidgetMenu(id: Int) {
        widgetBounds = null
        isResizing = false
        movedWidget = null
        menuWidget = id
    }

    fun closeWidgetMenu() {
        menuWidget = null
    }

    fun openSearch() {
        isSearchOverList = listOpen
        query = ""
        showList()
    }

    private fun showList(speed: Float = 0f) {
        if (!isBetween) slides = false
        isPulled = false
        settling = Settling(1f, speed)
        listOpen = true
    }

    /** @param animated Nobody has to see the list go when another app was in front. */
    fun goHome(animated: Boolean = true, speed: Float = 0f) {
        if (!isBetween) slides = false
        isPulled = false
        settling = Settling(0f, speed)
        if (!animated) {
            openness = 0f
            query = null
        }
        menuOpen = false
        moving = null
        menuApp = null
        folder = null
        closeWidgetMenu()
        movedWidget = null
        privateSpaceOpen = false
        target = null
        listOpen = false
    }

    /** What the home button does. */
    fun startOver(animated: Boolean) {
        // Nobody sees the page turn behind the list or another app.
        if (!animated || openness > 0f) pager.requestScrollToPage(0)
        goHome(animated)
        if (animated) homePresses++
    }

    fun goBack() {
        when {
            query != null && isSearchOverList -> query = null
            isAside && !listOpen -> homePresses++
            else -> goHome()
        }
    }

    /** How much of [section] shows while a finger picks a letter: all of it once it gets there. */
    fun visibilityOf(section: Int, layout: ListLayout): Float {
        if (section != (destination ?: section)) return 0f
        return 1f - abs(layout.positionAt(scroll(layout)) - section).coerceAtMost(1f)
    }

    private fun scroll(layout: ListLayout): Float =
        layout.scrollAt(list.firstVisibleItemIndex, list.firstVisibleItemScrollOffset)

    private fun jump(section: Int, layout: ListLayout, distance: Float) = list.requestScrollToItem(
        layout.firstRowOf(section),
        (layout.offsetOf(section) + distance).roundToInt()
    )

    private companion object {
        /** Quick enough to keep up with a finger, slow enough to see where the list goes. */
        const val STIFFNESS = 700f
    }
}
