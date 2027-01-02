package com.example.virtualcompanion.service

/** How the blue monkey meets the user after the phone was unlocked. */
enum class MonkeyGreeting {
    /** It was no unlock, or the user does not want it: everything just goes on. */
    NONE,

    /** A quick hello from where it is. */
    SHORT,

    /** It looks in from the side of the screen, comes in and waves. */
    PEEK,

    /** It runs in, jumps and holds its arms out. */
    JOY,

    /** The first time in the morning: it is still asleep and wakes up. */
    MORNING,

    /** At night: it is asleep, gets up for a short wave, and soon goes back to bed. */
    NIGHT;

    companion object {
        private const val MINUTE = 60_000L
        private const val PEEK_AFTER_MS = 30 * MINUTE
        private const val JOY_AFTER_MS = 240 * MINUTE

        /** A shorter break early in the day is no night, so the morning is saved for later. */
        private const val NIGHT_REST_MS = 60 * MINUTE

        /**
         * Every unlock gets a greeting, however short the phone was locked. [awayMs] is that time; [hadMorning] is true
         * once it woke up in front of the user today; [sleeps] is true if it was asleep when the user saw it last. If not,
         * it is still up after a short time at night.
         */
        fun after(awayMs: Long, dayTime: MonkeyBrain.DayTime, hadMorning: Boolean, sleeps: Boolean): MonkeyGreeting = when {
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
    private var isUnlocked = true

    /** When the user went away; null if that is not known. */
    var offAt: Long? = null
        private set
    private var awayMs: Long? = null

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

    /** Returns the time away if this is an unlock. */
    fun onUnlocked(now: Long): Long? {
        if (isUnlocked) return null
        isUnlocked = true
        awayMs = offAt?.let { now - it }
        return awayMs
    }

    /** The companion can be seen now: how long the user was away, or null if this is not the first time since the unlock. */
    fun take(): Long? = awayMs.also { awayMs = null }
}
