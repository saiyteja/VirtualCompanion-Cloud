package com.example.virtualcompanion.service

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.sqrt

/** What has happened to the phone in the hand of the user, besides the battery. */
enum class PhoneEvent { HEADPHONES_IN, HEADPHONES_OUT, FACE_DOWN, FACE_UP }

/** How much the phone is being shaken right now. */
enum class Shake { NONE, LIGHT, HARD }

/**
 * Turns what the sensors say into something the monkey can answer to: the phone is shaken, it lies on its face, or
 * headphones were connected. Nothing of it is kept.
 */
class MonkeySenses {
    companion object {
        const val GRAVITY = 9.81f

        /** The pull of the earth is what remains of the movement over about this time. */
        private const val GRAVITY_SEC = 0.5f

        /** One jolt of a shake is at least this strong, in m/s². Walking stays well below it. */
        private const val JOLT = 8f
        private const val HARD_JOLT = 17f

        /** So many jolts to and fro, each within this time after the one before, are a shake. */
        private const val JOLTS = 3
        private const val JOLT_SEC = 0.45f

        /** It is a strong one with this many strong jolts, or if it simply goes on. */
        private const val HARD_JOLTS = 6
        private const val MANY_JOLTS = 14

        /** Flat on its face: the earth pulls out of the screen, and it lies more still than any hand can hold it. */
        private const val DOWN = -8.8f
        private const val STILL = 0.25f
        private const val STILL_SEC = 1.2f
        private const val TURNED_UP = -7f
        private const val UP_SEC = 0.35f

        /** A Bluetooth connection can come and go for a moment. */
        private const val SETTLE_SEC = 0.8f

        /** When the monkey has no time for so long, the headphones are no news any more. */
        private const val OLD_NEWS_SEC = 20f
    }

    /** The user wants it to react to the phone. */
    var isOn = true
        set(value) {
            field = value
            if (!value) forget()
        }

    private var felt = Shake.NONE
    private val gravity = FloatArray(3)
    private val jolt = FloatArray(3)
    private val rest = FloatArray(3)
    private var knowsGravity = false
    private var jolts = 0
    private var hardJolts = 0
    private var sinceJolt = 0f
    private var stillSec = 0f
    private var upSec = 0f
    private var isDown = false
    private var toldDown = false

    private var headphones: Boolean? = null
    private var reading: Boolean? = null
    private var settleSec = 0f
    private var news: PhoneEvent? = null
    private var newsSec = 0f

    // for testing
    private var pretendedShake = Shake.NONE
    private var shakesForSec = 0f
    private var downForSec = 0f

    val shake: Shake
        get() = if (!isOn) Shake.NONE else maxOf(felt, if (shakesForSec > 0f) pretendedShake else Shake.NONE)

    private val liesDown: Boolean
        get() = isDown || downForSec > 0f

    /** What the monkey should answer to now. It stays the same until [onTold], or until it is not true any more. */
    val event: PhoneEvent?
        get() = when {
            !isOn -> null
            liesDown && !toldDown -> PhoneEvent.FACE_DOWN
            !liesDown && toldDown -> PhoneEvent.FACE_UP
            else -> news
        }

    /** The monkey has answered to it, or does not want to. */
    fun onTold(event: PhoneEvent) {
        when (event) {
            PhoneEvent.FACE_DOWN -> toldDown = true
            PhoneEvent.FACE_UP -> toldDown = false
            PhoneEvent.HEADPHONES_IN, PhoneEvent.HEADPHONES_OUT -> news = null
        }
    }

    /** The monkey was not to be seen and nobody has watched the phone meanwhile. */
    fun forget() {
        felt = Shake.NONE
        knowsGravity = false
        jolts = 0
        hardJolts = 0
        stillSec = 0f
        isDown = false
        toldDown = false
        headphones = null
        reading = null
        news = null
        shakesForSec = 0f
        downForSec = 0f
    }

    /** The first answer after a while is no news. */
    fun onHeadphones(areIn: Boolean) {
        if (headphones == null) headphones = areIn
        if (reading != areIn) settleSec = 0f
        reading = areIn
    }

    /** What the sensor of acceleration says: [x] to the right, [y] to the top, [z] out of the screen, in m/s². */
    fun onMotion(x: Float, y: Float, z: Float, dt: Float) {
        if (dt <= 0f) return
        if (!knowsGravity) {
            knowsGravity = true
            set(gravity, x, y, z)
            set(rest, x, y, z)
        }
        val k = 1f - exp(-dt / GRAVITY_SEC)
        gravity[0] += (x - gravity[0]) * k
        gravity[1] += (y - gravity[1]) * k
        gravity[2] += (z - gravity[2]) * k
        feelJolts(x - gravity[0], y - gravity[1], z - gravity[2], dt)
        feelTable(x, y, z, dt)
    }

    private fun feelJolts(x: Float, y: Float, z: Float, dt: Float) {
        sinceJolt += dt
        if (sinceJolt > JOLT_SEC) {
            jolts = 0
            hardJolts = 0
            felt = Shake.NONE
        }
        val strength = sqrt(x * x + y * y + z * z)
        if (strength < JOLT) return
        // only a turn back counts, so one long push or a bump on the table is no shake
        if (jolts > 0 && x * jolt[0] + y * jolt[1] + z * jolt[2] >= 0f) return
        set(jolt, x, y, z)
        sinceJolt = 0f
        jolts++
        if (strength >= HARD_JOLT) hardJolts++
        if (jolts < JOLTS) return
        felt = if (hardJolts >= HARD_JOLTS || jolts >= MANY_JOLTS || felt == Shake.HARD) Shake.HARD else Shake.LIGHT
    }

    private fun feelTable(x: Float, y: Float, z: Float, dt: Float) {
        if (abs(x - rest[0]) > STILL || abs(y - rest[1]) > STILL || abs(z - rest[2]) > STILL) {
            set(rest, x, y, z)
            stillSec = 0f
        } else stillSec += dt
        if (!isDown) {
            isDown = z < DOWN && stillSec >= STILL_SEC
            upSec = 0f
            return
        }
        upSec = if (z > TURNED_UP) upSec + dt else 0f
        if (upSec >= UP_SEC) isDown = false
    }

    private fun set(to: FloatArray, x: Float, y: Float, z: Float) {
        to[0] = x
        to[1] = y
        to[2] = z
    }

    /** Must be called for every step of time in which the monkey can be seen. */
    fun step(dt: Float) {
        shakesForSec -= dt
        downForSec -= dt
        settleSec += dt
        newsSec += dt
        if (newsSec > OLD_NEWS_SEC) news = null
        val now = reading ?: return
        if (now == headphones || settleSec < SETTLE_SEC) return
        headphones = now
        // in and out again before the monkey had time for it: nothing has happened
        news = if (news != null) null else if (now) PhoneEvent.HEADPHONES_IN else PhoneEvent.HEADPHONES_OUT
        newsSec = 0f
    }

    /** For testing: this happens now. */
    fun pretend(test: PhoneTest) {
        when (test) {
            PhoneTest.HEADPHONES_IN -> news = PhoneEvent.HEADPHONES_IN
            PhoneTest.HEADPHONES_OUT -> news = PhoneEvent.HEADPHONES_OUT
            PhoneTest.SHAKE, PhoneTest.SHAKE_HARD -> {
                pretendedShake = if (test == PhoneTest.SHAKE) Shake.LIGHT else Shake.HARD
                shakesForSec = test.forSec
            }
            PhoneTest.FACE_DOWN -> {
                downForSec = test.forSec
                toldDown = false
            }
        }
        newsSec = 0f
    }
}

/** What the phone can pretend for testing, and for how long. */
enum class PhoneTest(val forSec: Float = 0f) {
    HEADPHONES_IN,
    HEADPHONES_OUT,
    SHAKE(1.5f),
    SHAKE_HARD(2f),
    FACE_DOWN(14f)
}
