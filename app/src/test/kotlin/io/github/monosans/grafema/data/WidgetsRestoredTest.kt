package io.github.monosans.grafema.data

import android.appwidget.AppWidgetManager
import android.content.Intent
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class WidgetsRestoredTest {
    private val context = RuntimeEnvironment.getApplication()

    @Test
    fun `widgets keep their order and height under new numbers`() {
        runBlocking {
            context.preferences.updateData {
                Preferences(widgets = listOf(Widget(5, 102), Widget(6, 220), Widget(7, 338)))
            }
        }
        val intent =
            Intent(AppWidgetManager.ACTION_APPWIDGET_HOST_RESTORED)
                .putExtra(AppWidgetManager.EXTRA_HOST_ID, Widgets.HOST_ID)
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_OLD_IDS, intArrayOf(5, 6))
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, intArrayOf(6, 7))
        WidgetsRestored().onReceive(context, intent)

        val widgets = runBlocking { context.preferences.data.first().widgets }
        assertEquals(listOf(Widget(6, 102), Widget(7, 220)), widgets)
    }
}
