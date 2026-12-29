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

    /** At night: it stays asleep and only opens one eye. */
    NIGHT;

    companion object {
        private const val MINUTE = 60_000L
        private const val SHORT_AFTER_MS = 2 * MINUTE
        private const val PEEK_AFTER_MS = 30 * MINUTE
        private const val JOY_AFTER_MS = 240 * MINUTE

        /** A shorter break early in the day is no night, so the morning is saved for later. */
        private const val NIGHT_REST_MS = 60 * MINUTE

        /** [awayMs] is the time the phone was locked; [hadMorning] is true once it woke up in front of the user today. */
        fun after(awayMs: Long, dayTime: MonkeyBrain.DayTime, hadMorning: Boolean): MonkeyGreeting = when {
            awayMs < SHORT_AFTER_MS -> NONE
            dayTime == MonkeyBrain.DayTime.NIGHT -> NIGHT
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
    private var offAt = -1L
    private var awayMs = -1L
    private var unlockedAt = 0L

    fun onScreenOff(now: Long) {
        // looking at the lock screen in between does not end the time away
        if (isUnlocked || offAt < 0L) offAt = now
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
        awayMs = if (offAt < 0L) -1L else now - offAt
    }

    /** The companion can be seen now: how long the user was away, or null if this is not the first time since the unlock. */
    fun take(now: Long): Long? {
        val ms = awayMs
        awayMs = -1L
        return ms.takeIf { it >= 0L && now - unlockedAt <= FRESH_MS }
    }
}
