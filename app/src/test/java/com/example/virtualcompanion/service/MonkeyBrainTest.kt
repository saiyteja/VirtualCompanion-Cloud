package com.example.virtualcompanion.service

import com.example.virtualcompanion.service.MonkeyMovementController.Stage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class MonkeyBrainTest {
    private val bounds = MovementBounds(minX = -125, maxX = 600, minY = -50, maxY = 1750)

    private fun brain(hour: Int = 12, energy: Float = 0.85f, mood: Float = 0.6f, seed: Int = 3) =
        MonkeyBrain(Random(seed)) { hour }.apply { restore(energy, mood, 0f) }

    /** The acts of a long time, with a fixed energy and mood. */
    private fun acts(hour: Int, energy: Float, mood: Float = 0.6f, alone: Boolean = false): Map<MonkeyAct, Int> {
        val b = brain(hour, energy, mood)
        val count = mutableMapOf<MonkeyAct, Int>()
        repeat(4_000) {
            if (!alone) b.onTouched()
            b.pass(12f, MonkeyEffort.AWAKE)
            b.restore(energy, mood, 0f)
            val act = b.nextAct()
            b.onAct(act)
            count[act] = (count[act] ?: 0) + 1
        }
        return count.withDefault { 0 }
    }

    @Test
    fun neverDoesTheSameTwiceInARow() {
        for (hour in 0..23) {
            val b = brain(hour, seed = hour)
            var last: MonkeyAct? = null
            repeat(2_000) {
                b.pass(3f, MonkeyEffort.AWAKE)
                val act = b.nextAct()
                assertTrue("$act twice", act != last)
                b.onAct(act)
                last = act
            }
        }
    }

    @Test
    fun climbsWhenFullOfEnergyAndRestsWhenTired() {
        val fit = acts(12, 1f)
        val tired = acts(12, 0.12f)
        assertTrue(fit.getValue(MonkeyAct.CLIMB) > 4 * tired.getValue(MonkeyAct.CLIMB))
        assertTrue(tired.getValue(MonkeyAct.SIT) > fit.getValue(MonkeyAct.SIT))
        assertTrue(tired.getValue(MonkeyAct.YAWN) > 3 * fit.getValue(MonkeyAct.YAWN))
        assertTrue(tired.getValue(MonkeyAct.NAP) > 0)
        assertEquals(0, fit.getValue(MonkeyAct.NAP))
    }

    @Test
    fun aGoodMoodBringsTricks() {
        fun tricks(m: Map<MonkeyAct, Int>) =
            m.getValue(MonkeyAct.DANCE) + m.getValue(MonkeyAct.FLIP) + m.getValue(MonkeyAct.CARTWHEEL)
        assertTrue(tricks(acts(12, 0.9f, mood = 1f)) > 2 * tricks(acts(12, 0.9f, mood = 0.4f)))
    }

    @Test
    fun wavesOnlyAfterALongTimeAlone() {
        assertEquals(0, acts(12, 0.8f).getValue(MonkeyAct.WAVE))
        assertTrue(acts(12, 0.8f, alone = true).getValue(MonkeyAct.WAVE) > 100)
    }

    @Test
    fun knowsTheTimeOfDay() {
        val morning = acts(8, 0.8f)
        val noon = acts(12, 0.8f)
        val evening = acts(20, 0.8f)
        val night = acts(1, 0.8f)
        assertTrue(morning.getValue(MonkeyAct.STRETCH) > 1.5 * noon.getValue(MonkeyAct.STRETCH))
        assertTrue(noon.getValue(MonkeyAct.CLIMB) > evening.getValue(MonkeyAct.CLIMB))
        assertTrue(evening.getValue(MonkeyAct.CLIMB) > 2 * night.getValue(MonkeyAct.CLIMB))
        // at night it goes to bed when it is left alone, and until then it yawns
        assertEquals(0, night.getValue(MonkeyAct.NAP))
        assertTrue(night.getValue(MonkeyAct.YAWN) > 3 * noon.getValue(MonkeyAct.YAWN))
        for (hour in 0..23) {
            val b = brain(hour)
            val isNight = hour >= 22 || hour < 6
            val times = List(30) {
                if (it % 10 == 0) b.onUnlocked() else b.onTouched()
                var sec = 0f
                while (!b.wantsToBed && sec < 40f) {
                    b.pass(0.1f, MonkeyEffort.AWAKE)
                    sec += 0.1f
                }
                b.onBed()
                sec
            }
            if (!isNight) assertTrue(times.all { it >= 40f })
            else {
                // the first time after an unlock soon, later now and then
                for (i in 0 until 30 step 10) assertEquals(15f, times[i], 0.2f)
                assertTrue("$times", times.all { it in 14.8f..30.2f } && times.max() - times.min() > 8f)
            }
        }
    }

    @Test
    fun foodLoveAndPlayChangeEnergyAndMood() {
        val b = brain(energy = 0.4f, mood = 0.5f)
        b.onFed()
        assertEquals(0.65f, b.energy, 0.001f)
        assertEquals(0.64f, b.mood, 0.001f)
        b.onLoved()
        assertEquals(0.84f, b.mood, 0.001f)
        b.onPlayed()
        assertTrue(b.energy < 0.65f)
        repeat(20) { b.onLoved(); b.onFed() }
        assertEquals(1f, b.mood, 0f)
        assertEquals(1f, b.energy, 0f)
    }

    @Test
    fun theMoodNeverBecomesBad() {
        val b = brain(mood = 0.6f)
        repeat(24 * 60) { b.pass(60f, MonkeyEffort.SITTING) }
        assertTrue(b.mood >= 0.3f)
        assertEquals(1f, b.boredom, 0f)
        b.onTouched()
        assertEquals(0f, b.boredom, 0f)
    }

    @Test
    fun remembersAndRestsWhileAway() {
        val b = brain()
        b.restore(0.2f, 0.9f, 3_600f)
        assertEquals(0.7f, b.energy, 0.001f)
        assertTrue(b.mood in 0.55f..0.9f)
        b.restore(Float.NaN, 0.9f, 10f)
        assertEquals(0.7f, b.energy, 0.001f)
        b.restore(7f, -3f, -5f)
        assertEquals(1f, b.energy, 0f)
        assertEquals(0.3f, b.mood, 0f)
    }

    /** One hour without any wish at four times of the day: enough variety, enough rest, never stuck. */
    @Test
    fun livesAVariedLifeAtAnyTimeOfDay() {
        val quiet = setOf(Stage.IDLE, Stage.SIT, Stage.DOZE, Stage.ASLEEP, Stage.TAIL_PLAY, Stage.BEDTIME)
        val quietShare = mutableMapOf<Int, Float>()
        for (hour in listOf(8, 13, 20, 1)) {
            val time = mutableMapOf<Stage, Float>()
            for (seed in 1..4) {
                val random = Random(seed)
                val m = MonkeyMovementController(MovementConfig(), random, MonkeyBrain(random) { hour })
                m.windowHeightPx = 550f
                m.initialize(-125f, 1750f)
                var t = 0f
                while (t < 3_600f) {
                    m.step(0.02f, bounds)
                    time[m.stage] = (time[m.stage] ?: 0f) + 0.02f
                    t += 0.02f
                }
            }
            val all = time.values.sum()
            quietShare[hour] = quiet.sumOf { (time[it] ?: 0f).toDouble() }.toFloat() / all
            if (hour == 1) {
                assertTrue("it sleeps at night", (time[Stage.ASLEEP] ?: 0f) / all > 0.9f)
                continue
            }
            assertTrue("too little variety at $hour: ${time.keys}", time.size >= 20)
            assertTrue("one thing fills the hour at $hour", time.values.max() / all < 0.6f)
        }
        assertTrue(quietShare.getValue(1) > quietShare.getValue(20))
        assertTrue(quietShare.getValue(20) > quietShare.getValue(13))
        assertTrue("moves too much by day", quietShare.getValue(13) > 0.3f)
        assertTrue("moves too little by day", quietShare.getValue(13) < 0.75f)
    }
}
