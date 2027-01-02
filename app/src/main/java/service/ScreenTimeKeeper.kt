package com.example.virtualcompanion.service

import android.content.Context
import android.util.Log

/**
 * Connects [ScreenTimeCoach] with the phone: the settings, the usage list ([log], filled by [CompanionPresence]) and the
 * character, which says what the coach has to say.
 */
internal class ScreenTimeKeeper(private val context: Context) {
    private val settings = ScreenTimeSettings(context)
    private val coach = ScreenTimeCoach(settings.said)
    private var saved = settings.said
    private var groups = settings.groups.orEmpty()
    private var fastSince = settings.fastSince
    private var told: Reminder? = null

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
                groups = settings.groups.orEmpty()
                fastSince = settings.fastSince
            },
            onTest = ::pretend
        )
    }

    private var onReminder: (Reminder?) -> Unit = {}

    fun stop() {
        settings.stopWatching()
        onReminder = {}
        keep()
    }

    /** Must be called about once a second while the phone is used. */
    fun look(isHome: Boolean) {
        if (!isOn) return
        val isFast = fastSince > 0L
        coach.look(
            log, groups, if (isFast) fastSince else startOfToday(), System.currentTimeMillis(), isHome,
            if (isFast) 1_000L else 60_000L
        )
        tell()
    }

    /** The phone was locked, or the time does not count any more. */
    fun pause() {
        coach.end()
        tell()
    }

    private fun tell() {
        keep()
        val now = coach.reminder
        if (now === told) return
        told = now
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
        val minutes = if (kind == ReminderKind.ASK) group.askMin else group.breakMin
        coach.pretend(Reminder(kind, group, group.apps.first(), minutes, isTest = true))
        tell()
    }

    // ------------------------------------------------------------ what the companion has done

    fun onShown() {
        coach.onShown(System.currentTimeMillis())
        keep()
    }

    fun onAnswer(minutes: Int) = coach.onAnswer(minutes, System.currentTimeMillis())

    fun onClose() = coach.onClose(System.currentTimeMillis())

    fun onNoAnswer() = coach.onNoAnswer()

    fun end() {
        coach.end()
        tell()
    }
}
