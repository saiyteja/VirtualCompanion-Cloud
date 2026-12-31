package com.example.virtualcompanion.service

import com.example.virtualcompanion.service.MonkeyMovementController.Stage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.random.Random

private const val LEAP_PX = 60f

class MonkeyTouchTest {
    private val bounds = MovementBounds(minX = -125, maxX = 600, minY = -50, maxY = 1750)
    private val sounds = mutableListOf<MonkeySound>()
    private var hour = 12
    private val head = MonkeySpot(MonkeyPart.HEAD, 1)
    private val belly = MonkeySpot(MonkeyPart.BELLY, 1)
    private fun cheek(side: Int) = MonkeySpot(MonkeyPart.CHEEK, side)

    private fun monkey(seed: Int = 5) = Random(seed)
        .let { MonkeyMovementController(MovementConfig(), it, MonkeyBrain(it) { hour }) { s -> sounds += s } }
        .apply { windowHeightPx = 550f; initialize(200f, 1750f); waitFor(Stage.IDLE) }

    private fun MonkeyMovementController.run(sec: Float, petted: MonkeySpot? = null, until: () -> Boolean = { false }): List<Stage> {
        val seen = mutableListOf(stage)
        var count = stageCount
        var t = 0f
        while (t < sec && !until()) {
            petted?.let { pet(it, 0.016f) }
            val x = posX
            val y = posY
            step(0.016f, bounds)
            // the fastest fall covers this much in one step
            assertTrue("leap in $stage", abs(posX - x) <= LEAP_PX && abs(posY - y) <= LEAP_PX)
            t += 0.016f
            if (count != stageCount) seen += stage
            count = stageCount
        }
        return seen
    }

    private fun MonkeyMovementController.waitFor(wanted: Stage, sec: Float = 400f): List<Stage> =
        run(sec) { stage == wanted }.also { assertEquals("seen $it", wanted, stage) }

    // ------------------------------------------------------------ which part

    /** The joints of the standing monkey in monkey heights, y downwards from the crown. */
    private val standing = mapOf(
        "ear_L" to (0.20f to 0.18f), "ear_R" to (-0.20f to 0.18f), "nose" to (0f to 0.25f),
        "blush_L" to (0.114f to 0.26f), "blush_R" to (-0.114f to 0.26f), "chest" to (0f to 0.52f), "hips" to (0f to 0.66f),
        "foot_L" to (0.085f to 0.95f), "foot_R" to (-0.085f to 0.95f),
        "tail_3" to (0.10f to 0.75f), "tail_4" to (0.20f to 0.72f), "tail_5" to (0.27f to 0.66f),
        "tail_6" to (0.30f to 0.60f), "tail_7" to (0.30f to 0.55f), "tail_8" to (0.29f to 0.50f)
    )

    /** 400 pixels high, its middle at x = 300. */
    private fun body(turn: (Pair<Float, Float>) -> Pair<Float, Float> = { it }) =
        MonkeyBodyMap { standing[it]?.let(turn)?.let { p -> 300f + p.first * 400f to 100f + p.second * 400f } }

    @Test
    fun everyPartIsFoundWhereItIsSeen() {
        fun at(x: Float, y: Float) = body().spotAt(300f + x * 400f, 100f + y * 400f, 400f)
        assertEquals(MonkeyPart.NOSE, at(0.01f, 0.26f)?.part)
        assertEquals(MonkeyPart.HEAD, at(0f, 0.05f)?.part)
        assertEquals(cheek(1), at(0.13f, 0.27f))
        assertEquals(cheek(-1), at(-0.13f, 0.27f))
        assertEquals(MonkeySpot(MonkeyPart.EAR, 1), at(0.26f, 0.17f))
        assertEquals(MonkeySpot(MonkeyPart.EAR, -1), at(-0.26f, 0.17f))
        assertEquals(MonkeyPart.BELLY, at(0.02f, 0.60f)?.part)
        assertEquals(MonkeySpot(MonkeyPart.FOOT, 1), at(0.09f, 0.97f))
        assertEquals(MonkeySpot(MonkeyPart.FOOT, -1), at(-0.09f, 0.97f))
        assertEquals(MonkeyPart.TAIL, at(0.31f, 0.58f)?.part)
        assertNull("beside the body", at(-0.42f, 0.60f))
        assertNull("above it", at(0f, -0.15f))
    }

    @Test
    fun findsThePartsAlsoWhileItLiesOnItsSide() {
        // turned by a quarter: the crown points to the left
        val lying = body { (x, y) -> y - 0.5f to 0.8f - x }
        assertEquals(MonkeyPart.HEAD, lying.spotAt(300f + (0.05f - 0.5f) * 400f, 100f + 0.8f * 400f, 400f)?.part)
        assertEquals(MonkeyPart.BELLY, lying.spotAt(300f + (0.6f - 0.5f) * 400f, 100f + 0.8f * 400f, 400f)?.part)
        assertEquals(MonkeyPart.FOOT, lying.spotAt(300f + (0.96f - 0.5f) * 400f, 100f + 0.72f * 400f, 400f)?.part)
        assertNull("without a model there is nothing to touch", MonkeyBodyMap { null }.spotAt(1f, 1f, 400f))
    }

    // ------------------------------------------------------------ fingers

    private fun MonkeyFingers.rub(sec: Float, spot: MonkeySpot = head, from: Float = 0f): Int {
        var hearts = 0
        var t = 0f
        while (t < sec) {
            onRub(0.1f * kotlin.math.sin(9f * (from + t)), 0f, spot)
            if (step(0.016f)) hearts++
            t += 0.016f
        }
        return hearts
    }

    @Test
    fun rubbingCountsAfterAShortMomentAndHeartsFollowAfterFour() {
        val fingers = MonkeyFingers()
        fingers.onDown()
        fingers.rub(0.2f)
        assertFalse("picking up is as short as this", fingers.isPetting)
        fingers.rub(0.2f)
        assertTrue(fingers.isPetting)
        assertEquals(0, fingers.rub(3.5f))
        assertTrue(fingers.rub(3f) in 3..6)
        fingers.onUp()
        repeat(30) { assertFalse("no hearts without a finger", fingers.step(0.016f)) }
        assertTrue("the finger may come back", fingers.isPetting)
        repeat(20) { fingers.step(0.016f) }
        assertFalse(fingers.isPetting)
    }

    @Test
    fun shortStrokesAreOnePetting() {
        val fingers = MonkeyFingers()
        var hearts = 0
        repeat(16) { stroke ->
            fingers.onDown()
            hearts += fingers.rub(0.15f, from = 0.25f)
            if (stroke > 3) assertTrue("stroke $stroke", fingers.isPetting)
            fingers.onUp()
            repeat(20) { fingers.step(0.016f) }
        }
        assertEquals("only the time with a finger counts", 0, hearts)
        fingers.stop()
        assertFalse("picked up: over at once", fingers.isPetting)
    }

    @Test
    fun onlyAFingerThatIsFarAwayPicksItUp() {
        val oneDp = 1f / 150f
        val fingers = MonkeyFingers()
        fingers.onDown()
        assertFalse("a small rub beside the body", fingers.picksUp(isOnBody = false, way = 0.3f, oneDp = oneDp))
        assertFalse("a long way on the body", fingers.picksUp(isOnBody = true, way = 0.9f, oneDp = oneDp))
        assertTrue(fingers.picksUp(isOnBody = false, way = 0.55f, oneDp = oneDp))
        assertFalse("a small monkey needs a real move too", fingers.picksUp(isOnBody = false, way = 0.55f, oneDp = 1f / 68f))
        fingers.rub(1f)
        assertFalse("while petting it is even harder", fingers.picksUp(isOnBody = false, way = 0.65f, oneDp = oneDp))
        assertTrue(fingers.picksUp(isOnBody = false, way = 0.75f, oneDp = oneDp))
    }

    @Test
    fun aTremblingFingerDoesNotCloseTheMenuButRubbingDoes() {
        val fingers = MonkeyFingers()
        fingers.onDown()
        fingers.rub(0.2f)
        fingers.onLongPress()
        repeat(60) { fingers.onRub(if (it % 2 == 0) 0f else 0.002f, 0f, head); fingers.step(0.016f) }
        assertFalse(fingers.isPetting)
        fingers.rub(0.8f)
        assertTrue(fingers.isPetting)
        // and the next time a short way is enough again
        fingers.stop()
        fingers.onDown()
        fingers.rub(0.4f)
        assertTrue(fingers.isPetting)
    }

    @Test
    fun rubbingOnBesideTheBodyCountsAsThePartBefore() {
        val fingers = MonkeyFingers()
        fingers.onDown()
        fingers.onRub(0f, 0f, null)
        assertNull("it has not touched anything yet", fingers.spot)
        fingers.rub(0.5f, cheek(1))
        repeat(20) { fingers.onRub(0.3f + 0.01f * it, 0f, null); fingers.step(0.016f) }
        assertTrue(fingers.isPetting)
        assertEquals(cheek(1), fingers.spot)
    }

    @Test
    fun aRestingFingerDoesNotRub() {
        val fingers = MonkeyFingers()
        fingers.onDown()
        fingers.onRub(0f, 0f, head)
        repeat(200) { fingers.step(0.016f) }
        assertFalse(fingers.isPetting)
    }

    @Test
    fun theMostRubbedPartWins() {
        val fingers = MonkeyFingers()
        fingers.onDown()
        fingers.rub(2f, head)
        fingers.rub(0.05f, cheek(1))
        assertEquals("passing over the cheek changes nothing", head, fingers.spot)
        fingers.rub(1f, cheek(1))
        assertEquals(cheek(1), fingers.spot)
    }

    @Test
    fun fiveQuickTapsAreTooMany() {
        val fingers = MonkeyFingers()
        repeat(4) { assertFalse(fingers.onTap()); fingers.step(0.2f) }
        assertTrue(fingers.onTap())
        // slow ones never are
        repeat(20) { fingers.step(1f); assertFalse(fingers.onTap()) }
    }

    // ------------------------------------------------------------ petting

    @Test
    fun enjoysPettingAsLongAsItLasts() {
        val m = monkey()
        val mood = m.brain.mood
        sounds.clear()
        assertEquals(listOf(Stage.IDLE, Stage.PET_HEAD), m.run(5f, head))
        assertTrue("purrs on and on", sounds.count { it == MonkeySound.PURR } in 3..4)
        m.run(1f, cheek(-1))
        assertEquals("Pet_Cheek_L", m.clip)
        m.run(1f, cheek(1))
        assertEquals("Pet_Cheek_R", m.clip)
        m.run(2f, belly)
        assertEquals(Stage.TICKLE, m.stage)
        assertTrue(MonkeySound.LAUGH in sounds)
        assertTrue(m.brain.mood > mood + 0.1f)
        m.endPet()
        assertEquals(Stage.PET_END, m.stage)
        assertEquals(listOf(Stage.PET_END, Stage.IDLE), m.run(2f))
    }

    @Test
    fun staysInItsPlaceWhileItIsPetted() {
        // seated
        val seated = monkey(3)
        seated.waitFor(Stage.SIT)
        seated.run(3f, head)
        assertEquals(Stage.PET_SIT, seated.stage)
        assertTrue(seated.isSeated)
        seated.endPet()
        assertEquals(Stage.SIT, seated.stage)
        // on the wall
        val climber = monkey(4)
        climber.waitFor(Stage.CLIMB_UP)
        climber.run(0.5f)
        val y = climber.posY
        climber.run(4f, head)
        assertEquals(Stage.PET_CLING, climber.stage)
        assertTrue("moved ${climber.posY - y}", abs(climber.posY - y) < 40f)
        climber.endPet()
        assertEquals(Stage.CLIMB_UP, climber.stage)
        // with music
        val lying = monkey(6)
        lying.music.isPlaying = true
        lying.waitFor(Stage.CHILL)
        lying.run(3f, belly)
        assertEquals(Stage.PET_CHILL, lying.stage)
        assertTrue(lying.wearsPhones)
        lying.endPet()
        assertEquals(Stage.CHILL, lying.stage)
    }

    @Test
    fun sleepsOnWhenItIsPettedAndMakesNoSoundAtNight() {
        hour = 23
        val m = monkey()
        m.waitFor(Stage.ASLEEP)
        sounds.clear()
        assertEquals(listOf(Stage.ASLEEP, Stage.PET_SLEEP), m.run(6f, cheek(1)))
        assertTrue(m.isAsleep && m.isTucked)
        m.endPet()
        assertEquals(Stage.ASLEEP, m.stage)
        assertTrue(m.isTucked)
        assertTrue("$sounds", sounds.none { it == MonkeySound.PURR })
    }

    @Test
    fun aMoveInTheAirIsNeverInterrupted() {
        val m = monkey()
        m.trick()
        m.run(0.3f)
        assertFalse(m.mayBePetted)
        val move = m.stage
        m.run(0.3f, head)
        assertEquals(move, m.stage)
        assertFalse(m.answerTap(head))
        assertEquals(move, m.stage)
    }

    // ------------------------------------------------------------ taps

    @Test
    fun everyPartHasItsOwnAnswer() {
        val answers = MonkeyPart.entries.associateWith { part ->
            val m = monkey()
            assertTrue(m.answerTap(MonkeySpot(part, -1)))
            val clip = m.clip
            assertEquals(listOf(m.stage, Stage.IDLE), m.run(2.2f) { m.stage == Stage.IDLE })
            clip
        }
        assertEquals("Ear_Tap_L", answers[MonkeyPart.EAR])
        assertEquals("Foot_Tap_L", answers[MonkeyPart.FOOT])
        assertEquals("Belly_Tap", answers[MonkeyPart.BELLY])
        assertEquals("Tail_Tap", answers[MonkeyPart.TAIL])
        assertEquals("Nose_Tap", answers[MonkeyPart.NOSE])
    }

    @Test
    fun looksUpAtTheBubbleAfterItsAnswer() {
        val m = monkey()
        m.answerTap(belly)
        m.run(0.4f)
        assertTrue(m.waitForUser())
        assertTrue("the bubble stays open", m.isWaiting)
        assertEquals("the answer is not cut off", Stage.BELLY_TAP, m.stage)
        assertEquals(listOf(Stage.BELLY_TAP, Stage.CURIOUS), m.run(5f))
        m.goOn()
        assertEquals(Stage.IDLE, m.stage)
        // closed again before the answer has ended
        m.answerTap(belly)
        m.waitForUser()
        m.goOn()
        assertFalse(m.isWaiting)
        assertEquals(listOf(Stage.BELLY_TAP, Stage.IDLE), m.run(1.4f))
    }

    // ------------------------------------------------------------ too many taps

    @Test
    fun forgivesByItselfAfterAboutTenSeconds() {
        val m = monkey()
        val mood = m.brain.mood
        m.sulk()
        assertTrue(m.brain.mood < mood)
        var sec = 0f
        while (m.isSulking) { m.step(0.016f, bounds); sec += 0.016f }
        assertTrue("$sec", sec in 8f..12f)
        assertEquals(Stage.IDLE, m.stage)
    }

    @Test
    fun pettingMakesUpForIt() {
        val m = monkey()
        m.sulk()
        m.run(3f)
        assertEquals(Stage.SULK, m.stage)
        assertEquals(listOf(Stage.SULK, Stage.SULK_OUT, Stage.IDLE, Stage.PET_HEAD), m.run(4f, head))
    }

    @Test
    fun moreTapsMakeItLongerButNotForever() {
        val m = monkey()
        m.sulk()
        var sec = 0f
        while (m.isSulking && sec < 60f) { m.run(0.2f); m.sulkMore(); sec += 0.2f }
        assertTrue("$sec", sec in 14f..20f)
    }

    @Test
    fun foodMakesUpForItToo() {
        val m = monkey()
        m.sulk()
        m.run(3f)
        m.eat()
        assertEquals(listOf(Stage.SULK, Stage.SULK_OUT, Stage.EAT), m.run(5f) { m.stage == Stage.EAT })
    }

    @Test
    fun getsUpOrComesDownFirst() {
        val climber = monkey(4)
        climber.waitFor(Stage.CLIMB_UP)
        climber.run(2f)
        climber.sulk()
        assertEquals(Stage.DROP, climber.waitFor(Stage.SULK_IN, 5f).first())
        val seated = monkey(3)
        seated.waitFor(Stage.SIT)
        seated.sulk()
        assertEquals(listOf(Stage.SIT_UP, Stage.SULK_IN), seated.waitFor(Stage.SULK_IN, 5f))
        hour = 23
        val sleeper = monkey()
        sleeper.waitFor(Stage.ASLEEP)
        sleeper.sulk()
        assertEquals(listOf(Stage.NIGHT_RISE, Stage.SULK_IN), sleeper.waitFor(Stage.SULK_IN, 9f))
        assertFalse(sleeper.isTucked)
    }

    @Test
    fun oneMoreTapWhileItGetsUpDoesNotCheerItUp() {
        hour = 23
        val m = monkey()
        m.waitFor(Stage.ASLEEP)
        m.sulk()
        m.run(1f)
        assertTrue(m.isSulking)
        m.sulkMore()
        assertEquals(listOf(Stage.NIGHT_RISE, Stage.SULK_IN), m.waitFor(Stage.SULK_IN, 9f))
    }

    @Test
    fun anyTouchAtAnyMomentIsSafe() {
        val spots = MonkeyPart.entries.flatMap { listOf(MonkeySpot(it, 1), MonkeySpot(it, -1)) }
        for (seed in 0..60) {
            hour = if (seed % 3 == 0) 23 else 12
            val r = Random(seed)
            val m = monkey(seed)
            repeat(60) {
                if (r.nextInt(8) == 0) m.music.isPlaying = !m.music.isPlaying
                m.run(r.nextFloat() * 6f)
                val spot = spots.random(r)
                when (r.nextInt(7)) {
                    0, 1 -> { m.run(r.nextFloat() * 5f, spot); m.endPet() }
                    2 -> if (!m.answerTap(spot)) m.waitForUser()
                    3 -> m.sulk()
                    4 -> if (m.isAsleep) m.tapAsleep() else m.eat()
                    5 -> { m.answerTap(spot); m.waitForUser(); m.goOn() }
                    else -> m.sleep()
                }
                assertTrue(m.posX in bounds.minX.toFloat()..bounds.maxX.toFloat() && m.posY in -80f..1750f)
            }
            // left alone it always finds back into its everyday life
            m.music.isPlaying = false
            if (m.isAsleep) { m.tapAsleep(); m.run(5f); if (m.isAsleep) m.tapAsleep() }
            m.goOn()
            m.run(40f) { m.stage == Stage.IDLE || m.isAsleep }
            assertTrue("seed $seed stuck in ${m.stage}", m.stage == Stage.IDLE || m.isAsleep)
        }
    }
}
