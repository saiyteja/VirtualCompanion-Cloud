package com.example.virtualcompanion.service

import android.content.Context

/** Keeps energy and mood of the monkey on this phone, so that it does not start from zero every time. */
internal class MonkeyMemory(context: Context) {
    private companion object {
        const val KEY_ENERGY = "monkey_energy"
        const val KEY_MOOD = "monkey_mood"
        const val KEY_SAVED_AT = "monkey_saved_at"
        const val KEY_MORNING = "monkey_morning"
        const val KEY_BATTERY = "monkey_battery"
    }

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun load(brain: MonkeyBrain) {
        if (!prefs.contains(KEY_SAVED_AT)) return
        // zero if the clock of the phone was set back
        val awaySec = ((System.currentTimeMillis() - prefs.getLong(KEY_SAVED_AT, 0L)) / 1000f).coerceAtLeast(0f)
        brain.restore(prefs.getFloat(KEY_ENERGY, brain.energy), prefs.getFloat(KEY_MOOD, brain.mood), awaySec)
    }

    /** The last day on which it woke up in front of the user, counted since 1970. */
    var lastMorning: Long
        get() = prefs.getLong(KEY_MORNING, 0L)
        set(value) = prefs.edit().putLong(KEY_MORNING, value).apply()

    /** What it has already said about the battery, see [MonkeyBattery.saved]. */
    var battery: Int
        get() = prefs.getInt(KEY_BATTERY, MonkeyBattery.UNKNOWN)
        set(value) = prefs.edit().putInt(KEY_BATTERY, value).apply()

    fun save(brain: MonkeyBrain) = prefs.edit()
        .putFloat(KEY_ENERGY, brain.energy)
        .putFloat(KEY_MOOD, brain.mood)
        .putLong(KEY_SAVED_AT, System.currentTimeMillis())
        .apply()
}
