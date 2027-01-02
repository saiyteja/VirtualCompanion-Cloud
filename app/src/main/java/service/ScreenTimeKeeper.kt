package com.example.virtualcompanion.service

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.Log
import java.time.LocalDate
import java.time.LocalTime
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

/**
 * Connects [ScreenTimeCoach] with the phone: the settings, the usage list ([log], filled by [CompanionPresence]) and the
 * character, which says what the coach has to say.
 */
internal class ScreenTimeKeeper(private val context: Context) {
    private val settings = ScreenTimeSettings(context)
    private val coach = ScreenTimeCoach(settings.said)
    private var saved = settings.said
    private var groups = timed()
    private var fastSince = settings.fastSince
    private var told: Reminder? = null

    /** The days before [beforeDate]; they are read again on every new day, away from the main thread. */
    private var before: DaysBefore? = null
    private var beforeDate: LocalDate? = null
    private var reading: ExecutorService? = null
    private val handler = Handler(Looper.getMainLooper())

    val log = UsageLog()

    var isOn = settings.isOn
        private set

    /** There is something to say, or it is being said. */
    val isReminding: Boolean
        get() = coach.reminder != null

    /** [onSwitch]: time begins or stops to count. [onReminder]: something new has to be said, or nothing any more. */
    fun start(onSwitch: () -> Unit, onReminder: (Reminder?) -> Unit) {
        this.onReminder = onReminder
        settings.watch(
            onSwitch = {
                isOn = settings.isOn
                if (!isOn) end()
                onSwitch()
            },
            onGroups = {
                groups = timed()
                fastSince = settings.fastSince
                beforeDate = null
            },
            onTest = ::pretend
        )
    }

    private var onReminder: (Reminder?) -> Unit = {}

    private fun timed() = settings.groups.orEmpty().filterNot { it.isQuiet }

    /** What has to be said. */
    val reminder: Reminder?
        get() = coach.reminder

    fun stop() {
        settings.stopWatching()
        onReminder = {}
        keep()
        reading?.shutdown()
        reading = null
        beforeDate = null
    }

    /** Must be called about once a second while the phone is used. */
    fun look(isHome: Boolean, isFullScreen: Boolean) {
        if (!isOn) return
        val isFast = fastSince > 0L
        if (beforeDate != LocalDate.now()) readDaysBefore()
        coach.look(
            log, groups, if (isFast) fastSince else startOfToday(), System.currentTimeMillis(), isHome,
            if (isFast) 1_000L else 60_000L,
            // the other days were not that fast
            before = if (isFast) null else before, isFullScreen = isFullScreen
        )
        tell()
    }

    private fun readDaysBefore() {
        val date = LocalDate.now()
        beforeDate = date
        before = null
        val apps = groups.flatMapTo(mutableSetOf()) { it.apps }
        val thread = reading ?: Executors.newSingleThreadExecutor().also { reading = it }
        thread.execute {
            try {
                val new = ScreenTimeDays.before(context, apps)
                handler.post { if (beforeDate == date) before = new }
            } catch (e: Exception) {
                Log.w(LOG_TAG, "Cannot read the days before", e)
            }
        }
    }

    /** The user is back after [awayMs]. At night it stays quiet. */
    fun onUnlocked(awayMs: Long) {
        val isNight = MonkeyBrain.DayTime.of(LocalTime.now().hour) == MonkeyBrain.DayTime.NIGHT
        if (isOn && !isNight) coach.onUnlocked(awayMs, System.currentTimeMillis())
    }

    fun onLocked() {
        coach.onLocked()
        tell()
    }

    /** The companion is not shown any more. */
    fun onHidden() {
        coach.onHidden()
        tell()
    }

    private fun tell() {
        keep()
        val now = coach.reminder
        if (now === told) return
        told = now
        if (now?.kind == ReminderKind.PRAISE && !now.isTest && fastSince == 0L) ScreenTimeDays.count(context, closed = 1)
        Log.d(LOG_TAG, if (now == null) "Nothing to say" else "Screen time: ${now.kind} after ${now.minutes} min")
        onReminder(now)
    }

    private fun keep() {
        val now = coach.save()
        if (now == saved) return
        saved = now
        settings.said = now
    }

    private fun pretend() {
        val kind = settings.test ?: return
        val group = groups.firstOrNull() ?: AppGroup(0, null, listOf("com.instagram.android"))
        val (minutes, before) = when (kind) {
            ReminderKind.BREAK, ReminderKind.PRAISE -> group.breakMin to 0
            ReminderKind.ASK, ReminderKind.LEFT_LATE -> group.askMin to 0
            ReminderKind.OPENED_LESS -> 20 to 45
            ReminderKind.OPENED_MORE -> 40 to 30
            ReminderKind.CLOSED_LESS -> 10 to 20
            ReminderKind.WELCOME_TODAY -> 10 to 35
            ReminderKind.WELCOME_YESTERDAY -> 20 to 45
        }
        coach.pretend(Reminder(kind, group, group.apps.first(), minutes, isTest = true, before = before))
        tell()
    }

    // ------------------------------------------------------------ what the companion has done

    fun onShown() {
        coach.onShown(System.currentTimeMillis())
        keep()
    }

    fun onAnswer(minutes: Int) {
        if (coach.reminder?.isTest == false && fastSince == 0L) ScreenTimeDays.count(context, added = 1)
        coach.onAnswer(minutes, System.currentTimeMillis())
    }

    fun onClose() = coach.onClose(System.currentTimeMillis())

    fun onNoAnswer() = coach.onNoAnswer()

    fun end() {
        coach.end()
        tell()
    }
}
