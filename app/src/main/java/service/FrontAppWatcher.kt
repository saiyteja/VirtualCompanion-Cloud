package com.example.virtualcompanion.service

import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import android.util.Log
import java.time.LocalDate
import java.time.ZoneId

/** Reads the usage list of Android. It needs the permission "Usage access"; without it the list is empty. */
internal class UsageReader(context: Context) {
    private companion object {
        /** Numbers of the newer names in [UsageEvents.Event], which older phones simply never send. */
        const val SCREEN_OFF = 16
        const val SHUTDOWN = 26
    }

    private val usage = context.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager

    fun read(fromMs: Long, toMs: Long): List<AppEvent> {
        val events = usage.queryEvents(fromMs, toMs) ?: return emptyList()
        val found = mutableListOf<AppEvent>()
        val event = UsageEvents.Event()
        while (events.getNextEvent(event)) {
            // the same numbers are called ACTIVITY_RESUMED and ACTIVITY_PAUSED since Android 10
            @Suppress("DEPRECATION")
            when (event.eventType) {
                UsageEvents.Event.MOVE_TO_FOREGROUND -> found += AppEvent(event.packageName, event.className, event.timeStamp, true)
                UsageEvents.Event.MOVE_TO_BACKGROUND -> found += AppEvent(event.packageName, event.className, event.timeStamp, false)
                SCREEN_OFF, SHUTDOWN -> found += AppEvent(null, null, event.timeStamp, false)
            }
        }
        return found
    }
}

/** What was open at midnight was opened before. */
private const val BEFORE_MIDNIGHT_MS = 3_600_000L

/** Midnight at the beginning of today. */
internal fun startOfToday(): Long = LocalDate.now().atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()

private fun homeIntent() = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)

/** Shows the home screen, as if the user had pressed the home button. The app in front stays as it is. */
internal fun goHome(context: Context) {
    try {
        context.startActivity(homeIntent().addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (e: ActivityNotFoundException) {
        Log.w(LOG_TAG, "No home screen", e)
    }
}

/** The home screen apps of this phone. */
internal fun findHomePackages(context: Context): Set<String> {
    val home = homeIntent()
    val packages = context.packageManager
    val chosen = packages.resolveActivity(home, PackageManager.MATCH_DEFAULT_ONLY)?.activityInfo?.packageName
    if (chosen != null && chosen != "android") return setOf(chosen)
    // no home app is chosen yet; the settings app only stands in while the phone starts
    return packages.queryIntentActivities(home, PackageManager.MATCH_DEFAULT_ONLY)
        .map { it.activityInfo.packageName }.toSet() - "com.android.settings"
}

/**
 * Tells which app is in front. Android has no message for that, so while it runs it reads the newest entries of the usage
 * list again and again, away from the main thread, and adds them to [log]. Nothing of it is saved or sent.
 */
internal class FrontAppWatcher(context: Context, private val log: UsageLog, private val onLook: () -> Unit) {
    private companion object {
        /** So often if the companion has to appear at once on the home screen, and so often only to count the time. */
        const val QUICK_MS = 500L
        const val CALM_MS = 1_000L

        /** Entries can reach the list a little late. */
        const val OVERLAP_MS = 3_000L
        const val SHORT_LOOK_BACK_MS = 10 * 60_000L
        const val LONG_LOOK_BACK_MS = 24 * 3_600_000L
    }

    private val reader = UsageReader(context)
    private val mainHandler = Handler(Looper.getMainLooper())
    private var run: Run? = null

    // only used by one thread after the other
    private var readFromMs = Long.MAX_VALUE
    private var readUntilMs = 0L

    /** [countsTime]: it also needs to know what was used since midnight, and looks at the clock all the time. */
    fun start(isQuick: Boolean, countsTime: Boolean) {
        val old = run
        if (old != null && old.isQuick == isQuick && old.countsTime == countsTime) return
        stop()
        run = Run(isQuick, countsTime).also { it.begin() }
    }

    fun stop() {
        run?.end()
        run = null
    }

    /** Everything between one start and the next stop. */
    private inner class Run(val isQuick: Boolean, val countsTime: Boolean) : Runnable {
        private val thread = HandlerThread("FrontAppWatcher")
        private lateinit var handler: Handler
        private var isFirst = true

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
                synchronized(this@FrontAppWatcher) { look() }
            } catch (e: Exception) {
                Log.w(LOG_TAG, "Cannot read which app is in front", e)
            }
            handler.postDelayed(this, if (isQuick) QUICK_MS else CALM_MS)
        }

        private fun look() {
            val now = System.currentTimeMillis()
            val wanted = if (countsTime) startOfToday() - BEFORE_MIDNIGHT_MS else now - SHORT_LOOK_BACK_MS
            // at the beginning, when time begins to count, and when the clock of the phone was set back
            val startsNew = now < readUntilMs || wanted < readFromMs
            val from = if (startsNew) wanted else readUntilMs - OVERLAP_MS
            var events = reader.read(from, now)
            if (startsNew && events.none { it.isOpened }) events = reader.read(now - LONG_LOOK_BACK_MS, now)
            if (startsNew) readFromMs = from
            readUntilMs = now
            if (events.isEmpty() && !countsTime && !isFirst) return
            isFirst = false
            mainHandler.post {
                // entries that were read must not get lost, but after the stop nobody wants to hear of them
                if (startsNew) log.clear()
                events.forEach(log::on)
                if (run === this) onLook()
            }
        }
    }
}

/** How long every app was used today. */
class UsedToday private constructor(private val log: UsageLog, private val sinceMs: Long, private val nowMs: Long) {
    fun minutes(apps: Collection<String>): Int = (apps.sumOf { log.timeOf(it, sinceMs, nowMs) } / 60_000L).toInt()

    companion object {
        /** Takes a moment, so not on the main thread. */
        fun read(context: Context): UsedToday {
            val now = System.currentTimeMillis()
            val today = startOfToday()
            val log = UsageLog()
            UsageReader(context).read(today - BEFORE_MIDNIGHT_MS, now).forEach(log::on)
            return UsedToday(log, today, now)
        }
    }
}
