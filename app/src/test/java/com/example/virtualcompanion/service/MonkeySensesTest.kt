package com.example.virtualcompanion.service

import com.example.virtualcompanion.service.MonkeyMovementController.Stage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random

class MonkeySensesTest {
    private val noise = Random(3)
    private val dt = 0.04f

    /** Holds the phone in this direction, trembling a little, and moves it on top of that. Returns all that was felt. */
    private fun MonkeySenses.move(
        sec: Float, x: Float = 0f, y: Float = 6f, z: Float = 7.8f, tremble: Float = 0.3f, by: (Float) -> Float = { 0f }
    ): Set<Shake> {
        val felt = mutableSetOf<Shake>()
        for (i in 0 until (sec / dt).toInt()) {
            fun hand() = (noise.nextFloat() - 0.5f) * 2f * tremble
            onMotion(x + hand() + by(i * dt), y + hand(), z + hand(), dt)
            step(dt)
            felt += shake
        }
        return felt
    }

    private fun shaking(strength: Float, timesPerSec: Float) = { t: Float -> strength * sin(2f * PI.toFloat() * timesPerSec * t) }

    // ------------------------------------------------------------ shaking

    @Test
    fun itFeelsAShakeAndItsEnd() {
        for (hz in listOf(2.5f, 3.3f, 4.5f, 6f)) {
            val s = MonkeySenses()
            s.move(2f)
            assertTrue("$hz", Shake.LIGHT in s.move(1f, by = shaking(13f, hz)))
            s.move(0.7f)
            assertEquals(Shake.NONE, s.shake)
        }
    }

    @Test
    fun aStrongOrLongShakeIsAHardOne() {
        val s = MonkeySenses()
        s.move(1f)
        assertTrue(Shake.HARD in s.move(1.5f, by = shaking(28f, 4f)))
        val long = MonkeySenses()
        long.move(1f)
        assertFalse(Shake.HARD in long.move(1f, by = shaking(13f, 4f)))
        assertTrue(Shake.HARD in long.move(2f, by = shaking(13f, 4f)))
    }

    @Test
    fun everydayMovementsAreNoShake() {
        val still = setOf(Shake.NONE)
        val s = MonkeySenses()
        s.move(1f)
        assertEquals("walking", still, s.move(20f, by = shaking(5f, 2f)))
        assertEquals("a bump", still, s.move(0.1f, by = { 20f }) + s.move(1f))
        assertEquals("turned round", still, s.move(1f, x = 9.8f, y = 0f, z = 0f) + s.move(1f, y = -6f) + s.move(1f, x = -9.8f, z = 0f))
        assertEquals("put down", still, s.move(0.08f, by = { -12f }) + s.move(0.08f, by = { 12f }) + s.move(1f))
    }

    // ------------------------------------------------------------ lying on its face

    private fun MonkeySenses.layDown(sec: Float = 2f) = move(sec, y = 0.1f, z = -9.75f, tremble = 0.04f)

    @Test
    fun itKnowsWhenThePhoneLiesOnItsFace() {
        val s = MonkeySenses()
        s.move(1f)
        assertNull(s.event)
        s.layDown()
        assertEquals(PhoneEvent.FACE_DOWN, s.event)
        s.onTold(PhoneEvent.FACE_DOWN)
        s.layDown(60f)
        assertNull(s.event)
        s.move(1f)
        assertEquals(PhoneEvent.FACE_UP, s.event)
        s.onTold(PhoneEvent.FACE_UP)
        s.move(1f)
        assertNull(s.event)
    }

    @Test
    fun onlyATableCounts() {
        val s = MonkeySenses()
        s.move(20f, y = 2f, z = -9.6f, tremble = 0.35f)
        assertNull("the user lies in bed and holds it above the head", s.event)
        s.layDown(0.8f)
        assertNull("turned over for a moment only", s.event)
        s.layDown()
        s.move(1f)
        assertNull("taken up again before the monkey had time", s.event)
    }

    // ------------------------------------------------------------ headphones

    private fun MonkeySenses.pass(sec: Float) = repeat((sec / dt).toInt()) { step(dt) }

    @Test
    fun headphonesAreToldOnce() {
        for (before in listOf(false, true)) {
            val s = MonkeySenses()
            s.onHeadphones(before)
            s.pass(2f)
            assertNull("so it was when it came", s.event)
            s.onHeadphones(!before)
            assertNull(s.event)
            s.pass(1f)
            val event = if (before) PhoneEvent.HEADPHONES_OUT else PhoneEvent.HEADPHONES_IN
            assertEquals(event, s.event)
            s.onTold(event)
            s.onHeadphones(!before)
            s.pass(5f)
            assertNull(s.event)
        }
    }

    @Test
    fun aShakyConnectionIsNoNews() {
        val s = MonkeySenses()
        s.onHeadphones(false)
        repeat(10) {
            s.onHeadphones(it % 2 == 0)
            s.pass(0.4f)
            assertNull(s.event)
        }
        s.pass(1f)
        assertNull(s.event)
        s.onHeadphones(true)
        s.pass(1f)
        s.onHeadphones(false)
        s.pass(1f)
        assertNull("in and out again before the monkey had time", s.event)
        s.onHeadphones(true)
        s.pass(25f)
        assertNull("old news", s.event)
    }

    @Test
    fun theSwitchTurnsAllOfItOff() {
        val s = MonkeySenses()
        s.isOn = false
        s.onHeadphones(false)
        s.onHeadphones(true)
        s.layDown(3f)
        assertNull(s.event)
        assertEquals(setOf(Shake.NONE), s.move(2f, by = shaking(28f, 4f)))
        PhoneTest.entries.forEach {
            s.pretend(it)
            assertNull(s.event)
            assertEquals(Shake.NONE, s.shake)
        }
    }

    @Test
    fun theTestSectionCanPretendEverything() {
        val s = MonkeySenses()
        repeat(2) {
            s.pretend(PhoneTest.HEADPHONES_IN)
            assertEquals(PhoneEvent.HEADPHONES_IN, s.event)
            s.onTold(PhoneEvent.HEADPHONES_IN)
            s.pretend(PhoneTest.SHAKE)
            assertEquals(Shake.LIGHT, s.shake)
            s.pass(2f)
            assertEquals(Shake.NONE, s.shake)
            s.pretend(PhoneTest.FACE_DOWN)
            assertEquals(PhoneEvent.FACE_DOWN, s.event)
            s.onTold(PhoneEvent.FACE_DOWN)
            s.pass(15f)
            assertEquals(PhoneEvent.FACE_UP, s.event)
            s.onTold(PhoneEvent.FACE_UP)
        }
    }

    // ------------------------------------------------------------ what the monkey does

    private val bounds = MovementBounds(minX = -125, maxX = 600, minY = -50, maxY = 1750)
    private val sounds = mutableListOf<MonkeySound>()
    private var hour = 12

    private fun monkey(seed: Int = 5) = Random(seed)
        .let { MonkeyMovementController(MovementConfig(), it, MonkeyBrain(it) { hour }) { s -> sounds += s } }
        .apply { windowHeightPx = 550f; initialize(200f, 1750f); waitFor(Stage.IDLE) }

    private fun MonkeyMovementController.run(sec: Float, shake: Shake = Shake.NONE, until: () -> Boolean = { false }): List<Stage> {
        val seen = mutableListOf(stage)
        var count = stageCount
        var t = 0f
        while (t < sec && !until()) {
            feelShake(shake)
            if (count != stageCount) seen += stage
            count = stageCount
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
    fun itKeepsItsBalanceWhenShaken() {
        val m = monkey()
        assertEquals(listOf(Stage.IDLE, Stage.WOBBLE), m.run(2f, Shake.LIGHT))
        assertEquals(listOf(Stage.WOBBLE, Stage.IDLE), m.waitFor(Stage.IDLE, 0.1f))
        // also if it was over at once
        m.run(0.1f, Shake.LIGHT)
        m.run(0.5f)
        assertEquals(Stage.WOBBLE, m.stage)
        m.waitFor(Stage.IDLE, 1f)
    }

    @Test
    fun aHardShakeMakesItDizzy() {
        for (first in listOf(Shake.LIGHT, Shake.HARD)) {
            val m = monkey()
            m.run(0.5f, first)
            m.run(1f, Shake.HARD)
            assertEquals(listOf(Stage.WOBBLE, Stage.DIZZY, Stage.SIT), m.waitFor(Stage.SIT, 7f))
            assertTrue(m.isSeated)
        }
        // it does not go on for ever
        val m = monkey()
        assertEquals(listOf(Stage.IDLE, Stage.WOBBLE, Stage.DIZZY), m.run(5f, Shake.HARD))
    }

    @Test
    fun atTheWallItHoldsOnOrSlips() {
        val m = monkey()
        m.waitFor(Stage.CLIMB_UP)
        m.run(1.2f)
        assertEquals(Stage.CLIMB_UP, m.stage)
        val y = m.posY
        m.run(1.5f, Shake.LIGHT)
        assertEquals(Stage.HOLD_ON, m.stage)
        assertEquals(y, m.posY, 0.2f * m.monkeyPx)
        assertEquals(listOf(Stage.HOLD_ON, Stage.CLIMB_UP), m.waitFor(Stage.CLIMB_UP, 1f))
        m.run(0.3f)
        assertEquals(listOf(Stage.CLIMB_UP, Stage.HOLD_ON, Stage.SLIP, Stage.FALL, Stage.LAND), m.run(8f, Shake.HARD) { m.stage == Stage.LAND })
    }

    @Test
    fun whereItWasToldToStayItOnlyHoldsOn() {
        val m = monkey()
        m.waitFor(Stage.CLIMB_UP)
        m.run(1f)
        m.stay()
        m.run(1f)
        assertEquals(listOf(Stage.CLING, Stage.HOLD_ON), m.run(5f, Shake.HARD))
        m.waitFor(Stage.CLING, 1f)
        m.run(20f)
        assertEquals(Stage.CLING, m.stage)
    }

    @Test
    fun sittingAndPlayingOnlyAHardShakeMatters() {
        val m = monkey()
        m.waitFor(Stage.SIT)
        assertFalse(Stage.DIZZY in m.run(1f, Shake.LIGHT))
        assertTrue(m.isSeated)
        m.run(0.1f)
        assertEquals(listOf(Stage.SIT, Stage.SIT_UP, Stage.DIZZY), m.run(3f, Shake.HARD))
        m.waitFor(Stage.IDLE)
        m.playWith(MonkeyToy.BALL)
        m.run(1f, Shake.LIGHT)
        assertEquals(MonkeyToy.BALL, m.toy)
        m.run(0.1f)
        m.run(1f, Shake.HARD)
        assertEquals(Stage.DIZZY, m.stage)
        assertNull(m.toy)
    }

    @Test
    fun itGoesOnWithWhatTheUserWants() {
        val m = monkey()
        m.eat()
        assertEquals(listOf(Stage.EAT), m.run(2f, Shake.HARD))
        m.waitFor(Stage.IDLE)
        m.waitForUser()
        assertEquals("the menu is open", listOf(Stage.CURIOUS), m.run(2f, Shake.HARD))
        assertFalse(m.react(PhoneEvent.HEADPHONES_IN))
        assertFalse(m.react(PhoneEvent.FACE_DOWN))
        m.goOn()
        m.run(0.1f)
        m.staysUp = true
        assertFalse("the user is typing", Stage.WOBBLE in m.run(2f, Shake.HARD))
        assertFalse(m.react(PhoneEvent.HEADPHONES_IN))
    }

    @Test
    fun itOpensOneEyeWhenShakenInItsSleep() {
        val m = monkey()
        m.sleep()
        m.waitFor(Stage.ASLEEP)
        assertEquals(listOf(Stage.ASLEEP, Stage.SLEEP_EYE), m.run(1f, Shake.HARD))
        m.waitFor(Stage.ASLEEP, 4f)
        m.run(60f)
        assertTrue(m.isAsleep)
    }

    @Test
    fun itAnswersToHeadphones() {
        val m = monkey()
        assertTrue(m.react(PhoneEvent.HEADPHONES_IN))
        assertEquals(listOf(Stage.LISTEN, Stage.IDLE), m.waitFor(Stage.IDLE, 3f))
        assertTrue(MonkeySound.TAP in sounds)
        assertTrue(m.react(PhoneEvent.HEADPHONES_OUT))
        assertEquals(listOf(Stage.WAVE, Stage.IDLE), m.waitFor(Stage.IDLE, 3f))
        // then the music starts
        m.react(PhoneEvent.HEADPHONES_IN)
        m.music.isPlaying = true
        m.waitFor(Stage.PHONES_ON, 8f)
        m.run(4f)
        assertTrue("it has its own on", m.react(PhoneEvent.HEADPHONES_IN))
        assertFalse("first it takes off its own", m.react(PhoneEvent.HEADPHONES_OUT))
        m.music.isPlaying = false
        m.waitFor(Stage.PHONES_OFF, 12f)
        m.waitFor(Stage.IDLE, 4f)
        assertTrue(m.react(PhoneEvent.HEADPHONES_OUT))
        assertEquals(Stage.WAVE, m.stage)
    }

    @Test
    fun headphonesEndItsOwnGameButNotThatOfTheUser() {
        val m = monkey()
        m.playWith(MonkeyToy.BALL)
        m.playRunTo(m.posX + 30f)
        assertEquals(Stage.WALK, m.stage)
        assertFalse(m.react(PhoneEvent.HEADPHONES_IN))
        assertEquals(MonkeyToy.BALL, m.toy)
        val alone = monkey()
        alone.brain.mayTakeToys = true
        alone.run(7_200f) { alone.toy != null }
        assertTrue(alone.playsAlone)
        alone.waitFor(Stage.READY, 8f)
        assertTrue(alone.react(PhoneEvent.HEADPHONES_IN))
        assertEquals(Stage.LISTEN, alone.stage)
        assertNull(alone.toy)
    }

    @Test
    fun itSleepsAsLongAsThePhoneLiesOnItsFace() {
        for (h in listOf(12, 23)) {
            hour = h
            val m = monkey()
            assertTrue(m.react(PhoneEvent.FACE_DOWN))
            m.waitFor(Stage.ASLEEP, 15f)
            m.run(600f)
            assertTrue("$h", m.isAsleep)
            assertTrue(m.react(PhoneEvent.FACE_UP))
            m.waitFor(Stage.HELLO, 9f)
            m.waitFor(Stage.IDLE, 4f)
        }
    }

    @Test
    fun turnedRoundEarlyItSimplyGoesOn() {
        for (sec in listOf(0.5f, 2f, 4f, 5.5f, 7f)) {
            val m = monkey()
            m.react(PhoneEvent.FACE_DOWN)
            m.run(sec)
            m.react(PhoneEvent.FACE_UP)
            m.waitFor(Stage.IDLE, 12f)
            assertFalse("$sec", m.isAsleep)
        }
    }

    @Test
    fun whoeverSleepsAlreadySleepsOn() {
        val m = monkey()
        m.sleep()
        m.waitFor(Stage.ASLEEP)
        assertTrue(m.react(PhoneEvent.FACE_DOWN))
        assertTrue(m.react(PhoneEvent.FACE_UP))
        m.run(5f)
        assertEquals(Stage.ASLEEP, m.stage)
        // it was told to stay, or dances
        val other = monkey()
        other.stay()
        assertTrue(other.react(PhoneEvent.FACE_DOWN))
        other.run(5f)
        assertEquals(Stage.IDLE, other.stage)
    }

    @Test
    fun afterAnUnlockItDoesNotSleepForEver() {
        val m = monkey()
        m.react(PhoneEvent.FACE_DOWN)
        m.waitFor(Stage.ASLEEP, 15f)
        // the phone was locked and is taken up without anybody watching it
        m.onSeenAgain(bounds)
        m.waitFor(Stage.IDLE, 120f)
    }

    @Test
    fun atNightItMakesNoSoundForThePhone() {
        hour = 23
        val m = monkey()
        sounds.clear()
        m.react(PhoneEvent.HEADPHONES_IN)
        m.waitFor(Stage.IDLE, 4f)
        m.run(1f, Shake.HARD)
        m.waitFor(Stage.SIT, 8f)
        assertEquals(emptyList<MonkeySound>(), sounds)
    }
}
