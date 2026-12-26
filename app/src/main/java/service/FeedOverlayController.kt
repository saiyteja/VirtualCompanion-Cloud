package com.example.virtualcompanion.service

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.AnimatorSet
import android.animation.ObjectAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.DisplayMetrics
import android.util.Log
import android.view.Gravity
import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.View
import android.view.WindowInsets
import android.view.WindowManager
import android.view.animation.DecelerateInterpolator
import android.widget.LinearLayout
import android.widget.TextView
import kotlin.math.hypot

data class FoodItem(
    val name: String,
    val emoji: String
)

class FeedOverlayController(
    private val context: Context,
    private val windowManager: WindowManager,
    private val mainHandler: Handler = Handler(Looper.getMainLooper()),
    private val getCharacterParams: () -> WindowManager.LayoutParams?,
    private val onFoodDragMoved: (foodCenterX: Float) -> Unit,
    private val onFoodEaten: (FoodItem) -> Unit,
    private val onTrayClosedWithoutEating: () -> Unit
) {
    companion object {
        private const val TAG = "FeedOverlayController"

        // Configurable collision box ratios relative to the Corgi's WindowManager overlay
        const val HITBOX_LEFT_RATIO = 0.15f
        const val HITBOX_RIGHT_RATIO = 0.85f
        const val HITBOX_TOP_RATIO = 0.15f
        const val HITBOX_BOTTOM_RATIO = 0.82f

        private const val THROW_TICK_MS = 16L
        private const val MAX_FLIGHT_TIME_MS = 2200L
        private const val MAX_VELOCITY_PX_PER_SEC = 1800f
        private const val GRAVITY_PX_PER_SEC2 = 1400f
        private const val SPIN_DEG_PER_SEC = 360f

        private val FOOD_ITEMS = listOf(
            FoodItem("Bone", "🦴"),
            FoodItem("Meat", "🥩"),
            FoodItem("Biscuit", "🍪"),
            FoodItem("Fish", "🐟")
        )
    }

    private var trayView: View? = null
    private var trayOpenedAtMs = 0L

    // Single active food item state
    private var activeFoodView: TextView? = null
    private var activeFoodParams: WindowManager.LayoutParams? = null
    private var activeFoodAnimator: AnimatorSet? = null
    private var activeTraySlot: View? = null
    private var velocityTracker: VelocityTracker? = null
    private var throwRunnable: Runnable? = null

    private var touchDownRawX = 0f
    private var touchDownRawY = 0f

    fun isTrayShowing(): Boolean = trayView != null

    @SuppressLint("ClickableViewAccessibility")
    fun showTray() {
        dismissAll()

        val charParams = getCharacterParams() ?: return
        val density = context.resources.displayMetrics.density

        val trayLayout = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            val padH = (12 * density).toInt()
            val padV = (8 * density).toInt()
            setPadding(padH, padV, padH, padV)
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#F01E1E24"))
                cornerRadius = 24 * density
                setStroke((1 * density).toInt(), Color.parseColor("#33FFFFFF"))
            }
            elevation = 12 * density
        }

        FOOD_ITEMS.forEach { food ->
            val slotView = TextView(context).apply {
                text = food.emoji
                textSize = 26f
                gravity = Gravity.CENTER
                val sizePx = (48 * density).toInt()
                layoutParams = LinearLayout.LayoutParams(sizePx, sizePx).apply {
                    marginEnd = (6 * density).toInt()
                }
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(Color.parseColor("#26FFFFFF"))
                }
            }

            slotView.setOnTouchListener { view, event ->
                handleFoodTouch(food, view, event)
            }

            trayLayout.addView(slotView)
        }

        // Close button inside tray
        val closeView = TextView(context).apply {
            text = "✕"
            textSize = 18f
            setTextColor(Color.parseColor("#CCCCCC"))
            gravity = Gravity.CENTER
            val sizePx = (36 * density).toInt()
            layoutParams = LinearLayout.LayoutParams(sizePx, sizePx).apply {
                marginStart = (4 * density).toInt()
            }
            setOnClickListener {
                dismissAll()
                onTrayClosedWithoutEating()
            }
        }
        trayLayout.addView(closeView)

        trayLayout.measure(
            View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED),
            View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
        )
        val trayWidth = trayLayout.measuredWidth
        val trayHeight = trayLayout.measuredHeight

        val (screenWidth, screenHeight, topInset, bottomInset) = getScreenDimensions()

        val desiredX = charParams.x + (charParams.width - trayWidth) / 2
        val trayX = desiredX.coerceIn(
            (8 * density).toInt(),
            (screenWidth - trayWidth - (8 * density).toInt()).coerceAtLeast(0)
        )

        val spaceAbove = charParams.y - topInset
        val desiredY = if (spaceAbove >= trayHeight + (12 * density).toInt()) {
            charParams.y - trayHeight - (12 * density).toInt()
        } else {
            charParams.y + charParams.height + (12 * density).toInt()
        }
        val trayY = desiredY.coerceIn(
            topInset + (8 * density).toInt(),
            (screenHeight - bottomInset - trayHeight - (8 * density).toInt()).coerceAtLeast(topInset)
        )

        val trayParams = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = trayX
            y = trayY
        }

        trayLayout.setOnTouchListener { _, event ->
            if (event.action == MotionEvent.ACTION_OUTSIDE && activeFoodView == null) {
                if (SystemClock.elapsedRealtime() - trayOpenedAtMs > 250L) {
                    dismissAll()
                    onTrayClosedWithoutEating()
                }
                true
            } else {
                false
            }
        }

        try {
            windowManager.addView(trayLayout, trayParams)
            trayView = trayLayout
            trayOpenedAtMs = SystemClock.elapsedRealtime()
        } catch (e: Exception) {
            Log.e(TAG, "Failed to show feeding tray", e)
        }
    }

    private fun handleFoodTouch(food: FoodItem, slotView: View, event: MotionEvent): Boolean {
        val density = context.resources.displayMetrics.density
        val halfFoodPx = (24 * density).toInt()

        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                // Only one active food item at a time
                if (activeFoodView != null) return true

                slotView.alpha = 0.35f
                activeTraySlot = slotView
                touchDownRawX = event.rawX
                touchDownRawY = event.rawY

                velocityTracker?.recycle()
                velocityTracker = VelocityTracker.obtain().apply {
                    addMovement(event)
                }

                val foodView = TextView(context).apply {
                    text = food.emoji
                    textSize = 38f
                    gravity = Gravity.CENTER
                    setShadowLayer(4f * density, 0f, 2f * density, Color.parseColor("#88000000"))
                }

                val foodParams = WindowManager.LayoutParams(
                    WindowManager.LayoutParams.WRAP_CONTENT,
                    WindowManager.LayoutParams.WRAP_CONTENT,
                    WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                            WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                    PixelFormat.TRANSLUCENT
                ).apply {
                    gravity = Gravity.TOP or Gravity.START
                    x = event.rawX.toInt() - halfFoodPx
                    y = event.rawY.toInt() - halfFoodPx
                }

                try {
                    windowManager.addView(foodView, foodParams)
                    activeFoodView = foodView
                    activeFoodParams = foodParams
                    onFoodDragMoved(event.rawX)
                } catch (e: Exception) {
                    Log.e(TAG, "Failed to spawn draggable food view", e)
                    cleanupActiveFood(restoreSlot = true)
                }
                return true
            }

            MotionEvent.ACTION_MOVE -> {
                val foodView = activeFoodView ?: return true
                val foodParams = activeFoodParams ?: return true

                velocityTracker?.addMovement(event)
                foodParams.x = event.rawX.toInt() - halfFoodPx
                foodParams.y = event.rawY.toInt() - halfFoodPx

                try {
                    windowManager.updateViewLayout(foodView, foodParams)
                    onFoodDragMoved(event.rawX)
                } catch (e: Exception) {
                    Log.e(TAG, "Failed to move food view", e)
                }
                return true
            }

            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                val foodView = activeFoodView ?: return true
                val foodParams = activeFoodParams ?: return true

                val vt = velocityTracker
                var vx = 0f
                var vy = 0f
                if (vt != null) {
                    vt.addMovement(event)
                    vt.computeCurrentVelocity(1000, MAX_VELOCITY_PX_PER_SEC)
                    vx = vt.xVelocity
                    vy = vt.yVelocity
                    vt.recycle()
                }
                velocityTracker = null

                val movedDistance = hypot(
                    (event.rawX - touchDownRawX).toDouble(),
                    (event.rawY - touchDownRawY).toDouble()
                )
                val wasQuickTap = movedDistance < (18f * density)

                when {
                    wasQuickTap -> startArcTossToMouth(food, foodView, foodParams, halfFoodPx)
                    isOverCharacter(foodParams, halfFoodPx) -> onFoodHitCharacter(food, foodView)
                    else -> startThrowPhysics(food, foodView, foodParams, halfFoodPx, vx, vy)
                }
                return true
            }
        }
        return false
    }

    private fun startThrowPhysics(
        food: FoodItem,
        foodView: TextView,
        foodParams: WindowManager.LayoutParams,
        halfFoodPx: Int,
        initialVx: Float,
        initialVy: Float
    ) {
        val (screenWidth, screenHeight, _, _) = getScreenDimensions()
        val marginPx = (80 * context.resources.displayMetrics.density).toInt()
        val startTimeMs = SystemClock.elapsedRealtime()
        var lastTickMs = startTimeMs

        var posX = foodParams.x.toFloat()
        var posY = foodParams.y.toFloat()
        val vx = initialVx
        var vy = initialVy
        val spinDir = if (vx >= 0f) 1f else -1f

        val runnable = object : Runnable {
            override fun run() {
                if (activeFoodView !== foodView) return

                val now = SystemClock.elapsedRealtime()
                val dtSec = ((now - lastTickMs) / 1000f).coerceIn(0f, 0.05f)
                val elapsedMs = now - startTimeMs
                lastTickMs = now

                posX += vx * dtSec
                posY += vy * dtSec
                vy += GRAVITY_PX_PER_SEC2 * dtSec

                foodParams.x = posX.toInt()
                foodParams.y = posY.toInt()
                foodView.rotation = (foodView.rotation + spinDir * SPIN_DEG_PER_SEC * dtSec) % 360f

                try {
                    windowManager.updateViewLayout(foodView, foodParams)
                } catch (_: Exception) {
                    cleanupActiveFood(restoreSlot = true)
                    return
                }

                if (isOverCharacter(foodParams, halfFoodPx)) {
                    throwRunnable = null
                    onFoodHitCharacter(food, foodView)
                    return
                }

                val outOfBounds = posX < -marginPx ||
                        posX > screenWidth + marginPx ||
                        posY > screenHeight + marginPx

                if (outOfBounds || elapsedMs >= MAX_FLIGHT_TIME_MS) {
                    throwRunnable = null
                    fadeOutMissedFood(foodView)
                    return
                }

                mainHandler.postDelayed(this, THROW_TICK_MS)
            }
        }

        throwRunnable = runnable
        mainHandler.post(runnable)
    }

    private fun startArcTossToMouth(
        food: FoodItem,
        foodView: TextView,
        foodParams: WindowManager.LayoutParams,
        halfFoodPx: Int
    ) {
        val charParams = getCharacterParams() ?: run {
            cleanupActiveFood(restoreSlot = true)
            return
        }

        val startX = foodParams.x.toFloat()
        val startY = foodParams.y.toFloat()

        // Target near the Corgi's mouth area
        val targetX = charParams.x + (charParams.width * 0.50f) - halfFoodPx
        val targetY = charParams.y + (charParams.height * 0.38f) - halfFoodPx

        val density = context.resources.displayMetrics.density
        val arcPeakHeight = 90f * density
        val durationSec = 0.65f
        val startTimeMs = SystemClock.elapsedRealtime()
        var lastTickMs = startTimeMs

        val runnable = object : Runnable {
            override fun run() {
                if (activeFoodView !== foodView) return

                val now = SystemClock.elapsedRealtime()
                val dtSec = ((now - lastTickMs) / 1000f).coerceIn(0f, 0.05f)
                lastTickMs = now

                val t = ((now - startTimeMs) / (durationSec * 1000f)).coerceIn(0f, 1f)

                // Linear X + upward parabolic arc on Y
                val x = startX + (targetX - startX) * t
                val linearY = startY + (targetY - startY) * t
                val arcOffset = 4f * arcPeakHeight * t * (1f - t)
                val y = linearY - arcOffset

                foodParams.x = x.toInt()
                foodParams.y = y.toInt()
                foodView.rotation = (foodView.rotation + SPIN_DEG_PER_SEC * dtSec) % 360f
                onFoodDragMoved(x + halfFoodPx)

                try {
                    windowManager.updateViewLayout(foodView, foodParams)
                } catch (_: Exception) {
                    cleanupActiveFood(restoreSlot = true)
                    return
                }

                if (t >= 1f) {
                    throwRunnable = null
                    onFoodHitCharacter(food, foodView)
                    return
                }

                mainHandler.postDelayed(this, THROW_TICK_MS)
            }
        }

        throwRunnable = runnable
        mainHandler.post(runnable)
    }

    private fun isOverCharacter(foodParams: WindowManager.LayoutParams, halfFoodPx: Int): Boolean {
        val charParams = getCharacterParams() ?: return false
        val foodCenterX = (foodParams.x + halfFoodPx).toFloat()
        val foodCenterY = (foodParams.y + halfFoodPx).toFloat()

        val hitLeft = charParams.x + (charParams.width * HITBOX_LEFT_RATIO)
        val hitRight = charParams.x + (charParams.width * HITBOX_RIGHT_RATIO)
        val hitTop = charParams.y + (charParams.height * HITBOX_TOP_RATIO)
        val hitBottom = charParams.y + (charParams.height * HITBOX_BOTTOM_RATIO)

        return foodCenterX in hitLeft..hitRight && foodCenterY in hitTop..hitBottom
    }

    private fun onFoodHitCharacter(food: FoodItem, foodView: TextView) {
        activeFoodAnimator?.cancel()

        val scaleX = ObjectAnimator.ofFloat(foodView, View.SCALE_X, 1f, 0.2f).setDuration(180L)
        val scaleY = ObjectAnimator.ofFloat(foodView, View.SCALE_Y, 1f, 0.2f).setDuration(180L)
        val fadeOut = ObjectAnimator.ofFloat(foodView, View.ALPHA, 1f, 0f).setDuration(180L)

        activeFoodAnimator = AnimatorSet().apply {
            interpolator = DecelerateInterpolator()
            playTogether(scaleX, scaleY, fadeOut)
            addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: Animator) {
                    dismissAll()
                    onFoodEaten(food)
                }

                override fun onAnimationCancel(animation: Animator) {
                    cleanupActiveFood(restoreSlot = false)
                }
            })
            start()
        }
    }

    private fun fadeOutMissedFood(foodView: TextView) {
        activeFoodAnimator?.cancel()

        val fadeOut = ObjectAnimator.ofFloat(foodView, View.ALPHA, foodView.alpha, 0f).setDuration(160L)
        activeFoodAnimator = AnimatorSet().apply {
            play(fadeOut)
            addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: Animator) {
                    cleanupActiveFood(restoreSlot = true)
                }

                override fun onAnimationCancel(animation: Animator) {
                    cleanupActiveFood(restoreSlot = true)
                }
            })
            start()
        }
    }

    private fun cleanupActiveFood(restoreSlot: Boolean) {
        throwRunnable?.let { mainHandler.removeCallbacks(it) }
        throwRunnable = null

        activeFoodAnimator?.cancel()
        activeFoodAnimator = null

        velocityTracker?.recycle()
        velocityTracker = null

        activeFoodView?.let { view ->
            try {
                windowManager.removeView(view)
            } catch (_: Exception) {
            }
        }
        activeFoodView = null
        activeFoodParams = null

        if (restoreSlot) {
            activeTraySlot?.alpha = 1.0f
        }
        activeTraySlot = null
    }

    fun dismissAll() {
        cleanupActiveFood(restoreSlot = false)
        trayView?.let { view ->
            try {
                windowManager.removeView(view)
            } catch (_: Exception) {
            }
        }
        trayView = null
    }

    private data class ScreenDimensions(
        val width: Int,
        val height: Int,
        val topInset: Int,
        val bottomInset: Int
    )

    private fun getScreenDimensions(): ScreenDimensions {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val metrics = windowManager.currentWindowMetrics
            val insets = metrics.windowInsets.getInsetsIgnoringVisibility(WindowInsets.Type.systemBars())
            ScreenDimensions(metrics.bounds.width(), metrics.bounds.height(), insets.top, insets.bottom)
        } else {
            @Suppress("DEPRECATION")
            val dm = DisplayMetrics().also { windowManager.defaultDisplay.getMetrics(it) }
            ScreenDimensions(dm.widthPixels, dm.heightPixels, 0, 0)
        }
    }
}