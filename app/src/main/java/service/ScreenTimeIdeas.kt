package com.example.virtualcompanion.service

import android.content.Context
import androidx.annotation.StringRes
import com.example.virtualcompanion.R
import com.example.virtualcompanion.service.MonkeyBrain.DayTime
import com.example.virtualcompanion.service.MonkeyMovementController.Stage
import kotlin.random.Random

/** What the user could do instead for a moment, and when. If the monkey can, it does the same: [move]. */
enum class ScreenTimeIdea(@StringRes val text: Int, val move: Stage?, vararg val times: DayTime) {
    STRETCH(R.string.idea_stretch, Stage.STRETCH, DayTime.MORNING, DayTime.DAY, DayTime.EVENING),
    WATER(R.string.idea_water, null, DayTime.MORNING, DayTime.DAY, DayTime.EVENING),
    WINDOW(R.string.idea_window, Stage.LOOK_AROUND, DayTime.MORNING, DayTime.DAY),
    SHORT_BREAK(R.string.idea_break, Stage.YAWN, DayTime.DAY),
    WALK(R.string.idea_walk, null, DayTime.DAY, DayTime.EVENING),
    TEA(R.string.idea_tea, null, DayTime.EVENING),
    EYES(R.string.idea_eyes, Stage.YAWN, DayTime.EVENING, DayTime.NIGHT),
    BED(R.string.idea_bed, Stage.YAWN, DayTime.NIGHT)
}

/** "15 minutes" or "1 h 10 min". */
internal fun minutesText(context: Context, minutes: Int): String =
    if (minutes < 60) context.resources.getQuantityString(R.plurals.minutes, minutes, minutes)
    else if (minutes % 60 == 0) context.resources.getQuantityString(R.plurals.hours, minutes / 60, minutes / 60)
    else context.getString(R.string.hours_minutes, minutes / 60, minutes % 60)

/** Chooses ideas and words, and does not take the same ones twice in a row. */
class ScreenTimeWords(private val random: Random = Random.Default) {
    private companion object {
        val BREAKS = listOf(R.string.break_1, R.string.break_2, R.string.break_3)
        val QUESTIONS = listOf(R.string.ask_1, R.string.ask_2)
        val QUESTIONS_AGAIN = listOf(R.string.ask_again_1, R.string.ask_again_2)
        val PRAISES = listOf(R.string.praise_1, R.string.praise_2, R.string.praise_3)
    }

    private var lastIdea: ScreenTimeIdea? = null
    private val last = mutableMapOf<List<Int>, Int>()

    fun idea(time: DayTime): ScreenTimeIdea =
        ScreenTimeIdea.entries.filter { time in it.times && it != lastIdea }.random(random).also { lastIdea = it }

    /** The first line. All but the praise have a place for the name of the app and one for the time. */
    @StringRes
    fun title(reminder: Reminder): Int {
        val all = when (reminder.kind) {
            ReminderKind.BREAK -> BREAKS
            ReminderKind.ASK -> if (reminder.isAgain) QUESTIONS_AGAIN else QUESTIONS
            ReminderKind.PRAISE -> PRAISES
        }
        return all.filter { it != last[all] }.random(random).also { last[all] = it }
    }
}
