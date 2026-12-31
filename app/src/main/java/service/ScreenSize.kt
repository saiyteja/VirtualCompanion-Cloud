package com.example.virtualcompanion.service

import android.os.Build
import android.util.DisplayMetrics
import android.view.Gravity
import android.view.WindowInsets
import android.view.WindowManager

/**
 * Lets x and y of a floating window count from the upper left corner of the screen, like [ScreenSize] does. Without this
 * Android counts from below the status bar and the camera, and the character would stand too low by their height.
 */
internal fun WindowManager.LayoutParams.fromScreenCorner() = apply {
    gravity = Gravity.TOP or Gravity.START
    flags = flags or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        fitInsetsTypes = 0
        layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
    } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
    }
}

/**
 * Size of the screen and the height of the system bars, in pixels. Before Android 11 the bars are not known (0). The
 * characters stand on the lower edge of the screen, or [floorInset] above it if there is a bar with buttons; the thin line
 * for gestures does not count.
 */
data class ScreenSize(
    val width: Int, val height: Int, val topInset: Int, val bottomInset: Int, val floorInset: Int = bottomInset
) {

    companion object {
        fun of(wm: WindowManager): ScreenSize {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val metrics = wm.currentWindowMetrics
                val insets = metrics.windowInsets
                    .getInsetsIgnoringVisibility(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
                val buttons = metrics.windowInsets
                    .getInsetsIgnoringVisibility(WindowInsets.Type.tappableElement() or WindowInsets.Type.displayCutout())
                return ScreenSize(
                    metrics.bounds.width(), metrics.bounds.height(), insets.top, insets.bottom,
                    floorInset = minOf(buttons.bottom, insets.bottom)
                )
            }
            @Suppress("DEPRECATION")
            val dm = DisplayMetrics().also { wm.defaultDisplay.getMetrics(it) }
            return ScreenSize(dm.widthPixels, dm.heightPixels, 0, 0)
        }
    }

    /**
     * The places a character window of this size may take, so that the body itself meets the sides of the screen, the
     * status bar and the floor.
     */
    fun boundsFor(model: CompanionModel, windowWidthPx: Int, windowHeightPx: Int, density: Float): MovementBounds {
        // Deeper side inset for the orange creature so hands and feet reach the left and right screen edges
        val edgePaddingPx = when {
            model.isMonkey -> (windowWidthPx * MonkeyMovementController.SIDE_PADDING).toInt()
            model.isOrange -> (windowWidthPx * 0.24f).toInt()
            else -> (windowWidthPx * 0.15f).toInt()
        }
        // Smaller bottom lift for the orange creature so feet sit visually flush with the bottom
        val bottomLiftPx = when {
            model.isMonkey -> -(windowHeightPx * MonkeyMovementController.SPACE_BELOW_FEET).toInt()
            model.isOrange -> (4f * density).toInt()
            else -> (16f * density).toInt()
        }
        // The monkey's head meets the status bar
        val topPaddingPx =
            if (model.isMonkey) (windowHeightPx * MonkeyMovementController.SPACE_ABOVE_HEAD).toInt() else edgePaddingPx

        val minX = -edgePaddingPx
        val maxX = (width - windowWidthPx + edgePaddingPx).coerceAtLeast(minX)
        val minY = topInset - topPaddingPx
        val maxY = (height - floorInset - windowHeightPx - bottomLiftPx).coerceAtLeast(minY)
        return MovementBounds(minX, maxX, minY, maxY)
    }
}
