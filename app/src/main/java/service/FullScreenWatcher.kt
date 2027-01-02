package com.example.virtualcompanion.service

import android.annotation.SuppressLint
import android.content.Context
import android.content.res.Configuration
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
 * Knows whether an app uses the whole screen, for example for a film or a game: then the status bar is hidden. Also knows
 * whether a phone is held sideways. An invisible window, one pixel wide, is told both by Android; it sees nothing of the app,
 * and no permission is needed for it.
 */
internal class FullScreenWatcher(private val context: Context, private val onChange: () -> Unit) {
    private companion object {
        /** Gone quickly, but back only when it stays so. */
        const val HIDDEN_AFTER_MS = 120L
        const val BACK_AFTER_MS = 700L
        private const val LOOK_AGAIN_MS = 5_000L

        /** From this width on, in dp, it is a tablet, which is often held sideways. */
        const val TABLET_DP = 600
    }

    private val wm = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val handler = Handler(Looper.getMainLooper())
    private var view: View? = null
    private var seesBarHidden = false
    private var seesSideways = false

    /** An app has hidden the status bar. */
    var isBarHidden = false
        private set

    /** A phone is held sideways. */
    var isSideways = false
        private set

    private val tell = Runnable {
        if (isBarHidden == seesBarHidden && isSideways == seesSideways) return@Runnable
        isBarHidden = seesBarHidden
        isSideways = seesSideways
        Log.d(LOG_TAG, "Full screen: $isBarHidden, sideways: $isSideways")
        handler.removeCallbacks(lookAgain)
        if (isBarHidden) handler.postDelayed(lookAgain, LOOK_AGAIN_MS)
        onChange()
    }

    /** A new window always learns how it is now: so the companion cannot stay away because a change was not told. */
    private val lookAgain = object : Runnable {
        override fun run() {
            if (view == null) return
            val old = view
            view = null
            addView()
            old?.let { runCatching { wm.removeView(it) } }
            if (isBarHidden) handler.postDelayed(this, LOOK_AGAIN_MS)
        }
    }

    fun start() {
        if (view == null) addView()
    }

    private fun addView() {
        @SuppressLint("ViewConstructor")
        val new = object : View(context) {
            override fun onConfigurationChanged(newConfig: Configuration) {
                super.onConfigurationChanged(newConfig)
                turn(newConfig)
            }
        }
        val params = WindowManager.LayoutParams(
            1, WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            // before Android 11 a normal window begins below the status bar, and at the top if there is none
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) fromScreenCorner()
            alpha = 0f
            title = "Full screen watcher"
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) new.setOnApplyWindowInsetsListener { v, insets ->
            if (v === view) look(barHidden = !insets.isVisible(WindowInsets.Type.statusBars()))
            v.onApplyWindowInsets(insets)
        } else new.addOnLayoutChangeListener { v, _, _, _, _, _, _, _, _ ->
            if (v === view) look(barHidden = Rect().also { v.getWindowVisibleDisplayFrame(it) }.top <= 0)
        }
        try {
            view = new
            wm.addView(new, params)
            turn(context.resources.configuration)
        } catch (e: Exception) {
            view = null
            Log.e(LOG_TAG, "Failed to watch for full screen", e)
        }
    }

    private fun turn(now: Configuration) =
        look(sideways = now.orientation == Configuration.ORIENTATION_LANDSCAPE && now.smallestScreenWidthDp < TABLET_DP)

    private fun look(barHidden: Boolean = seesBarHidden, sideways: Boolean = seesSideways) {
        if (barHidden == seesBarHidden && sideways == seesSideways) return
        seesBarHidden = barHidden
        seesSideways = sideways
        handler.removeCallbacks(tell)
        handler.postDelayed(tell, if (barHidden || sideways) HIDDEN_AFTER_MS else BACK_AFTER_MS)
    }

    /** Does not call back. */
    fun stop() {
        handler.removeCallbacks(tell)
        handler.removeCallbacks(lookAgain)
        view?.let { runCatching { wm.removeView(it) } }
        view = null
        seesBarHidden = false
        seesSideways = false
        isBarHidden = false
        isSideways = false
    }
}
