package com.example.virtualcompanion.renderer

import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.exp
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Smooth changes between clips. At a change nothing is faded: the new clip plays at once, and the difference to the pose
 * that was on the screen (with its speed) is added on top and runs out softly. So a change never jumps, never stops a
 * movement dead, and can itself be interrupted at any time.
 *
 * A pose holds [STRIDE] numbers per bone: place x y z, turn as quaternion x y z w, size x y z.
 */
class InertialPose(private val bones: Int) {
    companion object {
        const val STRIDE = 10
        private const val MAX_SPEED = 12f

        /** After the blend time about 5 % of the difference is left. */
        private const val SETTLE = 4.7f
    }

    private val shown = FloatArray(bones * STRIDE)
    private val shownBefore = FloatArray(bones * STRIDE)
    private var shownDt = 0f
    private var frames = 0

    // difference and its speed: place 3, turn as axis times angle 3, size 3
    private val off = FloatArray(bones * 9)
    private val speed = FloatArray(bones * 9)
    private val rate = FloatArray(bones)
    private var active = false

    /** True while something of the last change is still left, and in the frame in which it ends. */
    var isActive = false
        private set
    private val a = FloatArray(3)
    private val q = FloatArray(4)

    /**
     * Starts a change. [now] is the first pose of the new clip and [soon] the pose [dt] seconds later.
     * [blendSec] gives the length of the change for each bone; 0 changes at once, below 0 leaves the bone alone.
     */
    fun change(now: FloatArray, soon: FloatArray, dt: Float, blendSec: (Int) -> Float) {
        if (frames == 0) return
        for (b in 0 until bones) {
            val p = b * STRIDE
            val o = b * 9
            val sec = blendSec(b)
            if (sec < 0f) continue
            if (sec <= 0f) {
                off.fill(0f, o, o + 9)
                speed.fill(0f, o, o + 9)
                rate[b] = 0f
                continue
            }
            rate[b] = SETTLE / sec
            for (k in 0..2) {
                difference(o + k, shown[p + k] - now[p + k], moved(p + k), (soon[p + k] - now[p + k]) / dt)
                difference(o + 6 + k, shown[p + 7 + k] - now[p + 7 + k], moved(p + 7 + k), (soon[p + 7 + k] - now[p + 7 + k]) / dt)
            }
            turnBetween(now, shown, p)
            off[o + 3] = a[0]; off[o + 4] = a[1]; off[o + 5] = a[2]
            if (frames > 1 && shownDt > 0f) turnBetween(shownBefore, shown, p) else a.fill(0f)
            val s = if (shownDt > 0f) 1f / shownDt else 0f
            speed[o + 3] = a[0] * s; speed[o + 4] = a[1] * s; speed[o + 5] = a[2] * s
            turnBetween(now, soon, p)
            for (k in 0..2) speed[o + 3 + k] = (speed[o + 3 + k] - a[k] / dt).coerceIn(-MAX_SPEED, MAX_SPEED)
        }
        active = true
    }

    private fun moved(i: Int) = if (frames > 1 && shownDt > 0f) (shown[i] - shownBefore[i]) / shownDt else 0f

    private fun difference(i: Int, d: Float, speedBefore: Float, speedNew: Float) {
        off[i] = d
        speed[i] = (speedBefore - speedNew).coerceIn(-MAX_SPEED, MAX_SPEED)
    }

    /** Adds what is left of the last change to [pose] and remembers the result as the pose on the screen. */
    fun apply(pose: FloatArray, dt: Float) {
        isActive = active
        if (active) {
            var left = 0f
            for (b in 0 until bones) {
                val w = rate[b]
                if (w <= 0f) continue
                val p = b * STRIDE
                val o = b * 9
                val e = exp(-w * dt)
                for (k in o until o + 9) {
                    val c = speed[k] + w * off[k]
                    val next = (off[k] + c * dt) * e
                    speed[k] = c * e - w * next
                    off[k] = next
                    left = maxOf(left, abs(next), abs(speed[k]) * 0.02f)
                }
                for (k in 0..2) {
                    pose[p + k] += off[o + k]
                    pose[p + 7 + k] += off[o + 6 + k]
                }
                turnBy(pose, p + 3, off[o + 3], off[o + 4], off[o + 5])
            }
            if (left < 1e-4f) active = false
        }
        System.arraycopy(shown, 0, shownBefore, 0, shown.size)
        System.arraycopy(pose, 0, shown, 0, shown.size)
        shownDt = dt
        frames++
    }

    /** a = axis times angle that turns the quaternion of [from] into that of [to], the short way round. */
    private fun turnBetween(from: FloatArray, to: FloatArray, p: Int) {
        val i = p + 3
        // to * conjugate(from)
        multiply(to[i], to[i + 1], to[i + 2], to[i + 3], -from[i], -from[i + 1], -from[i + 2], from[i + 3])
        if (q[3] < 0f) for (k in 0..3) q[k] = -q[k]
        val n = sqrt(q[0] * q[0] + q[1] * q[1] + q[2] * q[2])
        val f = if (n < 1e-6f) 2f else 2f * acos(min(1f, q[3])) / n
        for (k in 0..2) a[k] = q[k] * f
    }

    private fun turnBy(pose: FloatArray, i: Int, x: Float, y: Float, z: Float) {
        val angle = sqrt(x * x + y * y + z * z)
        if (angle < 1e-7f) return
        val s = sin(angle / 2f) / angle
        val w = kotlin.math.cos(angle / 2f)
        multiply(x * s, y * s, z * s, w, pose[i], pose[i + 1], pose[i + 2], pose[i + 3])
        for (k in 0..3) pose[i + k] = q[k]
    }

    private fun multiply(ax: Float, ay: Float, az: Float, aw: Float, bx: Float, by: Float, bz: Float, bw: Float) {
        q[0] = aw * bx + ax * bw + ay * bz - az * by
        q[1] = aw * by - ax * bz + ay * bw + az * bx
        q[2] = aw * bz + ax * by - ay * bx + az * bw
        q[3] = aw * bw - ax * bx - ay * by - az * bz
    }
}

/** Takes a column-major matrix apart into place, turn and size, and puts it together again. */
object PoseMath {
    fun read(m: FloatArray, pose: FloatArray, p: Int) {
        pose[p] = m[12]; pose[p + 1] = m[13]; pose[p + 2] = m[14]
        val sx = length(m, 0); val sy = length(m, 4); val sz = length(m, 8)
        pose[p + 7] = sx; pose[p + 8] = sy; pose[p + 9] = sz
        val ix = 1f / maxOf(sx, 1e-9f); val iy = 1f / maxOf(sy, 1e-9f); val iz = 1f / maxOf(sz, 1e-9f)
        val r00 = m[0] * ix; val r10 = m[1] * ix; val r20 = m[2] * ix
        val r01 = m[4] * iy; val r11 = m[5] * iy; val r21 = m[6] * iy
        val r02 = m[8] * iz; val r12 = m[9] * iz; val r22 = m[10] * iz
        val trace = r00 + r11 + r22
        val x: Float; val y: Float; val z: Float; val w: Float
        if (trace > 0f) {
            val s = sqrt(trace + 1f) * 2f
            w = s / 4f; x = (r21 - r12) / s; y = (r02 - r20) / s; z = (r10 - r01) / s
        } else if (r00 > r11 && r00 > r22) {
            val s = sqrt(1f + r00 - r11 - r22) * 2f
            w = (r21 - r12) / s; x = s / 4f; y = (r01 + r10) / s; z = (r02 + r20) / s
        } else if (r11 > r22) {
            val s = sqrt(1f + r11 - r00 - r22) * 2f
            w = (r02 - r20) / s; x = (r01 + r10) / s; y = s / 4f; z = (r12 + r21) / s
        } else {
            val s = sqrt(1f + r22 - r00 - r11) * 2f
            w = (r10 - r01) / s; x = (r02 + r20) / s; y = (r12 + r21) / s; z = s / 4f
        }
        pose[p + 3] = x; pose[p + 4] = y; pose[p + 5] = z; pose[p + 6] = w
    }

    fun write(pose: FloatArray, p: Int, m: FloatArray) {
        val x = pose[p + 3]; val y = pose[p + 4]; val z = pose[p + 5]; val w = pose[p + 6]
        val sx = pose[p + 7]; val sy = pose[p + 8]; val sz = pose[p + 9]
        m[0] = (1 - 2 * (y * y + z * z)) * sx; m[1] = 2 * (x * y + z * w) * sx; m[2] = 2 * (x * z - y * w) * sx; m[3] = 0f
        m[4] = 2 * (x * y - z * w) * sy; m[5] = (1 - 2 * (x * x + z * z)) * sy; m[6] = 2 * (y * z + x * w) * sy; m[7] = 0f
        m[8] = 2 * (x * z + y * w) * sz; m[9] = 2 * (y * z - x * w) * sz; m[10] = (1 - 2 * (x * x + y * y)) * sz; m[11] = 0f
        m[12] = pose[p]; m[13] = pose[p + 1]; m[14] = pose[p + 2]; m[15] = 1f
    }

    private fun length(m: FloatArray, i: Int) = sqrt(m[i] * m[i] + m[i + 1] * m[i + 1] + m[i + 2] * m[i + 2])
}
