package com.example.virtualcompanion.service

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.sin
import kotlin.math.sqrt

/** The toys; [file] is the picture in assets/monkey_toys and [start] the move with which the monkey begins. */
enum class MonkeyToy(val file: String, val label: String, val tint: Int, val start: MonkeyMovementController.Stage) {
    BALL("ball", "Ball", 0xFF2F8DF5.toInt(), MonkeyMovementController.Stage.READY),
    BALLOON("balloon", "Balloon", 0xFFFF5470.toInt(), MonkeyMovementController.Stage.BALLOON_BLOW),
    BUBBLES("bubbles", "Bubbles", 0xFF8A5CF6.toInt(), MonkeyMovementController.Stage.BUBBLE_BLOW)
}

/** The room in which toys fly, in pixels of the screen. [unit] is the height of the monkey. */
class ToyRoom(val left: Float, val top: Float, val right: Float, val floor: Float, val unit: Float)

/**
 * One ball, balloon or soap bubble that flies over the screen. Places are pixels of the screen, speeds are monkey heights
 * per second, so everything looks the same at every size.
 */
class ToyThing(
    val kind: MonkeyToy, var x: Float, var y: Float, var radius: Float,
    private val phase: Float = 0f, private val lifeSec: Float = Float.MAX_VALUE
) {
    companion object {
        private const val STEP_SEC = 1f / 120f

        private const val BALL_GRAVITY = 4.6f
        private const val BALL_BOUNCE = 0.64f
        private const val BALL_WALL = 0.78f
        private const val BALL_ROLL = 0.42f
        private const val BALL_AIR = 0.10f

        /** Slower than this it does not bounce again, but rolls. */
        private const val BALL_RESTS = 0.45f

        /** A balloon sinks with this speed, and a push fades away quickly. */
        private const val BALLOON_SINKS = 0.31f
        private const val BALLOON_AIR = 1.7f
        private const val BALLOON_SIDE_AIR = 0.9f
        private const val BALLOON_BOUNCE = 0.45f

        private const val BUBBLE_AIR = 1.6f

        /** The balloon is longer than wide: from its middle down to the knot. */
        const val BALLOON_BELOW = 1.38f
        const val BALLOON_ABOVE = 1.06f

        /** So long it takes until nothing is left of it. */
        const val GONE_SEC = 0.28f
        const val FASTEST = 7f
    }

    var speedX = 0f
    var speedY = 0f

    /** Degrees; the ball rolls, the balloon leans. */
    var turn = 0f

    /** The user holds it with a finger. */
    var isHeld = false

    /** The monkey holds it or is just picking it up: then it does not fly and the user cannot take it. */
    var isInHands = false

    /** False while it is part of the 3D model. */
    var isShown = true

    /** The user can take or hit it. */
    val canBeTouched: Boolean
        get() = !isInHands && !isLeaving

    private var unit = 1f
    var age = 0f
        private set

    /** Seconds since it burst or began to shrink, or NaN. */
    var goneFor = Float.NaN
        private set
    var hasBurst = false
        private set
    val isLeaving: Boolean
        get() = !goneFor.isNaN()
    val isGone: Boolean
        get() = goneFor >= GONE_SEC

    /** How hard it has just hit something, in monkey heights per second; 0 if it has not. */
    var hit = 0f
        private set

    val below: Float
        get() = radius * if (kind == MonkeyToy.BALLOON) BALLOON_BELOW else 1f
    private val above: Float
        get() = radius * if (kind == MonkeyToy.BALLOON) BALLOON_ABOVE else 1f

    fun isOnFloor(room: ToyRoom) = y + below > room.floor - 0.05f * room.unit

    val isSlow: Boolean
        get() = abs(speedX) < 0.25f && abs(speedY) < 0.5f

    /** Seconds until the lower side of the ball has fallen to [level], or NaN if it does not come so high. */
    fun fallSec(level: Float): Float {
        val way = (level - y - radius) / unit
        val s = speedY * speedY + 2f * BALL_GRAVITY * way
        return if (s < 0f) Float.NaN else (sqrt(s) - speedY) / BALL_GRAVITY
    }

    /** Where the ball is after this time if it does not touch the floor. */
    fun xAfter(sec: Float, room: ToyRoom) = between(x + speedX * sec * room.unit, room)

    /** Where the ball will about lie still. */
    fun restX(room: ToyRoom): Float {
        val fly = if (isOnFloor(room)) 0f else 0.5f
        val way = speedX * fly + 0.6f * speedX * abs(speedX) / (2f * BALL_ROLL)
        return between(x + way.coerceIn(-1.2f, 1.2f) * room.unit, room)
    }

    /** A place behind the edge of the screen is where the ball comes to after it has hit the edge. */
    private fun between(at: Float, room: ToyRoom): Float {
        val from = room.left + radius
        val to = room.right - radius
        val back = when {
            at < from -> from + (from - at) * BALL_WALL
            at > to -> to - (at - to) * BALL_WALL
            else -> at
        }
        return back.coerceIn(from, maxOf(from, to))
    }

    /** It bursts at once. */
    fun burst() {
        if (isLeaving) return
        hasBurst = true
        goneFor = 0f
    }

    /** It shrinks away. */
    fun vanish() {
        if (!isLeaving) goneFor = 0f
    }

    /** Moves it along the floor by [way] pixels. */
    fun roll(way: Float) {
        x += way
        turn += Math.toDegrees((way / radius).toDouble()).toFloat()
    }

    /** The same side is up again as in the picture, like the ball in the hands. */
    fun turnUpright(share: Float) {
        turn -= (turn - 360f * Math.round(turn / 360f)) * share
    }

    fun push(x: Float, y: Float) {
        speedX = x.coerceIn(-FASTEST, FASTEST)
        speedY = y.coerceIn(-FASTEST, FASTEST)
    }

    fun step(dt: Float, room: ToyRoom) {
        hit = 0f
        unit = room.unit
        age += dt
        if (isLeaving) {
            goneFor += dt
            return
        }
        if (isInHands) return
        if (isHeld) {
            speedX = 0f
            speedY = 0f
            keepInside(room)
            return
        }
        var rest = dt
        while (rest > 1e-5f) {
            val h = minOf(rest, STEP_SEC)
            rest -= h
            when (kind) {
                MonkeyToy.BALL -> stepBall(h, room)
                MonkeyToy.BALLOON -> stepBalloon(h, room)
                MonkeyToy.BUBBLES -> stepBubble(h, room)
            }
        }
    }

    private fun stepBall(h: Float, room: ToyRoom) {
        val u = room.unit
        speedY += BALL_GRAVITY * h
        speedX *= exp(-BALL_AIR * h)
        roll(speedX * u * h)
        y += speedY * u * h
        if (y + radius >= room.floor) {
            y = room.floor - radius
            if (speedY > BALL_RESTS) {
                hit = maxOf(hit, speedY)
                speedY *= -BALL_BOUNCE
                speedX *= 0.94f
            } else {
                speedY = 0f
                val slower = BALL_ROLL * h
                speedX = if (abs(speedX) <= slower) 0f else speedX - slower * (if (speedX > 0f) 1f else -1f)
            }
        }
        // thrown above the screen it comes back by itself
        walls(room, BALL_WALL)
    }

    private fun stepBalloon(h: Float, room: ToyRoom) {
        val u = room.unit
        speedY += (BALLOON_SINKS - speedY) * (1f - exp(-BALLOON_AIR * h))
        speedX += (0.05f * sin(age * 1.1f + phase) - speedX) * (1f - exp(-BALLOON_SIDE_AIR * h))
        x += speedX * u * h
        y += speedY * u * h
        if (y + below >= room.floor) {
            y = room.floor - below
            speedY = -BALLOON_BOUNCE * speedY
            if (abs(speedY) < 0.15f) speedY = 0f
        }
        if (y - above < room.top) {
            y = room.top + above
            speedY = abs(speedY) * BALLOON_BOUNCE
        }
        walls(room, 0.7f)
        val lean = (speedX * 26f).coerceIn(-24f, 24f) + 4f * sin(age * 2.1f + phase)
        turn += (lean - turn) * (1f - exp(-5f * h))
    }

    private fun stepBubble(h: Float, room: ToyRoom) {
        val u = room.unit
        // each one has its own way: some rise, some sink
        val lift = -0.05f + 0.13f * sin(phase * 3f) + 0.05f * sin(age * 0.9f + phase)
        val drift = 0.09f * sin(age * 0.7f + phase * 2f)
        val k = 1f - exp(-BUBBLE_AIR * h)
        speedY += (lift - speedY) * k
        speedX += (drift - speedX) * k
        x += speedX * u * h
        y += speedY * u * h
        if (y + radius > room.floor || y - radius < room.top || age > lifeSec) burst()
        walls(room, 0.5f)
        turn = 6f * sin(age * 1.3f + phase * PI.toFloat())
    }

    private fun walls(room: ToyRoom, bounce: Float) {
        val out = if (x - radius < room.left) 1 else if (x + radius > room.right) -1 else return
        x = if (out > 0) room.left + radius else room.right - radius
        if (speedX * out < 0f) {
            hit = maxOf(hit, abs(speedX))
            speedX *= -bounce
        }
    }

    private fun keepInside(room: ToyRoom) {
        x = x.coerceIn(room.left + radius, maxOf(room.left + radius, room.right - radius))
        y = y.coerceIn(room.top + above, maxOf(room.top + above, room.floor - below))
    }
}
