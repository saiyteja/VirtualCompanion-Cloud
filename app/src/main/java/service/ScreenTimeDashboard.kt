package com.example.virtualcompanion.service

import java.time.LocalDate

/** How the monkey feels about the day. It is never angry. */
enum class DayMood {
    /** Nothing was used yet. */
    FRESH,
    CALM,

    /** Much of the time is used. */
    BUSY,

    /** The user has closed an app by themselves. */
    PROUD,

    /** An app was used longer than planned. */
    WORRIED
}

/** An app and its minutes of today; after [limit] minutes the companion asks. */
data class AppUse(val app: String, val minutes: Int, val limit: Int)

/** One bar. [minutes] is null if the day is not known. */
data class DayUse(val date: LocalDate, val minutes: Int?, val apps: List<Pair<String, Int>>)

/** Everything the dashboard shows. All sums are made of the minutes that can be seen, so that they always fit together. */
data class Dashboard(
    val apps: List<AppUse>, val week: List<DayUse>, val closed: Int, val added: Int, val scrollApps: List<String>, val mood: DayMood
) {
    val minutes: Int = apps.sumOf { it.minutes }
    val limit: Int = apps.sumOf { it.limit }
    val scrollMinutes: Int = apps.filter { it.app in scrollApps }.sumOf { it.minutes }

    companion object {
        const val DAYS = 7
        private const val BUSY_PART = 0.7f

        /** [isThere] tells whether an app is still on the phone. */
        fun of(
            groups: List<AppGroup>, days: Map<LocalDate, ScreenDay>, today: ScreenDay, isThere: (String) -> Boolean
        ): Dashboard {
            val apps = groups.flatMap { group -> group.apps.filter(isThere).map { AppUse(it, today.minutes(it), group.askMin) } }
                .sortedByDescending { it.minutes }
            val week = (DAYS - 1 downTo 0).map { ago ->
                val date = today.date.minusDays(ago.toLong())
                val day = if (ago == 0) today else days[date]?.takeIf { it.isWhole }
                val used = apps.map { it.app to (day?.minutes(it.app) ?: 0) }.filter { it.second > 0 }.sortedByDescending { it.second }
                DayUse(date, if (day == null) null else used.sumOf { it.second }, used)
            }
            val minutes = apps.sumOf { it.minutes }
            val mood = when {
                minutes == 0 -> DayMood.FRESH
                apps.any { it.minutes > it.limit } -> DayMood.WORRIED
                today.closed > 0 -> DayMood.PROUD
                minutes > apps.sumOf { it.limit } * BUSY_PART -> DayMood.BUSY
                else -> DayMood.CALM
            }
            return Dashboard(apps, week, today.closed, today.added, apps.map { it.app }.filter { it in ScrollApps }, mood)
        }
    }
}
