package io.github.monosans.grafema.ui

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.tappableElement
import androidx.compose.foundation.layout.union
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import io.github.monosans.grafema.data.Place
import io.github.monosans.grafema.data.Preferences
import io.github.monosans.grafema.data.RailSide
import io.github.monosans.grafema.data.TABLET_WIDTH_DP
import io.github.monosans.grafema.data.isTablet

/**
 * Where everything on the home screen goes.
 *
 * @property top The place of the clock and the widgets.
 * @property apps The place of the apps.
 * @property isSideBySide Whether they share the width instead of standing one above the other.
 */
data class HomeLayout(val top: Place, val apps: Place, val isSideBySide: Boolean) {
    val appsComeFirst: Boolean get() = apps < top
}

@Composable
@ReadOnlyComposable
fun homeLayout(
    preferences: Preferences,
    isSideways: Boolean = isSideways(preferences)
): HomeLayout = homeLayout(
    preferences,
    homeWindow(preferences, isSideways),
    LocalConfiguration.current.isTablet
)

/** Phones hold their home screen still unless told otherwise, tablets always turn it. */
@Composable
@ReadOnlyComposable
fun turnsHome(preferences: Preferences): Boolean =
    preferences.rotate || LocalConfiguration.current.isTablet

/** The ways to hold the home screen, upright first. True is for sideways. */
@Composable
@ReadOnlyComposable
fun waysToHold(preferences: Preferences): List<Boolean> =
    if (turnsHome(preferences)) listOf(false, true) else listOf(false)

/** Whether the home screen is on its side now, see [Preferences.fitOn]. */
@Composable
@ReadOnlyComposable
fun isSideways(preferences: Preferences): Boolean = turnsHome(preferences) && isHeldSideways()

@Composable
@ReadOnlyComposable
fun isHeldSideways(): Boolean = LocalWindowInfo.current.containerDpSize.run { width > height }

/** The size of the home screen, held the way the device isn't as well. */
@Composable
@ReadOnlyComposable
fun homeWindow(preferences: Preferences, isSideways: Boolean = isSideways(preferences)): DpSize {
    val window = LocalWindowInfo.current.containerDpSize
    return if (isSideways == isHeldSideways()) {
        window
    } else {
        DpSize(window.height, window.width)
    }
}

/** How much of its width and height the system covers. */
@Composable
fun homeBars(isSideways: Boolean): DpSize = homeInsets(isSideways).total()

/**
 * What the home screen stays clear of when held that way. A cutout turns with the device, and so do
 * the buttons of a phone, while everything else keeps to the top and the bottom.
 */
@Composable
fun homeInsets(isSideways: Boolean): WindowInsets {
    if (isSideways == isHeldSideways()) return screenInsets
    val cutout = WindowInsets.displayCutout.total()
    val status = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val below = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    return if (isSideways) {
        val buttons = WindowInsets.tappableElement.asPaddingValues().calculateBottomPadding()
        val aside = if (LocalConfiguration.current.isTablet) 0.dp else buttons
        WindowInsets(cutout.height, status, aside, below - aside)
    } else {
        val aside = WindowInsets.navigationBars.total().width
        // The status bar is around the cutout.
        WindowInsets(cutout.height, maxOf(status, cutout.width), 0.dp, below + aside)
    }
}

@Composable
private fun WindowInsets.total(): DpSize = asPaddingValues().run {
    DpSize(
        calculateLeftPadding(LayoutDirection.Ltr) + calculateRightPadding(LayoutDirection.Ltr),
        calculateTopPadding() + calculateBottomPadding()
    )
}

/**
 * Follows what the user has chosen. Otherwise everything on a tablet stands away from the letters,
 * so that one hand picks a letter and the other opens an app, and widgets on a wide screen have the
 * apps next to them. On a wide screen different places are enough to put them side by side.
 */
fun homeLayout(preferences: Preferences, window: DpSize, isTablet: Boolean): HomeLayout {
    val isWide = window.width > window.height
    val isLow = window.height < TABLET_WIDTH_DP.dp
    val hasWidgets = preferences.homeWidgets.isNotEmpty()
    val isAtEnd = isTablet && preferences.sides == listOf(RailSide.START)
    val away = if (isAtEnd) Place.END else Place.START
    val opposite = if (isAtEnd) Place.START else Place.END
    val top = preferences.topPlace ?: away
    val apps =
        preferences.place ?: when {
            !isWide || !hasWidgets -> away
            top == opposite -> away
            else -> opposite
        }
    return HomeLayout(top, apps, isWide && (isLow || (hasWidgets && top != apps)))
}

/**
 * What the home screen stays clear of. The keyboard isn't among it: it only comes with the search,
 * and everything would move along with it on the way back.
 */
val screenInsets: WindowInsets
    @Composable get() =
        (LocalWindowInfo.current as? MiniatureWindow)?.insets
            ?: WindowInsets.systemBars.union(WindowInsets.displayCutout)

fun Place.toAlignment(): Alignment.Horizontal = when (this) {
    Place.START -> Alignment.Start
    Place.CENTER -> Alignment.CenterHorizontally
    Place.END -> Alignment.End
}
