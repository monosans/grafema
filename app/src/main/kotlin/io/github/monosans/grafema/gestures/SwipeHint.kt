package io.github.monosans.grafema.gestures

import android.animation.Animator
import android.animation.ObjectAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.os.Build
import android.util.FloatProperty
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.view.WindowManager.LayoutParams
import androidx.core.graphics.ColorUtils
import kotlin.math.exp

/**
 * Follows the finger during a swipe from a side: a black wave with an arrow, as Xiaomi phones have it
 * with their own home screen.
 */
internal class SwipeHint(context: Context) : View(context) {
    private val density get() = resources.displayMetrics.density
    private val paint =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
    private val path = Path()
    private var touch: EdgeTouch? = null
    private var isLeaving = false

    /** 0 without the arrow, 1 with it, which means that letting go counts. */
    private var arrow = 0f

    /** From 1 to 0 while the wave goes back into the edge. */
    private var rest = 1f
    private var isFar = false
    private var arrowAnimator: Animator? = null
    private var restAnimator: Animator? = null

    init {
        visibility = GONE
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
    }

    val params =
        overlayParams().apply {
            flags = flags or LayoutParams.FLAG_NOT_TOUCHABLE
            width = 0
            height = 0
        }

    // The edges of the screen are where they are in every language.
    @SuppressLint("RtlHardcoded")
    fun show(touch: EdgeTouch, windows: WindowManager) {
        if (this.touch !== touch || isLeaving) {
            this.touch = touch
            isLeaving = false
            arrowAnimator?.cancel()
            restAnimator?.cancel()
            arrow = 0f
            rest = 1f
            isFar = false
            val side = if (touch.edge == Edge.LEFT) Gravity.LEFT else Gravity.RIGHT
            params.gravity = Gravity.TOP or side
            params.width = (WAVE_WIDTH + OUTLINE).px.toInt()
            params.height = WAVE_LENGTH.px.toInt()
            params.y = touch.startY.toInt() - params.height / 2
            visibility = VISIBLE
            windows.updateViewLayout(this, params)
        }
        if (touch.isFar != isFar) {
            isFar = touch.isFar
            arrowAnimator?.cancel()
            arrowAnimator =
                ObjectAnimator.ofFloat(this, ARROW, if (isFar) 1f else 0f).apply {
                    duration = if (isFar) ARROW_IN else ARROW_OUT
                    start()
                }
        }
        invalidate()
    }

    /** Goes away after [delay] milliseconds. */
    fun hide(delay: Long = 0) {
        if (touch == null || isLeaving) return
        isLeaving = true
        restAnimator =
            ObjectAnimator.ofFloat(this, REST, 0f).apply {
                startDelay = delay
                duration = COLLAPSE
                start()
            }
    }

    /** The further the finger goes, the less the wave follows. */
    override fun onDraw(canvas: Canvas) {
        val touch = touch ?: return
        val crest = rest * WAVE_WIDTH.px * (1 - exp(-touch.distance / SOFTNESS.px))
        val middle = height / 2f
        val isLeft = touch.edge == Edge.LEFT
        val side = if (isLeft) 0f else width.toFloat()
        val inward = if (isLeft) 1 else -1
        val top = side + inward * crest
        path.rewind()
        path.moveTo(side, 0f)
        path.cubicTo(side, middle * 0.5f, top, middle * 0.6f, top, middle)
        path.cubicTo(top, middle * 1.4f, side, middle * 1.5f, side, height.toFloat())
        paint.style = Paint.Style.FILL
        paint.color = Color.BLACK
        canvas.drawPath(path, paint)
        // Otherwise it would be lost on a black screen.
        paint.style = Paint.Style.STROKE
        paint.color = ColorUtils.setAlphaComponent(Color.WHITE, EDGE)
        paint.strokeWidth = OUTLINE.px
        canvas.drawPath(path, paint)
        if (arrow == 0f) return

        val x = (side + top) / 2
        val halfWidth = ARROW_WIDTH.px / 2 * if (layoutDirection == LAYOUT_DIRECTION_RTL) -1 else 1
        val halfHeight = ARROW_HEIGHT.px / 2
        path.rewind()
        path.moveTo(x + halfWidth, middle - halfHeight)
        path.lineTo(x - halfWidth, middle)
        path.lineTo(x + halfWidth, middle + halfHeight)
        paint.color = ColorUtils.setAlphaComponent(Color.WHITE, (255 * arrow * rest).toInt())
        paint.strokeWidth = ARROW_THICKNESS.px
        canvas.drawPath(path, paint)
    }

    private val Int.px get() = this * density

    private companion object {
        /** In dp, like the other sizes here. */
        const val WAVE_WIDTH = 28
        const val WAVE_LENGTH = 240
        const val SOFTNESS = 14
        const val OUTLINE = 1
        const val ARROW_WIDTH = 6
        const val ARROW_HEIGHT = 12
        const val ARROW_THICKNESS = 2

        /** In milliseconds, like the rest. */
        const val ARROW_IN = 100L
        const val ARROW_OUT = 50L
        const val COLLAPSE = 120L

        const val EDGE = 0x2E

        val ARROW =
            object : FloatProperty<SwipeHint>("arrow") {
                override fun get(hint: SwipeHint) = hint.arrow

                override fun setValue(hint: SwipeHint, value: Float) {
                    hint.arrow = value
                    hint.invalidate()
                }
            }
        val REST =
            object : FloatProperty<SwipeHint>("rest") {
                override fun get(hint: SwipeHint) = hint.rest

                override fun setValue(hint: SwipeHint, value: Float) {
                    hint.rest = value
                    if (value == 0f) hint.visibility = GONE
                    hint.invalidate()
                }
            }
    }
}

/** For a window that lies over all apps and lets everything but its own touches through. */
internal fun overlayParams() = LayoutParams(
    LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
    LayoutParams.FLAG_NOT_FOCUSABLE or
        LayoutParams.FLAG_NOT_TOUCH_MODAL or
        LayoutParams.FLAG_LAYOUT_IN_SCREEN or
        LayoutParams.FLAG_LAYOUT_NO_LIMITS,
    PixelFormat.TRANSLUCENT
).apply {
    // Otherwise the window glides to each new place, and touches there miss it meanwhile.
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
        setCanPlayMoveAnimation(false)
    }
}
