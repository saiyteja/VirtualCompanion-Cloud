package com.example.virtualcompanion.service

import com.example.virtualcompanion.service.MonkeyMovementController.Stage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.random.Random

class MonkeyMovementControllerTest {
    private val bounds = MovementBounds(minX = -125, maxX = 600, minY = -50, maxY = 1750)
    private val sounds = mutableListOf<MonkeySound>()

    private fun monkey(mode: MovementMode = MovementMode.RANDOM, seed: Int = 7) =
        MonkeyMovementController(MovementConfig(mode = mode), Random(seed)) { sounds += it }
            .apply { windowHeightPx = 550f }

    /** Runs for the given time and returns the stages in the order in which they came. */
    private fun MonkeyMovementController.run(ms: Long, tick: Long = 16L, check: () -> Unit = {}): List<Stage> {
        val seen = mutableListOf(stage)
        var t = 0L
        while (t < ms) {
            update(tick, 2.75f, bounds)
            check()
            if (stage != seen.last()) seen += stage
            t += tick
        }
        return seen
    }

    @Test
    fun firstRoundTellsTheWholeStory() {
        val m = monkey().apply { initialize(-125f, 1750f) }
        val seen = m.run(18_500)
        assertEquals(
            listOf(
                Stage.WALK, Stage.JUMP, Stage.CLIMB_UP, Stage.REST, Stage.CLIMB_UP,
                Stage.BONK, Stage.FALL, Stage.LAND
            ),
            seen
        )
        assertEquals(1, sounds.count { it == MonkeySound.BONK })
        assertTrue(sounds.contains(MonkeySound.THUD))
    }

    @Test
    fun staysInsideTheBoundsAndNeverLeapsForAnHour() {
        for (tick in listOf(16L, 33L, 100L)) {
            val m = monkey(seed = tick.toInt()).apply { initialize(-125f, 1750f) }
            var x = m.posX
            var y = m.posY
            val limit = 550f * 0.745f * 10f * tick / 1000f + 2f
            val seen = m.run(3_600_000, tick) {
                assertTrue(m.posX in -125f..600f && m.posY in -50f..1750f)
                assertTrue("leap in ${m.stage}", abs(m.posX - x) <= limit && abs(m.posY - y) <= limit)
                x = m.posX
                y = m.posY
            }
            assertEquals(Stage.entries.toSet() - Stage.HELD, seen.toSet())
        }
    }

    @Test
    fun usesBothSidesWithMatchingClips() {
        val m = monkey().apply { initialize(-125f, 1750f) }
        val clips = mutableSetOf<String>()
        m.run(600_000) { clips += m.clip }
        assertTrue(clips.containsAll(listOf("Walk_R", "Walk_L", "Climb_Up_R", "Climb_Up_L", "Fall_R", "Fall_L", "Land", "Idle")))
    }

    @Test
    fun dropsWhenLetGoInTheMiddle() {
        val m = monkey().apply { initialize(-125f, 1750f); run(100) }
        m.onHeld()
        assertEquals("Held", m.clip)
        m.resetToIdleAfterDrag(240f, 200f)
        assertEquals(Stage.DROP, m.stage)
        assertEquals(listOf(Stage.DROP, Stage.LAND), m.run(1_500))
        assertEquals(1750f, m.posY, 0f)
        m.resetToIdleAfterDrag(240f, 1500f)
        assertEquals(Stage.LAND_SOFT, m.run(400).last())
    }

    @Test
    fun climbsWhenLetGoAtAnEdge() {
        val m = monkey().apply { initialize(-125f, 1750f); run(100) }
        m.resetToIdleAfterDrag(-110f, 900f)
        assertEquals("Climb_Up_L", m.clip)
        assertEquals("Cling_L", m.restingClip)
        m.resetToIdleAfterDrag(590f, 900f)
        assertEquals("Climb_Up_R", m.clip)
        assertEquals(600f, m.posX, 0f)
    }

    @Test
    fun menuNeverLeavesAOneTimeMoveHalfDone() {
        val m = monkey().apply { initialize(-125f, 1750f) }
        val oneTime = setOf(Stage.JUMP, Stage.REST, Stage.BONK, Stage.FALL, Stage.LAND, Stage.LAND_SOFT)
        repeat(400) {
            m.run(370)
            m.pause()
            assertTrue("${m.stage}", m.stage !in oneTime)
            val y = m.posY
            m.update(16L, 2.75f, bounds)
            assertTrue(abs(m.posY - y) < 20f)
        }
    }

    @Test
    fun walkOnlyNeverClimbs() {
        val m = monkey(MovementMode.WALK_ONLY).apply { initialize(-125f, 1750f) }
        assertEquals(setOf(Stage.WALK, Stage.IDLE), m.run(300_000).toSet())
    }
}
