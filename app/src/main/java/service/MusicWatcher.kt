package com.example.virtualcompanion.service

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.AudioPlaybackConfiguration
import android.os.Handler
import android.os.Looper
import android.os.SystemClock

/**
 * Knows whether the phone plays music. Android tells every app that something plays and of what kind, but not which app
 * or which song, so this needs no permission and never uses the microphone. Some apps do not say whether they play music
 * or a video; that counts as music.
 *
 * Some apps keep a player open although it has stopped, and with the media volume at zero nobody hears anything. So
 * something must also really be sounding.
 */
internal class MusicWatcher(context: Context) {
    private companion object {
        /** This is asked for every picture, but Android only that often. */
        const val CHECK_MS = 250L
    }

    private val audio = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val callback = object : AudioManager.AudioPlaybackCallback() {
        override fun onPlaybackConfigChanged(configs: List<AudioPlaybackConfiguration>) {
            hasPlayer = configs.any { isMusic(it.audioAttributes) }
        }
    }
    private var isWatching = false
    private var hasPlayer = false
    private var sounds = false
    private var checkedAt = 0L

    val isPlaying: Boolean
        get() {
            if (!hasPlayer) return false
            val now = SystemClock.uptimeMillis()
            if (now - checkedAt >= CHECK_MS) {
                checkedAt = now
                sounds = audio.isMusicActive && audio.getStreamVolume(AudioManager.STREAM_MUSIC) > 0
            }
            return sounds
        }

    fun start() {
        if (isWatching) return
        isWatching = true
        audio.registerAudioPlaybackCallback(callback, Handler(Looper.getMainLooper()))
        checkedAt = 0L
        hasPlayer = audio.activePlaybackConfigurations.any { isMusic(it.audioAttributes) }
    }

    /** While nobody can see the monkey nothing is watched. */
    fun stop() {
        if (!isWatching) return
        isWatching = false
        audio.unregisterAudioPlaybackCallback(callback)
        hasPlayer = false
    }

    private fun isMusic(what: AudioAttributes) = what.usage == AudioAttributes.USAGE_MEDIA &&
            what.contentType != AudioAttributes.CONTENT_TYPE_MOVIE &&
            what.contentType != AudioAttributes.CONTENT_TYPE_SPEECH
}
