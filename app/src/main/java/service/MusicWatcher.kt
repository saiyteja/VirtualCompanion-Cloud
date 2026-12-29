package com.example.virtualcompanion.service

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.AudioPlaybackConfiguration
import android.os.Handler
import android.os.Looper

/**
 * Knows whether the phone plays music. Android tells every app that something plays and of what kind, but not which app
 * or which song, so this needs no permission and never uses the microphone. Some apps do not say whether they play music
 * or a video; that counts as music.
 */
internal class MusicWatcher(context: Context) {
    private val audio = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val callback = object : AudioManager.AudioPlaybackCallback() {
        override fun onPlaybackConfigChanged(configs: List<AudioPlaybackConfiguration>) {
            isPlaying = configs.any { isMusic(it.audioAttributes) }
        }
    }
    private var isWatching = false

    var isPlaying = false
        private set

    fun start() {
        if (isWatching) return
        isWatching = true
        audio.registerAudioPlaybackCallback(callback, Handler(Looper.getMainLooper()))
        isPlaying = audio.activePlaybackConfigurations.any { isMusic(it.audioAttributes) }
    }

    /** While nobody can see the monkey nothing is watched. */
    fun stop() {
        if (!isWatching) return
        isWatching = false
        audio.unregisterAudioPlaybackCallback(callback)
        isPlaying = false
    }

    private fun isMusic(what: AudioAttributes) = what.usage == AudioAttributes.USAGE_MEDIA &&
            what.contentType != AudioAttributes.CONTENT_TYPE_MOVIE &&
            what.contentType != AudioAttributes.CONTENT_TYPE_SPEECH
}
