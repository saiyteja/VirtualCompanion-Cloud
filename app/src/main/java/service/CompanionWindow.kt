package com.example.virtualcompanion.service

import android.content.Context
import android.graphics.PixelFormat
import android.view.TextureView
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import com.example.virtualcompanion.renderer.FilamentRenderer
import kotlin.math.ceil
import kotlin.math.floor

/** Log name of the companion parts that belong to the service. */
internal const val LOG_TAG = "CompanionService"

/** The sizes the user can choose on the settings page; by pinching every size between is possible too. */
enum class CompanionSizeChoice(val dp: Float) { SMALL(150f), NORMAL(220f), LARGE(300f) }

/** Height of the character in dp as the user chose it by pinching, and the window size that belongs to it. */
internal class CompanionSize(context: Context) {
    companion object {
        /** Window size for one dp of character size. The renderer's camera must know the height ratio. */
        const val WIDTH_RATIO = 1.0f
        const val HEIGHT_RATIO = 0.92f

        private const val MIN_SIZE_DP = 100f
        private const val MAX_SIZE_DP = 360f
    }

    private val density = context.resources.displayMetrics.density
    private val settings = CompanionSettings(context)

    private var sizeDp = saved()

    private fun saved() = settings.sizeDp.coerceIn(MIN_SIZE_DP, MAX_SIZE_DP)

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

    fun save() {
        settings.sizeDp = sizeDp
    }

    /** The user may have chosen another size on the settings page. Returns false if nothing has changed. */
    fun load(): Boolean {
        val newSizeDp = saved()
        if (newSizeDp == sizeDp) return false
        sizeDp = newSizeDp
        return true
    }
}

/** The part of the character's window that is really needed, as shares of it. The bottom always is. */
data class WindowCut(val left: Float, val right: Float, val top: Float) {
    companion object {
        val WHOLE = WindowCut(0f, 1f, 0f)
    }

    /** Large enough for both. */
    operator fun plus(other: WindowCut) = WindowCut(minOf(left, other.left), maxOf(right, other.right), minOf(top, other.top))
}

/**
 * The floating window of the character together with its 3D picture. All parts of the companion share it.
 *
 * [params] is the place of the whole picture. Android keeps every touch away from the app below that hits the window, also
 * beside the body. So the real window is only [cut] out of it, and the picture inside is moved so that it stays in its place.
 */
internal class CompanionWindow(
    val context: Context,
    val wm: WindowManager,
    val model: CompanionModel,
    val picture: TextureView,
    val params: WindowManager.LayoutParams,
    val renderer: FilamentRenderer
) {
    companion object {
        private const val FADE_IN_MS = 220L

        /** Since Android 12 touches only reach another app through a window that covers it no more than 80 %. */
        private const val LET_THROUGH_OPACITY = 0.78f
        private const val FADE_STEP = 0.02f

        fun createParams(size: CompanionSize) = WindowManager.LayoutParams(
            size.widthPx,
            size.heightPx,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                    WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            fromScreenCorner()
            alpha = 1.0f
        }
    }

    /** The real window. It must not be moved directly, but with [params] and [update]. */
    val view: View = FrameLayout(context).apply { addView(picture, params.width, params.height) }
    private val real = WindowManager.LayoutParams().apply { copyFrom(params) }

    private var shiftX = 0
    private var shiftY = 0

    var cut = WindowCut.WHOLE

    /** Lets all touches through to the app below. Android wants the window to be slightly transparent for that. */
    var isTouchable = true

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
        fit()
        wm.addView(view, real)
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

    /** Brings a new position or size from [params], a new [cut] and [isTouchable] to the screen. */
    fun update() {
        if (fit() && isAdded) wm.updateViewLayout(view, real)
    }

    /** Returns false if the real window is already as it should be. */
    private fun fit(): Boolean {
        val left = floor(cut.left * params.width).toInt()
        val right = ceil(cut.right * params.width).toInt()
        val top = floor(cut.top * params.height).toInt()
        val inside = picture.layoutParams
        if (inside.width != params.width || inside.height != params.height) {
            inside.width = params.width
            inside.height = params.height
            picture.layoutParams = inside
        }
        // only if it changes, because the older characters move the picture too
        if (left != shiftX || top != shiftY) {
            shiftX = left
            shiftY = top
            picture.translationX = -left.toFloat()
            picture.translationY = -top.toFloat()
        }
        val old = WindowManager.LayoutParams().apply { copyFrom(real) }
        real.x = params.x + left
        real.y = params.y + top
        real.width = right - left
        real.height = params.height - top
        // softly, a little with every picture
        real.alpha = if (isTouchable) minOf(params.alpha, real.alpha + FADE_STEP) else maxOf(LET_THROUGH_OPACITY, real.alpha - FADE_STEP)
        val through = WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
        real.flags = if (isTouchable) real.flags and through.inv() else real.flags or through
        return old.copyFrom(real) != 0
    }

    fun remove() {
        if (!isAdded) return
        isAdded = false
        isVisible = false
        view.animate().cancel()
        wm.removeView(view)
    }
}
