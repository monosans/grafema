package io.github.monosans.grafema.ui

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import io.github.monosans.grafema.data.HomePlace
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
data class HomeLayout(val top: HomePlace, val apps: HomePlace, val isSideBySide: Boolean) {
    val appsComeFirst: Boolean get() = apps < top
}

@Composable
@ReadOnlyComposable
fun homeLayout(preferences: Preferences): HomeLayout = homeLayout(
    preferences,
    LocalWindowInfo.current.containerDpSize,
    LocalConfiguration.current.isTablet
)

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
    val away = if (isAtEnd) HomePlace.END else HomePlace.START
    val opposite = if (isAtEnd) HomePlace.START else HomePlace.END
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
    @Composable get() = WindowInsets.systemBars.union(WindowInsets.displayCutout)

fun HomePlace.toAlignment(): Alignment.Horizontal = when (this) {
    HomePlace.START -> Alignment.Start
    HomePlace.CENTER -> Alignment.CenterHorizontally
    HomePlace.END -> Alignment.End
}
