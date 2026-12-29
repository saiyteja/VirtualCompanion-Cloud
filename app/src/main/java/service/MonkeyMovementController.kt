package com.example.virtualcompanion.service

import kotlin.math.abs
import kotlin.math.exp
import kotlin.random.Random

/**
 * How the blue monkey moves on the screen: walk to an edge, look up, jump on, climb, take a break, bump its head at the
 * top, slip, fall, land on its bottom, shake it off and wave; sit, stretch, scratch and play with its tail. What it does
 * next by itself is decided by [MonkeyBrain]. On request it eats, shows its tricks, or goes to sleep.
 *
 * Each stage names one clip of blue-monkey.glb. The clips stand still inside the window; this class moves the window.
 * [step] is called once per drawn picture, and [clipTime] is the only clock, so clip and window always belong together.
 * All speeds are in monkey heights, so the feet and hands stay put at every size. The numbers come from
 * glb-workspace/scripts/b2_clips.py (PATHS), b3_paths.py and b4_clips.py and must change together with the clips.
 */
class MonkeyMovementController(
    config: MovementConfig = MovementConfig(),
    private val random: Random = Random.Default,
    val brain: MonkeyBrain = MonkeyBrain(random),
    private val onSound: (MonkeySound) -> Unit = {}
) : MovementController(config, onOrientationChanged = { _, _ -> }) {

    /** [blendSec] is the time in which the pose of the stage before runs out. */
    enum class Stage(
        val clipName: String,
        val sided: Boolean,
        val loop: Boolean,
        val blendSec: Float,
        val seconds: Float = 0f
    ) {
        IDLE("Idle", false, true, 0.45f),
        WALK("Walk", true, true, 0.45f),
        JUMP("Jump", true, false, 0.30f, 2.05f),
        CLIMB_UP("Climb_Up", true, true, 0.35f),
        REST("Rest", true, false, 0.35f, 1.13f),
        CLIMB_DOWN("Climb_Down", true, true, 0.40f),
        CLING("Cling", true, true, 0.45f),
        BONK("Bonk", true, false, 0.12f, 0.91f),
        FALL("Fall", true, false, 0.12f, 1.0f),
        LAND("Land", false, false, 0.05f, 4.45f),
        DROP("Drop", false, true, 0.30f),
        LAND_SOFT("Land_Soft", false, false, 0.10f, 0.75f),
        HELD("Held", false, true, 0.35f),
        CURIOUS("Curious", false, true, 0.50f),
        HOPE("Hope", false, true, 0.45f),
        EAT("Eat", false, false, 0.30f, 4.70f),
        LOVE("Love", false, false, 0.35f, 2.55f),
        DANCE("Dance", false, true, 0.40f, 3.68f),
        FLIP("Flip", true, false, 0.30f, 1.60f),
        CARTWHEEL("Cartwheel", true, false, 0.30f, 1.13f),
        HANDSTAND("Handstand", true, false, 0.30f, 2.96f),
        CHEER("Cheer", false, false, 0.30f, 2.25f),
        BEDTIME("Bedtime", true, false, 0.45f, 6.18f),
        ASLEEP("Asleep", true, true, 0.60f),
        WAKE("Wake", true, false, 0.35f, 3.30f),
        STRETCH("Stretch", false, false, 0.35f, 3.65f),
        YAWN("Yawn", false, false, 0.35f, 3.70f),
        SCRATCH_HEAD("Scratch_Head", false, false, 0.35f, 2.70f),
        SCRATCH_BELLY("Scratch_Belly", false, false, 0.35f, 2.65f),
        LOOK_AROUND("Look_Around", false, false, 0.35f, 3.65f),
        WAVE("Wave", false, false, 0.35f, 2.30f),
        SIT_DOWN("Sit_Down", false, false, 0.30f, 1.42f),
        SIT("Sit", false, true, 0.45f),
        TAIL_PLAY("Tail_Play", false, false, 0.40f, 5.55f),
        DOZE("Doze", false, true, 0.60f),
        SIT_UP("Sit_Up", false, false, 0.30f, 1.32f)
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
        private const val JUMP_START = 1.63f
        private const val JUMP_END = 2.05f
        private const val GRAVITY = 9.5f
        private const val HARD_LANDING_SPEED = 5.0f
        private const val EDGE_GRAB_SHARE = 0.12f
        private const val SLIP_CHANCE = 0.65f
        private const val STEP_SEC = 0.4f
        private const val PULL_SEC = 0.3f
        private const val BED_ROOM = 0.30f
        private const val DOZE_LOOP_SEC = 5.6f

        /** A stroll leads at least this far, in monkey heights. */
        private const val STROLL = 0.7f

        /** It runs out softly after a stroll and needs this much room before the edge. */
        private const val RUN_OUT = 0.1f
        private const val GLIDE_RATE = 9f

        /** Sounds inside single moves: seconds after the start. */
        private val CUES: Map<Stage, List<Pair<Float, MonkeySound>>> = mapOf(
            Stage.EAT to listOf(
                0.86f to MonkeySound.JUMP, 1.06f to MonkeySound.POP, 1.31f to MonkeySound.STEP,
                2.02f to MonkeySound.MUNCH, 2.26f to MonkeySound.CHEW, 2.48f to MonkeySound.CHEW,
                2.72f to MonkeySound.MUNCH, 2.96f to MonkeySound.CHEW, 3.18f to MonkeySound.CHEW,
                3.42f to MonkeySound.MUNCH, 3.70f to MonkeySound.YUM, 4.06f to MonkeySound.POP
            ),
            Stage.LOVE to listOf(0.30f to MonkeySound.YUM),
            Stage.DANCE to (0..7).map { (0.02f + 0.46f * it) to MonkeySound.STEP },
            Stage.FLIP to listOf(0.56f to MonkeySound.WHOOSH, 1.19f to MonkeySound.LAND),
            Stage.CARTWHEEL to listOf(0.34f to MonkeySound.WHOOSH, 0.96f to MonkeySound.STEP, 1.06f to MonkeySound.STEP),
            Stage.HANDSTAND to listOf(0.34f to MonkeySound.WHOOSH, 0.62f to MonkeySound.STEP, 1.30f to MonkeySound.GIGGLE, 2.86f to MonkeySound.STEP),
            Stage.CHEER to listOf(0.28f to MonkeySound.TADA, 0.63f to MonkeySound.LAND),
            Stage.BEDTIME to listOf(0.70f to MonkeySound.YAWN, 3.72f to MonkeySound.STEP),
            Stage.WAKE to listOf(1.10f to MonkeySound.YAWN),
            Stage.STRETCH to listOf(0.45f to MonkeySound.STRETCH),
            Stage.YAWN to listOf(0.60f to MonkeySound.YAWN),
            Stage.SCRATCH_HEAD to (0..6).map { (0.52f + 0.217f * it) to MonkeySound.SCRATCH },
            Stage.SCRATCH_BELLY to (0..5).map { (0.50f + 0.238f * it) to MonkeySound.SCRATCH },
            Stage.WAVE to listOf(0.35f to MonkeySound.HELLO),
            Stage.SIT_DOWN to listOf(0.84f to MonkeySound.LAND),
            Stage.TAIL_PLAY to listOf(1.62f to MonkeySound.WHOOSH, 3.05f to MonkeySound.GIGGLE),
            Stage.SIT_UP to listOf(0.25f to MonkeySound.STEP)
        )

        /** How far the monkey walks in, in monkey heights, before it does what the user wished for meanwhile. */
        private const val WALK_IN = 0.6f

        /** With less drive than this it does not start with a climb, see [MonkeyBrain.drive]. */
        private const val SLEEPY = 0.35f

        private val ON_WALL = setOf(Stage.CLIMB_UP, Stage.CLIMB_DOWN, Stage.CLING, Stage.REST)
        private val SEATED = setOf(Stage.SIT_DOWN, Stage.SIT, Stage.TAIL_PLAY, Stage.DOZE)
        private val CALM = setOf(
            Stage.IDLE, Stage.WALK, Stage.CURIOUS, Stage.HOPE, Stage.LOVE, Stage.STRETCH, Stage.YAWN,
            Stage.SCRATCH_HEAD, Stage.SCRATCH_BELLY, Stage.LOOK_AROUND, Stage.WAVE,
            Stage.SIT, Stage.TAIL_PLAY, Stage.DOZE
        ) + ON_WALL
        private val IN_THE_AIR = setOf(Stage.FALL, Stage.DROP, Stage.HELD, Stage.BONK, Stage.JUMP) + ON_WALL
    }

    var stage: Stage = Stage.IDLE
        private set

    /** Counts every start of a stage, also when the same one starts again. */
    var stageCount: Int = 0
        private set

    /** 1 = right edge, -1 = left edge. */
    var side: Int = 1
        private set

    /** Seconds since the stage began. */
    var clipTime: Float = 0f
        private set

    /** Must be set before [step]; the size can change at any time by pinching. */
    var windowHeightPx: Float = 1f

    val monkeyPx: Float
        get() = windowHeightPx * HEIGHT_IN_WINDOW

    val clip: String
        get() = if (stage.sided) stage.clipName + (if (side > 0) "_R" else "_L") else stage.clipName

    /** True while the monkey can react to a tap at once. */
    val isCalm: Boolean
        get() = stage in CALM && !entering

    val isAsleep: Boolean
        get() = stage == Stage.BEDTIME || stage == Stage.ASLEEP || plan.contains(Stage.BEDTIME)

    /** True while it takes a nap by its own choice; it wakes up by itself. */
    val isNapping: Boolean
        get() = isAsleep && naps

    /** True while the monkey stands or sits and waits for the user (bubble or menu). */
    val isWaiting: Boolean
        get() = stage == Stage.CURIOUS || stage == Stage.HOPE || stage == Stage.CLING || waitsSeated

    val isSeated: Boolean
        get() = stage in SEATED

    /** True from the choice of a food until the monkey starts to jump for it. */
    val willEat: Boolean
        get() = plan.contains(Stage.EAT)

    private val plan = ArrayDeque<Stage>()
    private var stays = false
    private var wakesSoon = false
    private var naps = false
    private var waitsSeated = false
    private var baseX = 0f
    private var baseY = 0f
    private var glideX = 0f
    private var glideSpeedX = 0f
    private var glideY = 0f
    private var glideSpeedY = 0f
    private var lastX = 0f
    private var lastY = 0f
    private var speedX = 0f
    private var speedY = 0f
    private var idleSec = 0f
    private var sitSec = 0f
    private var napSec = 0f
    private var fallSpeed = 0f
    private var fallFrom = 0f
    private var restAtY = Float.NaN
    private var walkTo = Float.NaN
    private var climbsDone = 0
    private var entering = false
    private var bounds: MovementBounds? = null

    /** The monkey walks in from outside the left edge. */
    override fun initialize(startX: Float, startY: Float) {
        place(startX, startY)
        plan.clear()
        side = 1
        climbsDone = 0
        entering = true
        enter(Stage.WALK)
    }

    // ------------------------------------------------------------ wishes of the user

    /** A bubble or menu opens: stop and look up at it. Returns false while a move must not be interrupted. */
    fun waitForUser(hoping: Boolean = false): Boolean {
        if (!isCalm) return false
        if (stage in SEATED) {
            // it stays on the floor and only looks up
            if (waitsSeated) return true
            if (stage != Stage.SIT) enter(Stage.SIT)
            waitsSeated = true
            onSound(MonkeySound.HELLO)
            return true
        }
        val next = when {
            stage in ON_WALL -> Stage.CLING
            hoping -> Stage.HOPE
            else -> Stage.CURIOUS
        }
        if (stage != next) enter(next)
        return true
    }

    /** The bubble or menu closed without a choice. */
    fun goOn() {
        if (waitsSeated) {
            waitsSeated = false
            sitSec = clipTime + brain.sitSec()
            return
        }
        when (stage) {
            Stage.CURIOUS, Stage.HOPE -> enter(Stage.IDLE)
            Stage.CLING -> if (!stays) startClimb()
            else -> Unit
        }
    }

    fun eat() {
        brain.onFed()
        perform(Stage.EAT, Stage.DANCE, Stage.FLIP, Stage.CARTWHEEL, Stage.HANDSTAND, Stage.CHEER)
    }

    fun play() {
        brain.onPlayed()
        perform(Stage.DANCE, Stage.FLIP, Stage.CARTWHEEL, Stage.HANDSTAND, Stage.CHEER)
    }

    fun love() {
        brain.onLoved()
        perform(Stage.LOVE)
    }

    fun trick() {
        brain.onPlayed()
        perform(if (random.nextBoolean()) Stage.FLIP else Stage.CARTWHEEL)
    }

    /** Stays where it is until the next wish. */
    fun stay() {
        plan.clear()
        stays = true
        when {
            stage == Stage.ASLEEP || stage == Stage.BEDTIME -> wakeUp()
            stage in ON_WALL -> if (stage != Stage.CLING) enter(Stage.CLING)
            stage in SEATED -> if (isCalm && stage != Stage.SIT) enter(Stage.SIT)
            // still outside the screen: it comes in first
            isCalm && stage != Stage.IDLE -> enter(Stage.IDLE)
        }
    }

    fun sleep() {
        naps = false
        if (!isAsleep) perform(Stage.BEDTIME)
    }

    fun wakeUp() {
        when (stage) {
            Stage.ASLEEP -> enter(Stage.WAKE)
            // still standing or sitting: just carry on
            Stage.BEDTIME -> if (clipTime < 3f) enter(Stage.IDLE) else wakesSoon = true
            else -> plan.remove(Stage.BEDTIME)
        }
    }

    private fun perform(vararg stages: Stage) {
        plan.clear()
        plan.addAll(stages)
        stays = false
        waitsSeated = false
        if (stages.first() != Stage.BEDTIME) naps = false
        // a move that has begun is finished first
        if (stage in ON_WALL) enter(Stage.DROP)
        else if (isCalm || (stage == Stage.LAND && clipTime > 1.5f)) next()
    }

    /** The user has started to drag the monkey. */
    fun onHeld() {
        plan.clear()
        stays = false
        entering = false
        enter(Stage.HELD)
    }

    override fun resetToIdleAfterDrag(newX: Float, newY: Float) {
        place(newX, newY)
        val b = bounds ?: return enter(Stage.IDLE)
        val nearLeft = newX - b.minX
        val nearRight = b.maxX - newX
        when {
            b.maxY - newY < monkeyPx * 0.05f -> enter(Stage.LAND_SOFT)
            mode != MovementMode.WALK_ONLY && minOf(nearLeft, nearRight) < windowHeightPx * EDGE_GRAB_SHARE -> {
                side = if (nearRight <= nearLeft) 1 else -1
                val gap = newX - edgeX(b)
                baseX = edgeX(b)
                glideX = gap
                startClimb()
            }
            else -> enter(Stage.DROP)
        }
    }

    /** While dragged or resized the window is moved from outside. */
    fun place(x: Float, y: Float) {
        baseX = x
        baseY = y
        lastX = x
        lastY = y
        glideX = 0f
        glideY = 0f
        glideSpeedX = 0f
        glideSpeedY = 0f
        speedX = 0f
        speedY = 0f
        syncPosition(x, y)
    }

    // ------------------------------------------------------------ one step per drawn picture

    override fun update(dtMs: Long, density: Float, bounds: MovementBounds): Boolean {
        val x = posX
        val y = posY
        step(dtMs / 1000f, bounds)
        return x != posX || y != posY
    }

    fun step(dt: Float, bounds: MovementBounds) {
        this.bounds = bounds
        if (dt <= 0f) return
        val before = clipTime
        clipTime += dt
        brain.pass(
            dt, when (stage) {
                Stage.ASLEEP -> MonkeyEffort.ASLEEP
                Stage.DOZE -> MonkeyEffort.DOZING
                Stage.SIT, Stage.TAIL_PLAY -> MonkeyEffort.SITTING
                else -> MonkeyEffort.AWAKE
            }
        )
        val floor = bounds.maxY.toFloat()
        val top = bounds.minY.toFloat()
        val m = monkeyPx
        var travelX = 0f
        var travelY = 0f
        glide(dt)
        cues(before)
        if (plan.isNotEmpty()) {
            if (stage in ON_WALL) enter(Stage.DROP)
            else if (stage == Stage.ASLEEP) enter(Stage.WAKE)
        }
        if (stage == Stage.BEDTIME && clipTime > 5f && (wakesSoon || plan.isNotEmpty())) enter(Stage.WAKE)
        when (stage) {
            Stage.IDLE -> {
                baseY = floor
                if (clipTime >= idleSec && !stays) afterIdle(bounds)
            }
            Stage.SIT -> if (clipTime >= sitSec && !stays && !waitsSeated) afterSitting()
            Stage.DOZE -> if (clipTime >= sitSec) enter(Stage.SIT)
            Stage.ASLEEP -> if (naps && clipTime >= napSec) enter(Stage.WAKE)
            Stage.WALK -> {
                baseY = floor
                baseX += side * WALK_SPEED * m * dt
                if (beat(before, STEP_SEC)) onSound(MonkeySound.STEP)
                if (entering && walkTo.isNaN() && (stays || plan.isNotEmpty() || brain.drive < SLEEPY)) {
                    walkTo = (bounds.minX + WALK_IN * m).coerceAtMost(bounds.maxX.toFloat())
                }
                if (baseX > bounds.minX) entering = false
                val target = if (walkTo.isNaN()) edgeX(bounds) else walkTo
                if (!entering && (baseX - target) * side >= 0f) {
                    // in the middle of the floor nothing stops it dead, so it keeps the last part of its step
                    baseX = if (walkTo.isNaN()) target else baseX.coerceIn(bounds.minX.toFloat(), bounds.maxX.toFloat())
                    when {
                        !walkTo.isNaN() || plan.isNotEmpty() -> next()
                        mode == MovementMode.WALK_ONLY -> enter(Stage.IDLE)
                        else -> enter(Stage.JUMP)
                    }
                }
            }
            Stage.JUMP -> {
                baseX = edgeX(bounds)
                if (before < JUMP_START && clipTime >= JUMP_START) onSound(MonkeySound.JUMP)
                baseY = floor - JUMP_RISE * m * smooth((clipTime - JUMP_START) / (JUMP_END - JUMP_START))
                if (clipTime >= stage.seconds) {
                    onSound(MonkeySound.GRAB)
                    startClimb()
                }
            }
            Stage.CLIMB_UP -> {
                baseX = edgeX(bounds)
                baseY -= CLIMB_SPEED * m * dt
                if (beat(before, PULL_SEC)) onSound(MonkeySound.GRAB)
                if (baseY <= top) {
                    baseY = top
                    climbsDone++
                    // the first climb always ends with the fall, later ones only sometimes
                    enter(if (climbsDone == 1 || random.nextFloat() < SLIP_CHANCE) Stage.BONK else Stage.CLIMB_DOWN)
                } else if (baseY <= restAtY) {
                    restAtY = Float.NaN
                    enter(Stage.REST)
                }
            }
            Stage.CLIMB_DOWN -> {
                baseX = edgeX(bounds)
                baseY += CLIMB_SPEED * m * dt
                if (beat(before, PULL_SEC)) onSound(MonkeySound.GRAB)
                if (baseY >= floor - JUMP_RISE * m) enter(Stage.DROP)
            }
            Stage.REST -> if (clipTime >= stage.seconds) enter(Stage.CLIMB_UP)
            Stage.BONK -> if (clipTime >= stage.seconds) {
                fallFrom = baseY
                enter(Stage.FALL)
            }
            Stage.FALL -> {
                val k = (clipTime / stage.seconds).coerceAtMost(1f)
                baseY = fallFrom + (floor - fallFrom) * (0.1f * k + 0.9f * k * k)
                if (k >= 1f) land(hard = true)
            }
            Stage.DROP -> {
                fallSpeed += GRAVITY * dt
                baseY += fallSpeed * m * dt
                if (baseY >= floor) {
                    baseY = floor
                    land(hard = fallSpeed > HARD_LANDING_SPEED)
                }
            }
            Stage.EAT -> travelY = MonkeyPaths.EAT.z(clipTime)
            Stage.CHEER -> travelY = MonkeyPaths.CHEER.z(clipTime)
            Stage.FLIP -> travelY = MonkeyPaths.FLIP.z(clipTime)
            Stage.CARTWHEEL -> travelX = MonkeyPaths.CARTWHEEL.x(clipTime)
            Stage.HANDSTAND -> travelX = MonkeyPaths.HANDSTAND.x(clipTime)
            Stage.HELD, Stage.CLING, Stage.CURIOUS, Stage.HOPE, Stage.LAND, Stage.LAND_SOFT, Stage.LOVE,
            Stage.DANCE, Stage.BEDTIME, Stage.WAKE, Stage.STRETCH, Stage.YAWN, Stage.SCRATCH_HEAD,
            Stage.SCRATCH_BELLY, Stage.LOOK_AROUND, Stage.WAVE, Stage.SIT_DOWN, Stage.TAIL_PLAY, Stage.SIT_UP -> Unit
        }

        if (stage == Stage.HELD) return
        if (stage !in IN_THE_AIR) baseY = floor
        var x = baseX + side * travelX * m
        val y = baseY - travelY * m
        if (stage in SINGLE && clipTime >= stage.seconds) {
            baseX = x
            when {
                stage == Stage.BEDTIME -> enter(Stage.ASLEEP)
                stage in SEATED && plan.isEmpty() -> enter(Stage.SIT)
                else -> next()
            }
        }
        speedX = (x - lastX) / dt
        speedY = (y - lastY) / dt
        lastX = x
        lastY = y
        x += glideX
        val outside = if (entering) bounds.minX - 2f * m else bounds.minX.toFloat()
        syncPosition(x.coerceIn(outside, bounds.maxX.toFloat()), (y + glideY).coerceIn(top - 0.05f * m, maxOf(floor, top)))
    }

    // ------------------------------------------------------------ inside

    /** The window has weight: a change of speed runs out softly instead of happening at once. */
    private fun glide(dt: Float) {
        val e = exp(-GLIDE_RATE * dt)
        var c = glideSpeedX + GLIDE_RATE * glideX
        glideX = (glideX + c * dt) * e
        glideSpeedX = c * e - GLIDE_RATE * glideX
        c = glideSpeedY + GLIDE_RATE * glideY
        glideY = (glideY + c * dt) * e
        glideSpeedY = c * e - GLIDE_RATE * glideY
    }

    private fun edgeX(b: MovementBounds) = (if (side > 0) b.maxX else b.minX).toFloat()

    private fun afterIdle(b: MovementBounds) {
        if (mode == MovementMode.WALK_ONLY) return walkToEdge(b)
        val act = brain.nextAct()
        brain.onAct(act)
        when (act) {
            MonkeyAct.CLIMB -> walkToEdge(b)
            MonkeyAct.STROLL -> stroll(b)
            MonkeyAct.SIT -> enter(Stage.SIT_DOWN)
            MonkeyAct.STRETCH -> enter(Stage.STRETCH)
            MonkeyAct.YAWN -> enter(Stage.YAWN)
            MonkeyAct.SCRATCH_HEAD -> enter(Stage.SCRATCH_HEAD)
            MonkeyAct.SCRATCH_BELLY -> enter(Stage.SCRATCH_BELLY)
            MonkeyAct.LOOK_AROUND -> enter(Stage.LOOK_AROUND)
            MonkeyAct.WAVE -> enter(Stage.WAVE)
            MonkeyAct.FLIP -> doNow(Stage.FLIP)
            MonkeyAct.CARTWHEEL -> doNow(Stage.CARTWHEEL)
            MonkeyAct.DANCE -> doNow(Stage.DANCE)
            MonkeyAct.NAP -> {
                naps = true
                doNow(Stage.BEDTIME)
            }
            MonkeyAct.TAIL_PLAY, MonkeyAct.DOZE, MonkeyAct.GET_UP -> Unit
        }
    }

    private fun afterSitting() {
        val act = brain.nextSeatedAct()
        brain.onAct(act)
        enter(
            when (act) {
                MonkeyAct.TAIL_PLAY -> Stage.TAIL_PLAY
                MonkeyAct.DOZE -> Stage.DOZE
                else -> Stage.SIT_UP
            }
        )
    }

    private fun doNow(move: Stage) {
        plan.add(move)
        next()
    }

    private fun walkToEdge(b: MovementBounds) {
        if (abs(baseX - b.maxX) < monkeyPx * 0.1f) side = -1
        else if (abs(baseX - b.minX) < monkeyPx * 0.1f) side = 1
        walkTo = Float.NaN
        enter(Stage.WALK)
    }

    /** Walks to some other place on the floor. */
    private fun stroll(b: MovementBounds) {
        val least = STROLL * monkeyPx
        val from = b.minX + RUN_OUT * monkeyPx
        val to = b.maxX - RUN_OUT * monkeyPx
        val left = (baseX - least - from).coerceAtLeast(0f)
        val right = (to - baseX - least).coerceAtLeast(0f)
        if (left + right <= 0f) return walkToEdge(b)
        val way = random.nextFloat() * (left + right)
        side = if (way < left) -1 else 1
        walkTo = if (way < left) from + way else to - (way - left)
        enter(Stage.WALK)
    }

    private fun land(hard: Boolean) = enter(if (hard && plan.isEmpty()) Stage.LAND else Stage.LAND_SOFT)

    /** Goes on with the next planned move that has enough room, else rests a moment. */
    private fun next() {
        val b = bounds
        walkTo = Float.NaN
        if (stage in SEATED && plan.isNotEmpty()) return enter(Stage.SIT_UP)
        while (plan.isNotEmpty() && b != null) {
            val s = plan.first()
            if (s == Stage.CARTWHEEL || s == Stage.HANDSTAND || s == Stage.FLIP || s == Stage.BEDTIME) {
                // the right-hand clips travel to the left, so start from the side with more room behind
                side = if (baseX - b.minX >= b.maxX - baseX) 1 else -1
                val room = if (side > 0) baseX - b.minX else b.maxX - baseX
                if ((s == Stage.CARTWHEEL || s == Stage.HANDSTAND) && room < MonkeyPaths.WHEEL_LENGTH * monkeyPx) {
                    plan.removeFirst()
                    continue
                }
            }
            if (s == Stage.BEDTIME) {
                // lying down needs some room to both sides
                val need = (BED_ROOM * monkeyPx).coerceAtMost((b.maxX - b.minX) / 2f)
                val x = baseX.coerceIn(b.minX + need, b.maxX - need)
                if (abs(x - baseX) > 0.04f * monkeyPx) {
                    side = if (x > baseX) 1 else -1
                    walkTo = x
                    return enter(Stage.WALK)
                }
            }
            plan.removeFirst()
            return enter(s)
        }
        enter(Stage.IDLE)
    }

    private fun startClimb() {
        val b = bounds
        val way = if (b == null) 0f else baseY - b.minY
        restAtY = if (b != null && way > monkeyPx * 2f) b.minY + way * (0.25f + 0.4f * random.nextFloat()) else Float.NaN
        enter(Stage.CLIMB_UP)
    }

    private fun enter(next: Stage) {
        val old = stage
        stage = next
        stageCount++
        clipTime = 0f
        waitsSeated = false
        // carry the speed of the window over into the new stage; falls, jumps and landings keep their own timing
        if (next == Stage.HELD || old == Stage.HELD) { glideSpeedX = 0f; glideSpeedY = 0f }
        else {
            val m = monkeyPx
            val vx = when (next) {
                Stage.WALK -> side * WALK_SPEED * m
                else -> 0f
            }
            val vy = when (next) {
                Stage.CLIMB_UP -> -CLIMB_SPEED * m
                Stage.CLIMB_DOWN -> CLIMB_SPEED * m
                else -> 0f
            }
            if (next != Stage.JUMP) glideSpeedX += speedX - vx
            if (next in ON_WALL && old in ON_WALL) glideSpeedY += speedY - vy
            if (next !in ON_WALL) { glideY = 0f; glideSpeedY = 0f }
        }
        when (next) {
            Stage.IDLE -> idleSec = brain.pauseSec()
            Stage.SIT -> sitSec = brain.sitSec()
            // whole loops, so that it never stops with its head down
            Stage.DOZE -> sitSec = DOZE_LOOP_SEC * (1 + random.nextInt(3))
            Stage.ASLEEP -> napSec = brain.napSec()
            Stage.DROP -> fallSpeed = 0f
            Stage.BEDTIME -> wakesSoon = false
            Stage.REST -> onSound(MonkeySound.GIGGLE)
            Stage.BONK -> onSound(MonkeySound.BONK)
            Stage.FALL -> onSound(MonkeySound.WHISTLE)
            Stage.LAND -> onSound(MonkeySound.THUD)
            Stage.LAND_SOFT -> onSound(MonkeySound.LAND)
            Stage.CURIOUS, Stage.CLING -> onSound(MonkeySound.HELLO)
            else -> Unit
        }
    }

    private fun cues(before: Float) {
        CUES[stage]?.forEach { (at, sound) -> if (before < at && clipTime >= at) onSound(sound) }
        if (stage == Stage.ASLEEP && !naps && ((before + 2.2f) / 4.4f).toInt() != ((clipTime + 2.2f) / 4.4f).toInt()) onSound(MonkeySound.SNORE)
    }

    private fun beat(before: Float, every: Float) =
        before == 0f || (before / every).toInt() != (clipTime / every).toInt()

    private fun smooth(v: Float): Float {
        val t = v.coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }
}

private val SINGLE = MonkeyMovementController.Stage.entries.filter {
    it.seconds > 0f && it.name !in setOf("JUMP", "REST", "BONK", "FALL")
}.toSet()
