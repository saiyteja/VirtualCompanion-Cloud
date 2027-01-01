package com.example.virtualcompanion.service

import android.app.AppOpsManager
import android.content.Context
import android.content.SharedPreferences
import android.content.pm.ApplicationInfo
import android.os.Build
import android.os.Process
import kotlin.math.abs

/** Name of the file in which Android keeps the choices of the user. */
internal const val PREFS_NAME = "virtual_companion_prefs"

/** Where the user wants to see the companion. */
enum class CompanionPlace { EVERYWHERE, HOME_SCREEN }

/** What the battery can pretend for testing. */
enum class BatteryTest(val event: BatteryEvent, val isPlugged: Boolean, val percent: Int? = null) {
    PLUGGED_IN(BatteryEvent.PLUGGED_IN, true),
    FULL(BatteryEvent.FULL, true, 100),
    UNPLUGGED(BatteryEvent.UNPLUGGED, false),
    LOW(BatteryEvent.LOW, false, 20),
    VERY_LOW(BatteryEvent.VERY_LOW, false, 10)
}

/** Choices of the settings page. They are only kept on this phone. */
class CompanionSettings(context: Context) {
    private companion object {
        const val KEY_PLACE = "companion_place"
        const val KEY_SOUNDS = "companion_sounds"
        const val KEY_MUSIC = "companion_dances"
        const val KEY_GREETS = "companion_greets"
        const val KEY_BATTERY = "companion_battery"
        const val KEY_TOYS = "companion_toys"
        const val KEY_PHONE = "companion_phone"
        const val KEY_LOCKED_AT = "locked_at"
        const val KEY_SIZE_DP = "companion_size_dp"
        const val KEY_TEST_TIME = "test_time"
        const val KEY_TEST_AWAY = "test_away_min"
        const val KEY_TEST_RUN = "test_run"
        const val KEY_TEST_BATTERY = "test_battery"
        const val KEY_TEST_BATTERY_RUN = "test_battery_run"
        const val KEY_TEST_TOY = "test_toy"
        const val KEY_TEST_TOY_RUN = "test_toy_run"
        const val KEY_TEST_PHONE = "test_phone"
        const val KEY_TEST_PHONE_RUN = "test_phone_run"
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

    /** Whether it answers to the charging cable and to a full or empty battery. */
    var reactsToBattery: Boolean
        get() = prefs.getBoolean(KEY_BATTERY, true)
        set(value) = prefs.edit().putBoolean(KEY_BATTERY, value).apply()

    /** Whether it may take out a toy by itself. */
    var takesToys: Boolean
        get() = prefs.getBoolean(KEY_TOYS, true)
        set(value) = prefs.edit().putBoolean(KEY_TOYS, value).apply()

    /** Whether it reacts to headphones, to shaking and to lying on its face. */
    var reactsToPhone: Boolean
        get() = prefs.getBoolean(KEY_PHONE, true)
        set(value) = prefs.edit().putBoolean(KEY_PHONE, value).apply()

    /** Height of the companion in dp: one of [CompanionSizeChoice] or any other that was made by pinching. */
    var sizeDp: Float
        get() = prefs.getFloat(KEY_SIZE_DP, CompanionSizeChoice.NORMAL.dp)
        set(value) = prefs.edit().putFloat(KEY_SIZE_DP, value).apply()

    /** The choice that fits to [sizeDp], or null if it was made by pinching. */
    val sizeChoice: CompanionSizeChoice?
        get() = CompanionSizeChoice.entries.find { abs(it.dp - sizeDp) < 1f }

    /**
     * Since when the phone is locked, in milliseconds since 1970, or 0 while it is unlocked. Android may end the app while
     * the phone is locked, and the companion should still know how long the user was away.
     */
    var lockedAt: Long
        get() = prefs.getLong(KEY_LOCKED_AT, 0L)
        set(value) = prefs.edit().putLong(KEY_LOCKED_AT, value).apply()

    /** The test section is only there while the app is being developed, never in a release. */
    val hasTests = context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0

    /** For testing: the time of day in which the monkey believes, or null for the real one. */
    val testTime: MonkeyBrain.DayTime?
        get() = if (hasTests) MonkeyBrain.DayTime.entries.find { it.name == prefs.getString(KEY_TEST_TIME, null) } else null

    /** For testing: for how long the phone seems to have been locked, or 0 for the real time. */
    val testAwayMin: Int
        get() = if (hasTests) prefs.getInt(KEY_TEST_AWAY, 0) else 0

    /** Sets both and lets the monkey act at once, also if nothing has changed. */
    fun test(time: MonkeyBrain.DayTime?, awayMin: Int) = prefs.edit()
        .putString(KEY_TEST_TIME, time?.name)
        .putInt(KEY_TEST_AWAY, awayMin)
        .putInt(KEY_TEST_RUN, prefs.getInt(KEY_TEST_RUN, 0) + 1)
        .apply()

    /** For testing: what the battery pretends, or null for the real one. */
    val testBattery: BatteryTest?
        get() = if (hasTests) BatteryTest.entries.find { it.name == prefs.getString(KEY_TEST_BATTERY, null) } else null

    /** The monkey answers to it at once, also if it is the same again. */
    fun testBattery(test: BatteryTest?) = prefs.edit()
        .putString(KEY_TEST_BATTERY, test?.name)
        .putInt(KEY_TEST_BATTERY_RUN, prefs.getInt(KEY_TEST_BATTERY_RUN, 0) + 1)
        .apply()

    /** For testing: the toy it was told to take last. */
    val testToy: MonkeyToy?
        get() = if (hasTests) MonkeyToy.entries.find { it.name == prefs.getString(KEY_TEST_TOY, null) } else null

    /** The monkey takes this toy at once. */
    fun testToy(toy: MonkeyToy) = prefs.edit()
        .putString(KEY_TEST_TOY, toy.name)
        .putInt(KEY_TEST_TOY_RUN, prefs.getInt(KEY_TEST_TOY_RUN, 0) + 1)
        .apply()

    /** For testing: what the phone pretended last. */
    val testPhone: PhoneTest?
        get() = if (hasTests) PhoneTest.entries.find { it.name == prefs.getString(KEY_TEST_PHONE, null) } else null

    /** The phone pretends this now. */
    fun testPhone(test: PhoneTest) = prefs.edit()
        .putString(KEY_TEST_PHONE, test.name)
        .putInt(KEY_TEST_PHONE_RUN, prefs.getInt(KEY_TEST_PHONE_RUN, 0) + 1)
        .apply()

    fun watchPlace(onChange: () -> Unit) = watch(KEY_PLACE, onChange)

    fun watchSize(onChange: () -> Unit) = watch(KEY_SIZE_DP, onChange)

    fun watchTest(onChange: () -> Unit) = watch(KEY_TEST_RUN, onChange)

    fun watchBattery(onSwitch: () -> Unit, onTest: () -> Unit) = watch(mapOf(KEY_BATTERY to onSwitch, KEY_TEST_BATTERY_RUN to onTest))

    fun watchToys(onSwitch: () -> Unit, onTest: () -> Unit) = watch(mapOf(KEY_TOYS to onSwitch, KEY_TEST_TOY_RUN to onTest))

    fun watchPhone(onSwitch: () -> Unit, onTest: () -> Unit) = watch(mapOf(KEY_PHONE to onSwitch, KEY_TEST_PHONE_RUN to onTest))

    private fun watch(wanted: String, onChange: () -> Unit) = watch(mapOf(wanted to onChange))

    private fun watch(wanted: Map<String, () -> Unit>) {
        // Android keeps only a weak link to the listener, so it needs a field
        val new = SharedPreferences.OnSharedPreferenceChangeListener { _, key -> wanted[key]?.invoke() }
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
