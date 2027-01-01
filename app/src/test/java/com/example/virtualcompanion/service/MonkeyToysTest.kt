package com.example.virtualcompanion.service

import com.example.virtualcompanion.service.MonkeyMovementController.Stage
import kotlin.math.abs
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MonkeyToysTest {
    /** A phone screen of 1080 x 2400 with a monkey of the usual size. */
    private class World(seed: Int, hour: Int = 12) {
        val random = Random(seed)
        val height = 420f
        val width = 386f
        val bounds = MovementBounds((-0.185f * width).toInt(), (1080 - width + 0.185f * width).toInt(), 60, (2340 - height + 0.05f * height).toInt())
        val sounds = mutableListOf<MonkeySound>()
        val brain = MonkeyBrain(random) { hour }
        val monkey = MonkeyMovementController(random = random, brain = brain, playSound = { sounds += it })
        val play = MonkeyPlay(monkey, random) { sounds += it }
        val spot = MonkeyToyPaths.KICK
        val room: ToyRoom
            get() = ToyRoom(0f, 80f, 1080f, bounds.maxY + height * (spot.y + spot.radius), monkey.monkeyPx)
        val stages = mutableListOf<Stage>()
        private var seen = -1

        init {
            monkey.windowHeightPx = height
            monkey.place(400f, bounds.maxY.toFloat())
            monkey.resetToIdleAfterDrag(400f, bounds.maxY.toFloat())
            monkey.step(0.001f, bounds)
        }

        fun run(sec: Float, each: () -> Unit = {}) {
            repeat((sec * 60).toInt()) {
                monkey.step(1f / 60f, bounds)
                play.step(1f / 60f, room, bounds, width)
                if (seen != monkey.stageCount) {
                    seen = monkey.stageCount
                    stages += monkey.stage
                }
                each()
            }
        }

        /** Runs until [done]; fails after [most] seconds. */
        fun until(most: Float, what: String, done: () -> Boolean) {
            repeat((most * 60).toInt()) {
                if (done()) return
                run(1f / 59f)
            }
            throw AssertionError("$what did not happen in $most s, stages $stages")
        }
    }

    @Test
    fun ballIsKickedAndPickedUp() {
        for (seed in 1..20) {
            val w = World(seed)
            w.monkey.playWith(MonkeyToy.BALL)
            w.until(60f, "the end") { w.stages.contains(Stage.READY) && !w.play.isPlaying }
            assertTrue("seed $seed ${w.stages}", Stage.KICK in w.stages || Stage.BALL_PICK in w.stages)
            assertTrue("seed $seed ${w.stages.count { it == Stage.RUN }}", w.stages.size < 90)
            w.run(1f)
            assertTrue(w.play.things.isEmpty())
            assertNull(w.monkey.toy)
        }
    }

    @Test
    fun ballThrownByTheUserIsBroughtBack() {
        for (seed in 1..20) {
            val w = World(seed)
            w.monkey.playWith(MonkeyToy.BALL)
            w.until(8f, "a ball") { w.play.things.any { it.canBeTouched && it.age > 2f } }
            val ball = w.play.things.first()
            w.play.onHeld(ball)
            w.run(0.3f)
            w.play.onReleased(ball, if (seed % 2 == 0) 4f else -4f, -4f)
            w.stages.clear()
            w.until(25f, "bringing it back, seed $seed") { Stage.BALL_THROW in w.stages && ball.canBeTouched }
            assertTrue(Stage.BALL_PICK in w.stages)
            assertTrue("seed $seed thrown at ${w.monkey.posX}", abs(w.monkey.posX + w.width / 2 - 540f) < 0.5f * w.monkey.monkeyPx)
        }
    }

    @Test
    fun ballNeverJumpsAndStaysOnTheScreen() {
        val w = World(3)
        w.monkey.playWith(MonkeyToy.BALL)
        var x = Float.NaN
        var y = Float.NaN
        var shown = false
        var worst = 0f
        w.run(40f) {
            val ball = w.play.things.firstOrNull() ?: return@run
            // where the flying ball goes, the one in the hands must appear
            if (!ball.isShown && shown) assertTrue("${ball.x - w.monkey.posX - w.width / 2}", abs(ball.x - w.monkey.posX - w.width / 2) < 5f)
            if (ball.isShown && shown) worst = maxOf(worst, abs(ball.x - x), abs(ball.y - y))
            assertTrue(ball.x in 0f..1080f)
            assertTrue(ball.y + ball.radius <= w.room.floor + 0.12f * w.monkey.monkeyPx)
            x = ball.x
            y = ball.y
            shown = ball.isShown
        }
        // when it drops in from the top it reaches 8 monkey heights per second
        assertTrue("$worst", worst < 8.5f / 60f * w.monkey.monkeyPx)
    }

    @Test
    fun ballInTheHandsCannotBeTaken() {
        val w = World(5)
        w.monkey.playWith(MonkeyToy.BALL)
        w.until(40f, "picking up") { w.monkey.stage == Stage.BALL_PICK }
        val ball = w.play.things.first()
        assertFalse(ball.canBeTouched)
        w.play.onHeld(ball)
        assertFalse(ball.isHeld)
        assertTrue(ball.isShown)
        w.run(0.5f)
        assertFalse(ball.isShown)
    }

    @Test
    fun balloonIsKeptInTheAirAndBursts() {
        var headers = 0
        for (seed in 1..20) {
            val w = World(seed)
            w.monkey.playWith(MonkeyToy.BALLOON)
            w.until(5f, "a balloon") { w.play.things.isNotEmpty() }
            w.until(60f, "the end") { !w.play.isPlaying }
            headers += w.stages.count { it == Stage.HEADER }
            assertEquals("seed $seed", 1, w.sounds.count { it == MonkeySound.BURST })
            assertTrue(Stage.STARTLE in w.stages)
        }
        assertTrue("$headers headers", headers > 40)
    }

    @Test
    fun tapsKeepTheBalloonFlying() {
        val w = World(4)
        w.monkey.playWith(MonkeyToy.BALLOON)
        w.until(5f, "a balloon") { w.play.things.isNotEmpty() }
        val balloon = w.play.things.first()
        w.run(3f)
        val y = balloon.y
        w.play.onTap(balloon, 0.5f)
        w.run(0.5f)
        assertTrue(balloon.y < y)
        assertTrue(balloon.speedX < 0f)
        repeat(200) { if (!balloon.isLeaving) w.play.onTap(balloon, 0f) }
        assertTrue(balloon.hasBurst)
        w.until(3f, "the fright") { w.monkey.stage == Stage.STARTLE }
        w.until(4f, "a cheer after a good game") { w.monkey.stage == Stage.CHEER }
    }

    @Test
    fun bubblesComeInTwoRoundsAndMoreWhenTheUserPopsThem() {
        for (seed in 1..10) {
            val w = World(seed)
            w.monkey.playWith(MonkeyToy.BUBBLES)
            var most = 0
            w.run(50f) { most = maxOf(most, w.play.things.size) }
            assertTrue("$most", most in 4..6)
            assertEquals("${w.stages}", 2, w.stages.count { it == Stage.BUBBLE_BLOW })
            assertFalse(w.play.isPlaying)
        }
        val w = World(2)
        w.monkey.playWith(MonkeyToy.BUBBLES)
        w.run(60f) { w.play.things.firstOrNull { it.canBeTouched && it.age > 2f }?.let { w.play.onTap(it, 0f) } }
        assertTrue("${w.stages}", w.stages.count { it == Stage.BUBBLE_BLOW } > 3)
    }

    @Test
    fun toyGoesAtOnceWhenTheUserWantsSomethingElse() {
        for (toy in MonkeyToy.entries) for (wish in 0..4) {
            val w = World(toy.ordinal + 7)
            w.monkey.playWith(toy)
            w.until(8f, "playing") { w.play.things.isNotEmpty() }
            w.run(1f + wish)
            when (wish) {
                0 -> w.play.stop()
                1 -> w.monkey.staysUp = true
                2 -> w.monkey.onHeld()
                3 -> w.monkey.sleep()
                4 -> w.play.clear()
            }
            if (wish == 3) w.until(8f, "going to bed") { w.monkey.isAsleep && w.monkey.stage !in setOf(Stage.HEADER, Stage.KICK, Stage.BALL_THROW) }
            w.run(0.5f)
            assertTrue("$toy $wish ${w.play.things.size}", w.play.things.isEmpty())
            assertFalse(w.play.isPlaying)
            w.run(5f)
            assertTrue(w.play.things.isEmpty())
        }
    }

    @Test
    fun oneToyCanFollowAnother() {
        for (first in MonkeyToy.entries) for (second in MonkeyToy.entries) for (sec in 3..9) {
            val w = World(first.ordinal + sec)
            w.monkey.playWith(first)
            w.run(sec.toFloat())
            w.monkey.playWith(second)
            w.stages.clear()
            w.until(5f, "$second after $first") { w.monkey.toy == second && w.stages.lastOrNull() == second.start }
            w.until(6f, "$second in the air after $first") { w.play.things.any { it.kind == second && !it.isLeaving } }
            assertTrue(w.play.things.none { it.kind != second && !it.isLeaving })
        }
    }

    @Test
    fun headphonesComeOffBeforeItPlays() {
        for (toy in MonkeyToy.entries) for (musicSec in listOf(2f, 12f, 75f)) for (goesOn in listOf(false, true)) {
            val w = World(toy.ordinal + 20)
            w.until(900f, "standing") { w.monkey.stage == Stage.IDLE }
            w.monkey.music.isPlaying = true
            w.until(120f, "headphones") { w.monkey.wearsPhones }
            w.run(musicSec)
            w.monkey.playWith(toy)
            w.monkey.music.isPlaying = goesOn
            w.until(25f, "playing with $toy after $musicSec s") { w.play.isPlaying }
            w.run(20f) { if (w.play.isPlaying) assertFalse("$toy in ${w.monkey.stage}", w.monkey.wearsPhones) }
            // afterwards it dances again, but only if there is still music
            w.play.stop()
            w.run(12f)
            assertEquals(goesOn, w.monkey.wearsPhones)
        }
    }

    @Test
    fun aTapOnTheMonkeyDoesNotEndTheGame() {
        val w = World(9)
        w.monkey.playWith(MonkeyToy.BALL)
        w.until(8f, "waiting") { w.monkey.stage == Stage.READY }
        assertTrue(w.monkey.answerTap(MonkeySpot(MonkeyPart.NOSE, 1)))
        w.run(2f)
        assertTrue(w.play.isPlaying)
    }

    @Test
    fun itComesDownFromTheWallToPlay() {
        val w = World(11)
        w.until(900f, "a climb") { w.monkey.stage == Stage.CLIMB_UP && w.monkey.clipTime > 1f }
        w.monkey.playWith(MonkeyToy.BALL)
        w.until(8f, "playing") { w.monkey.stage == Stage.READY }
        w.run(0.1f)
        assertTrue(w.play.isPlaying)
    }

    @Test
    fun aloneItTakesAToyNowAndThenButNotAtNight() {
        fun count(hour: Int, allowed: Boolean = true): Int {
            var n = 0
            for (seed in 1..6) {
                val w = World(seed, hour)
                w.brain.mayTakeToys = allowed
                var was = false
                w.run(3600f) {
                    if (w.play.isPlaying && !was) n++
                    was = w.play.isPlaying
                    if (was) assertTrue(w.monkey.playsAlone)
                }
            }
            return n
        }
        val day = count(12)
        assertTrue("$day in 6 hours", day in 9..36)
        assertEquals(0, count(23))
        assertEquals(0, count(12, allowed = false))
    }

    @Test
    fun playingMakesHappyAndCostsEnergy() {
        val w = World(1)
        val mood = w.brain.mood
        val energy = w.brain.energy
        w.monkey.playWith(MonkeyToy.BALL)
        assertTrue(w.brain.mood > mood)
        assertTrue(w.brain.energy < energy)
    }
}
