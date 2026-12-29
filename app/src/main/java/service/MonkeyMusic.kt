package com.example.virtualcompanion.service

import com.example.virtualcompanion.service.MonkeyMovementController.Stage
import kotlin.random.Random

/** Turns "something is playing" into music that has begun, pauses or is over, so that short sounds change nothing. */
class MusicEar {
    private companion object {
        /** Music counts after this time, so a ringtone preview or a short clip does not start a dance. */
        const val START_SEC = 1.5f

        /** Shorter gaps, as between two songs of an album, are not even noticed. */
        const val GAP_SEC = 0.35f

        /** After this silence the music is over and the headphones go. */
        const val STOP_SEC = 3f
    }

    /** What the phone says right now, see [MusicWatcher]. */
    var isPlaying = false

    /** True from the start of the music until it was silent for [STOP_SEC]. */
    var isOn = false
        private set

    /** True while the music is on but silent at the moment. */
    val isPaused: Boolean
        get() = isOn && silentSec > GAP_SEC

    private var soundSec = 0f
    private var silentSec = 0f

    fun pass(sec: Float) {
        if (isPlaying) {
            soundSec += sec
            silentSec = 0f
            if (soundSec >= START_SEC) isOn = true
        } else {
            soundSec = 0f
            silentSec += sec
            if (silentSec >= STOP_SEC) isOn = false
        }
    }

    /** The monkey comes back into sight: whatever plays now counts at once, and what is silent now is over. */
    fun startAfresh() {
        isOn = isPlaying
        soundSec = if (isPlaying) START_SEC else 0f
        silentSec = 0f
    }
}

/** Puts the dance together. Every piece has eight beats and takes four seconds. */
internal class MonkeyDance(private val random: Random) {
    private val moves = listOf(Stage.MUSIC_ARMS, Stage.MUSIC_DISCO, Stage.MUSIC_HOP, Stage.MUSIC_TWIST)

    /** 48 or 52 seconds: it warms up, shows every move twice in a new order, turns around and ends with a pose. */
    fun pieces(): List<Stage> {
        val first = moves.shuffled(random)
        var second = moves.shuffled(random)
        if (second.first() == first.last()) second = second.reversed()
        val between = if (random.nextBoolean()) listOf(Stage.MUSIC_GROOVE) else emptyList()
        return listOf(Stage.MUSIC_GROOVE, Stage.MUSIC_STEP) + first + between + second +
                listOf(Stage.MUSIC_SPIN, Stage.MUSIC_END)
    }
}
