package com.example.virtualcompanion.service

import android.app.Service
import android.content.Intent
import android.os.IBinder
import android.provider.Settings
import android.util.Log
import android.view.TextureView
import android.view.WindowManager
import android.widget.Toast
import com.example.virtualcompanion.renderer.FilamentRenderer

/**
 * Keeps the companion alive and puts its parts together:
 * [CompanionModel] says which character it is, [CompanionWindow] shows it, [CompanionTouch] reads the fingers and
 * [CompanionCharacter] ([MonkeyCharacter] or [ClassicCharacter]) decides what it does.
 */
class CompanionService : Service() {

    companion object {
        private const val CLIP_BLEND_SEC = 0.25f

        var isRunning: Boolean = false
            private set
    }

    private var window: CompanionWindow? = null
    private var character: CompanionCharacter? = null

    override fun onCreate() {
        super.onCreate()
        isRunning = true
        Log.d(LOG_TAG, "CompanionService created (model=${ACTIVE_MODEL.file})")
        CompanionNotification.createChannel(this)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        isRunning = true
        startForeground(CompanionNotification.ID, CompanionNotification.build(this))
        if (window == null) showCharacter()
        return START_STICKY
    }

    private fun showCharacter() {
        if (!Settings.canDrawOverlays(this)) {
            Log.w(LOG_TAG, "Overlay permission not granted. Cannot show floating character.")
            return
        }

        try {
            val size = CompanionSize(this)
            val newWindow = createWindow(ACTIVE_MODEL, size)
            window = newWindow
            val newCharacter =
                if (ACTIVE_MODEL.isMonkey) MonkeyCharacter(newWindow, ::hide) else ClassicCharacter(newWindow, ::hide)
            character = newCharacter

            newCharacter.prepare()
            CompanionTouch(newWindow, size, newCharacter).attach()
            newWindow.show()
            newWindow.renderer.start()
            newCharacter.start()
        } catch (e: Exception) {
            Log.e(LOG_TAG, "Failed to create floating character overlay", e)
            removeCharacter()
        }
    }

    private fun createWindow(model: CompanionModel, size: CompanionSize): CompanionWindow {
        val view = TextureView(this)
        val renderer = FilamentRenderer(
            context = this,
            textureView = view,
            modelFileName = model.file,
            defaultAnimationName = model.defaultClip,
            normalViewportHeightRatio = CompanionSize.HEIGHT_RATIO,
            keepMouthClosedByDefault = model.hasV12Face && !model.hasMovementClips,
            clipBlendSec = if (model.hasMovementClips || model.isMonkey) CLIP_BLEND_SEC else 0f,
            jointBlend = if (model.isMonkey) MonkeyCompanion::jointBlend else null
        )
        val wm = getSystemService(WINDOW_SERVICE) as WindowManager
        return CompanionWindow(this, wm, model, view, CompanionWindow.createParams(size), renderer)
    }

    /** "Hide" in the menu. */
    private fun hide() {
        Toast.makeText(this, "Virtual Companion stopped", Toast.LENGTH_SHORT).show()
        stopSelf()
    }

    private fun removeCharacter() {
        character?.stop()
        character = null
        window?.let {
            it.renderer.destroy()
            try {
                it.remove()
            } catch (e: Exception) {
                Log.e(LOG_TAG, "Failed to remove overlay view", e)
            }
        }
        window = null
    }

    override fun onDestroy() {
        isRunning = false
        removeCharacter()
        stopForeground(STOP_FOREGROUND_REMOVE)
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
