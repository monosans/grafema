package io.github.monosans.grafema.data

import android.content.res.Configuration

/** Whether there is as much space as on a tablet, however it is held. An open foldable counts. */
val Configuration.isTablet: Boolean get() = smallestScreenWidthDp >= TABLET_WIDTH_DP

const val TABLET_WIDTH_DP = 600
