package io.github.monosans.grafema.gestures

import android.content.Context
import android.content.res.Configuration
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.os.Build
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.view.WindowManager.LayoutParams
import androidx.annotation.RequiresApi
import kotlin.math.roundToInt

/**
 * The line at the bottom of the screen, as Xiaomi phones have it with their own home screen. It lies
 * still over everything, half transparent. The system fits its color to what is under it. An overlay
 * can't, so the theme decides, and an outline helps where that is wrong.
 */
@RequiresApi(Build.VERSION_CODES.R)
internal class GestureLine(context: Context) : View(context) {
    private val density get() = resources.displayMetrics.density
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeCap = Paint.Cap.ROUND }

    init {
        visibility = GONE
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
    }

    val params =
        overlayParams().apply {
            flags = flags or LayoutParams.FLAG_NOT_TOUCHABLE
            fitInsetsTypes = 0
            gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
        }.also(::fit)

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        // The display size may have changed.
        fit(params)
        context.getSystemService(WindowManager::class.java).updateViewLayout(this, params)
        invalidate()
    }

    private fun fit(params: LayoutParams) {
        params.width = ((LENGTH + 2 * OUTLINE) * density).roundToInt()
        params.height = ((THICKNESS + 2 * OUTLINE) * density).roundToInt()
        params.y = ((BOTTOM - OUTLINE) * density).roundToInt()
    }

    override fun onDraw(canvas: Canvas) {
        val night = resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
        val isDark = night == Configuration.UI_MODE_NIGHT_YES
        drawLine(canvas, THICKNESS + 2 * OUTLINE, if (isDark) FAINT_BLACK else FAINT_WHITE)
        drawLine(canvas, THICKNESS, if (isDark) WHITE else BLACK)
    }

    private fun drawLine(canvas: Canvas, thickness: Float, color: Int) {
        val middle = height / 2f
        paint.color = color
        paint.strokeWidth = thickness * density
        canvas.drawLine(middle, middle, width - middle, middle, paint)
    }

    private companion object {
        /** In dp, like the other sizes here, measured on HyperOS 4. */
        const val LENGTH = 120f
        const val THICKNESS = 5f
        const val BOTTOM = 7.5f
        const val OUTLINE = 1f

        val WHITE = Color.argb(0x80, 255, 255, 255)
        val BLACK = Color.argb(0x80, 0, 0, 0)
        val FAINT_WHITE = Color.argb(0x66, 255, 255, 255)
        val FAINT_BLACK = Color.argb(0x33, 0, 0, 0)
    }
}
