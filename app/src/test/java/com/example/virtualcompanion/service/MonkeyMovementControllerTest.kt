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
    fun wishesWhileItWalksInWaitUntilItIsOnTheScreen() {
        val wishes = listOf<Pair<Stage, MonkeyMovementController.() -> Unit>>(
            Stage.IDLE to { stay() }, Stage.LOVE to { love() }, Stage.DANCE to { play() }, Stage.EAT to { eat() },
            Stage.BEDTIME to { sleep() }
        )
        for ((expected, wish) in wishes) {
            val m = monkey().apply { initialize(-550f, 1750f) }
            m.run(300)
            assertTrue("no bubble outside the screen", !m.waitForUser() && m.stage == Stage.WALK)
            m.wish()
            var firstX = Float.NaN
            val seen = m.run(6_000) { if (firstX.isNaN() && m.stage != Stage.WALK) firstX = m.posX }
            assertEquals(expected, seen[1])
            assertTrue("$expected began at $firstX", firstX >= bounds.minX + 100f)
        }
        // "Stay here" really stays
        val m = monkey().apply { initialize(-550f, 1750f) }
        m.stay()
        assertEquals(listOf(Stage.WALK, Stage.IDLE), m.run(60_000))
    }

    @Test
    fun staysInsideTheBoundsAndNeverLeapsForAnHour() {
        for (tick in listOf(8L, 16L, 33L, 50L)) {
            val m = monkey(seed = tick.toInt()).apply { initialize(-125f, 1750f) }
            var x = m.posX
            var y = m.posY
            val limit = 550f * 0.745f * 10f * tick / 1000f + 2f
            val wishes = Random(tick)
            val seen = m.run(3_600_000, tick) {
                if (wishes.nextInt(20_000 / tick.toInt()) == 0) when (wishes.nextInt(7)) {
                    0 -> m.eat()
                    1 -> m.play()
                    2 -> m.love()
                    3 -> m.sleep()
                    4 -> m.waitForUser(hoping = wishes.nextBoolean())
                    5 -> m.goOn()
                    else -> { m.wakeUp(); m.goOn() }
                }
                assertTrue(m.posX in -125f..600f && m.posY in -70.5f..1750f)
                assertTrue("leap in ${m.stage}", abs(m.posX - x) <= limit && abs(m.posY - y) <= limit)
                x = m.posX
                y = m.posY
            }
            assertEquals(Stage.entries.toSet() - Stage.HELD, seen.toSet())
        }
    }

    @Test
    fun windowNeverChangesItsSpeedSuddenlyOnTheFloor() {
        val m = monkey().apply { initialize(-125f, 1750f) }
        var x = m.posX
        var v = 0f
        var worst = 0f
        var where = ""
        val trace = ArrayDeque<String>()
        m.run(600_000) {
            val now = m.posX - x
            trace += "${m.stage}${m.side} ${m.clipTime} ${m.posX}"; if (trace.size > 9) trace.removeFirst()
            if (m.stage != Stage.JUMP && m.stage != Stage.HELD) { if (abs(now - v) > worst) where = trace.joinToString(); worst = maxOf(worst, abs(now - v)) }
            v = now
            x = m.posX
        }
        // walking is 3.6 px a frame; without soft starts the speed would change by all of it at once
        assertTrue("$worst in $where", worst < 1.2f)
    }

    @Test
    fun eatsShowsItsTricksAndGoesOn() {
        val m = monkey().apply { initialize(-125f, 1750f); run(3_000) }
        assertTrue(m.waitForUser())
        assertEquals("Curious", m.clip)
        assertTrue(m.waitForUser(hoping = true))
        m.eat()
        assertEquals(
            listOf(Stage.EAT, Stage.DANCE, Stage.FLIP, Stage.CARTWHEEL, Stage.HANDSTAND, Stage.CHEER, Stage.IDLE),
            m.run(17_300)
        )
        assertEquals(1750f, m.posY, 0.5f)
    }

    @Test
    fun comesDownFromTheWallBeforeItEats() {
        val m = monkey().apply { initialize(-125f, 1750f) }
        while (m.stage != Stage.CLIMB_UP) m.update(16L, 2.75f, bounds)
        m.run(2_000)
        assertTrue(m.waitForUser())
        assertEquals("Cling_R", m.clip)
        m.eat()
        assertTrue(m.willEat)
        assertEquals(listOf(Stage.DROP, Stage.LAND_SOFT, Stage.EAT), m.run(2_500))
    }

    @Test
    fun sleepsUntilWokenAndHasRoomToLieDown() {
        val m = monkey().apply { initialize(-125f, 1750f); run(200) }
        m.sleep()
        val seen = m.run(60_000)
        assertEquals(listOf(Stage.WALK, Stage.BEDTIME, Stage.ASLEEP), seen.takeLast(3))
        assertTrue(m.posX > -125f + 0.25f * m.monkeyPx)
        m.wakeUp()
        assertEquals(Stage.WAKE, m.stage)
        assertEquals(Stage.IDLE, m.run(3_500).last())
        m.sleep()
        m.run(6_800)
        assertTrue(m.isAsleep)
        m.love()
        assertEquals(listOf(Stage.WAKE, Stage.LOVE), m.run(5_000).takeLast(2))
    }

    @Test
    fun staysWhenAsked() {
        val m = monkey().apply { initialize(-125f, 1750f); run(3_000) }
        m.stay()
        assertEquals(listOf(Stage.IDLE), m.run(120_000))
        m.play()
        assertEquals(Stage.DANCE, m.stage)
    }

    @Test
    fun wishesNeverCutAMoveInTheAir() {
        val m = monkey().apply { initialize(-125f, 1750f); run(3_000) }
        m.play()
        while (m.stage != Stage.FLIP || m.clipTime < 0.8f) m.update(16L, 2.75f, bounds)
        m.sleep()
        assertEquals(Stage.FLIP, m.stage)
        assertEquals(listOf(Stage.FLIP, Stage.BEDTIME), m.run(2_500).let { it - Stage.WALK })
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
        assertTrue(m.waitForUser())
        assertEquals("Cling_L", m.clip)
        m.resetToIdleAfterDrag(590f, 900f)
        assertEquals("Climb_Up_R", m.clip)
        // it glides the last bit to the edge
        assertEquals(590f, m.posX, 0f)
        m.run(900)
        assertEquals(600f, m.posX, 0.5f)
    }

    @Test
    fun bubbleNeverInterruptsAOneTimeMove() {
        val m = monkey().apply { initialize(-125f, 1750f) }
        val busy = setOf(Stage.JUMP, Stage.BONK, Stage.FALL, Stage.LAND, Stage.LAND_SOFT, Stage.DROP)
        repeat(400) {
            m.run(370)
            val before = m.stage
            assertEquals(before !in busy, m.waitForUser())
            if (before in busy) assertEquals(before, m.stage)
            m.goOn()
        }
    }

    @Test
    fun walkOnlyNeverClimbs() {
        val m = monkey(MovementMode.WALK_ONLY).apply { initialize(-125f, 1750f) }
        assertEquals(setOf(Stage.WALK, Stage.IDLE), m.run(300_000).toSet())
    }
}
