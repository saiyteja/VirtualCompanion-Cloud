package com.example.virtualcompanion.service

import android.content.Context
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * What is kept of one day: how long the apps were used, in milliseconds, how often the user has [closed] one by themselves,
 * and how often they have [added] time. [isWhole] means that nothing of the day is missing.
 */
data class ScreenDay(
    val date: LocalDate, val used: Map<String, Long> = emptyMap(), val closed: Int = 0, val added: Int = 0,
    val isWhole: Boolean = false
) {
    fun minutes(app: String): Int = ((used[app] ?: 0L) / 60_000L).toInt()
}

/** The days by their date, as text and together with what the usage list of Android says. */
object DayBook {
    /** Older days are forgotten. */
    private const val KEEP_DAYS = 92L

    fun write(days: Map<LocalDate, ScreenDay>): String = days.values.sortedBy { it.date }.joinToString("\n") { d ->
        listOf(
            d.date, d.closed, d.added, if (d.isWhole) 1 else 0, d.used.entries.joinToString(",") { "${it.key}=${it.value}" }
        ).joinToString("|")
    }

    /** What cannot be read is left out. */
    fun read(text: String): Map<LocalDate, ScreenDay> = text.lines().mapNotNull { line ->
        val parts = line.split("|")
        val date = runCatching { LocalDate.parse(parts[0]) }.getOrNull()
        if (date == null || parts.size != 5) return@mapNotNull null
        val used = parts[4].split(",").mapNotNull { entry ->
            val ms = entry.substringAfter("=", "").toLongOrNull()
            if (ms == null) null else entry.substringBefore("=") to ms
        }
        ScreenDay(date, used.toMap(), parts[1].toIntOrNull() ?: 0, parts[2].toIntOrNull() ?: 0, parts[3] == "1")
    }.associateBy { it.date }

    /**
     * Adds what was [read] from the usage list. Android forgets its entries after some days, beginning with the oldest, so
     * the longer time of both is the right one.
     */
    fun merge(kept: Map<LocalDate, ScreenDay>, read: Collection<ScreenDay>, today: LocalDate): Map<LocalDate, ScreenDay> {
        val all = kept.toMutableMap()
        for (new in read) {
            val old = all[new.date] ?: ScreenDay(new.date)
            val used = (old.used.keys + new.used.keys).associateWith { maxOf(old.used[it] ?: 0L, new.used[it] ?: 0L) }
            all[new.date] = old.copy(used = used, isWhole = old.isWhole || new.isWhole)
        }
        return all.filterKeys { it > today.minusDays(KEEP_DAYS) }
    }

    /** Counts the entries of the usage list for every day from [first] to the day of [nowMs], for all apps or only for these. */
    fun count(events: List<AppEvent>, first: LocalDate, nowMs: Long, zone: ZoneId, only: Set<String>? = null): List<ScreenDay> {
        val log = UsageLog(keepMs = Long.MAX_VALUE)
        events.forEach(log::on)
        val apps = if (only == null) log.apps else log.apps intersect only
        val from = events.firstOrNull()?.timeMs ?: Long.MAX_VALUE
        val today = Instant.ofEpochMilli(nowMs).atZone(zone).toLocalDate()
        return generateSequence(first) { it.plusDays(1) }.takeWhile { it <= today }.map { date ->
            val start = date.startMs(zone)
            val end = minOf(date.plusDays(1).startMs(zone), nowMs)
            val used = apps.associateWith { log.timeOf(it, start, end) }.filterValues { it > 0L }
            ScreenDay(date, used, isWhole = from <= start && date < today)
        }.toList()
    }
}

internal fun LocalDate.startMs(zone: ZoneId = ZoneId.systemDefault()): Long = atStartOfDay(zone).toInstant().toEpochMilli()

/** What is known of the two days before today. A day of which something is missing is null. */
class DaysBefore(
    private val yesterday: ScreenDay?, private val dayBefore: ScreenDay?, private val log: UsageLog, private val yesterdayMs: Long,
    private val todayMs: Long
) {
    fun yesterday(app: String): Long? = yesterday?.let { it.used[app] ?: 0L }

    fun dayBefore(app: String): Long? = dayBefore?.let { it.used[app] ?: 0L }

    /** Only the part of yesterday until the same time of the day, because the whole day would not be fair. */
    fun yesterdayUntil(app: String, sinceMidnightMs: Long): Long? =
        if (yesterday == null) null else log.timeOf(app, yesterdayMs, minOf(yesterdayMs + sinceMidnightMs, todayMs))
}

/** Keeps the days on this phone. Nothing of it is sent. Used by the page and by the companion, in different threads. */
internal object ScreenTimeDays {
    private const val KEY = "screen_time_days"

    /** Android keeps its list for about a week. */
    private const val READ_DAYS = 8L

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    @Synchronized
    fun read(context: Context): Map<LocalDate, ScreenDay> = DayBook.read(prefs(context).getString(KEY, null) ?: "")

    @Synchronized
    private fun change(context: Context, change: (Map<LocalDate, ScreenDay>) -> Map<LocalDate, ScreenDay>): Map<LocalDate, ScreenDay> {
        val new = change(read(context))
        prefs(context).edit().putString(KEY, DayBook.write(new)).apply()
        return new
    }

    /** The user has closed an app by themselves, or has added time. */
    fun count(context: Context, closed: Int = 0, added: Int = 0) {
        val today = LocalDate.now()
        change(context) { days ->
            val day = days[today] ?: ScreenDay(today)
            days + (today to day.copy(closed = day.closed + closed, added = day.added + added))
        }
    }

    /** Reads the last days from the usage list and keeps the time of these [apps]. Takes a moment, so not on the main thread. */
    fun update(context: Context, apps: Set<String>): Map<LocalDate, ScreenDay> = update(context, apps, readAll(context))

    private fun readAll(context: Context): List<AppEvent> =
        UsageReader(context).read(LocalDate.now().minusDays(READ_DAYS).startMs(), System.currentTimeMillis())

    private fun update(context: Context, apps: Set<String>, events: List<AppEvent>): Map<LocalDate, ScreenDay> {
        val today = LocalDate.now()
        val counted = DayBook.count(events, today.minusDays(READ_DAYS), System.currentTimeMillis(), ZoneId.systemDefault(), apps)
        return change(context) { DayBook.merge(it, counted, today) }
    }

    /** Also keeps the days, see [update]. */
    fun before(context: Context, apps: Set<String>): DaysBefore {
        val events = readAll(context)
        val days = update(context, apps, events)
        val today = LocalDate.now()
        val yesterday = today.minusDays(1)
        val log = UsageLog(keepMs = Long.MAX_VALUE)
        events.filter { it.timeMs in yesterday.minusDays(1).startMs()..today.startMs() }.forEach(log::on)
        return DaysBefore(
            days[yesterday]?.takeIf { it.isWhole }, days[yesterday.minusDays(1)]?.takeIf { it.isWhole }, log,
            yesterday.startMs(), today.startMs()
        )
    }

    /** Today until now, with all apps. */
    fun today(context: Context): ScreenDay {
        val today = LocalDate.now()
        val now = System.currentTimeMillis()
        val events = UsageReader(context).read(today.startMs() - BEFORE_MIDNIGHT_MS, now)
        val day = DayBook.count(events, today, now, ZoneId.systemDefault()).single()
        val kept = read(context)[today]
        return day.copy(closed = kept?.closed ?: 0, added = kept?.added ?: 0)
    }
}
