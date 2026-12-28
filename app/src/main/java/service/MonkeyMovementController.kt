package com.example.virtualcompanion.service

import kotlin.math.abs
import kotlin.random.Random

/**
 * What the blue monkey does on the screen: walk to an edge, look up, jump on, climb, take a break,
 * bump its head at the top, slip, fall, land on its bottom, shake it off and wave.
 *
 * Each stage names one clip of blue-monkey.glb. The clips stand still inside the window; this class moves the window.
 * All speeds are in monkey heights, so the feet and hands stay put at every size. The numbers come from
 * glb-workspace/scripts/b2_clips.py (PATHS) and must change together with the clips.
 */
class MonkeyMovementController(
    config: MovementConfig = MovementConfig(),
    private val random: Random = Random.Default,
    private val onSound: (MonkeySound) -> Unit = {}
) : MovementController(config, onOrientationChanged = { _, _ -> }) {

    enum class Stage(
        val clipName: String,
        val sided: Boolean,
        val loop: Boolean,
        val blendSec: Float,
        val durationMs: Long = 0L
    ) {
        IDLE("Idle", false, true, 0.25f),
        WALK("Walk", true, true, 0.25f),
        JUMP("Jump", true, false, 0.18f, 2050L),
        CLIMB_UP("Climb_Up", true, true, 0.15f),
        REST("Rest", true, false, 0.18f, 1130L),
        CLIMB_DOWN("Climb_Down", true, true, 0.25f),
        BONK("Bonk", true, false, 0.06f, 910L),
        FALL("Fall", true, false, 0.05f, 1000L),
        LAND("Land", false, false, 0.02f, 4450L),
        DROP("Drop", false, true, 0.15f),
        LAND_SOFT("Land_Soft", false, false, 0.04f, 750L),
        HELD("Held", false, true, 0.18f)
    }

    companion object {
        /** Height of the monkey (feet to crown) as a share of the window height. */
        const val HEIGHT_IN_WINDOW = 0.745f

        /** Share of the window width that may leave the screen while the hands hold the edge. */
        const val SIDE_PADDING = 0.185f

        /** Share of the window height above the crown while climbing. */
        const val SPACE_ABOVE_HEAD = 0.083f

        /** Share of the window height that may sink below the bottom, so that the feet stand on it. */
        const val SPACE_BELOW_FEET = 0.05f

        private const val WALK_SPEED = 0.5437f
        private const val CLIMB_SPEED = 0.6226f
        private const val JUMP_RISE = 0.3372f
        private const val JUMP_START_MS = 1630f
        private const val JUMP_END_MS = 2050f
        private const val GRAVITY = 9.5f
        private const val HARD_LANDING_SPEED = 5.0f
        private const val EDGE_GRAB_SHARE = 0.12f
        private const val SLIP_CHANCE = 0.65f
        private const val STEP_MS = 400L
        private const val PULL_MS = 300L
    }

    var stage: Stage = Stage.IDLE
        private set

    /** 1 = right edge, -1 = left edge. */
    var side: Int = 1
        private set

    /** Must be set before [update]; the size can change at any time by pinching. */
    var windowHeightPx: Float = 1f

    private var stageMs = 0L
    private var idleMs = 0L
    private var startY = 0f
    private var fallSpeed = 0f
    private var restAtY = Float.NaN
    private var climbsDone = 0
    private var bounds: MovementBounds? = null

    private val monkeyPx: Float
        get() = windowHeightPx * HEIGHT_IN_WINDOW

    val clip: String
        get() = clipOf(stage)

    /** Clip for moments in which the app itself moves the window (menu, love, food). */
    val restingClip: String
        get() = when (stage) {
            Stage.CLIMB_UP, Stage.CLIMB_DOWN -> "Cling_" + sideName()
            Stage.DROP -> Stage.DROP.clipName
            else -> Stage.IDLE.clipName
        }

    private fun sideName() = if (side > 0) "R" else "L"
    private fun clipOf(s: Stage) = if (s.sided) s.clipName + "_" + sideName() else s.clipName

    override fun initialize(startX: Float, startY: Float) {
        syncPosition(startX, startY)
        side = 1
        climbsDone = 0
        enter(if (mode == MovementMode.CLIMB_ONLY) Stage.JUMP else Stage.WALK)
    }

    /** The menu is open: leave a one-time move, so that it is not cut in half or played twice. */
    fun pause() {
        when (stage) {
            Stage.JUMP -> enter(if (posY < (bounds?.maxY ?: 0)) Stage.CLIMB_UP else Stage.WALK)
            Stage.REST, Stage.BONK -> enter(Stage.CLIMB_UP)
            Stage.FALL -> enter(Stage.DROP)
            Stage.LAND, Stage.LAND_SOFT -> enter(Stage.IDLE)
            else -> Unit
        }
    }

    /** The user has started to drag the monkey. */
    fun onHeld() = enter(Stage.HELD)

    override fun resetToIdleAfterDrag(newX: Float, newY: Float) {
        syncPosition(newX, newY)
        val b = bounds ?: return enter(Stage.IDLE)
        val nearLeft = newX - b.minX
        val nearRight = b.maxX - newX
        when {
            b.maxY - newY < monkeyPx * 0.05f -> {
                syncPosition(newX, b.maxY.toFloat())
                enter(Stage.LAND_SOFT)
            }
            mode != MovementMode.WALK_ONLY && minOf(nearLeft, nearRight) < windowHeightPx * EDGE_GRAB_SHARE -> {
                side = if (nearRight <= nearLeft) 1 else -1
                syncPosition(edgeX(b), newY)
                startClimb(b)
            }
            else -> enter(Stage.DROP)
        }
    }

    private fun edgeX(b: MovementBounds) = (if (side > 0) b.maxX else b.minX).toFloat()

    override fun update(dtMs: Long, density: Float, bounds: MovementBounds): Boolean {
        this.bounds = bounds
        if (dtMs <= 0L) return false
        val oldX = posX.toInt()
        val oldY = posY.toInt()
        val before = stageMs
        stageMs += dtMs
        val dt = dtMs / 1000f
        val floor = bounds.maxY.toFloat()
        val top = bounds.minY.toFloat()
        var x = posX
        var y = posY

        when (stage) {
            Stage.IDLE -> {
                y = floor
                if (stageMs >= idleMs) {
                    if (abs(x - bounds.maxX) < monkeyPx * 0.1f) side = -1
                    else if (abs(x - bounds.minX) < monkeyPx * 0.1f) side = 1
                    enter(Stage.WALK)
                }
            }
            Stage.WALK -> {
                y = floor
                x += side * WALK_SPEED * monkeyPx * dt
                beat(before, STEP_MS, MonkeySound.STEP)
                if ((side > 0 && x >= bounds.maxX) || (side < 0 && x <= bounds.minX)) {
                    x = edgeX(bounds)
                    if (mode == MovementMode.WALK_ONLY) enter(Stage.IDLE) else enter(Stage.JUMP)
                }
            }
            Stage.JUMP -> {
                x = edgeX(bounds)
                if (before < JUMP_START_MS && stageMs >= JUMP_START_MS) onSound(MonkeySound.JUMP)
                y = floor - JUMP_RISE * monkeyPx * smooth((stageMs - JUMP_START_MS) / (JUMP_END_MS - JUMP_START_MS))
                if (stageMs >= stage.durationMs) {
                    onSound(MonkeySound.GRAB)
                    syncPosition(x, y)
                    startClimb(bounds)
                }
            }
            Stage.CLIMB_UP -> {
                x = edgeX(bounds)
                y -= CLIMB_SPEED * monkeyPx * dt
                beat(before, PULL_MS, MonkeySound.GRAB)
                if (y <= top) {
                    y = top
                    climbsDone++
                    // the first climb always ends with the fall, later ones only sometimes
                    enter(if (climbsDone == 1 || random.nextFloat() < SLIP_CHANCE) Stage.BONK else Stage.CLIMB_DOWN)
                } else if (y <= restAtY) {
                    restAtY = Float.NaN
                    enter(Stage.REST)
                }
            }
            Stage.REST -> if (stageMs >= stage.durationMs) enter(Stage.CLIMB_UP)
            Stage.CLIMB_DOWN -> {
                x = edgeX(bounds)
                y += CLIMB_SPEED * monkeyPx * dt
                beat(before, PULL_MS, MonkeySound.GRAB)
                if (y >= floor - JUMP_RISE * monkeyPx) enter(Stage.DROP)
            }
            Stage.BONK -> if (stageMs >= stage.durationMs) {
                startY = y
                enter(Stage.FALL)
            }
            Stage.FALL -> {
                val k = (stageMs.toFloat() / stage.durationMs).coerceAtMost(1f)
                y = startY + (floor - startY) * (0.1f * k + 0.9f * k * k)
                if (k >= 1f) enter(Stage.LAND)
            }
            Stage.DROP -> {
                fallSpeed += GRAVITY * dt
                y += fallSpeed * monkeyPx * dt
                if (y >= floor) {
                    y = floor
                    enter(if (fallSpeed > HARD_LANDING_SPEED) Stage.LAND else Stage.LAND_SOFT)
                }
            }
            Stage.LAND, Stage.LAND_SOFT -> {
                y = floor
                if (stageMs >= stage.durationMs) enter(Stage.IDLE)
            }
            Stage.HELD -> Unit
        }

        syncPosition(
            x.coerceIn(bounds.minX.toFloat(), bounds.maxX.toFloat()),
            y.coerceIn(top, floor.coerceAtLeast(top))
        )
        return posX.toInt() != oldX || posY.toInt() != oldY
    }

    private fun startClimb(b: MovementBounds) {
        val way = posY - b.minY
        restAtY = if (way > monkeyPx * 2f) b.minY + way * (0.25f + 0.4f * random.nextFloat()) else Float.NaN
        enter(Stage.CLIMB_UP)
    }

    private fun enter(next: Stage) {
        stage = next
        stageMs = 0L
        when (next) {
            Stage.IDLE -> idleMs = random.nextLong(1500L, 4000L)
            Stage.DROP -> fallSpeed = 0f
            Stage.REST -> onSound(MonkeySound.GIGGLE)
            Stage.BONK -> onSound(MonkeySound.BONK)
            Stage.FALL -> onSound(MonkeySound.WHISTLE)
            Stage.LAND -> onSound(MonkeySound.THUD)
            Stage.LAND_SOFT -> onSound(MonkeySound.STEP)
            else -> Unit
        }
    }

    private fun beat(beforeMs: Long, everyMs: Long, sound: MonkeySound) {
        if (beforeMs == 0L || beforeMs / everyMs != stageMs / everyMs) onSound(sound)
    }

    private fun smooth(v: Float): Float {
        val t = v.coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }
}
