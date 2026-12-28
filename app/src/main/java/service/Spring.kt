package com.example.virtualcompanion.service

import kotlin.math.PI
import kotlin.math.abs

/** A value on a spring: [response] is the time it needs in seconds, [damping] 1 = no overshoot, smaller = livelier. */
class Spring(var value: Float, private val response: Float = 0.35f, private val damping: Float = 0.8f) {
    var target: Float = value
    var speed: Float = 0f

    val resting: Boolean
        get() = abs(target - value) < 0.002f && abs(speed) < 0.02f

    fun step(dt: Float): Float {
        val w = (2 * PI / response).toFloat()
        var left = dt.coerceIn(0f, 0.1f)
        while (left > 0f) {
            val h = minOf(left, 0.004f)
            speed += (w * w * (target - value) - 2f * damping * w * speed) * h
            value += speed * h
            left -= h
        }
        if (resting) { value = target; speed = 0f }
        return value
    }

    fun jumpTo(v: Float) { value = v; target = v; speed = 0f }
}
