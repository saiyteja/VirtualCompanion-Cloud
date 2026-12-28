package com.example.virtualcompanion.renderer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.cos
import kotlin.math.sin

class InertialPoseTest {
    private val dt = 1f / 60f

    private fun pose(x: Float, angle: Float, size: Float = 1f) =
        floatArrayOf(x, 0f, 0f, 0f, sin(angle / 2f), 0f, cos(angle / 2f), size, size, size)

    private fun angle(p: FloatArray) = 2f * acos(p[6].coerceIn(-1f, 1f))

    @Test
    fun changesWithoutAJumpKeepsTheSpeedAndArrives() {
        val soft = InertialPose(1)
        var x = 0f
        repeat(30) { i -> soft.apply(pose(i * 0.01f, 0f), dt); x = i * 0.01f }
        // the new clip stands still at 1 and is turned by a right angle
        soft.change(pose(1f, 1.5708f), pose(1f, 1.5708f), dt) { 0.4f }
        var last = x
        var step = 0.01f
        var turn = 0f
        repeat(60) {
            val p = pose(1f, 1.5708f)
            soft.apply(p, dt)
            assertTrue("speed changes from $step to ${p[0] - last}", abs(p[0] - last - step) < 0.04f)
            assertTrue(angle(p) - turn < 0.25f && angle(p) >= turn - 1e-3f)
            step = p[0] - last
            last = p[0]
            turn = angle(p)
        }
        assertEquals(1f, last, 1e-3f)
        assertEquals(1.5708f, turn, 2e-3f)
    }

    @Test
    fun canBeInterruptedAtAnyTime() {
        val soft = InertialPose(1)
        soft.apply(pose(0f, 0f), dt)
        soft.apply(pose(0f, 0f), dt)
        var last = 0f
        var target = 0f
        repeat(200) { i ->
            if (i % 7 == 0) {
                target = if (target == 0f) 1f else 0f
                soft.change(pose(target, target), pose(target, target), dt) { 0.3f }
            }
            val p = pose(target, target)
            soft.apply(p, dt)
            assertTrue(abs(p[0] - last) < 0.2f)
            last = p[0]
        }
    }

    @Test
    fun leavesOrSwitchesSingleBones() {
        val soft = InertialPose(2)
        soft.apply(pose(0f, 0f) + pose(0f, 0f), dt)
        val next = pose(1f, 0f) + pose(1f, 0f)
        soft.change(next, next, dt) { if (it == 0) 0f else 0.5f }
        val p = next.copyOf()
        soft.apply(p, dt)
        assertEquals(1f, p[0], 0f)
        assertTrue(p[InertialPose.STRIDE] < 0.1f)
        assertTrue(soft.isActive)
    }

    @Test
    fun matrixAndPoseAreTheSame() {
        val m = FloatArray(16)
        val back = FloatArray(InertialPose.STRIDE)
        for (a in listOf(0f, 0.5f, 2f, 3.1f, -3.1f)) for (axis in 0..2) for (s in listOf(1f, 1e-4f)) {
            val p = floatArrayOf(1f, 2f, 3f, 0f, 0f, 0f, cos(a / 2f), s, s * 2f, s * 3f)
            p[3 + axis] = sin(a / 2f)
            PoseMath.write(p, 0, m)
            PoseMath.read(m, back, 0)
            val sign = if (back.slice(3..6).zip(p.slice(3..6)).sumOf { (it.first * it.second).toDouble() } < 0) -1f else 1f
            for (k in 0..9) assertEquals(p[k], if (k in 3..6) back[k] * sign else back[k], 1e-3f * maxOf(1f, p[k]))
        }
    }
}
