package com.example.virtualcompanion.service

import android.app.Service
import android.content.Intent
import android.os.IBinder
import android.provider.Settings
import android.util.Log
import android.view.TextureView
import android.view.WindowManager
import android.widget.Toast
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.example.virtualcompanion.renderer.FilamentRenderer

/**
 * Keeps the companion alive and puts its parts together:
 * [CompanionModel] says which character it is, [CompanionWindow] shows it, [CompanionPresence] knows when it may be
 * seen, [CompanionTouch] reads the fingers, [ScreenTimeKeeper] counts the time in the chosen apps, and
 * [CompanionCharacter] ([MonkeyCharacter] or [ClassicCharacter]) decides what it does.
 */
class CompanionService : Service() {

    companion object {
        private const val CLIP_BLEND_SEC = 0.25f

        /** The settings page follows this value by itself. */
        var isRunning: Boolean by mutableStateOf(false)
            private set
    }

    private var window: CompanionWindow? = null
    private var character: CompanionCharacter? = null
    private var touch: CompanionTouch? = null
    private var presence: CompanionPresence? = null
    private var goesSoftly = false
    private val screenTime by lazy { ScreenTimeKeeper(this) }
    private val sizeSettings by lazy { CompanionSettings(this) }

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
                if (ACTIVE_MODEL.isMonkey) MonkeyCharacter(newWindow, screenTime, ::hide) else ClassicCharacter(newWindow, ::hide)
            character = newCharacter

            newCharacter.prepare()
            touch = CompanionTouch(newWindow, size, newCharacter).also { it.attach() }
            sizeSettings.watchSize { touch?.applySize() }
            newWindow.add()
            val newPresence = CompanionPresence(this, CompanionSettings(this), screenTime, ::setVisible)
            presence = newPresence
            screenTime.start(onSwitch = newPresence::update, onReminder = ::remind)
            newPresence.start()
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

    /** Nothing is drawn while nobody can see it. */
    private fun setVisible(isVisible: Boolean, awayMs: Long?) {
        val window = window ?: return
        val character = character ?: return
        Log.d(LOG_TAG, if (isVisible) "Companion appears" else "Companion disappears")
        if (isVisible) {
            window.show()
            window.renderer.start()
            character.onShown(awayMs)
            // it had to wait, because an app was in full screen
            screenTime.reminder?.let { character.remind(it, presence?.isOnlyVisiting == true) }
        } else {
            touch?.release()
            character.onHidden()
            window.renderer.stop()
            window.hide(goesSoftly)
            screenTime.onHidden()
        }
    }

    /** In an app where it is not shown, it appears for this and goes away when everything is said. */
    private fun remind(reminder: Reminder?) {
        val presence = presence ?: return
        if (reminder == null) character?.remind(null, isVisiting = false)
        goesSoftly = reminder == null && presence.isOnlyVisiting
        presence.update()
        goesSoftly = false
        if (reminder != null) character?.remind(reminder, presence.isOnlyVisiting)
    }

    /** "Hide" in the menu. */
    private fun hide() {
        Toast.makeText(this, "Virtual Companion stopped", Toast.LENGTH_SHORT).show()
        stopSelf()
    }

    private fun removeCharacter() {
        sizeSettings.stopWatching()
        screenTime.stop()
        presence?.stop()
        presence = null
        touch = null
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
