package com.example.virtualcompanion.service

import android.content.Context
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.util.Log
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.ImageView
import kotlin.math.sin

/** The chosen food on its way from the bubble to the hands: a small window of its own that no touch can hit. */
class MonkeyFoodFlight(private val context: Context, private val windowManager: WindowManager) {
    private val density = context.resources.displayMetrics.density
    private var view: ImageView? = null
    private var params: WindowManager.LayoutParams? = null
    private var startX = 0f
    private var startY = 0f
    private var startSize = 0f
    private var side = 0
    private var waited = 0f

    val isFlying: Boolean
        get() = view != null

    fun begin(picture: Bitmap, x: Float, y: Float, size: Float, endSize: Float) {
        remove()
        startX = x
        startY = y
        startSize = size
        waited = 0f
        // large enough for the turned picture at both ends
        side = (maxOf(size, endSize) * 1.5f).toInt()
        val p = WindowManager.LayoutParams(
            side, side,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                    WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            this.x = (x - side / 2f).toInt()
            this.y = (y - side / 2f).toInt()
            title = "Monkey food"
        }
        val v = ImageView(context).apply {
            setImageBitmap(picture)
            scaleType = ImageView.ScaleType.FIT_CENTER
        }
        try {
            windowManager.addView(v, p)
            view = v
            params = p
            show(x, y, size, 0f)
        } catch (e: Exception) {
            Log.e("MonkeyFoodFlight", "Failed to show the food", e)
        }
    }

    /** The monkey is not ready yet: the food hovers where it was. */
    fun hover(dt: Float) {
        waited += dt
        show(startX, startY - 5f * density * sin(waited * 4f), startSize, 6f * sin(waited * 3f))
    }

    /** [u] runs from 0 to 1 at the catch at [endX], [endY]. */
    fun fly(u: Float, endX: Float, endY: Float, endSize: Float, endTurn: Float) {
        val t = u.coerceIn(0f, 1f)
        val s = t * t * (3f - 2f * t)
        val height = 70f * density
        val hover = if (waited > 0f) -5f * density * sin(waited * 4f) * (1f - s) else 0f
        show(
            startX + (endX - startX) * t,
            startY + (endY - startY) * t - 4f * height * t * (1f - t) + hover,
            startSize + (endSize - startSize) * s,
            (endTurn + 360f) * s
        )
    }

    private fun show(x: Float, y: Float, size: Float, turn: Float) {
        val v = view ?: return
        val p = params ?: return
        // the picture fills the width of its square window at a scale of 1
        val fill = side * 304f / 330f
        v.scaleX = size / fill
        v.scaleY = size / fill
        v.rotation = turn
        p.x = Math.round(x - side / 2f)
        p.y = Math.round(y - side / 2f)
        try {
            windowManager.updateViewLayout(v, p)
        } catch (_: Exception) {
        }
    }

    fun setVisible(isVisible: Boolean) {
        view?.visibility = if (isVisible) View.VISIBLE else View.GONE
    }

    fun remove() {
        view?.let {
            try {
                windowManager.removeView(it)
            } catch (_: Exception) {
            }
        }
        view = null
        params = null
    }
}
