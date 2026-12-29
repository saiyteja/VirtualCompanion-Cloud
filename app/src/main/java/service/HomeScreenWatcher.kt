package com.example.virtualcompanion.service

import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import android.util.Log

/** Finds out from the list of opened screens whether the home screen, or a page that counts as one, is in front. */
class FrontApp(private val homePackages: Set<String>) {
    private var latestMs = Long.MIN_VALUE

    /** Null until the first app was seen. */
    var isHome: Boolean? = null
        private set

    /** Must be called for every opened screen; repeated and older entries do no harm. */
    fun onOpened(packageName: String, timeMs: Long) {
        if (timeMs < latestMs) return
        latestMs = timeMs
        isHome = packageName in homePackages
    }
}

/**
 * Tells whether the home screen is in front. Android has no message for that, so while it runs it reads the newest
 * entries of the usage list twice a second, away from the main thread. It looks for nothing but the home screen, and
 * nothing is saved. The settings page of this app counts as home screen, so that the user sees the companion there.
 */
internal class HomeScreenWatcher(private val context: Context, private val onChange: (isHome: Boolean) -> Unit) {
    private companion object {
        const val LOOK_EVERY_MS = 500L

        /** Entries can reach the list a little late. */
        const val OVERLAP_MS = 3_000L
        const val SHORT_LOOK_BACK_MS = 10 * 60_000L
        const val LONG_LOOK_BACK_MS = 24 * 3_600_000L
    }

    private val usage = context.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
    private val mainHandler = Handler(Looper.getMainLooper())
    private var run: Run? = null

    fun start() {
        if (run == null) run = Run().also { it.begin() }
    }

    fun stop() {
        run?.end()
        run = null
    }

    /** Everything between one start and the next stop. */
    private inner class Run : Runnable {
        private val thread = HandlerThread("HomeScreenWatcher")
        private lateinit var handler: Handler
        private var front = createFrontApp()
        private val event = UsageEvents.Event()
        private var readUntilMs = 0L
        private var told: Boolean? = null

        fun begin() {
            thread.start()
            handler = Handler(thread.looper)
            handler.post(this)
        }

        fun end() {
            thread.quit()
        }

        override fun run() {
            try {
                look()
            } catch (e: Exception) {
                Log.w(LOG_TAG, "Cannot read which app is in front", e)
            }
            handler.postDelayed(this, LOOK_EVERY_MS)
        }

        private fun look() {
            val now = System.currentTimeMillis()
            if (now < readUntilMs) {
                // the clock of the phone was set back
                front = createFrontApp()
                readUntilMs = 0L
            }
            if (readUntilMs == 0L) {
                read(now - SHORT_LOOK_BACK_MS, now)
                if (front.isHome == null) read(now - LONG_LOOK_BACK_MS, now)
            } else {
                read(readUntilMs - OVERLAP_MS, now)
            }
            readUntilMs = now
            val isHome = front.isHome ?: return
            if (isHome == told) return
            told = isHome
            mainHandler.post { if (run === this) onChange(isHome) }
        }

        private fun read(fromMs: Long, toMs: Long) {
            val events = usage.queryEvents(fromMs, toMs) ?: return
            while (events.getNextEvent(event)) {
                // the same number is called ACTIVITY_RESUMED since Android 10
                @Suppress("DEPRECATION")
                if (event.eventType == UsageEvents.Event.MOVE_TO_FOREGROUND) {
                    front.onOpened(event.packageName, event.timeStamp)
                }
            }
        }
    }

    private fun createFrontApp() = FrontApp(findHomePackages() + context.packageName)

    private fun findHomePackages(): Set<String> {
        val home = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        val packages = context.packageManager
        val chosen = packages.resolveActivity(home, PackageManager.MATCH_DEFAULT_ONLY)?.activityInfo?.packageName
        if (chosen != null && chosen != "android") return setOf(chosen)
        // no home app is chosen yet; the settings app only stands in while the phone starts
        return packages.queryIntentActivities(home, PackageManager.MATCH_DEFAULT_ONLY)
            .map { it.activityInfo.packageName }.toSet() - "com.android.settings"
    }
}
