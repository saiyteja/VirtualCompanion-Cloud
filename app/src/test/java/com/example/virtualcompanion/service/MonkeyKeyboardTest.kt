package com.example.virtualcompanion.service

import com.example.virtualcompanion.service.MonkeyMovementController.Stage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.random.Random

class MonkeyKeyboardTest {
    private val bounds = MovementBounds(minX = -125, maxX = 600, minY = 60, maxY = 1850)
    private var hour = 12
    private val head = MonkeySpot(MonkeyPart.HEAD)

    private fun monkey(seed: Int = 5) = Random(seed)
        .let { MonkeyMovementController(MovementConfig(), it, MonkeyBrain(it) { hour }) }
        .apply { windowHeightPx = 550f; initialize(200f, 1850f); waitFor(Stage.IDLE) }

    private fun MonkeyMovementController.run(sec: Float, until: () -> Boolean = { false }): Float {
        var t = 0f
        while (t < sec && !until()) {
            val x = posX
            val y = posY
            step(0.016f, bounds)
            assertTrue("leap in $stage", abs(posX - x) <= 60f && abs(posY - y) <= 60f)
            t += 0.016f
        }
        return t
    }

    private fun MonkeyMovementController.waitFor(wanted: Stage, sec: Float = 400f) =
        run(sec) { stage == wanted }.also { assertEquals(wanted, stage) }

    private val MonkeyMovementController.isAtTop: Boolean
        get() = stage == Stage.CLING && posY <= bounds.minY + 25f

    @Test
    fun hurriesToTheTopAndStaysThere() {
        for (seed in 0..30) {
            val m = monkey(seed)
            m.staysUp = true
            // half the screen belongs to the keyboard; that part should be free soon
            val free = m.run(20f) { m.posY + 550f < 1100f }
            assertTrue("seed $seed: $free s", free < 5f)
            assertTrue("fingers get through meanwhile", m.isInTheWay)
            m.run(10f) { m.isAtTop }
            assertTrue("seed $seed ${m.stage} ${m.posY}", m.isAtTop)
            assertFalse(m.isInTheWay)
            m.run(60f) { !m.isAtTop }
            assertTrue("seed $seed stays: ${m.stage}", m.isAtTop)
        }
    }

    @Test
    fun hurriesInFromTheSideWhenTheKeyboardIsAlreadyOpen() {
        val calm = monkey(4).apply { initialize(-600f, 1850f) }
        val usual = calm.run(20f) { calm.stage != Stage.WALK }
        val m = monkey(4).apply { initialize(-600f, 1850f) }
        m.staysUp = true
        val hurried = m.run(20f) { m.stage != Stage.WALK }
        assertTrue("$hurried s instead of $usual s", hurried < 0.75f * usual)
        m.run(20f) { m.isAtTop }
        assertTrue("${m.stage}", m.isAtTop)
    }

    @Test
    fun comesDownWhenTheKeyboardCloses() {
        val m = monkey()
        m.staysUp = true
        m.run(15f)
        m.staysUp = false
        assertEquals(Stage.CLIMB_DOWN, m.stage)
        m.waitFor(Stage.IDLE, 20f)
        assertEquals(1850f, m.posY, 1f)
        m.run(200f) { m.stage == Stage.WALK }
        assertEquals("life goes on", Stage.WALK, m.stage)
    }

    @Test
    fun getsUpFromItsBedAndFromItsSeat() {
        hour = 23
        val sleeper = monkey()
        sleeper.waitFor(Stage.ASLEEP)
        assertTrue(sleeper.isTucked)
        sleeper.staysUp = true
        assertTrue(sleeper.run(20f) { sleeper.isAtTop } < 12f)
        sleeper.staysUp = false
        sleeper.waitFor(Stage.ASLEEP, 60f)
        hour = 12
        val seated = monkey(3)
        seated.waitFor(Stage.SIT)
        seated.staysUp = true
        assertTrue(seated.run(20f) { seated.isAtTop } < 10f)
    }

    @Test
    fun doesNotDanceOnTheKeyboard() {
        val m = monkey(6)
        m.music.isPlaying = true
        m.waitFor(Stage.CHILL)
        m.staysUp = true
        m.run(20f) { m.isAtTop }
        assertTrue("${m.stage}", m.isAtTop && m.wearsPhones)
        m.run(30f) { !m.isAtTop }
        assertTrue("${m.stage}", m.isAtTop)
        m.staysUp = false
        m.run(30f) { m.stage.name.startsWith("MUSIC") }
        assertTrue("dances on: ${m.stage}", m.stage.name.startsWith("MUSIC"))
    }

    @Test
    fun aWishComesFirstAndPettingIsPossibleUpThere() {
        val m = monkey()
        m.staysUp = true
        m.run(15f)
        repeat(100) { m.pet(head, 0.016f); m.step(0.016f, bounds) }
        assertEquals(Stage.PET_CLING, m.stage)
        m.endPet()
        m.run(2f)
        assertTrue("${m.stage}", m.isAtTop)
        m.love()
        m.waitFor(Stage.LOVE, 10f)
        m.run(30f) { m.isAtTop }
        assertTrue("and up again: ${m.stage}", m.isAtTop)
        // told to stay: it still makes room, and comes back to the floor afterwards
        val told = monkey(8)
        told.stay()
        told.staysUp = true
        told.run(20f) { told.isAtTop }
        assertTrue(told.isAtTop)
        told.staysUp = false
        told.waitFor(Stage.IDLE, 20f)
        told.run(60f) { told.stage != Stage.IDLE }
        assertEquals(Stage.IDLE, told.stage)
    }

    @Test
    fun theKeyboardMayOpenAndCloseAtAnyMoment() {
        for (seed in 0..60) {
            hour = if (seed % 3 == 0) 23 else 12
            val r = Random(seed)
            val m = monkey(seed)
            m.music.isPlaying = seed % 4 == 1
            repeat(25) {
                m.run(r.nextFloat() * 9f)
                when (r.nextInt(6)) {
                    0 -> m.eat()
                    1 -> m.trick()
                    2 -> { m.onHeld(); m.resetToIdleAfterDrag(r.nextInt(-125, 600).toFloat(), r.nextInt(60, 1850).toFloat()) }
                    else -> m.staysUp = !m.staysUp
                }
            }
            m.staysUp = true
            m.run(60f) { m.isAtTop }
            assertTrue("seed $seed stuck in ${m.stage}", m.isAtTop)
        }
    }

    @Test
    fun theEdgesOfTheWindowSlideAndAlwaysLeaveEnoughRoom() {
        val cut = SlidingCut()
        val r = Random(3)
        val clips = Stage.entries.map { MonkeyRoom.of(it.clipName + if (it.sided) "_R" else "", wearsPhones = false) }
        repeat(300) {
            val needed = clips.random(r)
            var t = 0f
            var resized = 0
            while (t < 4f) {
                val (left, top, width) = listOf(cut.left, cut.top, cut.width)
                cut.step(needed, 1 / 60f)
                t += 1 / 60f
                assertTrue("gives room soon", abs(cut.left - left) <= 0.0101f && abs(cut.top - top) <= 0.0101f)
                if (cut.width != width) resized++
                assertTrue("right", cut.left + cut.width >= needed.right - 0.0011f)
                assertTrue("bottom", cut.top + cut.height >= 1f - 0.0011f)
                // from the lowest clip to the highest it takes 0.62 s
                if (t > 0.65f) assertTrue("left and top", cut.left <= needed.left + 1e-4f && cut.top <= needed.top + 1e-4f)
            }
            assertTrue("resized $resized times", resized <= 2)
            assertTrue("$cut", needed.left - cut.left < 0.05f && needed.top - cut.top < 0.05f)
            assertTrue(cut.left + cut.width - needed.right < 0.05f && cut.top + cut.height < 1.001f)
        }
    }

    @Test
    fun theWindowIsNarrowInCalmMovesAndNeverTooSmall() {
        val standing = MonkeyRoom.of("Idle", wearsPhones = false)
        assertTrue(standing.right - standing.left < 0.62f)
        assertTrue(MonkeyRoom.of("Walk_R", wearsPhones = false).let { it.right - it.left } < 0.62f)
        assertTrue("room for the headphones", MonkeyRoom.of("Idle", wearsPhones = true).left < standing.left)
        assertEquals(WindowCut.WHOLE, MonkeyRoom.of("Cartwheel_R", wearsPhones = false))
        for (stage in Stage.entries) for (side in if (stage.sided) listOf("_R", "_L") else listOf("")) {
            val room = MonkeyRoom.of(stage.clipName + side, wearsPhones = false)
            assertTrue("$stage $room", room.left in 0f..0.45f && room.right in 0.55f..1f && room.top in 0f..0.45f)
        }
        assertEquals(WindowCut(0.1f, 0.9f, 0f), WindowCut(0.1f, 0.5f, 0.2f) + WindowCut(0.3f, 0.9f, 0f))
    }
}
