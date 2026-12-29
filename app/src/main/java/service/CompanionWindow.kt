package com.example.virtualcompanion.service

import android.content.Context
import android.graphics.PixelFormat
import android.view.Gravity
import android.view.TextureView
import android.view.View
import android.view.WindowManager
import com.example.virtualcompanion.renderer.FilamentRenderer

/** Log name of the companion parts that belong to the service. */
internal const val LOG_TAG = "CompanionService"

/** Height of the character in dp as the user chose it by pinching, and the window size that belongs to it. */
internal class CompanionSize(context: Context) {
    companion object {
        /** Window size for one dp of character size. The renderer's camera must know the height ratio. */
        const val WIDTH_RATIO = 1.0f
        const val HEIGHT_RATIO = 0.92f

        private const val KEY_SIZE_DP = "companion_size_dp"
        private const val DEFAULT_SIZE_DP = 220f
        private const val MIN_SIZE_DP = 100f
        private const val MAX_SIZE_DP = 360f
    }

    private val density = context.resources.displayMetrics.density
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private var sizeDp = prefs.getFloat(KEY_SIZE_DP, DEFAULT_SIZE_DP).coerceIn(MIN_SIZE_DP, MAX_SIZE_DP)

    val widthPx: Int
        get() = (sizeDp * density * WIDTH_RATIO).toInt().coerceAtLeast(1)
    val heightPx: Int
        get() = (sizeDp * density * HEIGHT_RATIO).toInt().coerceAtLeast(1)

    /** Returns false if the size was already at its limit. */
    fun scaleBy(factor: Float): Boolean {
        val newSizeDp = (sizeDp * factor).coerceIn(MIN_SIZE_DP, MAX_SIZE_DP)
        if (newSizeDp == sizeDp) return false
        sizeDp = newSizeDp
        return true
    }

    fun save() = prefs.edit().putFloat(KEY_SIZE_DP, sizeDp).apply()
}

/** The floating window of the character together with its 3D picture. All parts of the companion share it. */
internal class CompanionWindow(
    val context: Context,
    val wm: WindowManager,
    val model: CompanionModel,
    val view: TextureView,
    val params: WindowManager.LayoutParams,
    val renderer: FilamentRenderer
) {
    companion object {
        private const val FADE_IN_MS = 220L

        fun createParams(size: CompanionSize) = WindowManager.LayoutParams(
            size.widthPx,
            size.heightPx,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                    WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            alpha = 1.0f
        }
    }

    private var isAdded = false

    /** False while the user may not see the character, for example on the lock screen. */
    var isVisible = false
        private set

    /** True while a finger is on the character. */
    var isTouched = false

    val density: Float
        get() = context.resources.displayMetrics.density

    fun bounds(): MovementBounds = ScreenSize.of(wm).boundsFor(model, params.width, params.height, density)

    /** Gives the window to Android, still hidden. */
    fun add() {
        view.visibility = View.GONE
        wm.addView(view, params)
        isAdded = true
    }

    fun show() {
        isVisible = true
        view.alpha = 0f
        view.visibility = View.VISIBLE
        view.animate().alpha(1f).setDuration(FADE_IN_MS)
    }

    /** Hidden at once. Android then treats the window as if it was not there, also for touches. */
    fun hide() {
        isVisible = false
        view.animate().cancel()
        view.visibility = View.GONE
    }

    /** Brings a new position or size from [params] to the screen. */
    fun update() = wm.updateViewLayout(view, params)

    fun remove() {
        if (!isAdded) return
        isAdded = false
        isVisible = false
        view.animate().cancel()
        wm.removeView(view)
    }
}
