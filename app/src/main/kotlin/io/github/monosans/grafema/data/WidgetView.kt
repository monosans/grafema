package io.github.monosans.grafema.data

import android.appwidget.AppWidgetHostView
import android.content.Context
import android.os.Build
import android.os.Bundle
import android.util.SizeF
import android.view.GestureDetector
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.AbsListView
import android.widget.FrameLayout
import androidx.core.view.ViewCompat
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat.AccessibilityActionCompat
import androidx.core.view.children
import androidx.core.view.descendants
import kotlin.math.roundToInt

/** A widget that can also be held to open its menu. */
class WidgetView(context: Context) : AppWidgetHostView(context) {
    var onHold: () -> Unit = {}

    private var held = false
    private val detector =
        GestureDetector(
            context,
            object : GestureDetector.SimpleOnGestureListener() {
                override fun onLongPress(event: MotionEvent) {
                    held = true
                    // Moving on with the finger must not pull the list or turn the page.
                    parent.requestDisallowInterceptTouchEvent(true)
                    performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                    // Otherwise lifting the finger would click whatever is under it.
                    val cancel =
                        MotionEvent.obtain(event).apply { action = MotionEvent.ACTION_CANCEL }
                    super@WidgetView.dispatchTouchEvent(cancel)
                    cancel.recycle()
                    onHold()
                }
            }
        )

    private val report = Runnable(::reportSize)

    init {
        // For those who can't hold it.
        isLongClickable = true
        ViewCompat.replaceAccessibilityAction(
            this,
            AccessibilityActionCompat.ACTION_LONG_CLICK,
            null
        ) { _, _ ->
            onHold()
            true
        }
    }

    /** Hands on what a list in the widget has no use for, so that it doesn't stop the page. */
    override fun onViewAdded(child: View) {
        super.onViewAdded(child)
        val views = sequenceOf(child) + (child as? ViewGroup)?.descendants.orEmpty()
        views.filterIsInstance<AbsListView>().forEach { it.isNestedScrollingEnabled = true }
    }

    override fun onSizeChanged(width: Int, height: Int, oldWidth: Int, oldHeight: Int) {
        super.onSizeChanged(width, height, oldWidth, oldHeight)
        removeCallbacks(report)
        // While the user drags the height, its app would be called with every step.
        if (oldHeight == 0) reportSize() else postDelayed(report, REPORT_MILLIS)
    }

    /** Lets the app of the widget choose what to show in this much space. */
    private fun reportSize() {
        val density = resources.displayMetrics.density
        val size = SizeF(width / density, height / density)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            updateAppWidgetSize(Bundle(), listOf(size))
        } else {
            val (inWidth, inHeight) = size.width.toInt() to size.height.toInt()
            @Suppress("DEPRECATION")
            updateAppWidgetSize(null, inWidth, inHeight, inWidth, inHeight)
        }
    }

    override fun dispatchTouchEvent(event: MotionEvent): Boolean {
        if (event.actionMasked == MotionEvent.ACTION_DOWN) held = false
        detector.onTouchEvent(event)
        if (!held) super.dispatchTouchEvent(event)
        return true
    }

    private companion object {
        const val REPORT_MILLIS = 200L
    }
}

/** Shows the widget in it as a whole: where there is too little height, everything gets smaller. */
class WidgetFrame(context: Context) : FrameLayout(context) {
    /** The height the widget needs, in pixels. */
    var least = 0
        set(value) {
            if (field == value) return
            field = value
            requestLayout()
        }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val width = MeasureSpec.getSize(widthMeasureSpec)
        val height = MeasureSpec.getSize(heightMeasureSpec)
        val scale = if (height < least) maxOf(height / least.toFloat(), SMALLEST) else 1f
        for (widget in children) {
            widget.pivotX = 0f
            widget.pivotY = 0f
            widget.scaleX = scale
            widget.scaleY = scale
            widget.measure(
                MeasureSpec.makeMeasureSpec((width / scale).roundToInt(), MeasureSpec.EXACTLY),
                MeasureSpec.makeMeasureSpec(maxOf(height, least), MeasureSpec.EXACTLY)
            )
        }
        setMeasuredDimension(width, height)
    }

    /** Always from the left, which the scale goes by. */
    override fun onLayout(changed: Boolean, left: Int, top: Int, right: Int, bottom: Int) {
        for (widget in children) widget.layout(0, 0, widget.measuredWidth, widget.measuredHeight)
    }

    private companion object {
        /** Any smaller, and nothing in it could be read. */
        const val SMALLEST = 0.25f
    }
}
