package com.example.virtualcompanion.service

import kotlin.math.exp
import kotlin.math.hypot

/** What a finger can touch. */
enum class MonkeyPart { HEAD, CHEEK, NOSE, EAR, BELLY, FOOT, TAIL }

/** [side] tells the two ears, cheeks and feet apart: 1 is the right one as it is seen on the screen, -1 the left one. */
data class MonkeySpot(val part: MonkeyPart, val side: Int = 1)

/**
 * Finds out which part of the body lies under the finger. It asks for the place of a few joints ([joint] gives x and y in
 * pixels of the window), so it is right in every pose: standing, hanging on the wall or lying in bed. The sizes are in
 * monkey heights; the small parts are a little larger than they look, because a finger is not exact.
 */
class MonkeyBodyMap(private val joint: (String) -> Pair<Float, Float>?) {
    private companion object {
        const val NOSE = 0.050f
        const val CHEEK = 0.065f
        const val EAR = 0.085f
        const val HEAD = 0.235f
        const val FOOT = 0.085f
        const val TRUNK = 0.165f
        const val LEG = 0.080f
        const val TAIL = 0.060f

        /** The ears reach out from their joints. */
        const val EAR_OUT = 1.22f
    }

    /** The part under the finger, or null beside the body. [slack] makes the whole body larger. */
    fun spotAt(x: Float, y: Float, monkeyPx: Float, slack: Float = 0f): MonkeySpot? {
        val earA = joint("ear_L") ?: return null
        val earB = joint("ear_R") ?: return null
        val hips = joint("hips") ?: return null
        val chest = joint("chest") ?: return null
        val head = (earA.first + earB.first) / 2f to (earA.second + earB.second) / 2f
        fun far(p: Pair<Float, Float>?) = if (p == null) Float.MAX_VALUE else hypot(x - p.first, y - p.second) / monkeyPx
        fun out(ear: Pair<Float, Float>) =
            head.first + (ear.first - head.first) * EAR_OUT to head.second + (ear.second - head.second) * EAR_OUT

        val pairs = { a: String, b: String -> listOf(joint(a), joint(b)).filterNotNull() }
        val feet = pairs("foot_L", "foot_R")
        val near = { points: List<Pair<Float, Float>> -> points.minByOrNull(::far) }
        // one side of a pair is the right one if it is seen further to the right than the other
        fun spot(part: MonkeyPart, at: Pair<Float, Float>, middle: Float) = MonkeySpot(part, if (at.first >= middle) 1 else -1)

        if (far(joint("nose")) < NOSE) return MonkeySpot(MonkeyPart.NOSE)
        near(listOf(out(earA), out(earB)))?.let { if (far(it) < EAR) return spot(MonkeyPart.EAR, it, head.first) }
        near(pairs("blush_L", "blush_R"))?.let { if (far(it) < CHEEK) return spot(MonkeyPart.CHEEK, it, head.first) }
        if (far(head) < HEAD + slack) return MonkeySpot(MonkeyPart.HEAD)
        near(feet)?.let { foot ->
            if (far(foot) < FOOT + slack) return spot(MonkeyPart.FOOT, foot, feet.map { it.first }.average().toFloat())
        }
        if (toLine(x, y, hips, chest) / monkeyPx < TRUNK + slack) return MonkeySpot(MonkeyPart.BELLY)
        if (feet.any { toLine(x, y, hips, it) / monkeyPx < LEG + slack }) return MonkeySpot(MonkeyPart.BELLY)
        if ((3..8).any { far(joint("tail_$it")) < TAIL + slack }) return MonkeySpot(MonkeyPart.TAIL)
        return null
    }

    private fun toLine(x: Float, y: Float, a: Pair<Float, Float>, b: Pair<Float, Float>): Float {
        val dx = b.first - a.first
        val dy = b.second - a.second
        val length = dx * dx + dy * dy
        val k = if (length == 0f) 0f else (((x - a.first) * dx + (y - a.second) * dy) / length).coerceIn(0f, 1f)
        return hypot(x - a.first - k * dx, y - a.second - k * dy)
    }
}

/**
 * Tells rubbing from dragging and counts quick taps. A moving finger rubs; it picks the monkey up only when it has left the
 * body and is far from where it came down, see [picksUp]. Short strokes after each other are one long petting. All lengths
 * are in monkey heights.
 */
class MonkeyFingers {
    companion object {
        /** So long and so far a finger has to rub before it counts, so that picking up does not start a cuddle. */
        const val RUB_SEC = 0.3f
        const val RUB_WAY = 0.10f

        /** After a long press the menu is open; only clear rubbing closes it again, not a finger that trembles. */
        const val RUB_WAY_MENU = 0.25f

        /** A finger that has moved further than this, in dp, neither taps nor presses. */
        const val REST_DP = 5f

        /** The finger may slip off this far and still touches the monkey. */
        const val SLIP_OFF = 0.11f

        /** Only a finger that is so far from where it came down picks the monkey up; while it pets, it has to be further. */
        const val PICK_UP_WAY = 0.5f
        const val PICK_UP_WAY_PETTING = 0.7f

        /** The same for a very small monkey: a finger does not become smaller with it. */
        const val PICK_UP_DP = 56f

        /** The finger may be lifted for this time between two strokes. */
        const val PAUSE_SEC = 0.7f

        /** So many taps, each within this time after the one before, are too many. */
        const val MANY_TAPS = 5
        const val NEXT_TAP_SEC = 0.75f

        /** After this time of petting hearts rise, one after the other. */
        const val HEARTS_AFTER_SEC = 4f
        const val HEART_EVERY_SEC = 0.75f

        /** A finger that lies still for this time does not rub. */
        private const val STILL_SEC = 0.25f

        /** How fast the part that is rubbed most follows the finger. */
        private const val MEMORY_SEC = 0.35f
        private const val CLEARLY = 0.25f
    }

    /** True from the moment the rubbing counts until the finger has been gone for [PAUSE_SEC]. */
    var isPetting = false
        private set

    /** What is rubbed most at the moment. */
    var spot: MonkeySpot? = null
        private set

    /** How long it has been petted without a break. */
    var petSec = 0f
        private set

    /** True while the finger is on the monkey. */
    var isDown = false
        private set
    private var goneSec = 0f
    private var way = 0f
    private var neededWay = RUB_WAY
    private var rubSec = 0f
    private var stillSec = 0f
    private var lastX = Float.NaN
    private var lastY = Float.NaN
    private var under: MonkeySpot? = null
    private val share = mutableMapOf<MonkeySpot, Float>()
    private var taps = 0
    private var sinceTap = Float.MAX_VALUE

    fun onDown() {
        isDown = true
        stillSec = 0f
        lastX = Float.NaN
        lastY = Float.NaN
    }

    /** Whether a finger that is [way] away from where it came down may pick the monkey up. [oneDp] is in monkey heights. */
    fun picksUp(isOnBody: Boolean, way: Float, oneDp: Float): Boolean =
        !isOnBody && way > maxOf(if (isPetting) PICK_UP_WAY_PETTING else PICK_UP_WAY, PICK_UP_DP * oneDp)

    /** The finger moves above [spot], or a little beside the body, which counts as the part before. */
    fun onRub(x: Float, y: Float, touched: MonkeySpot?) {
        val spot = touched ?: under
        if (!isDown || spot == null) return
        if (!lastX.isNaN()) way += hypot(x - lastX, y - lastY)
        lastX = x
        lastY = y
        under = spot
        stillSec = 0f
    }

    /** The menu has opened under the finger. */
    fun onLongPress() {
        reset()
        isDown = true
        neededWay = RUB_WAY_MENU
    }

    /** The finger is lifted. If it soon comes back, the petting goes on. */
    fun onUp() {
        isDown = false
        goneSec = 0f
    }

    /** The petting ends at once, for example because the finger has picked the monkey up. */
    fun stop() = reset()

    /** Returns true if this was one tap too many. */
    fun onTap(): Boolean {
        taps = if (sinceTap < NEXT_TAP_SEC) taps + 1 else 1
        sinceTap = 0f
        if (taps < MANY_TAPS) return false
        taps = 0
        return true
    }

    /** One step of time. Returns true if a heart is due. */
    fun step(dt: Float): Boolean {
        sinceTap += dt
        val now = under ?: return false
        if (!isDown) {
            goneSec += dt
            if (goneSec >= PAUSE_SEC) reset()
            return false
        }
        stillSec += dt
        if (stillSec < STILL_SEC) rubSec += dt
        // back and forth over the whole head should not change the pose all the time
        val keep = exp(-dt / MEMORY_SEC)
        for (s in share.keys.toList()) share[s] = share.getValue(s) * keep
        share[now] = (share[now] ?: 0f) + 1f - keep
        // another part has to win clearly, because the head itself moves under the finger
        val best = share.maxBy { it.value }
        if (best.value > (share[spot] ?: 0f) + CLEARLY) spot = best.key
        if (!isPetting) {
            isPetting = rubSec >= RUB_SEC && way >= neededWay
            return false
        }
        val before = petSec
        petSec += dt
        return petSec >= HEARTS_AFTER_SEC &&
                (before < HEARTS_AFTER_SEC || (before / HEART_EVERY_SEC).toInt() != (petSec / HEART_EVERY_SEC).toInt())
    }

    private fun reset() {
        isDown = false
        isPetting = false
        spot = null
        under = null
        way = 0f
        neededWay = RUB_WAY
        rubSec = 0f
        petSec = 0f
        stillSec = 0f
        goneSec = 0f
        lastX = Float.NaN
        lastY = Float.NaN
        share.clear()
    }
}
