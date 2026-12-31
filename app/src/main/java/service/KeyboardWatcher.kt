package com.example.virtualcompanion.service

import android.content.Context
import android.graphics.PixelFormat
import android.graphics.Rect
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.View
import android.view.WindowInsets
import android.view.WindowManager

/**
 * Knows whether the keyboard is open, in every app. An invisible window, one pixel wide and as high as the screen, lies
 * where windows with text fields lie, and Android tells it how much of it the keyboard covers. It does not see what is
 * written, and no permission is needed for it.
 */
internal class KeyboardWatcher(
    private val context: Context,
    private val wm: WindowManager,
    private val onChange: (isOpen: Boolean) -> Unit
) {
    private companion object {
        /** The keyboard closes for a moment when the user goes from one text field to the next. */
        const val OPEN_AFTER_MS = 150L
        const val CLOSED_AFTER_MS = 900L

        /** Before Android 11: less than this share of the screen is a system bar, not a keyboard. */
        const val LEAST_SHARE = 0.15f
    }

    /** Since Android 11 every window is told whether the keyboard is open. */
    private val tellsKeyboard = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R
    private val handler = Handler(Looper.getMainLooper())
    private var view: View? = null
    private var isOpen = false
    private var seesOpen = false
    private val tell = Runnable {
        if (isOpen == seesOpen) return@Runnable
        isOpen = seesOpen
        Log.d(LOG_TAG, if (isOpen) "Keyboard opens" else "Keyboard closes")
        onChange(isOpen)
    }

    fun start() {
        if (view != null) return
        val new = View(context)
        @Suppress("DEPRECATION")
        val params = WindowManager.LayoutParams(
            1, WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                    // together with "not focusable": it lies behind the keyboard, as a window with a text field does
                    WindowManager.LayoutParams.FLAG_ALT_FOCUSABLE_IM,
            PixelFormat.TRANSLUCENT
        ).apply {
            // before Android 11 the keyboard makes a normal window lower, but not one over the whole screen
            if (tellsKeyboard) fromScreenCorner()
            softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
            alpha = 0f
            title = "Keyboard watcher"
        }
        new.setOnApplyWindowInsetsListener { v, insets ->
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) look(insets.isVisible(WindowInsets.Type.ime()))
            v.onApplyWindowInsets(insets)
        }
        if (!tellsKeyboard) new.addOnLayoutChangeListener { v, _, _, _, _, _, _, _, _ -> measure(v) }
        try {
            wm.addView(new, params)
            view = new
        } catch (e: Exception) {
            Log.e(LOG_TAG, "Failed to watch the keyboard", e)
        }
    }

    private fun measure(v: View) {
        val seen = Rect().also { v.getWindowVisibleDisplayFrame(it) }
        val screen = v.resources.displayMetrics.heightPixels
        look(screen - seen.bottom > screen * LEAST_SHARE)
    }

    private fun look(open: Boolean) {
        if (open == seesOpen) return
        seesOpen = open
        handler.removeCallbacks(tell)
        handler.postDelayed(tell, if (open) OPEN_AFTER_MS else CLOSED_AFTER_MS)
    }

    /** Nobody watches any more, so the keyboard counts as closed. */
    fun stop() {
        handler.removeCallbacks(tell)
        seesOpen = false
        tell.run()
        view?.let { runCatching { wm.removeView(it) } }
        view = null
    }
}
