package io.github.monosans.grafema.demo

import android.app.Activity
import android.app.WallpaperManager
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import android.os.Bundle
import androidx.core.graphics.applyCanvas
import androidx.core.graphics.createBitmap

/** An empty screen behind every demo app. Started with [WALLPAPER], it sets the demo wallpaper. */
class DemoActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (intent.getBooleanExtra(WALLPAPER, false)) {
            WallpaperManager.getInstance(this).setBitmap(drawWallpaper())
            finish()
        }
    }

    private fun drawWallpaper() = createBitmap(SIZE, SIZE).applyCanvas {
        val side = SIZE.toFloat()
        val sky =
            LinearGradient(
                0f,
                0f,
                0f,
                side,
                intArrayOf(
                    0xFF16213E.toInt(),
                    0xFF3A3A6A.toInt(),
                    0xFFB5566B.toInt(),
                    0xFFF0A06A.toInt()
                ),
                floatArrayOf(0f, 0.45f, 0.8f, 1f),
                Shader.TileMode.CLAMP
            )
        drawPaint(Paint().apply { shader = sky })
        val glow =
            RadialGradient(
                side * 0.62f,
                side * 0.86f,
                side * 0.45f,
                0x66FFD9A0,
                Color.TRANSPARENT,
                Shader.TileMode.CLAMP
            )
        drawPaint(Paint().apply { shader = glow })
    }

    private companion object {
        const val WALLPAPER = "wallpaper"
        const val SIZE = 2400
    }
}
