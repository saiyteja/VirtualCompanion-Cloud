package com.example.virtualcompanion.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager

/** Tells how full the battery is and whether the phone is plugged in. Android tells this to every app, without a permission. */
class BatteryWatcher(private val context: Context, private val onReading: (BatteryReading) -> Unit) {
    private var isStarted = false

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) = read(intent)
    }

    /** Calls back at once with the values of now. */
    fun start() {
        if (isStarted) return
        isStarted = true
        // Android keeps the last message and hands it out here; no other app can send it
        context.registerReceiver(receiver, IntentFilter(Intent.ACTION_BATTERY_CHANGED))?.let(::read)
    }

    fun stop() {
        if (!isStarted) return
        isStarted = false
        context.unregisterReceiver(receiver)
    }

    private fun read(intent: Intent) {
        val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
        if (level < 0 || scale <= 0) return
        // some phones stop a little below 100 and only say that they are full
        val isFull = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1) == BatteryManager.BATTERY_STATUS_FULL
        onReading(
            BatteryReading(
                percent = if (isFull) 100 else (level * 100 / scale).coerceIn(0, 100),
                isPlugged = intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0
            )
        )
    }
}
