package com.example.virtualcompanion.service

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class ScreenTimeDaysTest {
    private val min = 60_000L
    private val hour = 60 * min
    private val zone = ZoneId.of("Europe/Berlin")
    private val monday = LocalDate.of(2027, 1, 4)
    private val group = AppGroup(1, "Social media", listOf("insta", "face"))

    private fun use(app: String, from: Long, ms: Long) =
        listOf(AppEvent(app, "main", from, true), AppEvent(app, "main", from + ms, false))

    private fun at(date: LocalDate, hours: Long) = date.startMs(zone) + hours * hour

    // ------------------------------------------------------------ the days

    @Test
    fun everyDayHasItsOwnTime() {
        val events = use("insta", at(monday.minusDays(1), 20), 5 * min) + use("insta", at(monday, 10), 20 * min) +
            // over midnight
            use("face", at(monday.plusDays(1), 0) - 10 * min, 25 * min) + use("insta", at(monday.plusDays(1), 9), 7 * min)
        val days = DayBook.count(events, monday.minusDays(1), at(monday.plusDays(1), 12), zone)
        assertEquals(listOf(monday.minusDays(1), monday, monday.plusDays(1)), days.map { it.date })
        assertEquals(listOf(5, 20, 7), days.map { it.minutes("insta") })
        assertEquals(listOf(0, 10, 15), days.map { it.minutes("face") })
        // the list began in the evening of the first day, and the last one is not over
        assertEquals(listOf(false, true, false), days.map { it.isWhole })
    }

    @Test
    fun theDayOfTheClockChangeIsWhole() {
        val sunday = LocalDate.of(2027, 3, 28)
        val events = use("insta", at(sunday, 0) - hour, min) + use("insta", sunday.plusDays(1).startMs(zone) - 30 * min, 30 * min)
        val days = DayBook.count(events, sunday, at(sunday.plusDays(1), 5), zone)
        assertEquals(23 * hour, sunday.plusDays(1).startMs(zone) - sunday.startMs(zone))
        assertEquals(listOf(30, 0), days.map { it.minutes("insta") })
    }

    @Test
    fun whatAndroidForgetsIsKept() {
        val kept = mapOf(monday to ScreenDay(monday, mapOf("insta" to 40 * min, "face" to 5 * min), closed = 2, added = 1, isWhole = true))
        // only the evening is still in the list
        val read = listOf(ScreenDay(monday, mapOf("insta" to 10 * min, "tube" to 3 * min)), ScreenDay(monday.plusDays(1), mapOf("insta" to min)))
        val days = DayBook.merge(kept, read, monday.plusDays(1))
        assertEquals(ScreenDay(monday, mapOf("insta" to 40 * min, "face" to 5 * min, "tube" to 3 * min), 2, 1, true), days[monday])
        assertEquals(1, days[monday.plusDays(1)]?.minutes("insta"))
        assertTrue(DayBook.merge(days, emptyList(), monday.plusDays(200)).isEmpty())
    }

    @Test
    fun daysAreKeptAsText() {
        val days = listOf(
            ScreenDay(monday, mapOf("com.a.b" to 1_234L, "c" to 5L), 3, 2, true), ScreenDay(monday.plusDays(1))
        ).associateBy { it.date }
        assertEquals(days, DayBook.read(DayBook.write(days)))
        assertTrue(DayBook.read("").isEmpty())
        assertEquals(setOf(monday), DayBook.read("nonsense\n2027-01-04|x|1|1|a=b,=,c\n2027-13-99|1|1|1|").keys)
    }

    // ------------------------------------------------------------ the dashboard

    private val today = ScreenDay(monday, mapOf("insta" to 20 * min + 40_000, "face" to 5 * min + 40_000, "other" to hour))

    private fun board(today: ScreenDay, days: Map<LocalDate, ScreenDay> = emptyMap(), groups: List<AppGroup> = listOf(group)) =
        Dashboard.of(groups, days, today) { it != "gone" }

    @Test
    fun theSumIsWhatCanBeSeen() {
        val board = board(today, groups = listOf(group.copy(apps = listOf("face", "insta", "gone")), AppGroup(2, null, listOf("com.twitter.android"), askMin = 60)))
        assertEquals(listOf("insta" to 20, "face" to 5, "com.twitter.android" to 0), board.apps.map { it.app to it.minutes })
        assertEquals(25, board.minutes)
        assertEquals(120, board.limit)
        assertEquals(listOf("com.twitter.android"), board.scrollApps)
        assertEquals(0, board.scrollMinutes)
    }

    @Test
    fun theWeekEndsToday() {
        val yesterday = monday.minusDays(1)
        val days = listOf(
            ScreenDay(yesterday, mapOf("insta" to 50 * min, "face" to 0L, "gone" to hour), isWhole = true),
            // something is missing
            ScreenDay(yesterday.minusDays(1), mapOf("insta" to 9 * min))
        ).associateBy { it.date }
        val week = board(today, days).week
        assertEquals((6 downTo 0).map { monday.minusDays(it.toLong()) }, week.map { it.date })
        assertEquals(listOf(null, null, null, null, null, 50, 25), week.map { it.minutes })
        assertEquals(listOf("insta" to 50), week[5].apps)
    }

    @Test
    fun theMonkeyFeelsWithTheDay() {
        fun mood(insta: Int, face: Int, closed: Int = 0) =
            board(ScreenDay(monday, mapOf("insta" to insta * min, "face" to face * min), closed)).mood
        assertEquals(DayMood.FRESH, mood(0, 0))
        assertEquals(DayMood.CALM, mood(10, 5))
        assertEquals(DayMood.BUSY, mood(29, 29))
        assertEquals(DayMood.PROUD, mood(29, 29, closed = 1))
        assertEquals(DayMood.BUSY, mood(30, 30))
        assertEquals(DayMood.WORRIED, mood(31, 0, closed = 1))
    }

    // ------------------------------------------------------------ comparing

    /** Three days: the two before with these times at 8 and at 20 o'clock, and then today. */
    private inner class Phone(yesterday: Pair<Int, Int>, dayBefore: Int, saved: String = "") {
        val day = 24 * hour
        val start = 10 * day
        val old = UsageLog(Long.MAX_VALUE).also { log ->
            (use("insta", start - day + 8 * hour, yesterday.first * min) + use("insta", start - day + 20 * hour, yesterday.second * min)).forEach(log::on)
        }
        var before: DaysBefore? = DaysBefore(
            ScreenDay(monday, mapOf("insta" to (yesterday.first + yesterday.second) * min)),
            ScreenDay(monday, mapOf("insta" to dayBefore * min)), old, start - day, start
        )
        val log = UsageLog()
        var coach = ScreenTimeCoach(saved)
        var now = start + 12 * hour
        var startOfDay = start
        val said = mutableListOf<Reminder>()

        fun open(app: String, ms: Long, each: () -> Unit = {}) {
            log.on(AppEvent(app, "main", now, true))
            val end = now + ms
            while (now < end) {
                now += 1_000
                each()
                coach.look(log, listOf(group), startOfDay, now, isHome = log.front == "home", before = before)
                coach.reminder?.let {
                    said += it
                    coach.onShown(now)
                    coach.end()
                }
            }
            log.on(AppEvent(app, "main", now, false))
        }

        fun told() = said.map { Triple(it.kind, it.minutes, it.before) }
    }

    @Test
    fun openingAnAppTellsOfYesterdayOnceADay() {
        val p = Phone(yesterday = 10 to 10, dayBefore = 45)
        p.open("insta", 2 * min)
        p.open("home", 10_000)
        p.said.removeAll { it.kind == ReminderKind.CLOSED_LESS }
        p.open("insta", 2 * min)
        assertEquals(listOf(Triple(ReminderKind.OPENED_LESS, 20, 45)), p.told())
        // also when Android has started the app again
        p.coach = ScreenTimeCoach(p.coach.save())
        p.open("insta", 2 * min)
        assertEquals(1, p.said.size)
        p.startOfDay += 24 * hour
        p.now += 24 * hour
        p.open("insta", 2 * min)
        assertEquals(2, p.said.size)
    }

    @Test
    fun moreThanTheDayBeforeIsSaidToo() {
        val p = Phone(yesterday = 20 to 20, dayBefore = 30)
        p.open("insta", min)
        assertEquals(listOf(Triple(ReminderKind.OPENED_MORE, 40, 30)), p.told())
    }

    @Test
    fun aSmallDifferenceOrAnUnknownDayIsNotWorthAWord() {
        val small = Phone(yesterday = 20 to 2, dayBefore = 24)
        small.open("insta", min)
        assertTrue(small.said.isEmpty())
        val unknown = Phone(yesterday = 10 to 10, dayBefore = 45)
        unknown.before = null
        unknown.open("insta", min)
        unknown.open("home", min)
        assertTrue(unknown.said.isEmpty())
    }

    @Test
    fun whatIsKnownTooLateIsNotSaidInTheMiddle() {
        val p = Phone(yesterday = 10 to 10, dayBefore = 45)
        val before = p.before
        p.before = null
        val start = p.now
        p.open("insta", 4 * min) { if (p.now - start == 2 * min) p.before = before }
        assertTrue(p.said.isEmpty())
    }

    @Test
    fun leavingAnAppComparesWithTheSameTimeOfYesterday() {
        // the evening of yesterday does not count yet
        val p = Phone(yesterday = 20 to 50, dayBefore = 70)
        p.open("insta", 10 * min)
        p.open("home", min)
        assertEquals(listOf(Triple(ReminderKind.CLOSED_LESS, 10, 20)), p.told())
        // not every time
        p.open("insta", min)
        p.open("home", min)
        assertEquals(1, p.said.size)
        p.now += 10 * hour
        p.open("insta", min)
        p.open("home", min)
        assertEquals(Triple(ReminderKind.CLOSED_LESS, 12, 70), p.told().last())
        assertEquals(2, p.said.size)
    }

    @Test
    fun leavingAnAppIsOnlyToldOnTheHomeScreenAndIfItWasLess() {
        val more = Phone(yesterday = 10 to 0, dayBefore = 10)
        more.open("insta", 9 * min)
        more.open("home", min)
        assertTrue(more.said.isEmpty())
        val other = Phone(yesterday = 40 to 0, dayBefore = 40)
        other.open("insta", 9 * min)
        other.open("mail", min)
        other.open("home", min)
        assertTrue(other.said.isEmpty())
    }

    @Test
    fun aPraiseIsEnough() {
        val p = Phone(yesterday = 40 to 0, dayBefore = 40)
        p.open("insta", 15 * min + 20_000)
        p.open("home", min)
        assertEquals(listOf(ReminderKind.BREAK, ReminderKind.PRAISE), p.said.map { it.kind })
    }

    // ------------------------------------------------------------ after an unlock

    private fun Phone.unlock(awayMin: Int = 30, homeMs: Long = 30_000) {
        log.on(AppEvent(null, null, now, false))
        coach.onLocked()
        now += awayMin * min
        coach.onUnlocked(awayMin * min, now)
        open("home", homeMs)
    }

    @Test
    fun inTheMorningItCheersAboutYesterday() {
        val p = Phone(yesterday = 10 to 10, dayBefore = 45)
        p.now = p.start + 7 * hour
        p.unlock()
        assertEquals(listOf(Triple(ReminderKind.WELCOME_YESTERDAY, 20, 45)), p.told())
        // then it is not said again when the app is opened
        p.open("insta", 2 * min)
        assertEquals(1, p.said.size)
    }

    @Test
    fun laterItCheersAboutTodayButNotTooOften() {
        val p = Phone(yesterday = 40 to 40, dayBefore = 30)
        p.open("insta", 10 * min)
        p.said.clear()
        // the evening of yesterday does not count yet
        p.unlock()
        assertEquals(listOf(Triple(ReminderKind.WELCOME_TODAY, 10, 40)), p.told())
        p.unlock()
        p.coach = ScreenTimeCoach(p.coach.save())
        p.unlock(awayMin = 120)
        assertEquals("too early", 1, p.said.size)
        p.unlock(awayMin = 120)
        assertEquals(2, p.said.size)
        p.unlock(awayMin = 250)
        assertEquals("twice a day is enough", 2, p.said.size)
        p.startOfDay += 24 * hour
        assertEquals(p.start + 24 * hour, p.startOfDay)
        p.coach.look(p.log, listOf(group), p.startOfDay, p.now, isHome = true, before = p.before)
        assertEquals(",0", p.coach.save().substringBefore(";").takeLast(2))
    }

    @Test
    fun notUsedAtAllIsGoodNewsToo() {
        val p = Phone(yesterday = 25 to 0, dayBefore = 0)
        p.unlock()
        assertEquals(listOf(Triple(ReminderKind.WELCOME_TODAY, 0, 25)), p.told())
    }

    @Test
    fun badOrSmallNewsAreNotToldAfterAnUnlock() {
        for (p in listOf(
            Phone(yesterday = 50 to 0, dayBefore = 10).apply { open("insta", 45 * min); said.clear() },
            Phone(yesterday = 9 to 0, dayBefore = 10), Phone(yesterday = 0 to 0, dayBefore = 0), Phone(40 to 0, 40).apply { before = null }
        )) {
            p.unlock(awayMin = 200)
            assertEquals(emptyList<Any>(), p.told())
        }
        // less with one app, but as much more with the other
        val p = Phone(yesterday = 40 to 0, dayBefore = 40)
        p.open("face", 35 * min)
        p.said.clear()
        p.unlock(awayMin = 200)
        assertEquals(emptyList<Any>(), p.told())
    }

    @Test
    fun whoOnlyLooksAwayShortlyOrGoesOnInAnAppIsNotDisturbed() {
        val p = Phone(yesterday = 40 to 0, dayBefore = 40)
        p.unlock(awayMin = 4)
        assertTrue(p.said.isEmpty())
        p.log.on(AppEvent(null, null, p.now, false))
        p.coach.onUnlocked(30 * min, p.now)
        p.open("mail", 3_000)
        p.open("home", 30_000)
        assertTrue(p.said.isEmpty())
        // going home is no unlock
        p.open("mail", min)
        p.open("home", min)
        assertTrue(p.said.isEmpty())
    }

    @Test
    fun goodNewsThatHaveToWaitTooLongAreDropped() {
        val p = Phone(yesterday = 40 to 0, dayBefore = 40)
        p.log.on(AppEvent("home", "main", p.now, true))
        p.coach.onUnlocked(30 * min, p.now)
        fun look() = p.coach.look(p.log, listOf(group), p.start, p.now, isHome = true, before = p.before)
        look()
        assertEquals(ReminderKind.WELCOME_TODAY, p.coach.reminder?.kind)
        p.now += 50_000
        look()
        assertNull(p.coach.reminder)
        // it was not said, so it can come after the next unlock
        p.coach.onUnlocked(30 * min, p.now)
        look()
        assertEquals(ReminderKind.WELCOME_TODAY, p.coach.reminder?.kind)
        p.coach.onLocked()
        assertNull(p.coach.reminder)
    }

    @Test
    fun aTestThatIsClosedDoesNotCount() {
        val coach = ScreenTimeCoach()
        coach.pretend(Reminder(ReminderKind.ASK, group, "insta", 30, isTest = true))
        coach.onClose(1_000)
        val log = UsageLog().apply { on(AppEvent("home", "main", 2_000, true)) }
        coach.look(log, listOf(group), 0, 3_000, isHome = true)
        coach.end()
        coach.look(log, listOf(group), 0, 4_000, isHome = true)
        val praise = coach.reminder
        assertTrue(praise == null || praise.isTest)
    }

    @Test
    fun marksOfTheFirstVersionAreStillKnown() {
        val coach = ScreenTimeCoach("5;insta,1,2,3")
        assertEquals("5,0,0;insta,1,2,3,0,0", coach.save())
        assertEquals(coach.save(), ScreenTimeCoach(coach.save()).save())
    }

    @Test
    fun theWordsFitTheDifference() {
        val words = ScreenTimeWords()
        fun below(minutes: Int, before: Int) = words.below(Reminder(ReminderKind.CLOSED_LESS, group, "insta", minutes, before = before))
        assertEquals(com.example.virtualcompanion.R.string.closed_half, below(10, 20))
        assertEquals(com.example.virtualcompanion.R.string.closed_before, below(10, 30))
        assertEquals(com.example.virtualcompanion.R.string.closed_before, below(25, 30))
        assertEquals(
            com.example.virtualcompanion.R.string.opened_none, words.title(Reminder(ReminderKind.OPENED_LESS, group, "insta", 0, before = 30))
        )
        assertNull(Phone(0 to 0, 0).coach.reminder)
        assertFalse(ReminderKind.ASK.isAtHome)
    }
}
