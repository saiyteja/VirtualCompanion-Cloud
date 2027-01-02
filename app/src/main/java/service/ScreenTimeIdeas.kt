package com.example.virtualcompanion.service

import android.content.Context
import androidx.annotation.StringRes
import com.example.virtualcompanion.R
import com.example.virtualcompanion.service.MonkeyBrain.DayTime
import com.example.virtualcompanion.service.MonkeyMovementController.Stage
import kotlin.random.Random

/** What the user could do instead for a moment, and when. If the monkey can, it does the same: [move]. */
enum class ScreenTimeIdea(@StringRes val text: Int, val move: Stage?, val look: SpeechLook, vararg val times: DayTime) {
    STRETCH(R.string.idea_stretch, Stage.STRETCH, SpeechLook.STRETCH, DayTime.MORNING, DayTime.DAY, DayTime.EVENING),
    WATER(R.string.idea_water, null, SpeechLook.WATER, DayTime.MORNING, DayTime.DAY, DayTime.EVENING),
    WINDOW(R.string.idea_window, Stage.LOOK_AROUND, SpeechLook.WINDOW, DayTime.MORNING, DayTime.DAY),
    SHORT_BREAK(R.string.idea_break, Stage.YAWN, SpeechLook.PLANT, DayTime.DAY),
    WALK(R.string.idea_walk, null, SpeechLook.WALK, DayTime.DAY, DayTime.EVENING),
    TEA(R.string.idea_tea, null, SpeechLook.TEA, DayTime.EVENING),
    EYES(R.string.idea_eyes, Stage.YAWN, SpeechLook.EYES, DayTime.EVENING, DayTime.NIGHT),
    BED(R.string.idea_bed, Stage.YAWN, SpeechLook.BED, DayTime.NIGHT)
}

/** An idea that the user has written, for the times of the day when it fits. */
data class OwnIdea(val text: String, val times: Set<DayTime>) {
    companion object {
        const val MOST_LETTERS = 60

        fun write(all: List<OwnIdea>): String =
            all.joinToString("\n") { "${it.times.sorted().joinToString(",") { time -> time.name }}|${it.text.replace('\n', ' ')}" }

        /** What cannot be read is left out. */
        fun read(text: String): List<OwnIdea> = text.lines().mapNotNull { line ->
            val times = line.substringBefore("|").split(",").mapNotNull { name -> DayTime.entries.find { it.name == name } }
            val idea = line.substringAfter("|", "")
            if (times.isEmpty() || idea.isBlank()) null else OwnIdea(idea, times.toSet())
        }
    }
}

/** The ideas the monkey may use: all but those that are switched off, and the own ones. */
data class IdeaChoice(val off: Set<ScreenTimeIdea> = emptySet(), val own: List<OwnIdea> = emptyList()) {
    fun of(time: DayTime): List<MonkeyIdea> = ScreenTimeIdea.entries.filter { time in it.times && it !in off }.map { MonkeyIdea(it) } +
        own.filter { time in it.times }.map { MonkeyIdea(own = it.text) }
}

/** What the monkey proposes: one of its own ideas or one of the user. */
data class MonkeyIdea(val preset: ScreenTimeIdea? = null, val own: String? = null) {
    val move: Stage? get() = preset?.move
    val look: SpeechLook get() = preset?.look ?: SpeechLook.IDEA

    fun text(context: Context): String = own ?: preset?.let { context.getString(it.text) }.orEmpty()
}

/** "15 minutes" or "1 h 10 min". */
internal fun minutesText(context: Context, minutes: Int): String =
    if (minutes < 60) context.resources.getQuantityString(R.plurals.minutes, minutes, minutes)
    else if (minutes % 60 == 0) context.resources.getQuantityString(R.plurals.hours, minutes / 60, minutes / 60)
    else context.getString(R.string.hours_minutes, minutes / 60, minutes % 60)

/** Apps with an endless row of short videos or posts. For them the monkey speaks of doomscrolling. */
object ScrollApps {
    private val all = setOf(
        "com.instagram.android", "com.instagram.lite", "com.instagram.barcelona", "com.facebook.katana", "com.facebook.lite",
        "com.twitter.android", "com.twitter.android.lite", "com.google.android.youtube", "com.zhiliaoapp.musically",
        "com.zhiliaoapp.musically.go", "com.ss.android.ugc.trill", "com.snapchat.android", "com.reddit.frontpage", "com.pinterest",
        "com.linkedin.android", "com.tumblr", "xyz.blueskyweb.app", "in.mohalla.sharechat", "in.mohalla.video",
        "com.eterno.shortvideos", "com.kwai.bulldog", "video.like", "com.roposo.android"
    )

    operator fun contains(app: String) = app in all
}

/** Chooses ideas and words, and does not take the same ones twice in a row. */
class ScreenTimeWords(private val random: Random = Random.Default, private val choice: () -> IdeaChoice = { IdeaChoice() }) {
    private companion object {
        val BREAKS = listOf(R.string.break_1, R.string.break_2, R.string.break_3)
        val BREAKS_SCROLL = listOf(R.string.break_scroll_1, R.string.break_scroll_2, R.string.break_scroll_3)
        val QUESTIONS = listOf(R.string.ask_1, R.string.ask_2)
        val QUESTIONS_SCROLL = listOf(R.string.ask_scroll_1, R.string.ask_scroll_2)
        val QUESTIONS_AGAIN = listOf(R.string.ask_again_1, R.string.ask_again_2)
        val QUESTIONS_AGAIN_SCROLL = listOf(R.string.ask_again_scroll_1, R.string.ask_again_scroll_2)
        val STOPS = listOf(R.string.ask_stop_1, R.string.ask_stop_2, R.string.ask_stop_3)
        val MORES = listOf(R.string.more_1, R.string.more_2, R.string.more_3)
        val MORES_SCROLL = listOf(R.string.more_scroll_1, R.string.more_scroll_2, R.string.more_scroll_3)
        val OPENED_LESS = listOf(R.string.opened_less_1, R.string.opened_less_2)
        val OPENED_MORE = listOf(R.string.opened_more_1, R.string.opened_more_2)
        val CLOSED_LESS = listOf(R.string.closed_less_1, R.string.closed_less_2)
        val WELCOME_TODAY = listOf(R.string.welcome_today_1, R.string.welcome_today_2)
        val WELCOME_TODAY_SCROLL = listOf(R.string.welcome_today_scroll_1, R.string.welcome_today_scroll_2)
        val WELCOME_YESTERDAY_SCROLL = listOf(R.string.welcome_yesterday_scroll_1, R.string.welcome_yesterday_scroll_2)
        val CHEERS = listOf(R.string.cheers_1, R.string.cheers_2, R.string.cheers_3)
        val LEFT_LATE = listOf(R.string.left_late_1, R.string.left_late_2)
        val LEFT_LATE_SCROLL = listOf(R.string.left_late_scroll_1, R.string.left_late_scroll_2)
        val KEEP_UP = listOf(R.string.keep_up_1, R.string.keep_up_2, R.string.keep_up_3)
        val NEW_DAY = listOf(R.string.new_day_1, R.string.new_day_2, R.string.new_day_3)
        val PRAISES = listOf(R.string.praise_1, R.string.praise_2, R.string.praise_3)
        val PRAISES_SCROLL = listOf(R.string.praise_scroll_1, R.string.praise_scroll_2, R.string.praise_scroll_3)
    }

    private var lastIdea: MonkeyIdea? = null
    private val last = mutableMapOf<List<Int>, Int>()

    /** Null if the user has switched off all that fit this time. */
    fun idea(time: DayTime): MonkeyIdea? {
        val all = choice().of(time)
        return (all - setOfNotNull(lastIdea)).ifEmpty { all }.randomOrNull(random)?.also { lastIdea = it }
    }

    /** The first line. All but the praise have a place for the name of the app and one for the time. */
    @StringRes
    fun title(reminder: Reminder): Int {
        val scrolls = reminder.app in ScrollApps
        return pick(
            when (reminder.kind) {
                ReminderKind.BREAK -> if (scrolls) BREAKS_SCROLL else BREAKS
                ReminderKind.ASK ->
                    if (reminder.isAgain) if (scrolls) QUESTIONS_AGAIN_SCROLL else QUESTIONS_AGAIN
                    else if (scrolls) QUESTIONS_SCROLL else QUESTIONS
                ReminderKind.PRAISE -> if (scrolls) PRAISES_SCROLL else PRAISES
                ReminderKind.OPENED_LESS -> if (reminder.minutes == 0) return R.string.opened_none else OPENED_LESS
                ReminderKind.OPENED_MORE -> OPENED_MORE
                ReminderKind.CLOSED_LESS -> CLOSED_LESS
                ReminderKind.LEFT_LATE -> if (scrolls) LEFT_LATE_SCROLL else LEFT_LATE
                ReminderKind.WELCOME_TODAY ->
                    if (reminder.minutes == 0) return R.string.welcome_none
                    else if (scrolls) WELCOME_TODAY_SCROLL else WELCOME_TODAY
                ReminderKind.WELCOME_YESTERDAY ->
                    if (reminder.minutes == 0) return R.string.opened_none
                    else if (scrolls) WELCOME_YESTERDAY_SCROLL else OPENED_LESS
            }
        )
    }

    /** Below a comparison. The ones for the end of an app have a place for the earlier time. */
    @StringRes
    fun below(reminder: Reminder): Int = when (reminder.kind) {
        ReminderKind.OPENED_MORE -> pick(NEW_DAY)
        ReminderKind.CLOSED_LESS ->
            if (reminder.minutes * 20 in reminder.before * 9..reminder.before * 11) R.string.closed_half else R.string.closed_before
        ReminderKind.WELCOME_TODAY -> if (reminder.minutes == 0) R.string.closed_before else pick(CHEERS)
        ReminderKind.WELCOME_YESTERDAY -> pick(CHEERS)
        else -> pick(KEEP_UP)
    }

    /** Below the question. */
    @StringRes
    fun stop(): Int = pick(STOPS)

    /** Above the minutes to choose from. */
    @StringRes
    fun more(reminder: Reminder): Int = pick(if (reminder.app in ScrollApps) MORES_SCROLL else MORES)

    private fun pick(all: List<Int>): Int = all.filter { it != last[all] }.random(random).also { last[all] = it }
}
