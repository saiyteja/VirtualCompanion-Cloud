package com.example.virtualcompanion.service

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class ScreenTimeTest {
    private val min = 60_000L
    private val social = AppGroup(1, "Social media", listOf("insta", "face"))
    private val video = AppGroup(2, null, listOf("tube"))

    /** A phone whose user does something; the coach looks once a second. */
    private inner class Phone(var groups: List<AppGroup> = listOf(social, video), saved: String = "") {
        val log = UsageLog()
        var coach = ScreenTimeCoach(saved)
        var now = 1_000 * min
        var dayStart = 0L
        var minuteMs = min
        val said = mutableListOf<Pair<ReminderKind, Int>>()

        /** What the companion does with a reminder; by default it says it and is done. */
        var answer: (Reminder) -> Unit = {
            coach.onShown(now)
            if (it.kind == ReminderKind.ASK) coach.onAnswer(10, now)
            coach.end()
        }

        fun open(app: String, ms: Long) {
            log.on(AppEvent(app, "main", now, true))
            var left = ms
            while (left > 0) {
                now += 1_000
                left -= 1_000
                coach.look(log, groups, dayStart, now, isHome = log.front == "home", minuteMs)
                coach.reminder?.let {
                    if (said.lastOrNull() != it.kind to it.minutes) said += it.kind to it.minutes
                    answer(it)
                }
            }
            log.on(AppEvent(app, "main", now, false))
        }
    }

    // ------------------------------------------------------------ counting

    @Test
    fun itCountsOnlyWhatIsInFront() {
        val log = UsageLog()
        assertNull(log.front)
        log.on(AppEvent("insta", "a", 1_000, true))
        // another screen of the same app, told in either order
        log.on(AppEvent("insta", "a", 2_000, false))
        log.on(AppEvent("insta", "b", 2_000, true))
        log.on(AppEvent("insta", "c", 3_000, true))
        log.on(AppEvent("insta", "b", 3_100, false))
        assertEquals("insta", log.openApp)
        assertEquals(9_000, log.timeOf("insta", 0, 10_000))
        log.on(AppEvent("home", "h", 11_000, true))
        assertEquals(10_000, log.timeOf("insta", 0, 90_000))
        assertEquals("only since then", 4_000, log.timeOf("insta", 7_000, 90_000))
        assertEquals("home", log.front)
    }

    @Test
    fun theScreenGoesOff() {
        val log = UsageLog()
        log.on(AppEvent("insta", "a", 1_000, true))
        log.on(AppEvent(null, null, 5_000, false))
        assertNull(log.openApp)
        assertEquals("insta", log.front)
        assertEquals(4_000, log.timeOf("insta", 0, 100_000))
        log.on(AppEvent("insta", "a", 50_000, true))
        assertEquals(6_000, log.timeOf("insta", 0, 52_000))
    }

    @Test
    fun theSameEntriesAgainChangeNothing() {
        val events = listOf(
            AppEvent("insta", "a", 1_000, true), AppEvent("insta", "a", 4_000, false), AppEvent("home", "h", 4_000, true),
            AppEvent("home", "h", 6_000, false), AppEvent("insta", "a", 6_000, true)
        )
        val log = UsageLog()
        repeat(3) { events.forEach(log::on) }
        assertEquals(3_000 + 2_000, log.timeOf("insta", 0, 8_000))
        assertEquals("insta", log.openApp)
    }

    @Test
    fun aShortLookElsewhereIsNoBreak() {
        val log = UsageLog()
        log.on(AppEvent("insta", "a", 0, true))
        log.on(AppEvent("chat", "c", 5 * min, true))
        log.on(AppEvent("insta", "a", 6 * min, true))
        assertEquals(Sitting(0, 9 * min), log.sittingOf("insta", 0, 10 * min, 2 * min))
        log.on(AppEvent("face", "f", 10 * min, true))
        log.on(AppEvent("insta", "a", 13 * min, true))
        assertEquals("another app of the group is a break too", Sitting(13 * min, 1 * min), log.sittingOf("insta", 0, 14 * min, 2 * min))
    }

    // ------------------------------------------------------------ when it says something

    @Test
    fun aMessageAfterFifteenMinutesAndAQuestionAfterThirty() {
        val p = Phone()
        p.open("insta", 14 * min + 50_000)
        assertEquals(emptyList<Any>(), p.said)
        p.open("insta", 20_000)
        assertEquals(listOf(ReminderKind.BREAK to 15), p.said)
        p.open("insta", 14 * min)
        assertEquals(1, p.said.size)
        p.open("insta", 1 * min)
        assertEquals(ReminderKind.ASK to 30, p.said.last())
        p.open("insta", 9 * min)
        assertEquals(2, p.said.size)
        p.open("insta", 1 * min)
        assertEquals("after the ten minutes", ReminderKind.ASK to 40, p.said.last())
        assertEquals(3, p.said.size)
    }

    @Test
    fun breaksStartTheSittingAgainButNotTheDay() {
        val p = Phone()
        repeat(2) {
            p.open("insta", 12 * min)
            p.open("home", 5 * min)
        }
        assertEquals(emptyList<Any>(), p.said)
        p.open("insta", 7 * min)
        assertEquals(listOf(ReminderKind.ASK to 30), p.said)
    }

    @Test
    fun everyAppOfAGroupHasTheTimeForItself() {
        val p = Phone()
        p.open("insta", 14 * min)
        p.open("face", 14 * min)
        p.open("chat", 60 * min)
        assertEquals("28 minutes of the group are nothing", emptyList<Any>(), p.said)
        val apps = mutableListOf<String>()
        p.answer = { apps += it.app; p.coach.onShown(p.now); if (it.kind == ReminderKind.ASK) p.coach.onAnswer(10, p.now); p.coach.end() }
        p.open("insta", 16 * min + 5_000)
        assertEquals("no message right before the question", listOf(ReminderKind.ASK to 30), p.said)
        // the question about one app and its ten minutes change nothing for the other
        p.open("face", 16 * min + 5_000)
        assertEquals(listOf("insta", "face"), apps)
        p.open("insta", 8 * min)
        assertEquals(2, apps.size)
        p.open("insta", 2 * min)
        assertEquals(ReminderKind.ASK to 40, p.said.last())
    }

    @Test
    fun theQuestionGoesWhenTheUserChangesToAnotherAppOfTheGroup() {
        val p = Phone()
        p.answer = { p.coach.onShown(p.now) }
        p.open("insta", 15 * min + 5_000)
        assertEquals("insta", p.coach.reminder?.app)
        p.open("face", 5_000)
        assertNull(p.coach.reminder)
    }

    @Test
    fun closingTheAppIsPraisedAndNotAskedAgainOnTheWay() {
        val p = Phone()
        p.open("insta", 20 * min)
        p.answer = { p.coach.onShown(p.now) }
        p.open("insta", 10 * min + 5_000)
        val question = p.coach.reminder
        assertEquals(ReminderKind.ASK, question?.kind)
        p.coach.onClose(p.now)
        p.open("insta", 3_000)
        assertSame(question, p.coach.reminder)
        p.said.clear()
        p.open("home", 5_000)
        assertEquals(listOf(ReminderKind.PRAISE to 0), p.said)
        p.coach.end()
        p.open("home", 10 * min)
        // the time is still over
        p.open("insta", 5_000)
        assertEquals(listOf(ReminderKind.PRAISE, ReminderKind.ASK), p.said.map { it.first })
    }

    @Test
    fun noSmallMessageRightBeforeTheQuestion() {
        val p = Phone(listOf(social.copy(breakMin = 15, askMin = 30)))
        p.open("insta", 13 * min)
        p.open("home", 5 * min)
        p.open("insta", 18 * min)
        assertEquals(listOf(ReminderKind.ASK to 30), p.said)
    }

    @Test
    fun theQuestionWaitsUntilTheAppIsOpen() {
        val p = Phone()
        p.open("insta", 30 * min + 1_000)
        p.answer = { p.coach.onShown(p.now) }
        p.open("home", 20 * min)
        p.coach.end()
        p.said.clear()
        p.open("insta", 10 * min - 2_000)
        p.open("home", 20 * min)
        p.coach.end()
        p.said.clear()
        p.open("insta", 2_000)
        assertEquals(emptyList<Any>(), p.said)
        p.open("insta", 5_000)
        assertEquals(1, p.said.size)
    }

    @Test
    fun leavingTheAppTakesTheQuestionBackAndItComesAgain() {
        val p = Phone()
        p.open("insta", 20 * min)
        p.answer = { p.coach.onShown(p.now) }
        p.open("insta", 10 * min + 5_000)
        assertEquals(ReminderKind.ASK, p.coach.reminder?.kind)
        p.open("chat", 5_000)
        assertNull(p.coach.reminder)
        p.open("insta", 5_000)
        assertEquals(ReminderKind.ASK, p.coach.reminder?.kind)
        p.coach.onNoAnswer()
        p.coach.end()
        p.open("insta", 4 * min)
        assertNull(p.coach.reminder)
        p.open("insta", 2 * min)
        assertEquals(ReminderKind.ASK, p.coach.reminder?.kind)
    }

    @Test
    fun whileItHasToWaitTheMinutesGoOn() {
        val p = Phone()
        p.answer = {}
        p.open("insta", 17 * min + 5_000)
        assertEquals(listOf(15, 16, 17).map { ReminderKind.BREAK to it }, p.said)
        p.open("insta", 11 * min)
        assertEquals("not taken back", ReminderKind.BREAK, p.coach.reminder?.kind)
        p.open("insta", 2 * min)
        assertEquals(ReminderKind.ASK, p.coach.reminder?.kind)
        p.open("chat", 5_000)
        assertNull(p.coach.reminder)
    }

    @Test
    fun itIsHappyOnceWhenTheUserStopsByThemselves() {
        val p = Phone()
        p.open("insta", 15 * min + 30_000)
        p.open("home", 10 * min)
        assertEquals(listOf(ReminderKind.BREAK to 15, ReminderKind.PRAISE to 0), p.said)
        // much later it has nothing to do with the message any more
        p.open("insta", 13 * min)
        p.said.clear()
        p.open("home", 1 * min)
        assertEquals(emptyList<Any>(), p.said)
        // before the extra time is over
        p.open("insta", 2 * min)
        p.open("insta", 6 * min)
        p.open("home", 1 * min)
        assertEquals(listOf(ReminderKind.ASK, ReminderKind.PRAISE), p.said.map { it.first })
    }

    @Test
    fun aNewDayStartsFromZero() {
        val p = Phone()
        p.open("insta", 31 * min)
        p.open("home", 10 * min)
        p.said.clear()
        p.dayStart = p.now
        p.open("insta", 14 * min)
        assertEquals(emptyList<Any>(), p.said)
        p.open("insta", 2 * min)
        assertEquals(listOf(ReminderKind.BREAK to 15), p.said)
    }

    @Test
    fun itRemembersWhatItSaidWhenTheAppIsStartedAgain() {
        val p = Phone()
        p.open("insta", 16 * min)
        p.coach = ScreenTimeCoach(p.coach.save())
        p.open("insta", 5 * min)
        assertEquals(listOf(ReminderKind.BREAK to 15), p.said)
        p.open("insta", 10 * min)
        p.coach = ScreenTimeCoach(p.coach.save())
        p.open("insta", 8 * min)
        assertEquals(listOf(ReminderKind.BREAK to 15, ReminderKind.ASK to 30), p.said)
        assertNotNull(ScreenTimeCoach("nonsense;1,2;x,y,z,1"))
    }

    @Test
    fun otherTimesAndRemovedAppsCountAtOnce() {
        val p = Phone()
        p.open("insta", 14 * min)
        p.groups = listOf(social.copy(breakMin = 60, askMin = 60))
        p.open("insta", 30 * min)
        assertEquals(emptyList<Any>(), p.said)
        p.groups = emptyList()
        p.open("insta", 60 * min)
        assertEquals(emptyList<Any>(), p.said)
    }

    @Test
    fun forTestingAMinuteCanLastASecond() {
        val p = Phone()
        p.open("insta", 50 * min)
        p.said.clear()
        p.minuteMs = 1_000
        p.dayStart = p.now
        p.open("insta", 44_000)
        assertEquals(listOf(ReminderKind.BREAK to 15, ReminderKind.ASK to 30, ReminderKind.ASK to 40), p.said)
    }

    // ------------------------------------------------------------ groups

    @Test
    fun anAppIsOnlyInOneGroup() {
        var all = AppGroups.addTogether(emptyList(), listOf("insta", "face"), "Social media")
        all = AppGroups.addEach(all, listOf("tube", "flix"))
        assertEquals(listOf(1, 2, 3), all.map { it.id })
        all = AppGroups.addTo(all, 3, listOf("insta", "flix"))
        assertEquals(listOf(listOf("face"), listOf("tube"), listOf("flix", "insta")), all.map { it.apps })
        all = AppGroups.remove(all, "face")
        assertEquals(listOf(2, 3), all.map { it.id })
        all = AppGroups.single(all.map { it.copy(askMin = 45) }, "insta")
        assertEquals(AppGroup(4, null, listOf("insta"), askMin = 45), all.last())
        assertEquals(listOf("flix"), all[1].apps)
    }

    @Test
    fun groupsAreKeptAsText() {
        val all = listOf(social.copy(name = "Me | you", breakMin = 5, askMin = 120), video)
        assertEquals(all, AppGroups.read(AppGroups.write(all)))
        assertEquals(emptyList<AppGroup>(), AppGroups.read(""))
        assertEquals(listOf(video), AppGroups.read("rubbish\n" + AppGroups.write(listOf(video))))
    }
}
