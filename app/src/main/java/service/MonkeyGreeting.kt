package com.example.virtualcompanion.service

/** How the blue monkey meets the user after the phone was unlocked. */
enum class MonkeyGreeting {
    /** The user was hardly away, or does not want it: everything just goes on. */
    NONE,

    /** A quick hello from where it is. */
    SHORT,

    /** It looks in from the side of the screen, comes in and waves. */
    PEEK,

    /** It runs in, jumps and holds its arms out. */
    JOY,

    /** The first time in the morning: it is still asleep and wakes up. */
    MORNING,

    /** At night: it is asleep and only opens one eye. */
    NIGHT;

    companion object {
        private const val MINUTE = 60_000L
        private const val SHORT_AFTER_MS = MINUTE / 2
        private const val PEEK_AFTER_MS = 30 * MINUTE
        private const val JOY_AFTER_MS = 240 * MINUTE

        /** A shorter break early in the day is no night, so the morning is saved for later. */
        private const val NIGHT_REST_MS = 60 * MINUTE

        /**
         * [awayMs] is the time the phone was locked; [hadMorning] is true once it woke up in front of the user today;
         * [sleeps] is true if it was asleep when the user saw it last. If not, it is still up after a short time at night.
         */
        fun after(awayMs: Long, dayTime: MonkeyBrain.DayTime, hadMorning: Boolean, sleeps: Boolean): MonkeyGreeting = when {
            awayMs < SHORT_AFTER_MS -> NONE
            dayTime == MonkeyBrain.DayTime.NIGHT -> if (sleeps || awayMs >= PEEK_AFTER_MS) NIGHT else SHORT
            dayTime == MonkeyBrain.DayTime.MORNING && !hadMorning && awayMs >= NIGHT_REST_MS -> MORNING
            awayMs < PEEK_AFTER_MS -> SHORT
            awayMs < JOY_AFTER_MS -> PEEK
            else -> JOY
        }
    }
}

/**
 * Measures how long the user was away: from switching the screen off to unlocking it again. Going from an app back to the
 * home screen is not an unlock. All times come from a clock that also runs while the phone sleeps.
 */
internal class AwayTime {
    private companion object {
        /** Seen later than this after the unlock, for example because an app was opened first, it is no welcome any more. */
        const val FRESH_MS = 60_000L
    }

    private var isUnlocked = true

    /** When the user went away; null if that is not known. */
    var offAt: Long? = null
        private set
    private var awayMs: Long? = null
    private var unlockedAt = 0L

    fun onScreenOff(now: Long) {
        // looking at the lock screen in between does not end the time away
        if (isUnlocked || offAt == null) offAt = now
        isUnlocked = false
    }

    /** Android had ended the app while the phone was locked, and has started it again: goes on with the time from before. */
    fun restore(offAt: Long) {
        this.offAt = offAt
        isUnlocked = false
    }

    /** Some phones only lock a moment after the screen came on; then the unlock before was none. */
    fun onLocked() {
        isUnlocked = false
    }

    fun onUnlocked(now: Long) {
        if (isUnlocked) return
        isUnlocked = true
        unlockedAt = now
        awayMs = offAt?.let { now - it }
    }

    /** The companion can be seen now: how long the user was away, or null if this is not the first time since the unlock. */
    fun take(now: Long): Long? {
        val ms = awayMs
        awayMs = null
        return ms.takeIf { now - unlockedAt <= FRESH_MS }
    }
}
