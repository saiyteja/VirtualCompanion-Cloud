package com.example.virtualcompanion.service

import android.app.AppOpsManager
import android.content.Context
import android.content.SharedPreferences
import android.os.Build
import android.os.Process

/** Name of the file in which Android keeps the choices of the user. */
internal const val PREFS_NAME = "virtual_companion_prefs"

/** Where the user wants to see the companion. */
enum class CompanionPlace { EVERYWHERE, HOME_SCREEN }

/** Choices of the settings page. They are only kept on this phone. */
class CompanionSettings(context: Context) {
    private companion object {
        const val KEY_PLACE = "companion_place"
        const val KEY_SOUNDS = "companion_sounds"
        const val KEY_MUSIC = "companion_dances"
        const val KEY_GREETS = "companion_greets"
        const val KEY_LOCKED_AT = "locked_at"
    }

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private var listener: SharedPreferences.OnSharedPreferenceChangeListener? = null

    var place: CompanionPlace
        get() = CompanionPlace.entries.find { it.name == prefs.getString(KEY_PLACE, null) } ?: CompanionPlace.EVERYWHERE
        set(value) = prefs.edit().putString(KEY_PLACE, value.name).apply()

    /** Whether the companion may make sounds at all. */
    var sounds: Boolean
        get() = prefs.getBoolean(KEY_SOUNDS, true)
        set(value) = prefs.edit().putBoolean(KEY_SOUNDS, value).apply()

    /** Whether it puts on headphones and dances while music plays. */
    var dancesToMusic: Boolean
        get() = prefs.getBoolean(KEY_MUSIC, true)
        set(value) = prefs.edit().putBoolean(KEY_MUSIC, value).apply()

    /** Whether it says hello after the phone was unlocked. */
    var greets: Boolean
        get() = prefs.getBoolean(KEY_GREETS, true)
        set(value) = prefs.edit().putBoolean(KEY_GREETS, value).apply()

    /**
     * Since when the phone is locked, in milliseconds since 1970, or 0 while it is unlocked. Android may end the app while
     * the phone is locked, and the companion should still know how long the user was away.
     */
    var lockedAt: Long
        get() = prefs.getLong(KEY_LOCKED_AT, 0L)
        set(value) = prefs.edit().putLong(KEY_LOCKED_AT, value).apply()

    fun watchPlace(onChange: () -> Unit) {
        // Android keeps only a weak link to the listener, so it needs a field
        val new = SharedPreferences.OnSharedPreferenceChangeListener { _, key -> if (key == KEY_PLACE) onChange() }
        prefs.registerOnSharedPreferenceChangeListener(new)
        listener = new
    }

    fun stopWatching() {
        listener?.let { prefs.unregisterOnSharedPreferenceChangeListener(it) }
        listener = null
    }
}

/** "Usage access": the user's permission to see which app is in front. Only needed for [CompanionPlace.HOME_SCREEN]. */
object UsageAccess {
    @Suppress("DEPRECATION")
    fun isAllowed(context: Context): Boolean {
        val ops = context.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
        val name = AppOpsManager.OPSTR_GET_USAGE_STATS
        val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ops.unsafeCheckOpNoThrow(name, Process.myUid(), context.packageName)
        } else {
            ops.checkOpNoThrow(name, Process.myUid(), context.packageName)
        }
        return mode == AppOpsManager.MODE_ALLOWED
    }
}
