package com.example.virtualcompanion.service

import kotlin.math.max
import kotlin.math.min

/** One entry of Android's usage list. [app] is null if everything is closed, for example because the screen went off. */
data class AppEvent(val app: String?, val screen: String?, val timeMs: Long, val isOpened: Boolean)

/** How long an app was used without a real break, and since when. */
data class Sitting(val startMs: Long, val usedMs: Long)

/** Knows from the entries which app is in front and when each app was in front before. */
class UsageLog(private val keepMs: Long = 30 * 3_600_000L) {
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

    /** All apps that were in front. */
    val apps: Set<String>
        get() = stays.mapTo(mutableSetOf()) { it.app }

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
        while (stays.size > 1 && stays.first().toMs < event.timeMs - keepMs) stays.removeFirst()
    }

    private fun close(timeMs: Long) {
        if (isOpen) stays.last().toMs = timeMs
        isOpen = false
    }

    private fun endOf(stay: Stay, nowMs: Long) = if (isOpen && stay === stays.last()) max(nowMs, stay.fromMs) else stay.toMs

    /** How long this app was in front from [sinceMs] to [nowMs]. */
    fun timeOf(app: String, sinceMs: Long, nowMs: Long): Long =
        stays.sumOf { if (it.app == app) (min(endOf(it, nowMs), nowMs) - max(it.fromMs, sinceMs)).coerceAtLeast(0L) else 0L }

    /** The use that goes on until now. A time without this app that is shorter than [breakMs] does not end it. */
    fun sittingOf(app: String, sinceMs: Long, nowMs: Long, breakMs: Long): Sitting {
        var start = nowMs
        var used = 0L
        for (stay in stays.asReversed()) {
            if (stay.app != app) continue
            val end = endOf(stay, nowMs)
            if (start - end >= breakMs || end < sinceMs) break
            start = max(stay.fromMs, sinceMs)
            used += end - start
        }
        return Sitting(start, used)
    }
}

/**
 * Apps of which the user wants to use less. They have the same times, but each app has them for itself: the use of one
 * does not count for the others. [name] is null for a single app with its own times.
 * After [breakMin] minutes without a break comes a small message, and after [askMin] minutes of a day the question how
 * much longer it should be. [kind] is set for the ready-made categories, and [picture] is what the user has chosen for an own
 * one.
 */
data class AppGroup(
    val id: Int, val name: String?, val apps: List<String>, val breakMin: Int = BREAK_MIN, val askMin: Int = ASK_MIN,
    val kind: AppKind? = null, val picture: String? = null
) {
    /** Only sorted: no times, no messages, and not on the dashboard. */
    val isQuiet: Boolean
        get() = kind?.isQuiet == true

    /** The times are as proposed for this category. */
    val hasUsualTimes: Boolean
        get() = breakMin == (kind?.breakMin ?: BREAK_MIN) && askMin == (kind?.askMin ?: ASK_MIN)

    fun withUsualTimes() = copy(breakMin = kind?.breakMin ?: BREAK_MIN, askMin = kind?.askMin ?: ASK_MIN)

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

    fun addTogether(all: List<AppGroup>, apps: List<String>, name: String, picture: String? = null): List<AppGroup> =
        if (apps.isEmpty()) all else all.without(apps) + AppGroup(all.freeId(), name, apps, picture = picture)

    /**
     * Puts the apps into their categories: those that are in no group yet, and those of the groups that were proposed by
     * the first version and never changed ([isOld]). What the user has made stays as it is.
     */
    fun sort(
        all: List<AppGroup>, found: Map<AppKind, List<String>>, name: (AppKind) -> String, isOld: (AppGroup) -> Boolean = { false }
    ): List<AppGroup> {
        val fixed = all.filterNot(isOld).flatMapTo(mutableSetOf()) { it.apps }
        var groups = all
        for (kind in AppKind.entries) {
            val apps = found[kind].orEmpty() - fixed
            if (apps.isEmpty()) continue
            val old = groups.find { it.kind == kind }
            groups = if (old != null) addTo(groups, old.id, apps)
            else groups.without(apps) + AppGroup(maxOf(groups.freeId(), all.freeId()), name(kind), apps, kind = kind).withUsualTimes()
        }
        return groups
    }

    fun removeGroup(all: List<AppGroup>, id: Int): List<AppGroup> = all.filter { it.id != id }

    fun addEach(all: List<AppGroup>, apps: List<String>): List<AppGroup> =
        all.without(apps) + apps.mapIndexed { i, app -> AppGroup(all.freeId() + i, null, listOf(app)) }

    fun addTo(all: List<AppGroup>, id: Int, apps: List<String>): List<AppGroup> =
        all.map { if (it.id == id) it.copy(apps = it.apps + (apps - it.apps.toSet())) else it.copy(apps = it.apps - apps.toSet()) }
            .filter { it.apps.isNotEmpty() }

    /** Takes one app out of its group; it keeps the times until the user changes them. */
    fun single(all: List<AppGroup>, app: String): List<AppGroup> {
        val old = all.find { app in it.apps } ?: return all
        return all.without(listOf(app)) + old.copy(id = all.freeId(), name = null, apps = listOf(app), kind = null, picture = null)
    }

    fun remove(all: List<AppGroup>, app: String): List<AppGroup> = all.without(listOf(app))

    fun write(all: List<AppGroup>): String = all.joinToString("\n") {
        val look = listOf(it.id, it.kind?.name.orEmpty(), it.picture.orEmpty()).joinToString(":")
        listOf(look, it.breakMin, it.askMin, it.apps.joinToString(","), it.name?.replace('\n', ' ') ?: "").joinToString("|")
    }

    /** What cannot be read is left out. A group always has a name, so an empty one stands for none. */
    fun read(text: String): List<AppGroup> = text.lines().mapNotNull { line ->
        val parts = line.split("|", limit = 5)
        if (parts.size < 5) return@mapNotNull null
        val apps = parts[3].split(",").filter { it.isNotEmpty() }
        // the first version had only the number
        val look = parts[0].split(":")
        AppGroup(
            look[0].toIntOrNull() ?: return@mapNotNull null, parts[4].ifEmpty { null }, apps,
            parts[1].toIntOrNull() ?: AppGroup.BREAK_MIN, parts[2].toIntOrNull() ?: AppGroup.ASK_MIN,
            AppKind.entries.find { it.name == look.getOrNull(1) }, look.getOrNull(2)?.ifEmpty { null }
        ).takeIf { apps.isNotEmpty() }
    }
}

enum class ReminderKind {
    /** A small message after some time without a break. It goes away by itself. */
    BREAK,

    /** The time for this day is over: the user says how much longer it should be. */
    ASK,

    /** The user has left the app by themselves soon after one of the others. */
    PRAISE,

    /** An app was opened for the first time today: yesterday it was used less than the day before. */
    OPENED_LESS,

    /** The same, but it was used more. */
    OPENED_MORE,

    /** The user has left an app, and until now it was used less than yesterday until the same time. */
    CLOSED_LESS,

    /** The time was over, but the app was in full screen, where the companion is not shown. So it says it afterwards. */
    LEFT_LATE,

    /** Good news after an unlock: until now an app was used less than yesterday until the same time. */
    WELCOME_TODAY,

    /** The same about yesterday and the day before. */
    WELCOME_YESTERDAY;

    val isWelcome: Boolean
        get() = this == WELCOME_TODAY || this == WELCOME_YESTERDAY

    /** Said on the home screen, and not about the app in front. */
    val isAtHome: Boolean
        get() = this == PRAISE || this == CLOSED_LESS || this == LEFT_LATE || isWelcome
}

/**
 * What the companion has to say. [app] is the one in front, and [minutes] is how long it was used. If it compares two days,
 * [before] is the time of the earlier one.
 */
class Reminder(
    val kind: ReminderKind, val group: AppGroup, val app: String, val minutes: Int,
    /** The user has already asked for more time today. */
    val isAgain: Boolean = false,
    val isTest: Boolean = false,
    val before: Int = 0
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

        /** After it was said on the home screen only then. */
        const val MUCH_LATER_MIN = 15

        /** The app should be on the screen first. */
        const val SETTLE_MS = 3_000L

        /** Who leaves within this time after a message has stopped by themselves. */
        const val PRAISE_MS = 90_000L

        /** No small message so shortly before the question, in minutes. */
        private const val TOO_CLOSE_MIN = 3

        /** Less is no difference. */
        const val DIFFERENCE_MS = 5 * 60_000L

        /** What it says when an app is opened would be odd later. */
        private const val JUST_OPENED_MS = 60_000L

        /** So long it does not compare again when the same app is left. */
        const val CLOSED_AGAIN_MS = 3 * 3_600_000L
        private const val JUST_LEFT_MS = 10_000L

        /** Good news after an unlock: not after a short look away, and not too often. */
        const val WELCOME_AFTER_MS = 5 * 60_000L
        const val WELCOME_AGAIN_MS = 4 * 3_600_000L
        const val WELCOMES_A_DAY = 2
        const val WELCOME_DIFFERENCE_MS = 10 * 60_000L

        /** So long after the unlock it can begin, and so long it may wait for the monkey. */
        private const val JUST_UNLOCKED_MS = 20_000L
        private const val WELCOME_WAITS_MS = 45_000L

        /** Later on the day, yesterday is no news any more. */
        private const val YESTERDAY_UNTIL_MS = 12 * 3_600_000L
    }

    /** [openedDay] is the start of the day when it compared at the opening, [closedMs] the last time it did when leaving. */
    private class Mark(
        var askAtMs: Long = 0L, var sittingStart: Long = 0L, var breaks: Long = 0L, var openedDay: Long = 0L, var closedMs: Long = 0L
    )

    private class Hope(val group: AppGroup, val app: String, val untilMs: Long, val isTest: Boolean = false)
    private class Left(val group: AppGroup, val app: String, val seenMs: Long)

    /** For every app. */
    private val marks = mutableMapOf<String, Mark>()
    private var sinceMs = Long.MIN_VALUE
    private var hope: Hope? = null
    private var left: Left? = null
    private var unlockedMs: Long? = null
    private var welcomeMs = 0L
    private var welcomes = 0
    private var dueBreak = Sitting(0L, 0L) to 0L
    private var usedMs = 0L
    private var minuteMs = 60_000L

    /** Null if there is nothing to say, or not any more. */
    var reminder: Reminder? = null
        private set
    private var isShown = false
    private var isClosing = false
    private var wasInFullScreen = false

    init {
        val lines = saved.split(";")
        val day = lines.first().split(",").map { it.toLongOrNull() }
        day.first()?.let { sinceMs = it }
        welcomeMs = day.getOrNull(1) ?: 0L
        welcomes = day.getOrNull(2)?.toInt() ?: 0
        for (line in lines.drop(1)) {
            val n = line.split(",")
            // the first version had only four
            if (n.size == 4 || n.size == 6) marks[n[0]] = n.map { it.toLongOrNull() ?: 0L }
                .let { Mark(it[1], it[2], it[3], it.getOrElse(4) { 0L }, it.getOrElse(5) { 0L }) }
        }
    }

    /** To be kept, so that the same is not said twice when Android starts the app again. */
    fun save(): String =
        (listOf("$sinceMs,$welcomeMs,$welcomes") + marks.map { (app, m) ->
            "$app,${m.askAtMs},${m.sittingStart},${m.breaks},${m.openedDay},${m.closedMs}"
        }).joinToString(";")

    /** The user is back after [awayMs]. */
    fun onUnlocked(awayMs: Long, nowMs: Long) {
        unlockedMs = if (awayMs >= WELCOME_AFTER_MS) nowMs else null
    }

    fun onLocked() {
        unlockedMs = null
        end()
    }

    /**
     * [sinceMs] is the start of the day. For testing a minute can be shorter than it is. Without [before] it does not
     * compare with other days. While an app [isFullScreen] nothing can be shown.
     */
    fun look(
        log: UsageLog, groups: List<AppGroup>, sinceMs: Long, nowMs: Long, isHome: Boolean, minuteMs: Long = 60_000L,
        before: DaysBefore? = null, isFullScreen: Boolean = false
    ) {
        this.minuteMs = minuteMs
        if (sinceMs != this.sinceMs) {
            this.sinceMs = sinceMs
            marks.values.forEach { it.askAtMs = 0L }
            welcomes = 0
        }
        val app = log.openApp
        val group = groups.find { app in it.apps }
        if (group != null && app != null) usedMs = log.timeOf(app, sinceMs, nowMs)
        val current = reminder
        val isOver = when {
            current == null -> false
            isClosing -> isHome
            current.isTest -> false
            current.kind.isWelcome && !isShown && nowMs - (unlockedMs ?: 0L) > WELCOME_WAITS_MS -> true
            current.kind.isAtHome -> !isHome
            else -> group?.id != current.group.id || app != current.app
        }
        if (isFullScreen && current?.kind == ReminderKind.ASK && !isShown) wasInFullScreen = true
        if (isOver) {
            val isLate = isHome && wasInFullScreen && !isShown && current?.kind == ReminderKind.ASK && !current.isTest
            end()
            if (isLate) reminder = Reminder(ReminderKind.LEFT_LATE, current.group, current.app, current.minutes)
        }
        val hoped = hope != null
        hope?.let {
            if (nowMs > it.untilMs) hope = null
            else if (isHome && reminder == null) {
                hope = null
                reminder = Reminder(ReminderKind.PRAISE, it.group, it.app, 0, isTest = it.isTest)
            }
        }
        // while it has to wait, for example because the user is typing, the minutes go on, but it is not taken back
        val waits = reminder.let { it == null || !isShown && !it.isTest && !it.kind.isAtHome }
        if (waits && group != null && app != null && nowMs - log.openSinceMs >= SETTLE_MS) {
            val due = due(log, group, app, nowMs)
            if (due != null && (due.kind != reminder?.kind || due.minutes != reminder?.minutes)) {
                reminder = due
                isShown = false
            }
        }
        // who goes straight on to an app has other things in mind
        if (app != null && !isHome) unlockedMs = null
        if (before != null && reminder == null && !hoped) {
            reminder = compare(log, before, group, app, nowMs, isHome) ?: if (isHome) welcome(log, before, groups, nowMs) else null
        }
        left = if (group != null && app != null) Left(group, app, nowMs) else left?.takeIf { app == null }
    }

    private fun compare(log: UsageLog, before: DaysBefore, group: AppGroup?, app: String?, nowMs: Long, isHome: Boolean): Reminder? {
        fun minutes(ms: Long) = (ms / 60_000L).toInt()
        if (group != null && app != null) {
            if (nowMs - log.openSinceMs !in SETTLE_MS..JUST_OPENED_MS || marks[app]?.openedDay == sinceMs) return null
            val yesterday = before.yesterday(app) ?: return null
            val dayBefore = before.dayBefore(app) ?: return null
            val kind = when {
                dayBefore - yesterday >= DIFFERENCE_MS -> ReminderKind.OPENED_LESS
                yesterday - dayBefore >= DIFFERENCE_MS -> ReminderKind.OPENED_MORE
                else -> return null
            }
            return Reminder(kind, group, app, minutes(yesterday), before = minutes(dayBefore))
        }
        val it = left?.takeIf { isHome && nowMs - it.seenMs < JUST_LEFT_MS } ?: return null
        if (nowMs - (marks[it.app]?.closedMs ?: 0L) < CLOSED_AGAIN_MS) return null
        val today = log.timeOf(it.app, sinceMs, nowMs)
        val yesterday = before.yesterdayUntil(it.app, nowMs - sinceMs) ?: return null
        if (today < 60_000L || yesterday - today < DIFFERENCE_MS) return null
        return Reminder(ReminderKind.CLOSED_LESS, it.group, it.app, minutes(today), before = minutes(yesterday))
    }

    private class Saving(val group: AppGroup, val app: String, val nowMs: Long, val beforeMs: Long) {
        val ms: Long get() = beforeMs - nowMs
    }

    /** Only good news, about the app with the most of it, and only if it is not worse with the others. */
    private fun welcome(log: UsageLog, before: DaysBefore, groups: List<AppGroup>, nowMs: Long): Reminder? {
        val unlocked = unlockedMs ?: return null
        if (nowMs - unlocked > JUST_UNLOCKED_MS || welcomes >= WELCOMES_A_DAY || nowMs - welcomeMs < WELCOME_AGAIN_MS) return null
        fun best(used: (String) -> Long?, usedBefore: (String) -> Long?, isNews: (AppGroup, String, Long) -> Boolean): Saving? {
            val all = groups.flatMap { group ->
                group.apps.map { Saving(group, it, used(it) ?: return null, usedBefore(it) ?: return null) }
            }
            if (all.sumOf { it.ms } < WELCOME_DIFFERENCE_MS) return null
            return all.filter { it.ms >= WELCOME_DIFFERENCE_MS && isNews(it.group, it.app, it.nowMs) }.maxByOrNull { it.ms }
        }

        fun tell(kind: ReminderKind, it: Saving) =
            Reminder(kind, it.group, it.app, (it.nowMs / 60_000L).toInt(), before = (it.beforeMs / 60_000L).toInt())
        // what was already said when the app was opened or left is not said again
        if (welcomes == 0 && nowMs - sinceMs < YESTERDAY_UNTIL_MS) {
            best(before::yesterday, before::dayBefore) { _, app, _ -> marks[app]?.openedDay != sinceMs }
                ?.let { return tell(ReminderKind.WELCOME_YESTERDAY, it) }
        }
        return best({ log.timeOf(it, sinceMs, nowMs) }, { before.yesterdayUntil(it, nowMs - sinceMs) }) { group, app, used ->
            used < group.askMin * minuteMs && nowMs - (marks[app]?.closedMs ?: 0L) >= CLOSED_AGAIN_MS
        }?.let { tell(ReminderKind.WELCOME_TODAY, it) }
    }

    private fun due(log: UsageLog, group: AppGroup, app: String, nowMs: Long): Reminder? {
        val mark = marks.getOrPut(app) { Mark() }
        val askAt = max(group.askMin * minuteMs, mark.askAtMs)
        val sitting = log.sittingOf(app, sinceMs, nowMs, max(BREAK_MINUTES * minuteMs, SETTLE_MS * 2))
        val breaks = sitting.usedMs / (group.breakMin * minuteMs)
        dueBreak = sitting to breaks
        if (usedMs >= askAt) return Reminder(
            ReminderKind.ASK, group, app, (usedMs / minuteMs).toInt(), isAgain = mark.askAtMs > 0L
        )
        // from the first question on there are only questions
        if (usedMs >= group.askMin * minuteMs || askAt - usedMs < TOO_CLOSE_MIN * minuteMs) return null
        val said = if (mark.sittingStart == sitting.startMs) mark.breaks else 0L
        if (breaks <= said) return null
        return Reminder(ReminderKind.BREAK, group, app, (sitting.usedMs / minuteMs).toInt())
    }

    /** The user can read it now. */
    fun onShown(nowMs: Long) {
        val r = reminder ?: return
        isShown = true
        if (r.isTest) return
        if (r.kind.isWelcome) {
            welcomeMs = nowMs
            welcomes++
        }
        val mark = marks.getOrPut(r.app) { Mark() }
        when (r.kind) {
            ReminderKind.PRAISE -> Unit
            ReminderKind.LEFT_LATE -> askAgainIn(r, MUCH_LATER_MIN)
            ReminderKind.OPENED_LESS, ReminderKind.OPENED_MORE, ReminderKind.WELCOME_YESTERDAY -> mark.openedDay = sinceMs
            ReminderKind.CLOSED_LESS, ReminderKind.WELCOME_TODAY -> mark.closedMs = nowMs
            ReminderKind.BREAK, ReminderKind.ASK -> {
                mark.sittingStart = dueBreak.first.startMs
                mark.breaks = dueBreak.second
                hope = Hope(r.group, r.app, nowMs + PRAISE_MS)
            }
        }
    }

    /** The user wants so many more minutes. Who stops before they are over is praised too. */
    fun onAnswer(minutes: Int, nowMs: Long) {
        val r = reminder ?: return
        if (r.isTest) return
        askAgainIn(r, minutes)
        hope = Hope(r.group, r.app, nowMs + max(minutes * minuteMs, PRAISE_MS))
    }

    /** The user closes the app and is on the way to the home screen, where this is praised. Until then nothing else is said. */
    fun onClose(nowMs: Long) {
        val r = reminder ?: return
        isClosing = true
        hope = Hope(r.group, r.app, nowMs + PRAISE_MS, r.isTest)
    }

    /** The user has not answered the question. */
    fun onNoAnswer() {
        reminder?.let { if (!it.isTest) askAgainIn(it, LATER_MIN) }
    }

    private fun askAgainIn(r: Reminder, minutes: Int) {
        marks.getOrPut(r.app) { Mark() }.askAtMs = usedMs + minutes * minuteMs
    }

    /** Nobody can see it any more, because of full screen. A question will come again, a message was seen. */
    fun onHidden() {
        if (isShown && !isClosing) end()
    }

    /** Everything is said, or the phone was locked. */
    fun end() {
        reminder = null
        wasInFullScreen = false
        isShown = false
        isClosing = false
    }

    /** For testing: as if this happened now. */
    fun pretend(test: Reminder) {
        end()
        reminder = test
    }
}
