package com.example.virtualcompanion.service

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Handler
import android.os.Looper

/**
 * Tells [senses] how the phone is moved and whether headphones are connected. Android tells both to every app without a
 * permission. It does not tell Bluetooth headphones from a Bluetooth loudspeaker, so that counts too. Must only run while
 * the monkey can be seen.
 */
class PhoneWatcher(context: Context, private val senses: MonkeySenses) {
    private companion object {
        /** 25 times a second is enough to feel a shake. */
        const val EVERY_US = 40_000
        const val LONGEST_STEP_SEC = 0.2f

        val HEADPHONES = setOf(
            AudioDeviceInfo.TYPE_WIRED_HEADPHONES, AudioDeviceInfo.TYPE_WIRED_HEADSET, AudioDeviceInfo.TYPE_USB_HEADSET,
            AudioDeviceInfo.TYPE_BLUETOOTH_A2DP, AudioDeviceInfo.TYPE_BLE_HEADSET
        )
    }

    private val sensors = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    private val audio = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val handler = Handler(Looper.getMainLooper())
    private var isStarted = false
    private var lastNs = 0L

    private val motion = object : SensorEventListener {
        override fun onSensorChanged(event: SensorEvent) {
            val dt = if (lastNs == 0L) 0f else ((event.timestamp - lastNs) / 1e9f).coerceIn(0f, LONGEST_STEP_SEC)
            lastNs = event.timestamp
            senses.onMotion(event.values[0], event.values[1], event.values[2], dt)
        }

        override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
    }

    private val devices = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(added: Array<out AudioDeviceInfo>) = readDevices()
        override fun onAudioDevicesRemoved(removed: Array<out AudioDeviceInfo>) = readDevices()
    }

    fun start() {
        if (isStarted) return
        isStarted = true
        lastNs = 0L
        senses.forget()
        readDevices()
        audio.registerAudioDeviceCallback(devices, handler)
        // a phone without this sensor only does not feel the shaking
        sensors.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)?.let { sensors.registerListener(motion, it, EVERY_US, handler) }
    }

    fun stop() {
        if (!isStarted) return
        isStarted = false
        sensors.unregisterListener(motion)
        audio.unregisterAudioDeviceCallback(devices)
    }

    private fun readDevices() =
        senses.onHeadphones(audio.getDevices(AudioManager.GET_DEVICES_OUTPUTS).any { it.type in HEADPHONES })
}
