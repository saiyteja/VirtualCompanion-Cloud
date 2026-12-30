package com.example.virtualcompanion.service

import com.example.virtualcompanion.service.MonkeyBrain.DayTime
import com.example.virtualcompanion.service.MonkeyMovementController.Stage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.random.Random

class MonkeyGreetingTest {
    private val bounds = MovementBounds(minX = -125, maxX = 600, minY = -50, maxY = 1750)
    private val sounds = mutableListOf<MonkeySound>()
    private var hour = 12

    private fun monkey(seed: Int = 5) = Random(seed)
        .let { MonkeyMovementController(MovementConfig(), it, MonkeyBrain(it) { hour }) { s -> sounds += s } }
        .apply { windowHeightPx = 550f; initialize(200f, 1750f); run(1f) }

    private fun MonkeyMovementController.run(sec: Float, until: () -> Boolean = { false }): List<Stage> {
        val seen = mutableListOf(stage)
        var count = stageCount
        var t = 0f
        while (t < sec && !until()) {
            step(0.016f, bounds)
            t += 0.016f
            if (count != stageCount) seen += stage
            count = stageCount
        }
        return seen
    }

    private fun MonkeyMovementController.waitFor(wanted: Stage, sec: Float = 60f): List<Stage> =
        run(sec) { stage == wanted }.also { assertEquals("seen $it", wanted, stage) }

    private fun greeted(greeting: MonkeyGreeting, seed: Int = 5) =
        monkey(seed).apply { sounds.clear(); assertTrue(onSeenAgain(bounds, greeting)) }

    // ------------------------------------------------------------ which greeting

    @Test
    fun theTimeAwayDecides() {
        fun after(minutes: Double, time: DayTime = DayTime.DAY, sleeps: Boolean = false) =
            MonkeyGreeting.after((minutes * 60_000).toLong(), time, hadMorning = true, sleeps)
        for (time in listOf(DayTime.MORNING, DayTime.DAY, DayTime.EVENING)) {
            assertEquals(MonkeyGreeting.NONE, after(0.4, time))
            assertEquals(MonkeyGreeting.SHORT, after(0.5, time))
            assertEquals(MonkeyGreeting.SHORT, after(29.9, time))
            assertEquals(MonkeyGreeting.PEEK, after(30.0, time))
            assertEquals(MonkeyGreeting.PEEK, after(239.0, time))
            assertEquals(MonkeyGreeting.JOY, after(240.0, time))
        }
        for (minutes in listOf(0.5, 5.0, 60.0, 500.0)) assertEquals(MonkeyGreeting.NIGHT, after(minutes, DayTime.NIGHT, sleeps = true))
        // it was still up: it says hello first, but later it has gone to bed meanwhile
        assertEquals(MonkeyGreeting.SHORT, after(0.5, DayTime.NIGHT))
        assertEquals(MonkeyGreeting.SHORT, after(29.0, DayTime.NIGHT))
        assertEquals(MonkeyGreeting.NIGHT, after(30.0, DayTime.NIGHT))
        for (sleeps in listOf(true, false)) assertEquals(MonkeyGreeting.NONE, after(0.4, DayTime.NIGHT, sleeps))
    }

    @Test
    fun wakesUpOnceEveryMorning() {
        val night = 7 * 3_600_000L
        assertEquals(MonkeyGreeting.MORNING, MonkeyGreeting.after(night, DayTime.MORNING, hadMorning = false, sleeps = false))
        assertEquals(MonkeyGreeting.JOY, MonkeyGreeting.after(night, DayTime.MORNING, hadMorning = true, sleeps = false))
        assertEquals(MonkeyGreeting.SHORT, MonkeyGreeting.after(600_000L, DayTime.MORNING, hadMorning = false, sleeps = false))
        assertEquals("slept until noon", MonkeyGreeting.JOY, MonkeyGreeting.after(night, DayTime.DAY, hadMorning = false, sleeps = false))
    }

    // ------------------------------------------------------------ the time away

    @Test
    fun measuresFromScreenOffToUnlockAndTellsItOnce() {
        val away = AwayTime()
        assertNull("the service has just started", away.take(5_000))
        away.onScreenOff(10_000)
        away.onUnlocked(310_000)
        assertEquals(300_000L, away.take(310_500))
        assertNull("going home from an app is no unlock", away.take(320_000))
        away.onUnlocked(330_000)
        assertNull(away.take(330_000))
    }

    @Test
    fun lookingAtTheLockScreenDoesNotEndTheTimeAway() {
        val away = AwayTime()
        away.onScreenOff(0)
        away.onLocked()
        away.onScreenOff(100_000)
        away.onLocked()
        away.onUnlocked(200_000)
        assertEquals(200_000L, away.take(200_000))
    }

    @Test
    fun knowsTheTimeAwayAlsoAfterAndroidHadEndedTheApp() {
        // started again while the phone is still locked
        val locked = AwayTime()
        locked.restore(10_000)
        locked.onLocked()
        locked.onScreenOff(50_000)
        locked.onUnlocked(200_000)
        assertEquals(190_000L, locked.take(200_100))
        // started again only after the unlock; the lock can lie before the last start of the phone
        val open = AwayTime()
        open.restore(-3_600_000)
        open.onUnlocked(20_000)
        assertEquals(3_620_000L, open.take(20_000))
        assertNull(open.take(20_001))
    }

    @Test
    fun isNoWelcomeAnyMoreLongAfterTheUnlock() {
        val away = AwayTime()
        away.onScreenOff(0)
        away.onUnlocked(600_000)
        assertNull(away.take(661_000))
        assertNull(away.take(661_000))
    }

    // ------------------------------------------------------------ the greetings

    @Test
    fun shortHelloWhereItStands() {
        val first = (1..12).map { seed ->
            val m = greeted(MonkeyGreeting.SHORT, seed)
            val x = m.posX
            val seen = m.run(1f)
            assertEquals(Stage.IDLE, seen[0])
            assertEquals(x, m.posX, 1f)
            seen[1]
        }
        assertEquals(setOf(Stage.HELLO, Stage.HELLO_HOP, Stage.WAVE), first.toSet())
    }

    @Test
    fun peeksInAtTheEdgeAndWalksIn() {
        val sides = mutableSetOf<Int>()
        val kinds = mutableSetOf<Stage>()
        for (seed in 1..12) {
            val m = greeted(MonkeyGreeting.PEEK, seed)
            val px = 550f * 0.745f
            kinds += m.stage
            sides += m.side
            // the edge of the screen is .42 monkey heights before the first place, and .08 from the middle of the window
            val edge = if (m.side > 0) bounds.minX - 0.42f * px else bounds.maxX + 0.42f * px
            assertEquals(edge - m.side * 0.08f * px, m.posX, 1f)
            val x = m.posX
            m.run(3f)
            assertEquals("the clip moves it, not the window", x, m.posX, 0.01f)
            m.waitFor(Stage.WALK, 2f)
            assertEquals(x - m.side * 0.40f * px, m.posX, 4f)
            val seen = m.run(4f) { m.stage != Stage.WALK }
            assertTrue("$seen", seen.last() == Stage.WAVE || seen.last() == Stage.HELLO_HOP)
            assertTrue(m.posX in -125f..600f)
        }
        assertEquals(setOf(1, -1), sides)
        assertEquals(setOf(Stage.PEEK, Stage.PEEK_BOO), kinds)
    }

    @Test
    fun runsToTheMiddleForTheBigJoy() {
        for (seed in 1..8) {
            val m = greeted(MonkeyGreeting.JOY, seed)
            assertEquals(Stage.RUN, m.stage)
            assertTrue("starts outside", m.posX < bounds.minX - 300f || m.posX > bounds.maxX + 300f)
            m.waitFor(Stage.JOY, 3f)
            assertEquals((bounds.minX + bounds.maxX) / 2f, m.posX, 15f)
        }
    }

    @Test
    fun isFoundAsleepInTheMorningAndWakesUp() {
        hour = 7
        val m = greeted(MonkeyGreeting.MORNING)
        assertTrue(m.stage == Stage.ASLEEP && m.isTucked && m.hidesHair && m.isNapping)
        m.waitFor(Stage.NIGHT_RISE, 2.5f)
        assertTrue(m.isTucked && m.hidesHair)
        m.run(5.1f)
        assertTrue("the cap is off", m.stage == Stage.NIGHT_RISE && !m.hidesHair)
        m.waitFor(Stage.WAVE, 2f)
        assertFalse(m.isTucked)
    }

    @Test
    fun onlyOpensOneEyeAtNightWithoutASound() {
        hour = 23
        val m = greeted(MonkeyGreeting.NIGHT)
        val seen = m.run(1_800f)
        assertEquals(listOf(Stage.ASLEEP, Stage.SLEEP_EYE, Stage.ASLEEP), seen)
        assertEquals(emptyList<MonkeySound>(), sounds)
        assertTrue(m.isTucked && m.isNapping)
        hour = 6
        m.waitFor(Stage.NIGHT_RISE)
    }

    // ------------------------------------------------------------ the night

    @Test
    fun goesToBedAtNightWhenLeftAlone() {
        hour = 23
        for (seed in 1..6) {
            val m = monkey(seed)
            m.brain.onTouched()
            // whatever it does: half a minute, and then only the way to its bed
            m.waitFor(Stage.NIGHT_DOWN, 45f)
            sounds.clear()
            assertTrue(m.isTucked && !m.hidesHair && m.isNapping)
            m.run(4.8f)
            assertTrue(m.hidesHair)
            m.waitFor(Stage.ASLEEP, 5f)
            assertTrue(m.isTucked)
            assertEquals(emptyList<MonkeySound>(), sounds)
        }
    }

    @Test
    fun theFirstTapTurnsItOverAndTheSecondWakesIt() {
        for (h in listOf(23, 13)) {
            hour = h
            val m = monkey()
            m.sleep()
            m.waitFor(Stage.ASLEEP)
            assertEquals("cap and blanket are for the night", h == 23, m.isTucked)
            m.tapAsleep()
            assertEquals(listOf(Stage.SLEEP_TURN, Stage.ASLEEP), m.run(60f))
            m.tapAsleep()
            assertEquals("too late for a second tap", Stage.SLEEP_TURN, m.stage)
            m.run(1f)
            m.tapAsleep()
            assertEquals(if (h == 23) Stage.NIGHT_RISE else Stage.WAKE, m.stage)
            assertFalse(m.isAsleep)
            m.waitFor(if (h == 23) Stage.YAWN else Stage.STRETCH, 9f)
            if (h == 13) m.waitFor(Stage.HELLO, 9f) else {
                m.brain.onTouched()
                m.waitFor(Stage.NIGHT_DOWN, 200f)
            }
        }
    }

    // ------------------------------------------------------------ the user decides

    @Test
    fun wishesComeBeforeTheGreeting() {
        for (greeting in MonkeyGreeting.entries - MonkeyGreeting.NONE) for (after in listOf(0.1f, 1.5f, 2.5f, 5f)) {
            hour = if (greeting == MonkeyGreeting.NIGHT) 23 else 7
            val m = greeted(greeting)
            m.run(after)
            m.eat()
            val seen = m.waitFor(Stage.EAT, 14f)
            // a greeting that has begun may end, but no other one follows
            assertTrue("$greeting $seen", seen.drop(1).none { it in setOf(Stage.HELLO, Stage.HELLO_HOP, Stage.WAVE, Stage.JOY) })
            assertTrue(m.posX in -125f..600f)

            val held = greeted(greeting)
            held.run(after)
            held.onHeld()
            assertEquals(Stage.HELD, held.stage)
            assertFalse(held.isTucked)
        }
    }

    @Test
    fun noGreetingAfterSleepOrStayOrWithMusic() {
        for (greeting in MonkeyGreeting.entries) {
            val stays = monkey().apply { stay() }
            assertFalse(stays.onSeenAgain(bounds, greeting))
            assertEquals(listOf(Stage.IDLE), stays.run(30f).distinct())
            val sleeps = monkey().apply { sleep(); waitFor(Stage.ASLEEP) }
            assertFalse(sleeps.onSeenAgain(bounds, greeting))
            assertEquals(listOf(Stage.ASLEEP), sleeps.run(30f).distinct())
            val dances = monkey().apply { music.isPlaying = true; waitFor(Stage.MUSIC_STEP) }
            assertFalse(dances.onSeenAgain(bounds, greeting))
            assertTrue(dances.run(3f).all { it == Stage.IDLE || it.name.startsWith("MUSIC") })
        }
    }

    @Test
    fun anUnlockAtAnyMomentIsSafe() {
        val seen = mutableSetOf<Stage>()
        for (seed in 1..12) {
            hour = listOf(7, 13, 20, 23)[seed % 4]
            val m = monkey(seed)
            val random = Random(seed)
            repeat(80) {
                m.onSeenAgain(bounds, MonkeyGreeting.entries.random(random))
                var x = m.posX
                var y = m.posY
                var outside = m.stage
                seen += m.run(random.nextFloat() * 20f) {
                    if (random.nextInt(400) == 0) when (random.nextInt(6)) {
                        0 -> m.eat()
                        1 -> m.stay()
                        2 -> m.sleep()
                        3 -> if (m.isAsleep) m.tapAsleep()
                        4 -> m.play()
                        else -> { m.wakeUp(); m.goOn() }
                    }
                    // only the change from the peeking clip to walking moves the window at once
                    val ok = abs(m.posX - x) <= 70f && abs(m.posY - y) <= 70f || outside.name.startsWith("PEEK")
                    assertTrue("leap from $outside to ${m.stage}", ok)
                    x = m.posX
                    y = m.posY
                    outside = m.stage
                    false
                }
            }
            m.goOn()
            m.wakeUp()
            m.run(20f)
            assertTrue(m.posX in -125f..600f && m.posY in -70.5f..1750f)
        }
        val greetings = setOf(
            Stage.HELLO, Stage.HELLO_HOP, Stage.PEEK, Stage.PEEK_BOO, Stage.RUN, Stage.JOY,
            Stage.NIGHT_DOWN, Stage.SLEEP_EYE, Stage.SLEEP_TURN, Stage.NIGHT_RISE
        )
        assertEquals(emptySet<Stage>(), greetings - seen)
    }
}
