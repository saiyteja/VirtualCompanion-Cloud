package com.example.virtualcompanion.service

import com.example.virtualcompanion.service.MonkeyMovementController.Stage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class MonkeyBatteryTest {
    private val bounds = MovementBounds(minX = -125, maxX = 600, minY = -50, maxY = 1750)
    private val sounds = mutableListOf<MonkeySound>()
    private var hour = 12
    private var kept = MonkeyBattery.UNKNOWN

    // ------------------------------------------------------------ what counts as an event

    private fun battery(percent: Int, plugged: Boolean = false, memory: Int = MonkeyBattery.UNKNOWN) =
        MonkeyBattery(memory) { kept = it }.apply { onReading(BatteryReading(percent, plugged)) }

    /** Some seconds pass with these values. */
    private fun MonkeyBattery.now(percent: Int, plugged: Boolean, sec: Float = 3f): BatteryEvent? {
        onReading(BatteryReading(percent, plugged))
        repeat((sec / 0.1f).toInt()) { step(0.1f) }
        return event
    }

    private fun MonkeyBattery.tell(): BatteryEvent? = event?.also(::onTold)

    @Test
    fun theFirstLookIsNoNews() {
        assertNull(battery(60).event)
        assertNull(battery(60, plugged = true).event)
        assertNull("full since long ago", battery(100, plugged = true).event)
    }

    @Test
    fun theCableIsToldOnce() {
        val b = battery(60)
        assertEquals(BatteryEvent.PLUGGED_IN, b.now(60, true))
        assertEquals(BatteryEvent.PLUGGED_IN, b.tell())
        for (p in 61..99) assertNull(b.now(p, true))
        assertTrue(b.isCharging)
        assertEquals(BatteryEvent.FULL, b.now(100, true))
        b.tell()
        assertFalse("nothing left to charge", b.isCharging)
        for (p in listOf(99, 100, 99, 100)) assertNull(b.now(p, true))
        assertEquals(BatteryEvent.UNPLUGGED, b.now(100, false))
        b.tell()
        assertNull(b.now(99, false))
    }

    @Test
    fun aLooseCableIsNoNews() {
        val b = battery(60)
        repeat(10) {
            assertNull(b.now(60, true, sec = 0.5f))
            assertNull(b.now(60, false, sec = 0.5f))
        }
        assertNull(b.now(60, false))
        // in and out again before the monkey had time
        b.now(60, true)
        assertNull(b.now(60, false))
    }

    @Test
    fun theCableIsOldNewsAfterAWhile() {
        val b = battery(60)
        assertEquals(BatteryEvent.PLUGGED_IN, b.now(60, true, sec = 60f))
        assertNull(b.now(60, true, sec = 60f))
    }

    @Test
    fun aLowBatteryIsToldOnceAtEachLevel() {
        val b = battery(30)
        val told = (29 downTo 1).mapNotNull { p -> b.now(p, false)?.let { p to it }.also { b.tell() } }
        assertEquals(listOf(20 to BatteryEvent.LOW, 10 to BatteryEvent.VERY_LOW), told)
        assertTrue(b.isTired)
        assertEquals("the tired look is gone at once", BatteryEvent.RELIEVED, b.now(2, true))
        assertFalse(b.isTired)
        b.tell()
        // charged a little only: it has said it already
        b.now(18, true)
        assertEquals(BatteryEvent.UNPLUGGED, b.now(18, false))
        b.tell()
        assertNull(b.now(17, false))
        assertEquals("but nearly empty again is new", BatteryEvent.VERY_LOW, b.now(10, false))
    }

    @Test
    fun twentyPercentComesAgainOnlyAfterCharging() {
        val b = battery(21)
        b.now(20, false)
        assertEquals(BatteryEvent.LOW, b.tell())
        for (p in listOf(21, 20, 22, 20, 25, 19)) assertNull("$p", b.now(p, false))
        b.now(80, true)
        b.tell()
        b.now(80, false)
        b.tell()
        assertEquals(BatteryEvent.LOW, b.now(20, false))
    }

    @Test
    fun aRestartRepeatsNothing() {
        val b = battery(30)
        b.now(20, false); b.tell()
        b.now(10, false); b.tell()
        val again = battery(9, memory = kept)
        assertNull(again.event)
        assertTrue("but it is still tired", again.isTired)
        again.now(100, true)
        assertEquals(BatteryEvent.RELIEVED, again.tell())
        assertNull("plugged in and full at once: one joy is enough", again.now(100, true))
        assertNull(battery(100, plugged = true, memory = kept).event)
    }

    @Test
    fun whatHappenedWhileThePhoneWasLocked() {
        val b = battery(60)
        b.onSeenAgain(awaySec = 20f)
        assertEquals("just plugged in", BatteryEvent.PLUGGED_IN, b.apply { onReading(BatteryReading(60, true)) }.event)
        b.tell()
        b.onSeenAgain(awaySec = 8 * 3600f)
        b.onReading(BatteryReading(100, true))
        assertEquals("full over night", BatteryEvent.FULL, b.event)
        b.tell()
        b.onSeenAgain(awaySec = 3600f)
        b.onReading(BatteryReading(90, false))
        assertNull("unplugged long ago", b.event)
        b.onSeenAgain(awaySec = 3600f)
        b.onReading(BatteryReading(19, false))
        assertEquals(BatteryEvent.LOW, b.event)
    }

    @Test
    fun theSwitchTurnsAllOfItOff() {
        val b = battery(60).apply { isOn = false }
        for ((p, plugged) in listOf(60 to true, 100 to true, 100 to false, 20 to false, 9 to false)) assertNull(b.now(p, plugged))
        assertFalse(b.isTired)
        b.now(9, true)
        assertFalse(b.isCharging)
        b.isOn = true
        assertNull("no late news about the cable", b.now(9, true))
    }

    @Test
    fun theTestSectionCanRepeatEverything() {
        val b = battery(60)
        for (test in BatteryTest.entries + BatteryTest.entries.reversed()) repeat(2) {
            b.pretend(BatteryReading(test.percent ?: 60, test.isPlugged), test.event)
            assertEquals(test.event, b.event)
            repeat(30) { b.step(0.1f) }
            assertEquals(test.event, b.tell())
            assertNull(b.event)
        }
        b.pretend(BatteryReading(10, false), BatteryEvent.VERY_LOW)
        b.tell()
        b.pretend(BatteryReading(10, true), BatteryEvent.PLUGGED_IN)
        assertEquals(BatteryEvent.RELIEVED, b.event)
    }

    // ------------------------------------------------------------ what the monkey does

    private fun monkey(seed: Int = 5) = Random(seed)
        .let { MonkeyMovementController(MovementConfig(), it, MonkeyBrain(it) { hour }) { s -> sounds += s } }
        .apply { windowHeightPx = 550f; initialize(200f, 1750f); waitFor(Stage.IDLE) }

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

    private fun MonkeyMovementController.waitFor(wanted: Stage, sec: Float = 900f): List<Stage> =
        run(sec) { stage == wanted }.also { assertEquals("seen $it", wanted, stage) }

    @Test
    fun everyEventHasItsMove() {
        val moves = mapOf(
            BatteryEvent.PLUGGED_IN to Stage.CHARGE_IN, BatteryEvent.RELIEVED to Stage.CHARGE_IN,
            BatteryEvent.FULL to Stage.CHEER, BatteryEvent.UNPLUGGED to Stage.SALUTE,
            BatteryEvent.LOW to Stage.YAWN, BatteryEvent.VERY_LOW to Stage.BATTERY_LOW
        )
        for ((event, move) in moves) {
            val m = monkey()
            assertEquals(BatteryAnswer.MOVE, m.react(event))
            assertEquals(move, m.stage)
            if (event == BatteryEvent.RELIEVED) m.waitFor(Stage.FLIP, 4f)
            m.waitFor(Stage.IDLE, 8f)
        }
    }

    @Test
    fun thePictureOfTheBatteryBelongsToTheCableOnly() = assertEquals(
        setOf(BatteryEvent.PLUGGED_IN, BatteryEvent.RELIEVED, BatteryEvent.UNPLUGGED),
        BatteryEvent.entries.filter { it.isCable }.toSet()
    )

    @Test
    fun itGetsUpForItWhenItSits() {
        val m = monkey()
        m.waitFor(Stage.SIT)
        assertEquals(BatteryAnswer.MOVE, m.react(BatteryEvent.PLUGGED_IN))
        assertEquals(listOf(Stage.SIT_UP, Stage.CHARGE_IN), m.waitFor(Stage.CHARGE_IN, 3f))
    }

    @Test
    fun itLetsGoOfTheWallForTheCable() {
        for ((event, move) in listOf(BatteryEvent.PLUGGED_IN to Stage.CHARGE_IN, BatteryEvent.UNPLUGGED to Stage.SALUTE)) {
            val m = monkey()
            m.waitFor(Stage.CLIMB_UP)
            m.run(1.5f)
            assertEquals(BatteryAnswer.MOVE, m.react(event))
            assertEquals(listOf(Stage.DROP, Stage.LAND_SOFT, move), m.waitFor(move, 3f))
        }
    }

    @Test
    fun itFinishesWhatItDoesFirst() {
        val m = monkey()
        for (event in BatteryEvent.entries) {
            m.play()
            assertEquals(BatteryAnswer.LATER, m.react(event))
            m.eat()
            assertEquals(BatteryAnswer.LATER, m.react(event))
        }
        m.waitFor(Stage.IDLE)
        m.waitForUser()
        assertEquals("the menu is open", BatteryAnswer.LATER, m.react(BatteryEvent.FULL))
        m.goOn()
        m.pet(MonkeySpot(MonkeyPart.HEAD, 1), 0.1f)
        assertEquals(BatteryAnswer.LATER, m.react(BatteryEvent.FULL))
        m.endPet()
        m.waitFor(Stage.CLIMB_UP)
        assertEquals("on the wall", BatteryAnswer.LATER, m.react(BatteryEvent.FULL))
        m.waitFor(Stage.IDLE)
        m.staysUp = true
        assertEquals("the user is typing", BatteryAnswer.LATER, m.react(BatteryEvent.FULL))
    }

    @Test
    fun itStaysAsleep() {
        for (h in listOf(12, 23)) {
            hour = h
            val m = monkey()
            m.sleep()
            assertEquals("on its way to bed", BatteryAnswer.LATER, m.react(BatteryEvent.PLUGGED_IN))
            m.waitFor(Stage.ASLEEP)
            sounds.clear()
            for (event in BatteryEvent.entries) {
                assertEquals("$event", if (event.isCable) BatteryAnswer.QUIET else BatteryAnswer.LATER, m.react(event))
            }
            m.run(1f)
            assertEquals(Stage.ASLEEP, m.stage)
            assertEquals(emptyList<MonkeySound>(), sounds - MonkeySound.SNORE)
        }
    }

    @Test
    fun atNightItMakesNoSound() {
        hour = 23
        val m = monkey()
        for (event in BatteryEvent.entries) {
            sounds.clear()
            assertEquals(BatteryAnswer.MOVE, m.react(event))
            m.waitFor(Stage.IDLE, 10f)
            assertEquals("$event", emptyList<MonkeySound>(), sounds.toList())
            m.brain.onTouched()
        }
    }

    @Test
    fun itGoesOnDancing() {
        val m = monkey()
        m.music.isPlaying = true
        m.waitFor(Stage.CHILL)
        assertEquals(BatteryAnswer.QUIET, m.react(BatteryEvent.PLUGGED_IN))
        assertEquals(Stage.CHILL, m.stage)
        m.waitFor(Stage.CHILL_UP)
        m.run(6f)
        assertEquals(BatteryAnswer.QUIET, m.react(BatteryEvent.UNPLUGGED))
        assertEquals("nothing to see, so it waits", BatteryAnswer.LATER, m.react(BatteryEvent.FULL))
    }

    @Test
    fun itStaysWhereItWasToldTo() {
        val m = monkey()
        m.stay()
        m.react(BatteryEvent.PLUGGED_IN)
        assertEquals(Stage.CHARGE_IN, m.stage)
        val x = m.posX
        assertEquals(setOf(Stage.CHARGE_IN, Stage.IDLE), m.run(200f).toSet())
        assertEquals(x, m.posX, 1f)
    }

    @Test
    fun aTouchInterruptsItAtOnce() {
        for (event in BatteryEvent.entries - BatteryEvent.FULL) {
            val m = monkey()
            m.react(event)
            m.run(0.8f)
            assertTrue("$event", m.answerTap(MonkeySpot(MonkeyPart.BELLY, 1)))
            assertEquals(Stage.BELLY_TAP, m.stage)
        }
        val m = monkey()
        m.react(BatteryEvent.VERY_LOW)
        m.run(0.8f)
        m.eat()
        assertEquals(Stage.EAT, m.stage)
    }

    @Test
    fun itPlaysWithTheSmallBatteryNowAndThenWhileCharging() {
        val m = monkey()
        assertFalse(Stage.CHARGE_TOY in m.run(1800f))
        m.brain.isCharging = true
        val times = List(3) { seed -> monkey(seed).apply { brain.isCharging = true }.run(3600f).count { it == Stage.CHARGE_TOY } }
        assertTrue("in one hour $times", times.all { it in 6..16 })
    }

    @Test
    fun anEmptyBatteryMakesItCalmerButNotSlower() {
        fun hour(low: Boolean) = (0..3).flatMap { seed ->
            monkey(seed).apply { brain.isBatteryLow = low }.run(3600f)
        }.groupingBy { it }.eachCount()
        val usual = hour(low = false)
        val tired = hour(low = true)
        val both = "$usual\n$tired"
        assertTrue(both, tired.getValue(Stage.SIT_DOWN) > usual.getValue(Stage.SIT_DOWN))
        for (fun_ in listOf(Stage.CLIMB_UP, Stage.WALK, Stage.DANCE, Stage.FLIP)) {
            assertTrue("$fun_ $both", tired.getValue(fun_) > 0.6f * usual.getValue(fun_))
        }
        // the same way in the same time
        fun speed(low: Boolean) = monkey().run {
            brain.isBatteryLow = low
            waitFor(Stage.WALK)
            run(0.6f)
            val from = posX
            run(0.5f)
            kotlin.math.abs(posX - from)
        }
        assertEquals(speed(low = false), speed(low = true), 1f)
    }

    @Test
    fun theChargerGivesItsEnergyBack() {
        val m = monkey()
        m.brain.restore(0.2f, 0.5f, 0f)
        m.react(BatteryEvent.PLUGGED_IN)
        assertEquals(0.2f, m.brain.energy, 0.01f)
        m.waitFor(Stage.IDLE)
        m.react(BatteryEvent.RELIEVED)
        assertTrue(m.brain.energy > 0.55f)
    }
}
