package com.example.virtualcompanion.service

import com.example.virtualcompanion.service.MonkeyMovementController.Stage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class MonkeyMusicTest {
    private val bounds = MovementBounds(minX = -125, maxX = 600, minY = -50, maxY = 1750)
    private val lying = setOf(Stage.CHILL_DOWN, Stage.CHILL, Stage.CHILL_PEEK, Stage.CHILL_UP)

    private fun monkey(seed: Int = 5, hour: Int = 12) = Random(seed).let { MonkeyMovementController(MovementConfig(), it, MonkeyBrain(it) { hour }) }
        .apply { windowHeightPx = 550f; initialize(-125f, 1750f) }

    /** Runs for the given time and returns every stage with the time at which it began. */
    private fun MonkeyMovementController.run(sec: Float, until: () -> Boolean = { false }): List<Pair<Stage, Float>> {
        val seen = mutableListOf(stage to 0f)
        var count = stageCount
        var t = 0f
        while (t < sec && !until()) {
            step(0.016f, bounds)
            t += 0.016f
            if (count != stageCount) seen += stage to t
            count = stageCount
        }
        assertTrue("never happened, now $stage", sec < 1_000f || t < sec)
        return seen
    }

    private fun MonkeyMovementController.waitFor(vararg wanted: Stage) = run(1_000f) { stage in wanted }
    private fun List<Pair<Stage, Float>>.names() = map { it.first }
    private fun dancing(seed: Int = 5) = monkey(seed).apply { music.isPlaying = true; waitFor(Stage.MUSIC_STEP) }

    @Test
    fun shortSoundsDoNotStartADance() {
        val m = monkey()
        repeat(200) {
            m.music.isPlaying = true
            m.run(1.2f)
            m.music.isPlaying = false
            m.run(0.4f)
            assertFalse(m.wearsPhones)
        }
    }

    @Test
    fun takesTurnsBetweenALongDanceAndALongRest() {
        for (seed in 1..6) {
            val m = monkey(seed).apply { music.isPlaying = true }
            val seen = m.run(900f)
            val on = seen.indexOfFirst { it.first == Stage.PHONES_ON }
            assertTrue("it puts the headphones on once", seen.count { it.first == Stage.PHONES_ON } == 1)
            val downs = seen.filter { it.first == Stage.CHILL_DOWN }.map { it.second }
            val ups = seen.filter { it.first == Stage.CHILL_UP }.map { it.second }
            val starts = listOf(seen.drop(on).first { it.first == Stage.MUSIC_GROOVE }.second) + ups.map { it + 1.75f }
            assertTrue(downs.size >= 4)
            for (i in 0 until downs.size - 1) {
                assertTrue("dance ${downs[i] - starts[i]}", downs[i] - starts[i] in 45f..60f)
                assertTrue("rest ${ups[i] - downs[i]}", ups[i] - downs[i] in 90f..123f)
            }
            assertTrue(seen.drop(on).none { it.first !in lying && !it.first.name.startsWith("MUSIC") && it.first != Stage.PHONES_ON && it.first != Stage.WALK })
        }
    }

    @Test
    fun everyDanceHasAllMovesInANewOrder() {
        val dance = MonkeyDance(Random(1))
        val all = List(20) { dance.pieces() }
        assertTrue(all.toSet().size > 10)
        for (d in all) {
            assertEquals(8, d.toSet().size)
            assertEquals(Stage.MUSIC_END, d.last())
            assertTrue(d.zipWithNext().none { it.first == it.second })
        }
    }

    @Test
    fun aShortPauseKeepsTheHeadphonesOn() {
        val m = dancing()
        m.run(1f)
        val piece = m.stage
        m.music.isPlaying = false
        assertEquals(listOf(piece, Stage.MUSIC_WAIT), m.run(2.7f).names())
        assertTrue(m.wearsPhones)
        m.music.isPlaying = true
        assertEquals("it goes on where it was", listOf(Stage.MUSIC_WAIT, piece), m.run(1f).names())
    }

    @Test
    fun aGapBetweenTwoSongsIsNotNoticed() {
        val m = dancing()
        m.run(0.5f)
        m.music.isPlaying = false
        assertEquals(1, m.run(0.3f).size)
        m.music.isPlaying = true
        assertEquals(1, m.run(1f).size)
    }

    @Test
    fun afterThreeSecondsOfSilenceTheHeadphonesGo() {
        val m = dancing()
        m.run(1f)
        m.music.isPlaying = false
        val seen = m.run(6f)
        assertEquals(listOf(Stage.MUSIC_WAIT, Stage.PHONES_OFF, Stage.IDLE), seen.names().drop(1).take(3))
        assertEquals(3f, seen.first { it.first == Stage.PHONES_OFF }.second, 0.05f)
        assertFalse(m.wearsPhones)
        // and with new music they come back
        m.music.isPlaying = true
        m.waitFor(Stage.PHONES_ON)
        assertTrue(m.wearsPhones)
    }

    @Test
    fun takesThemOffLyingDownAndThenGetsUp() {
        val m = dancing().apply { waitFor(Stage.CHILL) }
        m.run(3f)
        m.music.isPlaying = false
        assertEquals(
            listOf(Stage.CHILL, Stage.CHILL_WAIT, Stage.CHILL_OFF, Stage.CHILL_UP, Stage.IDLE), m.run(7f).names().take(5)
        )
        assertFalse(m.wearsPhones)
    }

    @Test
    fun dancesAtOnceWhenTheUserComesBack() {
        val moments = listOf<MonkeyMovementController.() -> Unit>(
            { waitFor(Stage.IDLE) }, { waitFor(Stage.CLIMB_UP); run(2f) }, { waitFor(Stage.BONK) }, { waitFor(Stage.SIT) },
            { music.isPlaying = true; waitFor(Stage.CHILL); run(20f) }, { music.isPlaying = true; waitFor(Stage.MUSIC_SPIN) }
        )
        for (moment in moments) {
            val m = monkey().apply { moment() }
            m.music.isPlaying = true
            m.onSeenAgain(bounds)
            assertEquals(Stage.MUSIC_GROOVE, m.stage)
            assertTrue(m.wearsPhones)
            assertEquals(1750f, m.posY, 0f)
            assertEquals(Stage.MUSIC_STEP, m.run(4.1f).names().last())
            val down = m.run(1_000f) { m.stage == Stage.CHILL_DOWN }.last().second
            assertTrue("$down", down + 4.1f in 45f..60f)
        }
    }

    @Test
    fun theHeadphonesAreGoneIfTheMusicEndedMeanwhile() {
        for (moment in listOf(Stage.MUSIC_TWIST, Stage.CHILL)) {
            val m = dancing().apply { waitFor(moment) }
            m.music.isPlaying = false
            m.onSeenAgain(bounds)
            assertFalse(m.wearsPhones)
            assertEquals(Stage.IDLE, m.stage)
        }
        // without music nothing changes
        val m = monkey().apply { waitFor(Stage.SIT) }
        m.onSeenAgain(bounds)
        assertEquals(Stage.SIT, m.stage)
    }

    @Test
    fun musicDoesNotWakeItFromRealSleep() {
        val m = monkey().apply { sleep(); waitFor(Stage.ASLEEP) }
        m.music.isPlaying = true
        assertEquals(listOf(Stage.ASLEEP), m.run(200f).names())
        m.onSeenAgain(bounds)
        assertEquals(Stage.ASLEEP, m.stage)
        m.wakeUp()
        assertEquals(listOf(Stage.WAKE, Stage.IDLE, Stage.PHONES_ON), m.run(5f).names().take(3))
        // but a nap ends
        val n = monkey(hour = 13).apply { brain.restore(0.02f, 0.6f, 0f); waitFor(Stage.ASLEEP) }
        n.music.isPlaying = true
        assertEquals(listOf(Stage.ASLEEP, Stage.WAKE, Stage.PHONES_ON), n.run(6f).names())
    }

    @Test
    fun wishesComeBeforeTheMusic() {
        val m = dancing()
        m.love()
        assertEquals(listOf(Stage.LOVE, Stage.IDLE, Stage.MUSIC_GROOVE), m.run(4f).names())
        m.sleep()
        assertEquals(listOf(Stage.PHONES_OFF, Stage.BEDTIME, Stage.ASLEEP), (m.run(10f).names() - Stage.WALK))
        assertFalse(m.wearsPhones)
        // lying down it gets up first
        val n = dancing().apply { waitFor(Stage.CHILL) }
        n.eat()
        assertTrue(n.willEat)
        assertEquals(listOf(Stage.CHILL_UP, Stage.EAT), n.run(2f).names())
    }

    @Test
    fun stayMeansStay() {
        val m = dancing()
        m.stay()
        assertEquals(listOf(Stage.IDLE), m.run(120f).names())
        m.music.isPlaying = false
        assertEquals(listOf(Stage.IDLE, Stage.PHONES_OFF, Stage.IDLE), m.run(60f).names())
        assertFalse(m.wearsPhones)
        val n = dancing().apply { waitFor(Stage.CHILL); stay() }
        assertEquals(listOf(Stage.CHILL_UP, Stage.IDLE), n.run(60f).names())
    }

    @Test
    fun theBubbleOnlyInterrupts() {
        val m = dancing()
        assertTrue(m.waitForUser())
        assertEquals(listOf(Stage.CURIOUS), m.run(20f).names())
        m.goOn()
        assertTrue(m.stage.name.startsWith("MUSIC"))
        m.waitFor(Stage.CHILL)
        assertTrue(m.waitForUser() && m.isWaiting && m.isLying)
        assertEquals(listOf(Stage.CHILL_WAIT), m.run(20f).names())
        m.goOn()
        assertEquals(listOf(Stage.CHILL_WAIT, Stage.CHILL), m.run(1f).names())
    }

    @Test
    fun dancesOnAfterItWasDragged() {
        val m = dancing()
        m.onHeld()
        m.run(2f)
        assertTrue(m.wearsPhones)
        m.resetToIdleAfterDrag(240f, 900f)
        assertEquals(Stage.MUSIC_GROOVE, m.waitFor(Stage.MUSIC_GROOVE).last().first)
        // held while the music ends: it takes them off when it stands again
        m.onHeld()
        m.music.isPlaying = false
        m.run(5f)
        m.resetToIdleAfterDrag(240f, 1700f)
        m.waitFor(Stage.PHONES_OFF)
    }
}
