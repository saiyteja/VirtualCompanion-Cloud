package com.example.virtualcompanion.service

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.SoundPool

/** Sounds of the blue monkey: file in assets/monkey_sounds and volume. */
enum class MonkeySound(val file: String, val volume: Float) {
    STEP("step", 0.18f),
    GRAB("grab", 0.10f),
    JUMP("jump", 0.22f),
    GIGGLE("giggle", 0.25f),
    BONK("bonk", 0.45f),
    WHISTLE("whistle", 0.20f),
    THUD("thud", 0.70f),
    LAND("land", 0.35f),
    HELLO("hello", 0.22f),
    TAP("tap", 0.25f),
    POP("pop", 0.35f),
    MUNCH("munch", 0.40f),
    CHEW("chew", 0.22f),
    YUM("yum", 0.28f),
    WHOOSH("whoosh", 0.25f),
    TADA("tada", 0.32f),
    YAWN("yawn", 0.25f),
    SNORE("snore", 0.12f),
    SCRATCH("scratch", 0.10f),
    STRETCH("stretch", 0.18f),
    PURR("purr", 0.30f),
    LAUGH("laugh", 0.22f),
    HUFF("huff", 0.28f),
    POWER("power", 0.26f),
    SIGH("sigh", 0.24f),
    BOUNCE("bounce", 0.30f),
    BLOW("blow", 0.20f),
    BLIP("blip", 0.24f),
    BURST("burst", 0.45f)
}

/**
 * Plays the sounds. Stays quiet when the user has switched them off on the settings page, while the phone is on silent or
 * vibrate, and while music or a video plays.
 */
class MonkeySounds(context: Context) {
    private val settings = CompanionSettings(context)
    private val audio = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val pool = SoundPool.Builder()
        .setMaxStreams(4)
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
        )
        .build()
    private val ids = MonkeySound.entries.associateWith { sound ->
        context.assets.openFd("monkey_sounds/${sound.file}.ogg").use { pool.load(it, 1) }
    }

    fun play(sound: MonkeySound) {
        if (!settings.sounds) return
        if (audio.ringerMode != AudioManager.RINGER_MODE_NORMAL || audio.isMusicActive) return
        ids[sound]?.let { pool.play(it, sound.volume, sound.volume, 1, 0, 1f) }
    }

    fun release() = pool.release()
}
