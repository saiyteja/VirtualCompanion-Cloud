package com.example.virtualcompanion.service

import com.example.virtualcompanion.service.MonkeyMovementController.Stage
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sign
import kotlin.random.Random

/**
 * One round of playing: knows the toy, lets it fly and tells the monkey where to run and what to do with it. It begins when
 * [MonkeyMovementController.toy] is set and ends when nobody has touched the toy for a while, or at once when the monkey
 * does something else. It knows nothing about Android; the pictures of [things] are drawn by [MonkeyToyWindows].
 */
class MonkeyPlay(
    private val monkey: MonkeyMovementController,
    private val random: Random = Random.Default,
    private val playSound: (MonkeySound) -> Unit = {}
) {
    companion object {
        /** So long it plays on when the user does not touch the toy. */
        private const val IDLE_SEC = 30f
        private const val ALONE_SEC = 14f

        /** So many bubbles fly at most. */
        private const val MOST_BUBBLES = 6
        private const val BUBBLE_ROUNDS = 2

        /** In monkey heights: it stands right, it has to go, and it changes its aim. */
        private const val NEAR = 0.10f
        private const val FAR = 0.16f
        private const val WIDE = 0.24f
        private const val THINK_SEC = 0.15f
        private const val STEADY_SEC = 0.45f

        /** Above this the ball is worth a header, and below that the hands or the foot can reach it. */
        private const val HIGH = 0.9f
        private const val LOW = 0.30f
        private const val REACH = 0.45f
        private const val MOST_HEADERS = 2

        /** The 2D ball slides to where the 3D ball appears, before the hands reach it. */
        private const val PICK_SWAP_SEC = 0.30f

        /** Both are to be seen for this moment, because a window needs a little time to appear or to go. */
        private const val OVERLAP_SEC = 0.04f

        private const val SLIDE_SPEED = 2.4f

        /** After a good game with the user it cheers. */
        private const val GOOD_GAME = 3

        /** The balloon bursts after so many taps, sooner or later. */
        private const val BALLOON_TAPS = 8
        private const val BALLOON_BURSTS = 0.15f
        private const val BALLOON_MOST_SEC = 75f
    }

    /** What flies over the screen. */
    val things = mutableListOf<ToyThing>()

    private var toy: MonkeyToy? = null
    private var sinceUser = 0f
    private var playedFor = 0f
    private var userHits = 0
    private var round = 0
    private var headers = 0

    /** The user has touched the ball last, so the monkey fetches it. */
    private var fetches = false
    private var picksNext = false
    private var isCarried = false
    private var userPoppedInRound = false
    private var bubbleSide = 1
    private var stageSeen = -1
    private var clipSeen = 0f
    private var before = 0f

    val isPlaying: Boolean
        get() = toy != null

    /** The ball in the hands belongs to the clip, but while it bends down the flying one is still to be seen. */
    val showsBallInHands: Boolean
        get() = monkey.stage != Stage.BALL_PICK || monkey.clipTime >= PICK_SWAP_SEC

    /** What it looks at while it has its head free, or null. */
    val watched: ToyThing?
        get() = if (!monkey.awaitsOrder) null else ball ?: balloon
            ?: things.filter { !it.isLeaving }.minByOrNull { abs(it.x - monkey.posX - monkey.windowHeightPx / 2f) }

    private val ball: ToyThing?
        get() = things.firstOrNull { it.kind == MonkeyToy.BALL && !it.isLeaving }
    private val balloon: ToyThing?
        get() = things.firstOrNull { it.kind == MonkeyToy.BALLOON && !it.isLeaving }

    /** Everything shrinks away, and the monkey goes on with its day. */
    fun stop() {
        putAway()
        monkey.endPlay()
    }

    private fun putAway() {
        // what it has in its hands shrinks with the clip
        things.removeAll { !it.isShown }
        things.forEach { it.vanish() }
        toy = null
    }

    /** Nothing may be left, for example because the screen is locked. */
    fun clear() {
        stop()
        things.clear()
    }

    /** Must be called for every picture after the monkey has moved. [width] is the width of its window. */
    fun step(dt: Float, room: ToyRoom, bounds: MovementBounds, width: Float) {
        things.removeAll { it.isGone }
        if (toy != monkey.toy) {
            // the monkey may already have begun with the next toy, so only the old one goes
            if (toy != null) putAway()
            monkey.toy?.let { begin(it, room) }
        }
        for (thing in things) {
            thing.step(dt, room)
            if (thing.hit > 0.7f && thing.kind == MonkeyToy.BALL) playSound(MonkeySound.BOUNCE)
        }
        if (toy == null) return
        playedFor += dt
        sinceUser = if (things.any { it.isHeld }) 0f else sinceUser + dt
        if (stageSeen != monkey.stageCount) {
            stageSeen = monkey.stageCount
            clipSeen = 0f
        }
        before = clipSeen
        clipSeen = monkey.clipTime
        val view = View(room, bounds, width, monkey.windowHeightPx)
        when (toy) {
            MonkeyToy.BALL -> stepBall(dt, view)
            MonkeyToy.BALLOON -> stepBalloon(view)
            MonkeyToy.BUBBLES -> stepBubbles(view)
            null -> Unit
        }
    }

    private fun begin(new: MonkeyToy, room: ToyRoom) {
        things.forEach { it.vanish() }
        toy = new
        sinceUser = 0f
        playedFor = 0f
        userHits = 0
        round = 0
        headers = 0
        fetches = false
        picksNext = false
        isCarried = false
        userPoppedInRound = false
        stageSeen = monkey.stageCount
        clipSeen = 0f
        if (new != MonkeyToy.BALL) return
        val r = MonkeyToyPaths.KICK.radius * monkey.windowHeightPx
        val way = room.right - room.left
        things += ToyThing(MonkeyToy.BALL, room.left + way * (0.25f + 0.5f * random.nextFloat()), room.top - r, r).apply {
            push(0.5f * (random.nextFloat() - 0.5f), 0f)
        }
    }

    // ------------------------------------------------------------ the user

    fun onHeld(thing: ToyThing) {
        if (!thing.canBeTouched) return
        thing.isHeld = true
        touched(thing)
    }

    /** The finger lets go of the ball, with this speed in monkey heights per second. */
    fun onReleased(thing: ToyThing, speedX: Float, speedY: Float) {
        if (!thing.isHeld) return
        thing.isHeld = false
        thing.push(speedX, speedY)
        fetches = true
        sinceUser = 0f
    }

    /** A tap, [offset] from the middle of the thing: -1 at its left side, 1 at its right side. */
    fun onTap(thing: ToyThing, offset: Float) {
        if (!thing.canBeTouched) return
        thing.isHeld = false
        touched(thing)
        when (thing.kind) {
            MonkeyToy.BALL -> {
                thing.push(-0.9f * offset, -2.9f)
                playSound(MonkeySound.BOUNCE)
            }
            MonkeyToy.BALLOON -> if (userHits >= BALLOON_TAPS && random.nextFloat() < BALLOON_BURSTS) burstBalloon(thing)
            else {
                thing.push(-0.9f * offset, -2.0f)
                playSound(MonkeySound.TAP)
            }
            MonkeyToy.BUBBLES -> {
                thing.burst()
                userPoppedInRound = true
                playSound(MonkeySound.BLIP)
            }
        }
    }

    private fun touched(thing: ToyThing) {
        // a toy that is just shrinking away does not count
        if (toy != thing.kind) return
        sinceUser = 0f
        userHits++
        monkey.brain.onToyTouched()
    }

    // ------------------------------------------------------------ places

    /** The window of the monkey and the room around it at this moment. */
    private inner class View(val room: ToyRoom, val bounds: MovementBounds, val w: Float, val h: Float) {
        val m = room.unit
        val middle = monkey.posX + w / 2f

        /** Place of a spot on the screen now. */
        fun x(spot: MonkeyToyPaths.Spot, side: Int = 1) = monkey.posX + w * (0.5f + side * (spot.x - 0.5f))
        fun y(spot: MonkeyToyPaths.Spot) = monkey.posY + h * spot.y

        /** Where the window has to be so that the spot is at [x]. */
        fun windowFor(x: Float, spot: MonkeyToyPaths.Spot, side: Int = 1) = x - w * (0.5f + side * (spot.x - 0.5f))

        /** Height of the crown at the moment of a header. */
        val headerY = bounds.maxY + h * MonkeyToyPaths.CROWN.y - MonkeyToyPaths.HEADER.z(MonkeyToyPaths.HEADER_SEC) * m
        val roomySide = if (middle - room.left > room.right - middle) -1 else 1
        fun fits(windowX: Float) = windowX >= bounds.minX - 0.02f * m && windowX <= bounds.maxX + 0.02f * m
    }

    /** Goes there if it is too far away. Returns true if it stands right. */
    private fun goTo(x: Float, v: View, far: Float = FAR): Boolean {
        val goal = x.coerceIn(v.bounds.minX.toFloat(), v.bounds.maxX.toFloat())
        val way = abs(goal - monkey.posX) / v.m
        if (way < (if (monkey.stage == Stage.READY) far else NEAR)) return true
        if (monkey.clipTime < if (monkey.stage == Stage.READY) THINK_SEC else STEADY_SEC) {
            // it does not turn around at every small change
            val turns = (goal - monkey.posX) * monkey.side < 0f
            if (monkey.stage == Stage.READY || turns) return false
            monkey.playRunTo(goal, keepsPace = true)
        } else monkey.playRunTo(goal)
        return false
    }

    private fun crossed(at: Float) = before < at && clipSeen >= at

    private fun isOver() = sinceUser > if (monkey.playsAlone) ALONE_SEC else IDLE_SEC

    private fun finish() {
        val cheers = userHits >= GOOD_GAME
        things.forEach { it.vanish() }
        toy = null
        monkey.endPlay(if (cheers) Stage.CHEER else null)
    }

    // ------------------------------------------------------------ the ball

    private fun stepBall(dt: Float, v: View) {
        val ball = ball ?: return finish()
        when (monkey.stage) {
            Stage.KICK -> {
                if (ball.isHeld) return
                if (clipSeen < MonkeyToyPaths.KICK_SEC) return slide(ball, v.x(MonkeyToyPaths.KICK, monkey.side), v.room.floor - ball.radius, dt)
                if (crossed(MonkeyToyPaths.KICK_SEC) && abs(ball.x - v.x(MonkeyToyPaths.KICK, monkey.side)) < 0.3f * v.m) {
                    ball.push(monkey.side * (1.3f + 1.3f * random.nextFloat()), -(1.5f + 1.6f * random.nextFloat()))
                    playSound(MonkeySound.BOUNCE)
                }
            }
            Stage.BALL_PICK -> if (ball.isShown) {
                slide(ball, v.x(MonkeyToyPaths.PICK), v.y(MonkeyToyPaths.PICK), dt)
                if (clipSeen >= PICK_SWAP_SEC + OVERLAP_SEC) ball.isShown = false
            }
            Stage.BALL_THROW -> if (ball.isInHands && clipSeen >= MonkeyToyPaths.THROW_SEC - OVERLAP_SEC) {
                ball.x = v.x(MonkeyToyPaths.THROW, monkey.side)
                ball.y = v.y(MonkeyToyPaths.THROW)
                ball.turn = 0f
                ball.isShown = true
                if (clipSeen < MonkeyToyPaths.THROW_SEC) return
                ball.isInHands = false
                isCarried = false
                ball.push(monkey.side * (0.35f + 0.5f * random.nextFloat()), -(2.6f + 0.7f * random.nextFloat()))
            }
            Stage.HEADER -> if (abs(clipSeen - MonkeyToyPaths.HEADER_SEC) < 0.14f && ball.speedY > 0f && !ball.isHeld) {
                // as soon as it touches the crown
                val bottom = ball.y + ball.radius - v.y(MonkeyToyPaths.CROWN)
                if (abs(ball.x - v.middle) < 0.30f * v.m && bottom > 0f && bottom < 0.3f * v.m + ball.speedY * v.m * dt) {
                    // it may already be a little too deep in this picture
                    ball.y -= bottom
                    ball.push(v.roomySide * (0.3f + 0.6f * random.nextFloat()), -2.5f)
                    playSound(MonkeySound.BOUNCE)
                }
            }
            else -> if (monkey.awaitsOrder) orderForBall(ball, v)
        }
    }

    /** The ball is on its way into the hands or to the foot. */
    private fun slide(ball: ToyThing, x: Float, y: Float, dt: Float) {
        val far = hypot(x - ball.x, y - ball.y)
        ball.push(0f, 0f)
        if (far < 0.01f) return
        // softly, but never so fast that it seems to jump
        val k = min(1f - exp(-14f * dt), SLIDE_SPEED * monkey.monkeyPx * dt / far)
        ball.roll((x - ball.x) * k)
        ball.y += (y - ball.y) * k
        ball.turnUpright(k)
    }

    private fun orderForBall(ball: ToyThing, v: View) {
        if (ball.isInHands) {
            if (isCarried || !fetches) return monkey.playMove(Stage.BALL_THROW, v.roomySide)
            // what the user has thrown away is brought back to the middle
            isCarried = true
            fetches = false
            val goal = (v.bounds.minX + v.bounds.maxX) / 2f
            if (abs(goal - monkey.posX) > 0.3f * v.m) monkey.playCarryTo(goal) else monkey.playMove(Stage.BALL_THROW, v.roomySide)
            return
        }
        if (isOver()) return finish()
        if (ball.isHeld) {
            // it follows the finger with some distance
            if (monkey.stage == Stage.READY && abs(ball.x - v.middle) > 0.8f * v.m) goTo(ball.x - v.w / 2f, v)
            return
        }
        val t = MonkeyToyPaths.HEADER_SEC
        val height = (v.room.floor - ball.y - ball.radius) / v.m
        if (height > HIGH && !fetches && headers < MOST_HEADERS) {
            // it stands below and waits for the ball with its head
            val fall = ball.fallSec(v.headerY)
            if (fall.isNaN()) return
            val x = ball.xAfter(fall, v.room)
            if (goTo(x - v.w / 2f, v, WIDE) && fall < t + 0.03f && abs(x - v.middle) < 0.24f * v.m) {
                headers++
                monkey.playMove(Stage.HEADER)
            }
            return
        }
        val x = ball.restX(v.room)
        val dir = (x - v.middle).sign.toInt().let { if (it == 0) monkey.side else it }
        val toKick = v.windowFor(x, MonkeyToyPaths.KICK, dir)
        val picks = fetches || picksNext || !v.fits(toKick)
        val isThere = goTo(if (picks) v.windowFor(x, MonkeyToyPaths.PICK) else toKick, v, if (ball.isSlow) FAR else WIDE)
        // it does not wait until the ball lies still
        if (!isThere || height > LOW || ball.speedY < -0.6f || abs(ball.speedX) > 1.2f) return
        val spot = if (picks) v.x(MonkeyToyPaths.PICK) else v.x(MonkeyToyPaths.KICK, dir)
        if (abs(ball.x - spot) > REACH * v.m && !ball.isSlow) return
        headers = 0
        if (picks) {
            picksNext = false
            ball.isInHands = true
            monkey.playMove(Stage.BALL_PICK)
        } else {
            picksNext = random.nextFloat() < 0.35f
            monkey.playMove(Stage.KICK, dir)
        }
    }

    // ------------------------------------------------------------ the balloon

    private fun stepBalloon(v: View) {
        if (monkey.stage == Stage.BALLOON_BLOW) {
            if (crossed(MonkeyToyPaths.BALLOON_SEC - OVERLAP_SEC)) {
                val spot = MonkeyToyPaths.BALLOON
                things += ToyThing(MonkeyToy.BALLOON, v.x(spot), v.y(spot), spot.radius * v.h, random.nextFloat() * 6f).apply { push(0.25f, -1.5f) }
            }
            return
        }
        val balloon = balloon
        if (balloon == null) {
            // it has just burst
            if (round == 0 && monkey.awaitsOrder) {
                round = 1
                monkey.playMove(Stage.STARTLE)
            } else if (monkey.awaitsOrder) finish()
            return
        }
        when (monkey.stage) {
            Stage.HEADER -> if (crossed(MonkeyToyPaths.HEADER_SEC)) {
                val crown = v.y(MonkeyToyPaths.CROWN)
                val bottom = balloon.y + balloon.radius
                if (abs(balloon.x - v.middle) < 0.38f * v.m && bottom > crown - 0.16f * v.m && bottom < crown + 0.45f * v.m) {
                    balloon.push(aside(v) * (0.15f + 0.45f * random.nextFloat()), -1.9f)
                    playSound(MonkeySound.TAP)
                }
            }
            Stage.KICK -> if (crossed(MonkeyToyPaths.KICK_SEC) && abs(balloon.x - v.x(MonkeyToyPaths.KICK, monkey.side)) < 0.4f * v.m) {
                balloon.push(monkey.side * 0.3f, -2.6f)
                playSound(MonkeySound.TAP)
            }
            else -> if (monkey.awaitsOrder) orderForBalloon(balloon, v)
        }
    }

    /** The balloon should not stay at the edge of the screen. */
    private fun aside(v: View) = if (abs(v.middle - (v.room.left + v.room.right) / 2f) > 0.5f * v.m) v.roomySide else if (random.nextBoolean()) 1 else -1

    private fun orderForBalloon(balloon: ToyThing, v: View) {
        if (balloon.isHeld) return
        if (isOver() || playedFor > BALLOON_MOST_SEC) return burstBalloon(balloon)
        if (balloon.isOnFloor(v.room)) {
            val dir = (balloon.x - v.middle).sign.toInt().let { if (it == 0) v.roomySide else it }
            val goal = v.windowFor(balloon.x, MonkeyToyPaths.KICK, dir)
            val side = if (v.fits(goal)) dir else -dir
            if (goTo(v.windowFor(balloon.x, MonkeyToyPaths.KICK, side), v)) monkey.playMove(Stage.KICK, side)
            return
        }
        val t = MonkeyToyPaths.HEADER_SEC
        val x = balloon.x + balloon.speedX * 0.35f * v.m
        if (!goTo(x - v.w / 2f, v) && abs(x - v.middle) > 0.2f * v.m) return
        val bottom = balloon.y + balloon.radius + balloon.speedY * t * v.m
        if (balloon.speedY > 0.05f && bottom > v.headerY - 0.04f * v.m && bottom < v.headerY + 0.35f * v.m) monkey.playMove(Stage.HEADER)
    }

    private fun burstBalloon(balloon: ToyThing) {
        balloon.burst()
        playSound(MonkeySound.BURST)
    }

    // ------------------------------------------------------------ the soap bubbles

    private fun stepBubbles(v: View) {
        val flying = things.filter { it.kind == MonkeyToy.BUBBLES && !it.isLeaving }
        when (monkey.stage) {
            Stage.BUBBLE_BLOW -> for (at in MonkeyToyPaths.BUBBLES_SEC) if (crossed(at) && flying.size < MOST_BUBBLES) {
                val spot = MonkeyToyPaths.RING
                val radius = (0.080f + 0.060f * random.nextFloat()) * v.m
                // one after the other goes to another side
                bubbleSide = -bubbleSide
                things += ToyThing(MonkeyToy.BUBBLES, v.x(spot), v.y(spot), radius, random.nextFloat() * 6.28f, 7f + 4f * random.nextFloat()).apply {
                    push(0.5f + 0.9f * random.nextFloat() - (if (bubbleSide < 0) 0.9f else 0f), -0.2f - 1.0f * random.nextFloat())
                }
            }
            Stage.HEADER -> if (clipSeen in MonkeyToyPaths.HEADER_SEC - 0.12f..MonkeyToyPaths.HEADER_SEC + 0.12f) {
                val crown = v.y(MonkeyToyPaths.CROWN)
                flying.filter { abs(it.x - v.middle) < 0.26f * v.m && it.y + it.radius > crown - 0.06f * v.m && it.y < crown + 0.4f * v.m }.forEach {
                    it.burst()
                    playSound(MonkeySound.BLIP)
                }
            }
            else -> if (monkey.awaitsOrder) orderForBubbles(flying, v)
        }
    }

    private fun orderForBubbles(flying: List<ToyThing>, v: View) {
        if (flying.isEmpty()) {
            round++
            if (round >= BUBBLE_ROUNDS && !userPoppedInRound || isOver() && !userPoppedInRound) return finish()
            userPoppedInRound = false
            return monkey.playMove(Stage.BUBBLE_BLOW)
        }
        // the nearest one that is low enough to jump at
        val t = MonkeyToyPaths.HEADER_SEC
        val next = flying.filter { it.y + it.radius > v.headerY - 0.02f * v.m && it.age > 1.2f }.minByOrNull { abs(it.x - v.middle) } ?: return
        if (goTo(next.x + next.speedX * t * v.m - v.w / 2f, v)) monkey.playMove(Stage.HEADER)
    }
}
