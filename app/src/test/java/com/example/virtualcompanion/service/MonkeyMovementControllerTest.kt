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

    private fun monkey(mode: MovementMode = MovementMode.RANDOM, seed: Int = 7, hour: Int = 12) =
        Random(seed).let { MonkeyMovementController(MovementConfig(mode = mode), it, MonkeyBrain(it) { hour }) { s -> sounds += s } }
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
    fun climbsAreIrregularAndMostEndWithAFall() {
        val heights = mutableListOf<Float>()
        val ends = mutableMapOf<Stage, Int>()
        val firstRounds = mutableSetOf<List<Stage>>()
        var rests = 0
        for (seed in 1..200) {
            sounds.clear()
            val m = monkey(seed = seed).apply { initialize(-125f, 1750f) }
            var highest = m.posY
            val seen = mutableListOf(m.stage)
            while (seen.size < 12 && seen.last() !in setOf(Stage.LAND, Stage.LAND_SOFT)) {
                m.step(0.016f, bounds)
                highest = minOf(highest, m.posY)
                if (m.stage != seen.last()) seen += m.stage
            }
            assertEquals(listOf(Stage.WALK, Stage.JUMP, Stage.CLIMB_UP), seen.take(3))
            val end = seen.first { it == Stage.SLIP || it == Stage.BONK || it == Stage.CLIMB_DOWN }
            ends[end] = (ends[end] ?: 0) + 1
            if (Stage.REST in seen) rests++
            if (end != Stage.CLIMB_DOWN) {
                assertEquals(listOf(Stage.FALL, Stage.LAND), seen.takeLast(2))
                assertTrue(sounds.contains(MonkeySound.THUD))
            }
            val share = (1750f - highest) / 1800f
            if (end == Stage.SLIP) heights += share else assertEquals(1f, share, 0.01f)
            firstRounds += seen.toList()
        }
        val falls = ends.getValue(Stage.SLIP) + ends.getValue(Stage.BONK)
        assertTrue("$ends", falls in 150..190 && ends.getValue(Stage.SLIP) in 95..145 && ends.getValue(Stage.BONK) > 25)
        assertTrue("never below the middle: ${heights.min()}", heights.min() >= 0.5f)
        assertTrue("${heights.min()} ${heights.max()}", heights.min() < 0.62f && heights.max() in 0.85f..0.97f)
        assertTrue("$rests", rests in 75..145)
        assertTrue(firstRounds.size >= 6)
    }

    @Test
    fun walksInWithoutAClimbWhenTiredOrAtNight() {
        val tired = monkey().apply { brain.restore(0.1f, 0.6f, 0f) }
        for (m in listOf(tired, monkey(hour = 1))) {
            m.initialize(-550f, 1750f)
            assertEquals(listOf(Stage.WALK, Stage.IDLE), m.run(3_500))
            assertTrue(m.posX > bounds.minX + 100f)
        }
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
        val all = mutableSetOf<Stage>()
        for (tick in listOf(8L, 16L, 33L, 50L)) {
            val m = monkey(seed = tick.toInt()).apply { initialize(-125f, 1750f) }
            var x = m.posX
            var y = m.posY
            val limit = 550f * 0.745f * 10f * tick / 1000f + 2f
            val wishes = Random(tick)
            var ms = 0L
            val seen = m.run(5_400_000, tick) {
                ms += tick
                // the last half hour nobody plays with it
                if (ms in 3_600_000 until 3_600_000 + tick) { m.wakeUp(); m.goOn() }
                // music now and then, with short pauses, also while it walks, climbs, eats or sleeps
                val minute = ms % 420_000
                m.music.isPlaying = minute in 60_000..330_000 && ms % 47_000 > 2_000 && ms % 131_000 > 6_000
                if (ms < 3_600_000 && wishes.nextInt(10_000 / tick.toInt()) == 0) when (wishes.nextInt(7)) {
                    0 -> m.eat()
                    1 -> m.play()
                    2 -> m.love()
                    3 -> m.sleep()
                    4 -> m.waitForUser(hoping = wishes.nextBoolean())
                    5 -> m.goOn()
                    else -> { m.wakeUp(); m.goOn() }
                }
                // the cable goes in and out, whatever it is doing
                m.brain.isCharging = ms % 600_000 < 300_000
                if (ms < 3_600_000 && wishes.nextInt(60_000 / tick.toInt()) == 0) m.react(BatteryEvent.entries.random(wishes))
                // headphones come and go, the phone is laid down, taken up and shaken
                if (ms < 3_600_000 && wishes.nextInt(60_000 / tick.toInt()) == 0) m.react(PhoneEvent.entries.random(wishes))
                m.feelShake(if (ms < 3_600_000 && ms % 53_000 < 1_500) (if (ms % 106_000 < 53_000) Shake.LIGHT else Shake.HARD) else Shake.NONE)
                assertTrue(m.posX in -125f..600f && m.posY in -70.5f..1750f)
                assertTrue("leap in ${m.stage}", abs(m.posX - x) <= limit && abs(m.posY - y) <= limit)
                x = m.posX
                y = m.posY
            }
            all += seen
            assertTrue("tick $tick did only ${seen.toSet()}", seen.toSet().size > 45)
        }
        // what belongs to the unlocking and to the night is in MonkeyGreetingTest
        val others = setOf(
            Stage.HELD, Stage.HELLO, Stage.HELLO_HOP, Stage.PEEK, Stage.PEEK_BOO, Stage.RUN, Stage.JOY,
            Stage.NIGHT_DOWN, Stage.SLEEP_EYE, Stage.SLEEP_TURN, Stage.NIGHT_RISE,
            // and these to being touched, see MonkeyTouchTest
            Stage.PET_HEAD, Stage.PET_CHEEK, Stage.TICKLE, Stage.PET_SIT, Stage.PET_CHILL, Stage.PET_CLING, Stage.PET_SLEEP,
            Stage.PET_END, Stage.NOSE_TAP, Stage.EAR_TAP, Stage.BELLY_TAP, Stage.FOOT_TAP, Stage.TAIL_TAP,
            Stage.SULK_IN, Stage.SULK, Stage.SULK_OUT,
            // and these to the toys, see MonkeyToysTest
            Stage.READY, Stage.KICK, Stage.BALL_PICK, Stage.BALL_CARRY, Stage.BALL_THROW, Stage.HEADER,
            Stage.BALLOON_BLOW, Stage.BUBBLE_BLOW, Stage.STARTLE
        )
        assertEquals("never did", emptySet<Stage>(), Stage.entries.toSet() - others - all)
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
        // the cartwheel brings its own curve from the clip, a little over 1.2 at its fastest
        assertTrue("$worst in $where", worst < 1.4f)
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

    /** Runs until the monkey does the wanted thing by itself. */
    private fun MonkeyMovementController.waitFor(wanted: Stage, sec: Float = 1f) {
        var t = 0L
        while (stage != wanted || clipTime < sec) {
            update(16L, 2.75f, bounds)
            t += 16L
            assertTrue("no $wanted within an hour", t < 3_600_000)
        }
    }

    @Test
    fun getsUpFromTheFloorBeforeItDoesWhatTheUserWishes() {
        for (seated in listOf(Stage.SIT, Stage.TAIL_PLAY, Stage.DOZE)) {
            val m = monkey(hour = 20).apply { initialize(-125f, 1750f) }
            m.waitFor(seated)
            m.eat()
            assertTrue(m.willEat)
            assertEquals(listOf(Stage.SIT_UP, Stage.EAT), m.run(3_000))
        }
    }

    @Test
    fun staysSeatedWhileTheUserLooksAtTheBubble() {
        val m = monkey().apply { initialize(-125f, 1750f) }
        m.waitFor(Stage.SIT)
        assertTrue(m.waitForUser() && m.isWaiting && m.isSeated)
        val count = m.stageCount
        assertTrue(m.waitForUser(hoping = true))
        assertEquals(listOf(Stage.SIT), m.run(120_000))
        assertEquals("the clip must not start again", count, m.stageCount)
        m.goOn()
        assertTrue(!m.isWaiting)
        assertTrue(m.run(60_000).size > 1)
        // "Stay here" also works on the floor
        m.waitFor(Stage.SIT)
        m.stay()
        assertEquals(listOf(Stage.SIT), m.run(120_000))
        m.love()
        assertEquals(listOf(Stage.SIT_UP, Stage.LOVE), m.run(2_000))
    }

    @Test
    fun aNapEndsByItselfButSleepOnRequestDoesNot() {
        val m = monkey(hour = 13).apply { initialize(-125f, 1750f) }
        m.brain.restore(0.02f, 0.6f, 0f)
        m.waitFor(Stage.ASLEEP)
        assertTrue(m.isNapping)
        val before = m.brain.energy
        assertTrue(Stage.WAKE in m.run(100_000))
        assertTrue(m.brain.energy > before)
        m.sleep()
        m.waitFor(Stage.ASLEEP)
        assertTrue(!m.isNapping)
        assertEquals(listOf(Stage.ASLEEP), m.run(1_200_000))
        // a nap turns into real sleep when the user wishes it
        val n = monkey(hour = 13).apply { initialize(-125f, 1750f) }
        n.brain.restore(0.02f, 0.6f, 0f)
        n.waitFor(Stage.ASLEEP)
        n.sleep()
        assertTrue(n.isAsleep && !n.isNapping)
        assertEquals(listOf(Stage.ASLEEP), n.run(1_200_000))
    }

    @Test
    fun walkOnlyNeverClimbs() {
        val m = monkey(MovementMode.WALK_ONLY).apply { initialize(-125f, 1750f) }
        assertEquals(setOf(Stage.WALK, Stage.IDLE), m.run(300_000).toSet())
    }
}
