package com.example.virtualcompanion.service

import kotlin.math.max

/** One entry of Android's usage list. [app] is null if everything is closed, for example because the screen went off. */
data class AppEvent(val app: String?, val screen: String?, val timeMs: Long, val isOpened: Boolean)

/** How long some apps were used without a real break, and since when. */
data class Sitting(val startMs: Long, val usedMs: Long)

/** Knows from the entries which app is in front and when each app was in front before. */
class UsageLog {
    private companion object {
        const val KEEP_MS = 30 * 3_600_000L
    }

    private class Stay(val app: String, val fromMs: Long, var toMs: Long)

    private val stays = ArrayDeque<Stay>()
    private var latestMs = Long.MIN_VALUE
    private var screen: String? = null
    private var isOpen = false

    /** The app that was opened last, also if the screen is off now. Null until the first one was seen. */
    var front: String? = null
        private set

    /** The app that the user can see now. */
    val openApp: String?
        get() = if (isOpen) front else null

    /** Since when [openApp] is open. */
    val openSinceMs: Long
        get() = if (isOpen) stays.last().fromMs else Long.MAX_VALUE

    fun clear() {
        stays.clear()
        latestMs = Long.MIN_VALUE
        screen = null
        isOpen = false
        front = null
    }

    /** Must be called for every entry in its order; repeated and older entries do no harm. */
    fun on(event: AppEvent) {
        if (event.timeMs < latestMs) return
        latestMs = event.timeMs
        if (event.isOpened && event.app != null) {
            if (!isOpen || front != event.app) {
                close(event.timeMs)
                stays += Stay(event.app, event.timeMs, event.timeMs)
                isOpen = true
            }
            front = event.app
            screen = event.screen
        } else if (event.app == null || (event.app == front && event.screen == screen)) close(event.timeMs)
        while (stays.size > 1 && stays.first().toMs < event.timeMs - KEEP_MS) stays.removeFirst()
    }

    private fun close(timeMs: Long) {
        if (isOpen) stays.last().toMs = timeMs
        isOpen = false
    }

    private fun endOf(stay: Stay, nowMs: Long) = if (isOpen && stay === stays.last()) max(nowMs, stay.fromMs) else stay.toMs

    /** How long these apps were in front together since [sinceMs]. */
    fun timeOf(apps: Collection<String>, sinceMs: Long, nowMs: Long): Long =
        stays.sumOf { if (it.app in apps) (endOf(it, nowMs) - max(it.fromMs, sinceMs)).coerceAtLeast(0L) else 0L }

    /** The use that goes on until now. A time without these apps that is shorter than [breakMs] does not end it. */
    fun sittingOf(apps: Collection<String>, sinceMs: Long, nowMs: Long, breakMs: Long): Sitting {
        var start = nowMs
        var used = 0L
        for (stay in stays.asReversed()) {
            if (stay.app !in apps) continue
            val end = endOf(stay, nowMs)
            if (start - end >= breakMs || end < sinceMs) break
            start = max(stay.fromMs, sinceMs)
            used += end - start
        }
        return Sitting(start, used)
    }

    /** True if more than one of these apps was used since [sinceMs]. */
    fun usedSeveral(apps: Collection<String>, sinceMs: Long, nowMs: Long): Boolean =
        stays.filter { it.app in apps && endOf(it, nowMs) > sinceMs }.distinctBy { it.app }.size > 1
}

/**
 * Apps of which the user wants to use less. They share one timer. [name] is null for a single app with its own timer.
 * After [breakMin] minutes without a break comes a small message, and after [askMin] minutes of a day the question how
 * much longer it should be.
 */
data class AppGroup(
    val id: Int, val name: String?, val apps: List<String>, val breakMin: Int = BREAK_MIN, val askMin: Int = ASK_MIN
) {
    companion object {
        const val BREAK_MIN = 15
        const val ASK_MIN = 30
        const val STEP_MIN = 5
        const val MOST_MIN = 240
    }
}

/** Changes to the list of groups. An app is never in two groups, and a group without apps goes away. */
object AppGroups {
    private fun List<AppGroup>.without(apps: Collection<String>) =
        map { it.copy(apps = it.apps - apps.toSet()) }.filter { it.apps.isNotEmpty() }

    private fun List<AppGroup>.freeId() = (maxOfOrNull { it.id } ?: 0) + 1

    fun addTogether(all: List<AppGroup>, apps: List<String>, name: String): List<AppGroup> =
        if (apps.isEmpty()) all else all.without(apps) + AppGroup(all.freeId(), name, apps)

    fun addEach(all: List<AppGroup>, apps: List<String>): List<AppGroup> =
        all.without(apps) + apps.mapIndexed { i, app -> AppGroup(all.freeId() + i, null, listOf(app)) }

    fun addTo(all: List<AppGroup>, id: Int, apps: List<String>): List<AppGroup> =
        all.map { if (it.id == id) it.copy(apps = it.apps + (apps - it.apps.toSet())) else it.copy(apps = it.apps - apps.toSet()) }
            .filter { it.apps.isNotEmpty() }

    /** Takes one app out of its group; it keeps the times but counts alone from now on. */
    fun single(all: List<AppGroup>, app: String): List<AppGroup> {
        val old = all.find { app in it.apps } ?: return all
        return all.without(listOf(app)) + old.copy(id = all.freeId(), name = null, apps = listOf(app))
    }

    fun remove(all: List<AppGroup>, app: String): List<AppGroup> = all.without(listOf(app))

    fun write(all: List<AppGroup>): String = all.joinToString("\n") {
        listOf(it.id, it.breakMin, it.askMin, it.apps.joinToString(","), it.name?.replace('\n', ' ') ?: "").joinToString("|")
    }

    /** What cannot be read is left out. A group always has a name, so an empty one stands for none. */
    fun read(text: String): List<AppGroup> = text.lines().mapNotNull { line ->
        val parts = line.split("|", limit = 5)
        if (parts.size < 5) return@mapNotNull null
        val apps = parts[3].split(",").filter { it.isNotEmpty() }
        AppGroup(
            parts[0].toIntOrNull() ?: return@mapNotNull null, parts[4].ifEmpty { null }, apps,
            parts[1].toIntOrNull() ?: AppGroup.BREAK_MIN, parts[2].toIntOrNull() ?: AppGroup.ASK_MIN
        ).takeIf { apps.isNotEmpty() }
    }
}

enum class ReminderKind {
    /** A small message after some time without a break. It goes away by itself. */
    BREAK,

    /** The time for this day is over: the user says how much longer it should be. */
    ASK,

    /** The user has left the app by themselves soon after one of the others. */
    PRAISE
}

/** What the companion has to say. [app] is the one in front, [isShared] means that [minutes] counts several of the group. */
class Reminder(
    val kind: ReminderKind, val group: AppGroup, val app: String, val minutes: Int, val isShared: Boolean,
    /** The user has already asked for more time today. */
    val isAgain: Boolean = false,
    val isTest: Boolean = false
)

/**
 * Decides when the companion has something to say about the time in the chosen apps. It never closes an app: it only lets
 * the user notice, and is happy when they stop by themselves. Must be told what the companion has done with [reminder].
 */
class ScreenTimeCoach(saved: String = "") {
    companion object {
        /** So long without the apps counts as a real break, in minutes. */
        const val BREAK_MINUTES = 2

        /** An unanswered question comes back after so many minutes. */
        const val LATER_MIN = 5

        /** The app should be on the screen first. */
        const val SETTLE_MS = 3_000L

        /** Who leaves within this time after a message has stopped by themselves. */
        const val PRAISE_MS = 90_000L

        /** No small message so shortly before the question, in minutes. */
        private const val TOO_CLOSE_MIN = 3
    }

    private class Mark(var askAtMs: Long = 0L, var sittingStart: Long = 0L, var breaks: Long = 0L)
    private class Hope(val group: AppGroup, val app: String, val untilMs: Long)

    private val marks = mutableMapOf<Int, Mark>()
    private var sinceMs = Long.MIN_VALUE
    private var hope: Hope? = null
    private var dueBreak = Sitting(0L, 0L) to 0L
    private var usedMs = 0L
    private var minuteMs = 60_000L

    /** Null if there is nothing to say, or not any more. */
    var reminder: Reminder? = null
        private set
    private var isShown = false

    init {
        val lines = saved.split(";")
        lines.first().toLongOrNull()?.let { sinceMs = it }
        for (line in lines.drop(1)) {
            val n = line.split(",").map { it.toLongOrNull() ?: 0L }
            if (n.size == 4) marks[n[0].toInt()] = Mark(n[1], n[2], n[3])
        }
    }

    /** To be kept, so that the same is not said twice when Android starts the app again. */
    fun save(): String =
        (listOf("$sinceMs") + marks.map { (id, m) -> "$id,${m.askAtMs},${m.sittingStart},${m.breaks}" }).joinToString(";")

    /** [sinceMs] is the start of the day. For testing a minute can be shorter than it is. */
    fun look(log: UsageLog, groups: List<AppGroup>, sinceMs: Long, nowMs: Long, isHome: Boolean, minuteMs: Long = 60_000L) {
        this.minuteMs = minuteMs
        if (sinceMs != this.sinceMs) {
            this.sinceMs = sinceMs
            marks.values.forEach { it.askAtMs = 0L }
        }
        val app = log.openApp
        val group = groups.find { app in it.apps }
        if (group != null) usedMs = log.timeOf(group.apps, sinceMs, nowMs)
        val current = reminder
        if (current != null && !current.isTest) {
            val isOver = if (current.kind == ReminderKind.PRAISE) !isHome else group?.id != current.group.id
            if (isOver) end()
        }
        hope?.let {
            if (nowMs > it.untilMs) hope = null
            else if (isHome && reminder == null) {
                hope = null
                reminder = Reminder(ReminderKind.PRAISE, it.group, it.app, 0, isShared = false)
            }
        }
        // while it has to wait, for example because the user is typing, the minutes go on, but it is not taken back
        val waits = reminder.let { it == null || !isShown && !it.isTest && it.kind != ReminderKind.PRAISE }
        if (waits && group != null && app != null && nowMs - log.openSinceMs >= SETTLE_MS) {
            val due = due(log, group, app, nowMs)
            if (due != null && (due.kind != reminder?.kind || due.minutes != reminder?.minutes)) {
                reminder = due
                isShown = false
            }
        }
    }

    private fun due(log: UsageLog, group: AppGroup, app: String, nowMs: Long): Reminder? {
        val mark = marks.getOrPut(group.id) { Mark() }
        val askAt = max(group.askMin * minuteMs, mark.askAtMs)
        val sitting = log.sittingOf(group.apps, sinceMs, nowMs, max(BREAK_MINUTES * minuteMs, SETTLE_MS * 2))
        val breaks = sitting.usedMs / (group.breakMin * minuteMs)
        dueBreak = sitting to breaks
        if (usedMs >= askAt) return Reminder(
            ReminderKind.ASK, group, app, (usedMs / minuteMs).toInt(), log.usedSeveral(group.apps, sinceMs, nowMs),
            isAgain = mark.askAtMs > 0L
        )
        // from the first question on there are only questions
        if (usedMs >= group.askMin * minuteMs || askAt - usedMs < TOO_CLOSE_MIN * minuteMs) return null
        val said = if (mark.sittingStart == sitting.startMs) mark.breaks else 0L
        if (breaks <= said) return null
        return Reminder(
            ReminderKind.BREAK, group, app, (sitting.usedMs / minuteMs).toInt(),
            log.usedSeveral(group.apps, sitting.startMs, nowMs)
        )
    }

    /** The user can read it now. */
    fun onShown(nowMs: Long) {
        val r = reminder ?: return
        isShown = true
        if (r.isTest || r.kind == ReminderKind.PRAISE) return
        marks.getOrPut(r.group.id) { Mark() }.apply {
            sittingStart = dueBreak.first.startMs
            breaks = dueBreak.second
        }
        hope = Hope(r.group, r.app, nowMs + PRAISE_MS)
    }

    /** The user wants so many more minutes. Who stops before they are over is praised too. */
    fun onAnswer(minutes: Int, nowMs: Long) {
        val r = reminder ?: return
        if (r.isTest) return
        askAgainIn(r, minutes)
        hope = Hope(r.group, r.app, nowMs + max(minutes * minuteMs, PRAISE_MS))
    }

    /** The user has not answered the question. */
    fun onNoAnswer() {
        reminder?.let { if (!it.isTest) askAgainIn(it, LATER_MIN) }
    }

    private fun askAgainIn(r: Reminder, minutes: Int) {
        marks.getOrPut(r.group.id) { Mark() }.askAtMs = usedMs + minutes * minuteMs
    }

    /** Everything is said, or the phone was locked. */
    fun end() {
        reminder = null
        isShown = false
    }

    /** For testing: as if this happened now. */
    fun pretend(test: Reminder) {
        end()
        reminder = test
    }
}
