package com.example.virtualcompanion.service

import android.app.AppOpsManager
import android.app.KeyguardManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock

/**
 * Decides when the companion may be seen: only while the screen is on and the phone is unlocked, and only on the home
 * screen if the user wants it so; then it still comes for a moment when it has something to say about the screen time. It is
 * never there while an app uses the whole screen or a phone is held sideways.
 * While the phone is locked nothing is drawn and nothing is watched but the unlocking.
 */
internal class CompanionPresence(
    private val context: Context,
    private val settings: CompanionSettings,
    private val screenTime: ScreenTimeKeeper,
    /** [awayMs] is set at the first sight after an unlock: how long the phone was locked. */
    private val onChange: (isVisible: Boolean, awayMs: Long?) -> Unit
) {
    companion object {
        private const val LOCK_CHECK_MS = 800L

        /** [isHome] is null while it is not known which app is in front. */
        fun maySee(
            isUnlocked: Boolean, place: CompanionPlace, isHome: Boolean?, isReminding: Boolean = false, isFullScreen: Boolean = false
        ): Boolean = isUnlocked && !isFullScreen && (place == CompanionPlace.EVERYWHERE || isHome == true || isReminding)
    }

    private val keyguard = context.getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager
    private val power = context.getSystemService(Context.POWER_SERVICE) as PowerManager
    private val ops = context.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
    private val handler = Handler(Looper.getMainLooper())

    private var isUnlocked = false
    private val away = AwayTime()
    private var isHome: Boolean? = null
    private var isVisible = false
    private var homePackages = emptySet<String>()

    private val frontApp = FrontAppWatcher(context, screenTime.log) {
        // the settings page of this app counts as home screen, so that the user sees the companion there
        isHome = screenTime.log.front?.let { it in homePackages }
        screenTime.look(isHome == true, isFullScreen)
        update()
    }

    private val screen = FullScreenWatcher(context, ::update)

    /** Some home screens hide the status bar themselves. */
    private val isFullScreen: Boolean
        get() = screen.isSideways || screen.isBarHidden && isHome != true

    /** It is only there to say something, and goes again afterwards. */
    var isOnlyVisiting = false
        private set

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            handler.removeCallbacks(lockCheck)
            if (intent.action == Intent.ACTION_SCREEN_OFF) away.onScreenOff(SystemClock.elapsedRealtime())
            when (intent.action) {
                Intent.ACTION_SCREEN_OFF -> isUnlocked = false
                Intent.ACTION_USER_PRESENT -> isUnlocked = true
                Intent.ACTION_SCREEN_ON -> {
                    // without a lock, or shortly after switching off, there is nothing to unlock
                    isUnlocked = !keyguard.isKeyguardLocked
                    // some phones only lock a moment after the screen came on
                    handler.postDelayed(lockCheck, LOCK_CHECK_MS)
                }
            }
            update()
        }
    }
    private val lockCheck = Runnable {
        isUnlocked = !keyguard.isKeyguardLocked
        update()
    }

    // told by Android on another thread
    private val accessListener = AppOpsManager.OnOpChangedListener { _, _ -> handler.post(::update) }

    /** Calls back at once if the companion may be seen now. */
    fun start() {
        // all three are system messages that no other app can send
        context.registerReceiver(receiver, IntentFilter(Intent.ACTION_SCREEN_OFF).apply {
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_USER_PRESENT)
        })
        settings.watchPlace(::update)
        ops.startWatchingMode(AppOpsManager.OPSTR_GET_USAGE_STATS, context.packageName, accessListener)
        isUnlocked = power.isInteractive && !keyguard.isKeyguardLocked
        val lockedAt = settings.lockedAt
        if (lockedAt > 0L) {
            away.restore(SystemClock.elapsedRealtime() - (System.currentTimeMillis() - lockedAt).coerceAtLeast(0L))
        }
        update()
    }

    fun stop() {
        context.unregisterReceiver(receiver)
        settings.stopWatching()
        ops.stopWatchingMode(accessListener)
        frontApp.stop()
        screen.stop()
        handler.removeCallbacksAndMessages(null)
        // switched off by the user: then there is nobody to greet
        settings.lockedAt = 0L
    }

    private fun rememberLock(now: Long) {
        val isSaved = settings.lockedAt > 0L
        val offAt = away.offAt
        if (isUnlocked && isSaved) settings.lockedAt = 0L
        else if (!isUnlocked && !isSaved && offAt != null) settings.lockedAt = System.currentTimeMillis() - (now - offAt)
    }

    fun update() {
        // without the permission the home screen cannot be recognised; the settings page explains that
        val isAllowed = UsageAccess.isAllowed(context)
        val place = if (isAllowed) settings.place else CompanionPlace.EVERYWHERE
        val waitsForHome = place == CompanionPlace.HOME_SCREEN
        if (isUnlocked && isAllowed && (waitsForHome || screenTime.isOn)) {
            if (isHome == null) homePackages = findHomePackages(context) + context.packageName
            frontApp.start(isQuick = waitsForHome, countsTime = screenTime.isOn)
        } else {
            frontApp.stop()
            isHome = null
        }
        if (isUnlocked) screen.start() else screen.stop()
        val now = SystemClock.elapsedRealtime()
        if (isUnlocked) away.onUnlocked(now)?.let(screenTime::onUnlocked)
        else {
            away.onLocked()
            screenTime.onLocked()
        }
        rememberLock(now)
        val visible = maySee(isUnlocked, place, isHome, screenTime.isReminding, isFullScreen)
        isOnlyVisiting = visible && !maySee(isUnlocked, place, isHome)
        if (visible == isVisible) return
        isVisible = visible
        // the hello after an unlock waits for the home screen
        onChange(visible, if (visible && !isOnlyVisiting) away.take() else null)
    }
}
