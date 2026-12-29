package com.example.virtualcompanion.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter

/** Tells when the screen goes off and on again, so that nothing is drawn while nobody can see it. */
internal class ScreenOnOff(private val context: Context, private val onChange: (isOn: Boolean) -> Unit) {

    private var receiver: BroadcastReceiver? = null

    fun start() {
        if (receiver != null) return
        val new = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) =
                onChange(intent.action != Intent.ACTION_SCREEN_OFF)
        }
        // both are system messages that no other app can send
        context.registerReceiver(
            new, IntentFilter(Intent.ACTION_SCREEN_OFF).apply { addAction(Intent.ACTION_SCREEN_ON) }
        )
        receiver = new
    }

    fun stop() {
        receiver?.let { context.unregisterReceiver(it) }
        receiver = null
    }
}
