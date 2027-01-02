package com.example.virtualcompanion.service

import android.content.Context
import android.content.SharedPreferences
import android.content.pm.ApplicationInfo

/** The choices of the page "Screen time". Like all others they are only kept on this phone. */
class ScreenTimeSettings(context: Context) {
    private companion object {
        const val KEY_ON = "screen_time_on"
        const val KEY_GROUPS = "screen_time_groups"
        const val KEY_SORTED = "screen_time_sorted"
        const val KEY_IDEAS_OFF = "screen_time_ideas_off"
        const val KEY_OWN_IDEAS = "screen_time_own_ideas"
        const val KEY_SAID = "screen_time_said"
        const val KEY_FAST_SINCE = "screen_time_fast_since"
        const val KEY_TEST = "screen_time_test"
        const val KEY_TEST_RUN = "screen_time_test_run"
    }

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private var listener: SharedPreferences.OnSharedPreferenceChangeListener? = null
    private val hasTests = context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0

    var isOn: Boolean
        get() = prefs.getBoolean(KEY_ON, false)
        set(value) = prefs.edit().putBoolean(KEY_ON, value).apply()

    /** Null until the user has switched it on for the first time. */
    var groups: List<AppGroup>?
        get() = prefs.getString(KEY_GROUPS, null)?.let(AppGroups::read)
        set(value) = prefs.edit().putString(KEY_GROUPS, value?.let(AppGroups::write)).apply()

    /** The apps are in their categories, or the user does not want that. */
    var isSorted: Boolean
        get() = prefs.getBoolean(KEY_SORTED, false)
        set(value) = prefs.edit().putBoolean(KEY_SORTED, value).apply()

    /** What the monkey may propose. */
    var ideas: IdeaChoice
        get() = IdeaChoice(
            prefs.getString(KEY_IDEAS_OFF, null).orEmpty().split(",")
                .mapNotNullTo(mutableSetOf()) { name -> ScreenTimeIdea.entries.find { it.name == name } },
            OwnIdea.read(prefs.getString(KEY_OWN_IDEAS, null).orEmpty())
        )
        set(value) = prefs.edit()
            .putString(KEY_IDEAS_OFF, value.off.joinToString(",") { it.name })
            .putString(KEY_OWN_IDEAS, OwnIdea.write(value.own))
            .apply()

    /** See [ScreenTimeCoach.save]. */
    var said: String
        get() = prefs.getString(KEY_SAID, null) ?: ""
        set(value) = prefs.edit().putString(KEY_SAID, value).apply()

    /** For testing: since then every second counts as a minute, or 0. */
    var fastSince: Long
        get() = if (hasTests) prefs.getLong(KEY_FAST_SINCE, 0L) else 0L
        set(value) = prefs.edit().putLong(KEY_FAST_SINCE, value).apply()

    /** For testing: what the companion was told to say last. */
    val test: ReminderKind?
        get() = if (hasTests) ReminderKind.entries.find { it.name == prefs.getString(KEY_TEST, null) } else null

    /** The companion says this now. */
    fun test(kind: ReminderKind) = prefs.edit()
        .putString(KEY_TEST, kind.name)
        .putInt(KEY_TEST_RUN, prefs.getInt(KEY_TEST_RUN, 0) + 1)
        .apply()

    fun watch(onSwitch: () -> Unit, onGroups: () -> Unit, onTest: () -> Unit) {
        // Android keeps only a weak link to the listener, so it needs a field
        val new = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            when (key) {
                KEY_ON -> onSwitch()
                KEY_GROUPS, KEY_FAST_SINCE -> onGroups()
                KEY_TEST_RUN -> onTest()
            }
        }
        prefs.registerOnSharedPreferenceChangeListener(new)
        listener = new
    }

    fun stopWatching() {
        listener?.let { prefs.unregisterOnSharedPreferenceChangeListener(it) }
        listener = null
    }
}
