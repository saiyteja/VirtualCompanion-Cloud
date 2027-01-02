package com.example.virtualcompanion.service

import com.example.virtualcompanion.service.MonkeyBrain.DayTime
import com.example.virtualcompanion.service.MonkeyMovementController.Stage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.random.Random

class MonkeyTellingTest {
    private val bounds = MovementBounds(minX = -125, maxX = 600, minY = -50, maxY = 1750)
    private val middle = 237f
    private val dt = 0.016f

    private inner class Scene(seed: Int = 7, hour: Int = 12) : TellingStage {
        val monkey = Random(seed).let { MonkeyMovementController(MovementConfig(mode = MovementMode.RANDOM), it, MonkeyBrain(it) { hour }) }
            .apply { windowHeightPx = 550f }
        val events = mutableListOf<String>()
        override var isBusy = false
        override var userIsBusy = false
        val telling = MonkeyTelling(monkey, ScreenTimeWords(Random(seed)), this)
        var idea: MonkeyIdea? = null
        var seconds = 0f

        override fun say(reminder: Reminder, idea: MonkeyIdea?) { events += "say ${reminder.kind}"; this.idea = idea }
        override fun askMinutes(reminder: Reminder) { events += "how much" }
        override fun sayThanks(minutes: Int) { events += "thanks $minutes" }
        override fun closeSpeech() { if (events.lastOrNull() != "close") events += "close" }
        override fun onShown() { events += "shown" }
        override fun onAnswer(minutes: Int) { events += "answer $minutes" }
        override fun onClose() { events += "home" }
        override fun onNoAnswer() { events += "no answer" }
        override fun onDone() { events += "done" }

        fun run(sec: Float, until: () -> Boolean = { false }): Set<Stage> {
            val seen = mutableSetOf<Stage>()
            for (i in 0 until (sec / dt).toInt()) {
                seconds += dt
                telling.step(dt)
                monkey.step(dt, bounds)
                seen += monkey.stage
                if (until()) break
            }
            return seen
        }

        fun remind(kind: ReminderKind, isVisiting: Boolean = false) {
            events.clear()
            telling.remind(reminder(kind), isVisiting)
        }

        fun isSaid() = events.any { it.startsWith("say") }
    }

    private fun reminder(kind: ReminderKind, minutes: Int = 15) =
        Reminder(kind, AppGroup(1, null, listOf("insta")), "insta", minutes)

    private fun started(seed: Int = 7, hour: Int = 12) = Scene(seed, hour).apply { monkey.initialize(-125f, 1750f) }

    @Test
    fun itComesFromWhateverItDoes() {
        // also from the wall, in the middle of a fall, sitting, and while it plays by itself
        for (seed in 1..40) for (kind in ReminderKind.entries) {
            val s = started(seed)
            s.monkey.brain.mayTakeToys = false
            s.run(3f + seed * 1.7f)
            s.remind(kind)
            s.run(25f) { s.isSaid() }
            assertTrue("$seed $kind ${s.monkey.stage}", s.isSaid())
            assertEquals(listOf("say $kind", "shown"), s.events)
            assertEquals(Stage.HOPE, s.monkey.stage)
            if (kind == ReminderKind.ASK) assertTrue("${s.monkey.posX}", abs(s.monkey.posX - middle) < 0.4f * s.monkey.monkeyPx)
            s.run(60f) { "done" in s.events }
            assertEquals("done", s.events.last())
            s.run(90f)
            assertTrue("life goes on", s.run(60f).size > 2)
        }
    }

    @Test
    fun itDoesWhatItProposes() {
        for (seed in 1..30) {
            val s = started(seed)
            s.run(5f)
            s.remind(ReminderKind.BREAK)
            val seen = s.run(40f) { "done" in s.events }
            s.idea!!.move?.let { assertTrue("$it", it in seen) }
            assertTrue(DayTime.DAY in s.idea!!.preset!!.times)
        }
    }

    @Test
    fun itLooksProudWhenTheUserStops() {
        val s = started()
        s.run(5f)
        s.remind(ReminderKind.PRAISE)
        val seen = s.run(40f) { "done" in s.events }
        assertTrue("$seen", Stage.CHEER in seen && Stage.LOVE in seen)
    }

    @Test
    fun closingTheAppGoesHomeAndThereItIsPraised() {
        for (isVisiting in listOf(false, true)) {
            val s = started()
            s.run(5f)
            s.remind(ReminderKind.ASK, isVisiting)
            s.run(20f) { s.isSaid() }
            s.telling.onClose()
            s.telling.onClose()
            s.telling.onAnswer(5)
            assertEquals(listOf("close", "home"), s.events.takeLast(2))
            s.run(1f)
            s.telling.remind(null, isVisiting = false)
            s.remind(ReminderKind.PRAISE)
            assertTrue(Stage.CHEER in s.run(20f) { s.isSaid() })
            assertTrue(s.isSaid())
        }
        // if the home screen does not come, it asks again later
        val s = started()
        s.run(5f)
        s.remind(ReminderKind.ASK)
        s.run(20f) { s.isSaid() }
        s.telling.onClose()
        s.run(6f)
        assertEquals(listOf("home", "no answer", "done"), s.events.filter { it != "close" }.takeLast(3))
    }

    @Test
    fun atNightItStaysUpFromTheQuestionToThePraise() {
        for (seed in 1..10) {
            val s = started(seed, hour = 23)
            s.run(60f) { s.monkey.isAsleep }
            s.run(5f)
            assertTrue(s.monkey.isAsleep)
            s.remind(ReminderKind.ASK)
            s.run(40f) { s.isSaid() }
            s.telling.onClose()
            s.run(1f)
            s.remind(ReminderKind.PRAISE)
            val seen = s.run(20f) { s.isSaid() }
            assertTrue("$seen", s.isSaid() && seen.all { it == Stage.HOPE || it == Stage.CHEER })
            s.run(60f)
            assertTrue("and then back to bed", s.monkey.isAsleep)
        }
    }

    @Test
    fun ifTheNextIsTakenBackItGoesOn() {
        val s = started()
        s.run(5f)
        s.remind(ReminderKind.ASK)
        s.run(20f) { s.isSaid() }
        s.isBusy = true
        s.remind(ReminderKind.PRAISE)
        s.run(1f)
        s.telling.remind(null, isVisiting = false)
        s.isBusy = false
        assertTrue("life goes on", s.run(90f).size > 2)
    }

    @Test
    fun theQuestionWaitsForAnAnswerAndThenItSaysOkay() {
        val s = started()
        s.run(5f)
        s.remind(ReminderKind.ASK)
        s.run(20f) { s.isSaid() }
        s.telling.onTap()
        s.run(20f)
        assertEquals("a tap on it does not close the question", "shown", s.events.last())
        s.telling.onMore()
        assertEquals("how much", s.events.last())
        s.run(40f)
        assertEquals("now there is time to choose", "how much", s.events.last())
        s.telling.onAnswer(10)
        assertEquals(listOf("answer 10", "thanks 10"), s.events.takeLast(2))
        s.telling.onAnswer(5)
        s.run(6f)
        assertEquals(listOf("thanks 10", "close", "done"), s.events.takeLast(3))
        assertFalse(s.telling.isOn)
    }

    @Test
    fun withoutAnAnswerItGoesAwayAfterAWhile() {
        val s = started()
        s.run(5f)
        s.remind(ReminderKind.ASK)
        s.run(20f) { s.isSaid() }
        s.run(MonkeyTelling.QUESTION_SEC + 1f)
        assertEquals(listOf("no answer", "close", "done"), s.events.takeLast(3))
    }

    @Test
    fun aTapClosesTheMessage() {
        val s = started()
        s.run(5f)
        s.remind(ReminderKind.BREAK)
        s.run(20f) { s.isSaid() }
        s.telling.onTap()
        assertEquals(listOf("close", "done"), s.events.takeLast(2))
    }

    @Test
    fun itDoesNotDisturbTheUser() {
        val s = started()
        s.run(5f)
        s.isBusy = true
        s.remind(ReminderKind.ASK)
        s.run(20f)
        assertEquals(emptyList<String>(), s.events)
        s.isBusy = false
        // typing
        s.monkey.staysUp = true
        s.run(20f)
        assertEquals(emptyList<String>(), s.events)
        s.monkey.staysUp = false
        s.run(30f) { s.isSaid() }
        assertTrue(s.isSaid())
        s.monkey.staysUp = true
        s.run(1f)
        assertEquals(listOf("no answer", "close", "done"), s.events.takeLast(3))
    }

    @Test
    fun whenTheUserLeavesTheAppItStops() {
        val s = started()
        s.run(5f)
        s.remind(ReminderKind.ASK)
        s.telling.remind(null, false)
        assertFalse(s.telling.isOn)
        s.remind(ReminderKind.ASK)
        s.run(20f) { s.isSaid() }
        s.telling.remind(null, false)
        assertEquals("close", s.events.last())
        assertTrue(s.run(1f).first() != Stage.HOPE)
    }

    @Test
    fun takenAwayItComesBack() {
        val s = started()
        s.run(5f)
        s.remind(ReminderKind.ASK)
        s.run(0.2f)
        s.telling.dismiss()
        s.monkey.onHeld()
        s.run(2f)
        assertEquals(Stage.HELD, s.monkey.stage)
        s.monkey.resetToIdleAfterDrag(300f, 900f)
        s.run(25f) { s.isSaid() }
        assertTrue(s.isSaid())
    }

    @Test
    fun forAVisitItRunsInAndWavesAtTheEnd() {
        for (seed in 1..10) {
            val s = started(seed)
            s.run(4f + 3f * seed)
            s.monkey.onSeenAgain(bounds)
            s.remind(ReminderKind.ASK, isVisiting = true)
            s.telling.step(dt)
            assertTrue("outside", s.monkey.posX < bounds.minX || s.monkey.posX > bounds.maxX)
            val seen = s.run(10f) { s.isSaid() }
            assertEquals(setOf(Stage.RUN, Stage.HOPE), seen)
            assertTrue(abs(s.monkey.posX - middle) < 0.4f * s.monkey.monkeyPx)
            s.telling.onAnswer(5)
            assertTrue(Stage.WAVE in s.run(10f) { "done" in s.events })
            assertEquals("done", s.events.last())
        }
    }

    @Test
    fun itGoesBackToBedAndStaysWhereItWasTold() {
        val night = started(hour = 23)
        night.run(3f)
        night.monkey.sleep()
        night.run(20f)
        assertTrue(night.monkey.isAsleep)
        night.remind(ReminderKind.BREAK)
        night.run(40f) { "done" in night.events }
        assertTrue(DayTime.NIGHT in night.idea!!.preset!!.times)
        night.run(25f)
        assertTrue("${night.monkey.stage}", night.monkey.isAsleep)
        val s = started()
        s.run(3f)
        s.monkey.stay()
        s.run(3f)
        s.remind(ReminderKind.BREAK)
        s.run(40f) { "done" in s.events }
        s.run(3f)
        assertEquals(setOf(Stage.IDLE), s.run(60f))
    }

    @Test
    fun itGoesOnDancingAfterwards() {
        val s = started()
        s.run(3f)
        s.monkey.music.isPlaying = true
        s.run(25f)
        s.remind(ReminderKind.ASK)
        s.run(30f) { s.isSaid() }
        assertTrue("${s.monkey.stage}", s.isSaid())
        s.telling.onAnswer(10)
        s.run(30f)
        assertTrue(s.monkey.wearsPhones && s.monkey.stage != Stage.HOPE)
    }

    @Test
    fun ideasFitTheTimeAndDoNotRepeat() {
        val words = ScreenTimeWords(Random(4))
        for (time in DayTime.entries) {
            val all = List(60) { words.idea(time) }
            assertTrue(all.all { time in it!!.preset!!.times })
            assertTrue(all.zipWithNext().none { (a, b) -> a == b })
            assertTrue("$time", all.toSet().size >= 2)
        }
        for (kind in ReminderKind.entries) {
            val all = List(60) { words.title(reminder(kind)) }
            assertTrue(all.zipWithNext().none { (a, b) -> a == b })
        }
    }

    @Test
    fun goodNewsAfterAnUnlockFollowTheGreetingAtOnce() {
        for (greeting in listOf(MonkeyGreeting.SHORT, MonkeyGreeting.PEEK, MonkeyGreeting.JOY)) for (seed in 1..8) {
            val s = started(seed)
            s.monkey.onSeenAgain(bounds, greeting)
            // others would wait for some more seconds
            s.isBusy = true
            s.remind(ReminderKind.WELCOME_TODAY)
            val moves = s.run(20f) { s.isSaid() }
            assertTrue("$greeting $moves", s.isSaid())
            val after = s.seconds
            assertTrue("$greeting took $after s: $moves", after < 9f)
            assertTrue(Stage.CHEER in s.run(4f))
            s.run(10f)
            assertEquals("done", s.events.last())
        }
    }

    @Test
    fun itSpeaksOfDoomscrollingOnlyForAppsWithEndlessVideos() {
        val words = ScreenTimeWords(Random(3))
        val kinds = listOf(ReminderKind.BREAK, ReminderKind.ASK, ReminderKind.PRAISE)
        fun texts(app: String) = kinds.flatMap { kind ->
            listOf(false, true).flatMap { again ->
                val r = Reminder(kind, AppGroup(1, null, listOf(app)), app, 15, isAgain = again)
                List(20) { words.title(r) } + List(20) { words.more(r) }
            }
        }.toSet()
        val scrolling = texts("com.instagram.android")
        assertEquals(scrolling, texts("com.google.android.youtube"))
        assertEquals(3 + 2 + 2 + 3 + 3, scrolling.size)
        assertTrue((scrolling intersect texts("com.netflix.mediaclient")).isEmpty())
    }
}
