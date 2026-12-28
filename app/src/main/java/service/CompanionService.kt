package com.example.virtualcompanion.service

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.AnimatorSet
import android.animation.ObjectAnimator
import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.util.DisplayMetrics
import android.util.Log
import android.view.GestureDetector
import android.view.Gravity
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.TextureView
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowInsets
import android.view.WindowManager
import android.view.animation.AccelerateDecelerateInterpolator
import android.view.animation.DecelerateInterpolator
import android.view.animation.OvershootInterpolator
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.core.app.NotificationCompat
import com.example.virtualcompanion.MainActivity
import com.example.virtualcompanion.R
import com.example.virtualcompanion.renderer.FilamentRenderer
import kotlin.math.abs
import kotlin.random.Random

class CompanionService : Service() {

    companion object {
        private const val TAG = "CompanionService"
        const val CHANNEL_ID = "virtual_companion_channel"
        const val NOTIFICATION_ID = 1001

        enum class ActiveModel { CORGI, ORANGE_V6, ORANGE_V12, ORANGE_M5, ORANGE_M6, ORANGE_M7, BLUE_MONKEY }

        // Change this single line to switch between models anytime
        private val ACTIVE_MODEL = ActiveModel.BLUE_MONKEY

        private const val CORGI_MODEL_FILE = "companion_dog.glb"
        private const val ORANGE_V6_MODEL_FILE = "orange-creature-mobile-preview-v6.glb"
        private const val ORANGE_V12_MODEL_FILE = "orange-creature-mobile-preview-v12.glb"
        private const val ORANGE_M5_MODEL_FILE = "orange-creature-m5.glb"
        private const val ORANGE_M6_MODEL_FILE = "orange-creature-m6.glb"
        private const val ORANGE_M7_MODEL_FILE = "orange-creature-m7.glb"
        private const val BLUE_MONKEY_MODEL_FILE = "blue-monkey.glb"
        private const val MONKEY_DEFAULT_CLIP = "Idle"
        private const val ORANGE_DEFAULT_CLIP = "Gentle_Idle"
        private const val CORGI_DEFAULT_CLIP = "idle"

        private val ACTIVE_MODEL_FILE: String
            get() = when (ACTIVE_MODEL) {
                ActiveModel.CORGI -> CORGI_MODEL_FILE
                ActiveModel.ORANGE_V6 -> ORANGE_V6_MODEL_FILE
                ActiveModel.ORANGE_V12 -> ORANGE_V12_MODEL_FILE
                ActiveModel.ORANGE_M5 -> ORANGE_M5_MODEL_FILE
                ActiveModel.ORANGE_M6 -> ORANGE_M6_MODEL_FILE
                ActiveModel.ORANGE_M7 -> ORANGE_M7_MODEL_FILE
                ActiveModel.BLUE_MONKEY -> BLUE_MONKEY_MODEL_FILE
            }

        private val ACTIVE_DEFAULT_CLIP: String
            get() = when (ACTIVE_MODEL) {
                ActiveModel.CORGI -> CORGI_DEFAULT_CLIP
                ActiveModel.BLUE_MONKEY -> MONKEY_DEFAULT_CLIP
                else -> ORANGE_DEFAULT_CLIP
            }

        private val IS_ORANGE_CREATURE: Boolean
            get() = ACTIVE_MODEL != ActiveModel.CORGI && !IS_BLUE_MONKEY

        // The blue monkey has its own movement class, its faces are clips, and it always looks at the viewer
        private val IS_BLUE_MONKEY: Boolean
            get() = ACTIVE_MODEL == ActiveModel.BLUE_MONKEY

        // M5, M6 and M7 use the same clip names and the same first 13 morph targets as v12
        private val IS_ORANGE_V12: Boolean
            get() = ACTIVE_MODEL == ActiveModel.ORANGE_V12 || ACTIVE_MODEL == ActiveModel.ORANGE_M5 ||
                    ACTIVE_MODEL == ActiveModel.ORANGE_M6 || ACTIVE_MODEL == ActiveModel.ORANGE_M7

        // M7 brings its own walk and climb clips, so the procedural walk and climb stay off
        private val HAS_MOVEMENT_CLIPS: Boolean
            get() = ACTIVE_MODEL == ActiveModel.ORANGE_M7
        private const val CLIP_BLEND_SEC = 0.25f
        private const val CLIMB_VIEW_YAW = 80f

        // v12 Morph target indices (verified from GLB extras.targetNames)
        private const val MORPH_EYE_WIDE = 0
        private const val MORPH_BROW_HAPPY = 1
        private const val MORPH_BROW_SAD = 2
        private const val MORPH_BROW_ANGRY = 3
        private const val MORPH_EAR_TWITCH_L = 4
        private const val MORPH_EAR_TWITCH_R = 5
        private const val MORPH_BLINK_LEFT_FULL = 8
        private const val MORPH_BLINK_RIGHT_FULL = 9
        private const val MORPH_MOUTH_CLOSE = 10
        private const val MORPH_MOUTH_SEAL_CORRECTIVE = 11
        private const val MORPH_MOUTH_OPEN_ORIGINAL = 12

        // Whole faces of the new character (sliders 13 to 19 do not exist on v12)
        private val HAPPY_FACE: Map<Int, Float>
            get() = if (HAS_MOVEMENT_CLIPS) mapOf(MORPH_BROW_HAPPY to 1.0f, 13 to 1.0f, 17 to 1.0f)
            else mapOf(MORPH_BROW_HAPPY to 1.0f)
        private val SAD_FACE = mapOf(MORPH_BROW_SAD to 1.0f, 14 to 1.0f, 18 to 1.0f)
        private val ANGRY_FACE = mapOf(MORPH_BROW_ANGRY to 1.0f, 15 to 1.0f, 19 to 1.0f)

        private const val PREFS_NAME = "virtual_companion_prefs"
        private const val KEY_SIZE_DP = "companion_size_dp"
        private const val DEFAULT_SIZE_DP = 220f
        private const val MIN_SIZE_DP = 100f
        private const val MAX_SIZE_DP = 360f

        private const val NORMAL_WIDTH_RATIO = 1.0f
        private const val NORMAL_HEIGHT_RATIO = 0.92f

        private const val MOVE_TICK_MS = 33L
        private const val SLEEP_ZZZ_INTERVAL_MS = 1800L

        var isRunning: Boolean = false
            private set
    }

    private var windowManager: WindowManager? = null

    private var overlayView: TextureView? = null
    private var overlayParams: WindowManager.LayoutParams? = null
    private var filamentRenderer: FilamentRenderer? = null

    private var menuView: View? = null
    private var feedOverlayController: FeedOverlayController? = null

    private val mainHandler = Handler(Looper.getMainLooper())

    // Interaction & effect state (separate from MovementController)
    private var isCharacterAnimating = false
    private var isManualIdleActive = false
    private var isFeedingModeActive = false
    private var wasManualIdleBeforeFeed = false
    private var isSleeping = false
    private var isFallingToSleep = false
    private var characterAnimator: AnimatorSet? = null
    private var sleepBreathAnimator: AnimatorSet? = null
    private var sleepZzzRunnable: Runnable? = null
    private var menuAnimator: AnimatorSet? = null
    private var menuOpenedAtMs = 0L
    private val activeEffectViews = mutableListOf<View>()
    private val activeSleepViews = mutableListOf<View>()
    private var zzzStepIndex = 0
    private var expressionTestIndex = 0

    // Movement State Machine (initialized in onCreate to avoid recursive lambda type-checking)
    private var isMovementLoopActive = false
    private var isUserInteracting = false
    private var lastMoveTimeMs = 0L
    private lateinit var movementController: MovementController

    private val monkey: MonkeyMovementController?
        get() = movementController as? MonkeyMovementController
    private var monkeySounds: MonkeySounds? = null
    private var monkeyCompanion: MonkeyCompanion? = null

    // Nothing is drawn while the screen is off
    private var screenReceiver: BroadcastReceiver? = null

    /** Clip for moments in which the character does not move by itself. */
    private fun restingClip(): String = monkey?.clip ?: ACTIVE_DEFAULT_CLIP

    private fun playRestingClip(): Boolean =
        filamentRenderer?.playAnimation(restingClip(), loop = true) ?: false

    /** Shows a face: sliders on the orange creature, a face clip on the monkey, nothing on the dog. */
    private fun showFace(orangeFace: Map<Int, Float>, monkeyFace: String, durationMs: Long) {
        if (IS_BLUE_MONKEY) filamentRenderer?.playMouthClip(monkeyFace, durationMs)
        else if (IS_ORANGE_CREATURE) filamentRenderer?.triggerMorphExpression(orangeFace, durationMs)
    }

    private fun initMovementController() {
        if (IS_BLUE_MONKEY) {
            movementController = MonkeyMovementController(onSound = { monkeySounds?.play(it) })
            return
        }
        movementController = MovementController { yaw, pitch ->
            if (IS_ORANGE_CREATURE && movementController.currentState is MovementState.ClimbVertical) {
                faceWall(yaw, pitch)
            } else {
                filamentRenderer?.setTargetOrientation(yaw, pitch)
            }
        }
    }

    private fun faceWall(yaw: Float, pitch: Float) {
        val params = overlayParams
        val wm = windowManager
        val facingYaw = if (params != null && wm != null) {
            val bounds = getUsableScreenBounds(wm, params.width, params.height)
            val midX = (bounds.minX + bounds.maxX) / 2
            // Left half -> face left wall; right half -> face right wall
            val wallYaw = if (HAS_MOVEMENT_CLIPS) CLIMB_VIEW_YAW else 90f
            if (params.x <= midX) -wallYaw else wallYaw
        } else {
            yaw
        }
        filamentRenderer?.setTargetOrientation(facingYaw, if (HAS_MOVEMENT_CLIPS) 0f else pitch)
    }

    private val movementRunnable = object : Runnable {
        override fun run() {
            if (!isMovementLoopActive) return

            val now = SystemClock.elapsedRealtime()
            val dtMs = (now - lastMoveTimeMs).coerceIn(0L, 100L)
            lastMoveTimeMs = now

            val wm = windowManager
            val view = overlayView
            val params = overlayParams

            if (wm != null && view != null && params != null &&
                !isUserInteracting && !isCharacterAnimating && menuView == null
            ) {
                if (isFallingToSleep) {
                    val density = resources.displayMetrics.density
                    val bounds = getUsableScreenBounds(wm, params.width, params.height)

                    if (params.y < bounds.maxY) {
                        val fallSpeedPxPerSec = 520f * density
                        val fallStep = (fallSpeedPxPerSec * (dtMs / 1000f)).toInt().coerceAtLeast(1)
                        params.y = (params.y + fallStep).coerceAtMost(bounds.maxY)
                        movementController.syncPosition(params.x.toFloat(), params.y.toFloat())
                        filamentRenderer?.setWalking(false)
                        filamentRenderer?.setClimbing(false)
                        playRestingClip()
                        try {
                            wm.updateViewLayout(view, params)
                        } catch (e: Exception) {
                            Log.e(TAG, "Failed to update falling-to-sleep position", e)
                        }
                    } else {
                        isFallingToSleep = false
                        beginSleepAtCurrentPosition()
                    }
                } else if (isSleeping || isManualIdleActive || isFeedingModeActive) {
                    filamentRenderer?.setWalking(false)
                    filamentRenderer?.setClimbing(false)
                    if (filamentRenderer?.isAttackAnimationActive() != true) {
                        playRestingClip()
                    }
                } else {
                    val density = resources.displayMetrics.density
                    val bounds = getUsableScreenBounds(wm, params.width, params.height)

                    val moved = movementController.update(dtMs, density, bounds)
                    syncAnimationWithMovementState()

                    if (moved) {
                        params.x = movementController.posX.toInt()
                        params.y = movementController.posY.toInt()
                        try {
                            wm.updateViewLayout(view, params)
                        } catch (e: Exception) {
                            Log.e(TAG, "Failed to update character position", e)
                        }
                    }
                }
            }

            mainHandler.postDelayed(this, MOVE_TICK_MS)
        }
    }

    override fun onCreate() {
        super.onCreate()
        isRunning = true
        initMovementController()
        Log.d(TAG, "CompanionService created (model=$ACTIVE_MODEL_FILE)")
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        isRunning = true
        val notification = buildNotification()
        startForeground(NOTIFICATION_ID, notification)

        if (overlayView == null) {
            showFloatingCharacter()
        }

        return START_STICKY
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun showFloatingCharacter() {
        if (!Settings.canDrawOverlays(this)) {
            Log.w(TAG, "Overlay permission not granted. Cannot show floating character.")
            return
        }

        try {
            val wm = getSystemService(WINDOW_SERVICE) as WindowManager
            windowManager = wm

            feedOverlayController = FeedOverlayController(
                context = this,
                windowManager = wm,
                mainHandler = mainHandler,
                getCharacterParams = { overlayParams },
                onFoodDragMoved = { foodCenterX ->
                    val charParams = overlayParams ?: return@FeedOverlayController
                    val charCenterX = charParams.x + charParams.width / 2f
                    val yaw = ((foodCenterX - charCenterX) / (charParams.width * 0.8f) * 35f)
                        .coerceIn(-35f, 35f)
                    filamentRenderer?.setTargetOrientation(yaw, -6f)
                },
                onFoodEaten = { food ->
                    playEatingReaction(food)
                },
                onTrayClosedWithoutEating = {
                    isFeedingModeActive = false
                    isManualIdleActive = wasManualIdleBeforeFeed
                    applyOrientationForCurrentState()
                }
            )

            val density = resources.displayMetrics.density
            val prefs = getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            var currentSizeDp = prefs.getFloat(KEY_SIZE_DP, DEFAULT_SIZE_DP)
                .coerceIn(MIN_SIZE_DP, MAX_SIZE_DP)
            var windowWidthPx = (currentSizeDp * density * NORMAL_WIDTH_RATIO).toInt().coerceAtLeast(1)
            var windowHeightPx = (currentSizeDp * density * NORMAL_HEIGHT_RATIO).toInt().coerceAtLeast(1)

            val bounds = getUsableScreenBounds(wm, windowWidthPx, windowHeightPx)

            val startX = when (movementController.mode) {
                MovementMode.CLIMB_ONLY -> if (Random.nextBoolean()) bounds.minX else bounds.maxX
                MovementMode.WALK_AND_CLIMB,
                MovementMode.RANDOM,
                MovementMode.WALK_ONLY -> bounds.minX
            }

            val params = WindowManager.LayoutParams(
                windowWidthPx,
                windowHeightPx,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                        WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                        WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.TRANSLUCENT
            ).apply {
                gravity = Gravity.TOP or Gravity.START
                x = startX
                y = bounds.maxY
                alpha = 1.0f
            }
            overlayParams = params

            val textureView = TextureView(this)
            val renderer = FilamentRenderer(
                context = this,
                textureView = textureView,
                modelFileName = ACTIVE_MODEL_FILE,
                defaultAnimationName = ACTIVE_DEFAULT_CLIP,
                normalViewportHeightRatio = NORMAL_HEIGHT_RATIO,
                keepMouthClosedByDefault = IS_ORANGE_V12 && !HAS_MOVEMENT_CLIPS,
                clipBlendSec = if (HAS_MOVEMENT_CLIPS || IS_BLUE_MONKEY) CLIP_BLEND_SEC else 0f,
                jointBlend = if (IS_BLUE_MONKEY) MonkeyCompanion::jointBlend else null
            )
            filamentRenderer = renderer

            monkey?.let { controller ->
                // walks in from outside the screen
                params.x = -params.width
                val sounds = MonkeySounds(this)
                monkeySounds = sounds
                val companion = MonkeyCompanion(
                    this, wm, textureView, params, renderer, controller, sounds,
                    screen = { monkeyScreen(wm, params) }, isMenuOpen = { menuView != null }
                )
                monkeyCompanion = companion
                companion.attach()
                renderer.onFrame = companion::onFrame
            }
            movementController.initialize(params.x.toFloat(), params.y.toFloat())
            if (!IS_BLUE_MONKEY) syncAnimationWithMovementState()

            val touchSlop = ViewConfiguration.get(this).scaledTouchSlop
            var initialX = 0
            var initialY = 0
            var initialTouchX = 0f
            var initialTouchY = 0f
            var isDragging = false

            val scaleDetector = ScaleGestureDetector(
                this,
                object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
                    override fun onScale(detector: ScaleGestureDetector): Boolean {
                        if (isCharacterAnimating) return false

                        val newSizeDp = (currentSizeDp * detector.scaleFactor)
                            .coerceIn(MIN_SIZE_DP, MAX_SIZE_DP)

                        if (newSizeDp != currentSizeDp) {
                            val oldWidthPx = windowWidthPx
                            val oldHeightPx = windowHeightPx
                            currentSizeDp = newSizeDp
                            windowWidthPx = (currentSizeDp * density * NORMAL_WIDTH_RATIO).toInt().coerceAtLeast(1)
                            windowHeightPx = (currentSizeDp * density * NORMAL_HEIGHT_RATIO).toInt().coerceAtLeast(1)

                            params.width = windowWidthPx
                            params.height = windowHeightPx
                            params.x -= (windowWidthPx - oldWidthPx) / 2
                            params.y -= (windowHeightPx - oldHeightPx) / 2

                            val updatedBounds = getUsableScreenBounds(wm, windowWidthPx, windowHeightPx)
                            params.x = params.x.coerceIn(updatedBounds.minX, updatedBounds.maxX)
                            params.y = params.y.coerceIn(updatedBounds.minY, updatedBounds.maxY)
                            movementController.syncPosition(params.x.toFloat(), params.y.toFloat())
                            monkeyCompanion?.onResized()
                            wm.updateViewLayout(textureView, params)
                        }
                        return true
                    }

                    override fun onScaleEnd(detector: ScaleGestureDetector) {
                        prefs.edit().putFloat(KEY_SIZE_DP, currentSizeDp).apply()
                    }
                }
            )

            val gestureDetector = GestureDetector(
                this,
                object : GestureDetector.SimpleOnGestureListener() {
                    // the monkey answers at once, without waiting for a possible second tap
                    override fun onSingleTapUp(e: MotionEvent): Boolean {
                        monkeyCompanion?.onTap()
                        return true
                    }

                    override fun onSingleTapConfirmed(e: MotionEvent): Boolean {
                        if (IS_BLUE_MONKEY) return true
                        if (isSleeping || isFallingToSleep) {
                            wakeUp(resumeMovement = true)
                            Toast.makeText(this@CompanionService, "Yawn! Awake 😊", Toast.LENGTH_SHORT).show()
                            return true
                        }
                        if (!isCharacterAnimating) {
                            triggerSingleTapReaction()
                        }
                        return true
                    }

                    override fun onDoubleTap(e: MotionEvent): Boolean {
                        monkeyCompanion?.let {
                            it.onDoubleTap()
                            return true
                        }
                        if (isSleeping || isFallingToSleep) {
                            wakeUp(resumeMovement = true)
                        }
                        if (!isCharacterAnimating) {
                            triggerDoubleTapReaction()
                        }
                        return true
                    }

                    override fun onLongPress(e: MotionEvent) {
                        if (!isCharacterAnimating) {
                            isDragging = false
                            if (IS_BLUE_MONKEY || isSleeping || isFallingToSleep) {
                                showInteractionMenu(wm, params, params.width, params.height)
                            } else {
                                playLongPressSequence(wm, textureView, params, params.width, params.height)
                            }
                        }
                    }
                }
            )

            textureView.setOnTouchListener { _, event ->
                scaleDetector.onTouchEvent(event)

                if (event.pointerCount == 1 && !scaleDetector.isInProgress) {
                    gestureDetector.onTouchEvent(event)
                }

                when (event.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        isUserInteracting = true
                        initialX = params.x
                        initialY = params.y
                        initialTouchX = event.rawX
                        initialTouchY = event.rawY
                        isDragging = false
                    }
                    MotionEvent.ACTION_POINTER_DOWN -> {
                        isUserInteracting = true
                        isDragging = false
                    }
                    MotionEvent.ACTION_MOVE -> {
                        if (!isCharacterAnimating && !scaleDetector.isInProgress && event.pointerCount == 1) {
                            val deltaX = event.rawX - initialTouchX
                            val deltaY = event.rawY - initialTouchY

                            if (!isDragging && (abs(deltaX) > touchSlop || abs(deltaY) > touchSlop)) {
                                isDragging = true
                                monkeyCompanion?.let {
                                    dismissInteractionMenu("drag")
                                    // it may have walked on since the finger came down
                                    initialX = params.x - deltaX.toInt()
                                    initialY = params.y - deltaY.toInt()
                                    it.onDragStart()
                                }
                            }

                            if (isDragging) {
                                val currentBounds = getUsableScreenBounds(wm, params.width, params.height)
                                params.x = (initialX + deltaX.toInt()).coerceIn(currentBounds.minX, currentBounds.maxX)
                                params.y = (initialY + deltaY.toInt()).coerceIn(currentBounds.minY, currentBounds.maxY)

                                wm.updateViewLayout(textureView, params)
                            }
                        }
                    }
                    MotionEvent.ACTION_POINTER_UP -> {
                        val remainingIndex = if (event.actionIndex == 0) 1 else 0
                        if (remainingIndex < event.pointerCount) {
                            initialX = params.x
                            initialY = params.y
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                                initialTouchX = event.getRawX(remainingIndex)
                                initialTouchY = event.getRawY(remainingIndex)
                            }
                            isDragging = false
                        }
                    }
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                        val wasDragging = isDragging
                        isDragging = false
                        isUserInteracting = false
                        if (wasDragging) {
                            dismissFeedMode()
                            if (isSleeping || isFallingToSleep) wakeUp(resumeMovement = false)
                            isManualIdleActive = false
                            monkeyCompanion?.onDragEnd() ?: run {
                                movementController.resetToIdleAfterDrag(params.x.toFloat(), params.y.toFloat())
                                syncAnimationWithMovementState()
                            }
                        }
                    }
                }
                true
            }

            wm.addView(textureView, params)
            overlayView = textureView

            renderer.start()
            if (IS_BLUE_MONKEY) pauseWhileScreenIsOff() else startMovementLoop()
        } catch (e: Exception) {
            Log.e(TAG, "Failed to create floating character overlay", e)
            removeFloatingCharacter()
        }
    }

    private fun cycleNextExpressionTest() {
        val renderer = filamentRenderer ?: return
        if (IS_BLUE_MONKEY) {
            val faces = listOf("Happy", "Sad", "Surprised", "Angry", "Sleepy", "Dizzy")
            val face = faces[expressionTestIndex % faces.size]
            expressionTestIndex++
            renderer.playMouthClip("Face_$face", 2000L)
            Toast.makeText(this, "Expression: $face", Toast.LENGTH_SHORT).show()
            return
        }
        if (renderer.getMorphTargetCount() <= 0) {
            Toast.makeText(this, "No facial morph targets on this model", Toast.LENGTH_SHORT).show()
            return
        }

        if (!IS_ORANGE_V12) {
            val expressions = listOf(
                "Happy Eyebrows" to mapOf(MORPH_BROW_HAPPY to 1.0f),
                "Full Blink" to mapOf(MORPH_BLINK_LEFT_FULL to 1.0f, MORPH_BLINK_RIGHT_FULL to 1.0f),
                "Wide Eyes" to mapOf(MORPH_EYE_WIDE to 1.0f),
                "Left Ear Twitch" to mapOf(MORPH_EAR_TWITCH_L to 1.0f),
                "Right Ear Twitch" to mapOf(MORPH_EAR_TWITCH_R to 1.0f)
            )
            val (label, weights) = expressions[expressionTestIndex % expressions.size]
            expressionTestIndex++
            renderer.triggerMorphExpression(weights, durationMs = 1800L)
            Toast.makeText(this, "Expression: $label", Toast.LENGTH_SHORT).show()
            return
        }

        val steps = listOf(
            "Happy (Brows + Smile)" to {
                renderer.triggerMorphExpression(HAPPY_FACE, 2000L)
                if (!HAS_MOVEMENT_CLIPS) renderer.playMouthClip("Mouth_Smile", 2000L)
            },
            "Sad (Brows + Corners Down)" to {
                if (HAS_MOVEMENT_CLIPS) {
                    renderer.triggerMorphExpression(SAD_FACE, 2000L)
                } else {
                    renderer.triggerMorphExpression(mapOf(MORPH_BROW_SAD to 1.0f), 2000L)
                    renderer.playMouthClip("Mouth_CornersDown", 2000L)
                }
            },
            "Surprised (Wide Eyes + Open Mouth)" to {
                renderer.triggerMorphExpression(
                    mapOf(
                        MORPH_EYE_WIDE to 1.0f,
                        MORPH_MOUTH_OPEN_ORIGINAL to 1.0f,
                        MORPH_MOUTH_CLOSE to 0.0f,
                        MORPH_MOUTH_SEAL_CORRECTIVE to 0.0f
                    ),
                    2000L
                )
            },
            "Angry (Angry Brows)" to {
                renderer.triggerMorphExpression(
                    if (HAS_MOVEMENT_CLIPS) ANGRY_FACE else mapOf(MORPH_BROW_ANGRY to 1.0f),
                    2000L
                )
            },
            "Blink (Full)" to {
                renderer.triggerMorphExpression(
                    mapOf(MORPH_BLINK_LEFT_FULL to 1.0f, MORPH_BLINK_RIGHT_FULL to 1.0f),
                    450L
                )
            },
            "Sleepy (Closed Mouth)" to {
                renderer.clearMouthClip()
                renderer.triggerMorphExpression(
                    mapOf(
                        MORPH_BLINK_LEFT_FULL to 0.65f,
                        MORPH_BLINK_RIGHT_FULL to 0.65f,
                        MORPH_MOUTH_CLOSE to 1.0f,
                        MORPH_MOUTH_SEAL_CORRECTIVE to 1.0f
                    ),
                    2000L
                )
            },
            "Viseme A" to { renderer.playMouthClip("Viseme_A", 1400L) },
            "Viseme E" to { renderer.playMouthClip("Viseme_E", 1400L) },
            "Viseme I" to { renderer.playMouthClip("Viseme_I", 1400L) },
            "Viseme O" to { renderer.playMouthClip("Viseme_O", 1400L) },
            "Viseme U" to { renderer.playMouthClip("Viseme_U", 1400L) }
        )

        val (label, action) = steps[expressionTestIndex % steps.size]
        expressionTestIndex++
        action()
        Toast.makeText(this, "v12: $label", Toast.LENGTH_SHORT).show()
    }

    private fun dismissFeedMode() {
        feedOverlayController?.dismissAll()
        isFeedingModeActive = false
    }

    private fun startFeedMode() {
        wakeUp(resumeMovement = false)
        characterAnimator?.cancel()
        characterAnimator = null
        isCharacterAnimating = false

        wasManualIdleBeforeFeed = isManualIdleActive
        isFeedingModeActive = true
        filamentRenderer?.setWalking(false)
        filamentRenderer?.setClimbing(false)
        playRestingClip()
        filamentRenderer?.setTargetOrientation(0f, -4f)
        feedOverlayController?.showTray()
    }

    private fun playEatingReaction(food: FoodItem) {
        val targetView = overlayView ?: return
        val wm = windowManager ?: return
        val charParams = overlayParams ?: return

        isCharacterAnimating = true
        characterAnimator?.cancel()

        Toast.makeText(this, "Yum! Loved the ${food.name}! ${food.emoji}", Toast.LENGTH_SHORT).show()

        val density = resources.displayMetrics.density
        val chompBounce = AnimatorSet().apply {
            duration = 1200L
            interpolator = AccelerateDecelerateInterpolator()
            playTogether(
                ObjectAnimator.ofFloat(targetView, View.TRANSLATION_Y, 0f, 5f * density, -6f * density, 4f * density, -5f * density, 0f),
                ObjectAnimator.ofFloat(targetView, View.SCALE_X, 1f, 1.06f, 0.96f, 1.05f, 0.98f, 1f),
                ObjectAnimator.ofFloat(targetView, View.SCALE_Y, 1f, 0.94f, 1.05f, 0.96f, 1.03f, 1f),
                ObjectAnimator.ofFloat(targetView, View.ROTATION, 0f, -4f, 4f, -3f, 3f, 0f)
            )
        }

        val eatingSequence = AnimatorSet().apply {
            play(chompBounce)
            addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationStart(animation: Animator) {
                    playRestingClip()
                    showFace(HAPPY_FACE, "Face_Eat", 1200L)
                    filamentRenderer?.setTargetOrientation(0f, 10f)
                    spawnSparkles(wm, charParams, charParams.width, charParams.height)
                    mainHandler.postDelayed({
                        if (isCharacterAnimating) filamentRenderer?.setTargetOrientation(0f, -6f)
                    }, 280L)
                    mainHandler.postDelayed({
                        if (isCharacterAnimating) filamentRenderer?.setTargetOrientation(0f, 10f)
                    }, 560L)
                    mainHandler.postDelayed({
                        if (isCharacterAnimating) filamentRenderer?.setTargetOrientation(0f, -6f)
                    }, 840L)
                    mainHandler.postDelayed({
                        if (isCharacterAnimating) filamentRenderer?.setTargetOrientation(0f, 0f)
                    }, 1080L)
                }

                override fun onAnimationEnd(animation: Animator) {
                    isCharacterAnimating = false
                    isFeedingModeActive = false
                    isManualIdleActive = wasManualIdleBeforeFeed
                    characterAnimator = null
                    resetOverlayViewTransforms(targetView)
                    syncAnimationWithMovementState()
                    applyOrientationForCurrentState()
                }

                override fun onAnimationCancel(animation: Animator) {
                    isCharacterAnimating = false
                    isFeedingModeActive = false
                    isManualIdleActive = wasManualIdleBeforeFeed
                    characterAnimator = null
                    resetOverlayViewTransforms(targetView)
                    applyOrientationForCurrentState()
                }
            })
        }

        characterAnimator = eatingSequence
        eatingSequence.start()
    }

    private fun syncAnimationWithMovementState() {
        val renderer = filamentRenderer ?: return
        if (renderer.isAttackAnimationActive()) return

        if (IS_BLUE_MONKEY) return

        if (HAS_MOVEMENT_CLIPS) {
            val clip = when (val state = movementController.currentState) {
                is MovementState.WalkHorizontal -> "Walk"
                is MovementState.ClimbVertical -> if (state.direction < 0) "Climb_Up" else "Climb_Down"
                is MovementState.Idle, is MovementState.ReturnToBottom -> ORANGE_DEFAULT_CLIP
            }
            renderer.playAnimation(clip, loop = true)
            return
        }

        if (IS_ORANGE_CREATURE) {
            renderer.playAnimation(ORANGE_DEFAULT_CLIP, loop = true)
            when (movementController.currentState) {
                is MovementState.WalkHorizontal -> {
                    renderer.setWalking(true)
                    renderer.setClimbing(false)
                }
                is MovementState.ClimbVertical -> {
                    renderer.setWalking(false)
                    renderer.setClimbing(true)
                }
                is MovementState.Idle,
                is MovementState.ReturnToBottom -> {
                    renderer.setWalking(false)
                    renderer.setClimbing(false)
                }
            }
            return
        }

        when (movementController.currentState) {
            is MovementState.Idle -> renderer.playAnimation("idle", loop = true)
            is MovementState.WalkHorizontal -> renderer.playAnimation("walk", loop = true)
            is MovementState.ClimbVertical -> renderer.playAnimation("walk", loop = true)
            is MovementState.ReturnToBottom -> renderer.playAnimation("idle", loop = true)
        }
    }

    private fun startMovementLoop() {
        if (!isMovementLoopActive) {
            isMovementLoopActive = true
            lastMoveTimeMs = SystemClock.elapsedRealtime()
            mainHandler.removeCallbacks(movementRunnable)
            mainHandler.post(movementRunnable)
            Log.d(TAG, "Movement state machine loop started")
        }
    }

    private fun stopMovementLoop() {
        isMovementLoopActive = false
        mainHandler.removeCallbacks(movementRunnable)
    }

    private fun applyOrientationForCurrentState() {
        if (isManualIdleActive) {
            filamentRenderer?.setTargetOrientation(0f, 0f)
        } else if (isSleeping) {
            filamentRenderer?.setTargetOrientation(0f, if (IS_BLUE_MONKEY) 0f else 12f)
        } else {
            val (yaw, pitch) = movementController.getOrientationForCurrentState()
            if (HAS_MOVEMENT_CLIPS && movementController.currentState is MovementState.ClimbVertical) {
                faceWall(yaw, pitch)
            } else {
                filamentRenderer?.setTargetOrientation(yaw, pitch)
            }
        }
    }

    private fun resetOverlayViewTransforms(targetView: TextureView) {
        targetView.scaleX = 1f
        targetView.scaleY = 1f
        targetView.translationY = 0f
        targetView.rotation = 0f
    }

    // --- Sleep Mode ---

    private fun startSleepMode() {
        val wm = windowManager ?: return
        val params = overlayParams ?: return
        if (overlayView == null || isSleeping || isFallingToSleep) return

        dismissFeedMode()
        isManualIdleActive = false
        characterAnimator?.cancel()
        characterAnimator = null
        isCharacterAnimating = false
        stopSleepEffects()

        val bounds = getUsableScreenBounds(wm, params.width, params.height)
        if (params.y < bounds.maxY) {
            isFallingToSleep = true
            filamentRenderer?.setWalking(false)
            filamentRenderer?.setClimbing(false)
            playRestingClip()
            filamentRenderer?.setTargetOrientation(0f, 0f)
        } else {
            beginSleepAtCurrentPosition()
        }
    }

    private fun beginSleepAtCurrentPosition() {
        val targetView = overlayView ?: return
        if (isSleeping) return

        isFallingToSleep = false
        isSleeping = true
        zzzStepIndex = 0

        filamentRenderer?.setWalking(false)
        filamentRenderer?.setClimbing(false)
        playRestingClip()
        filamentRenderer?.setTargetOrientation(0f, if (IS_BLUE_MONKEY) 0f else 12f)

        val density = resources.displayMetrics.density
        val settleDown = AnimatorSet().apply {
            duration = 350L
            interpolator = DecelerateInterpolator()
            playTogether(
                ObjectAnimator.ofFloat(targetView, View.TRANSLATION_Y, targetView.translationY, 6f * density),
                ObjectAnimator.ofFloat(targetView, View.SCALE_X, targetView.scaleX, 1.04f),
                ObjectAnimator.ofFloat(targetView, View.SCALE_Y, targetView.scaleY, 0.94f),
                ObjectAnimator.ofFloat(targetView, View.ROTATION, targetView.rotation, 0f)
            )
            addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: Animator) {
                    if (isSleeping && overlayView != null) {
                        startSleepBreathingLoop(targetView)
                        scheduleSleepZzzLoop()
                    }
                }
            })
        }

        sleepBreathAnimator = settleDown
        settleDown.start()
    }

    private fun startSleepBreathingLoop(targetView: TextureView) {
        sleepBreathAnimator?.cancel()

        val breathY = ObjectAnimator.ofFloat(targetView, View.SCALE_Y, 0.94f, 0.98f).apply {
            duration = 2400L
            repeatCount = ValueAnimator.INFINITE
            repeatMode = ValueAnimator.REVERSE
            interpolator = AccelerateDecelerateInterpolator()
        }
        val breathX = ObjectAnimator.ofFloat(targetView, View.SCALE_X, 1.04f, 1.01f).apply {
            duration = 2400L
            repeatCount = ValueAnimator.INFINITE
            repeatMode = ValueAnimator.REVERSE
            interpolator = AccelerateDecelerateInterpolator()
        }

        sleepBreathAnimator = AnimatorSet().apply {
            playTogether(breathX, breathY)
            start()
        }
    }

    private fun scheduleSleepZzzLoop() {
        sleepZzzRunnable?.let { mainHandler.removeCallbacks(it) }

        val runnable = object : Runnable {
            override fun run() {
                if (!isSleeping) return
                val wm = windowManager ?: return
                val charParams = overlayParams ?: return
                if (overlayView == null) return

                spawnSingleSleepZzz(wm, charParams, charParams.width, charParams.height)
                mainHandler.postDelayed(this, SLEEP_ZZZ_INTERVAL_MS)
            }
        }
        sleepZzzRunnable = runnable
        mainHandler.post(runnable)
    }

    private fun spawnSingleSleepZzz(
        wm: WindowManager,
        charParams: WindowManager.LayoutParams,
        charWidthPx: Int,
        charHeightPx: Int
    ) {
        val density = resources.displayMetrics.density
        val labels = listOf("Z", "z", "Z")
        val label = labels[zzzStepIndex % labels.size]
        val textSp = when (zzzStepIndex % labels.size) {
            0 -> 24f
            1 -> 30f
            else -> 36f
        }
        zzzStepIndex++

        val zzzView = TextView(this).apply {
            text = label
            textSize = textSp
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.parseColor("#E3F2FD"))
            setShadowLayer(6f * density, 0f, 2f * density, Color.parseColor("#CC000000"))
            alpha = 0f
            scaleX = 0.8f
            scaleY = 0.8f
        }

        val zzzParams = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                    WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = charParams.x + (charWidthPx * 0.62f).toInt()
            y = charParams.y + (charHeightPx * 0.24f).toInt()
        }

        try {
            wm.addView(zzzView, zzzParams)
            activeSleepViews.add(zzzView)

            val floatUp = ObjectAnimator.ofFloat(zzzView, View.TRANSLATION_Y, 0f, -64f * density).setDuration(2200L)
            val driftRight = ObjectAnimator.ofFloat(zzzView, View.TRANSLATION_X, 0f, 24f * density).setDuration(2200L)
            val scaleX = ObjectAnimator.ofFloat(zzzView, View.SCALE_X, 0.8f, 1.35f).setDuration(2200L)
            val scaleY = ObjectAnimator.ofFloat(zzzView, View.SCALE_Y, 0.8f, 1.35f).setDuration(2200L)
            val fadeIn = ObjectAnimator.ofFloat(zzzView, View.ALPHA, 0f, 1.0f).setDuration(400L)
            val fadeOut = ObjectAnimator.ofFloat(zzzView, View.ALPHA, 1.0f, 0f).setDuration(650L)

            AnimatorSet().apply {
                playTogether(floatUp, driftRight, scaleX, scaleY, fadeIn)
                play(fadeOut).after(1550L)
                addListener(object : AnimatorListenerAdapter() {
                    override fun onAnimationEnd(animation: Animator) {
                        removeSleepView(wm, zzzView)
                    }
                    override fun onAnimationCancel(animation: Animator) {
                        removeSleepView(wm, zzzView)
                    }
                })
                start()
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to add sleep Zzz view", e)
        }
    }

    private fun removeSleepView(wm: WindowManager, zzzView: View) {
        if (activeSleepViews.remove(zzzView)) {
            try {
                wm.removeView(zzzView)
            } catch (_: Exception) {
            }
        }
    }

    private fun stopSleepEffects() {
        sleepZzzRunnable?.let { mainHandler.removeCallbacks(it) }
        sleepZzzRunnable = null

        sleepBreathAnimator?.cancel()
        sleepBreathAnimator = null

        val wm = windowManager
        if (wm != null) {
            activeSleepViews.toList().forEach { zzzView ->
                removeSleepView(wm, zzzView)
            }
        }
        activeSleepViews.clear()
    }

    private fun wakeUp(resumeMovement: Boolean = true) {
        if (!isSleeping && !isFallingToSleep) return

        isFallingToSleep = false
        isSleeping = false
        stopSleepEffects()

        overlayView?.let { resetOverlayViewTransforms(it) }

        if (resumeMovement) {
            isManualIdleActive = false
            syncAnimationWithMovementState()
        }
        applyOrientationForCurrentState()
    }

    // --- Interactions ---

    private fun playLongPressSequence(
        wm: WindowManager,
        targetView: TextureView,
        charParams: WindowManager.LayoutParams,
        charWidthPx: Int,
        charHeightPx: Int
    ) {
        isCharacterAnimating = true
        dismissInteractionMenu("new long-press sequence")
        characterAnimator?.cancel()

        val density = resources.displayMetrics.density

        val squashX = ObjectAnimator.ofFloat(targetView, View.SCALE_X, 1f, 1.15f).setDuration(120)
        val squashY = ObjectAnimator.ofFloat(targetView, View.SCALE_Y, 1f, 0.85f).setDuration(120)
        val dipDown = ObjectAnimator.ofFloat(targetView, View.TRANSLATION_Y, 0f, 8f * density).setDuration(120)
        val stage1 = AnimatorSet().apply {
            interpolator = AccelerateDecelerateInterpolator()
            playTogether(squashX, squashY, dipDown)
        }

        val stretchX = ObjectAnimator.ofFloat(targetView, View.SCALE_X, 1.15f, 0.94f).setDuration(150)
        val stretchY = ObjectAnimator.ofFloat(targetView, View.SCALE_Y, 0.85f, 1.08f).setDuration(150)
        val jumpUp = ObjectAnimator.ofFloat(targetView, View.TRANSLATION_Y, 8f * density, -14f * density).setDuration(150)
        val wobble = ObjectAnimator.ofFloat(targetView, View.ROTATION, 0f, -6f, 6f, 0f).setDuration(260)
        val stage2Up = AnimatorSet().apply {
            interpolator = DecelerateInterpolator()
            playTogether(stretchX, stretchY, jumpUp, wobble)
        }

        val settleX = ObjectAnimator.ofFloat(targetView, View.SCALE_X, 0.94f, 1f).setDuration(160)
        val settleY = ObjectAnimator.ofFloat(targetView, View.SCALE_Y, 1.08f, 1f).setDuration(160)
        val settleYPos = ObjectAnimator.ofFloat(targetView, View.TRANSLATION_Y, -14f * density, 0f).setDuration(160)
        val stage2Settle = AnimatorSet().apply {
            interpolator = OvershootInterpolator(1.4f)
            playTogether(settleX, settleY, settleYPos)
        }

        val fullSequence = AnimatorSet().apply {
            playSequentially(stage1, stage2Up, stage2Settle)
            addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationStart(animation: Animator) {
                    mainHandler.postDelayed({
                        if (overlayView != null) {
                            spawnSparkles(wm, charParams, charWidthPx, charHeightPx)
                        }
                    }, 120L)
                }

                override fun onAnimationEnd(animation: Animator) {
                    isCharacterAnimating = false
                    characterAnimator = null
                    resetOverlayViewTransforms(targetView)
                    if (overlayView != null) {
                        showInteractionMenu(wm, charParams, charWidthPx, charHeightPx)
                    }
                }

                override fun onAnimationCancel(animation: Animator) {
                    isCharacterAnimating = false
                    characterAnimator = null
                    resetOverlayViewTransforms(targetView)
                }
            })
        }

        characterAnimator = fullSequence
        fullSequence.start()
    }

    private fun playPlayfulAnimation() {
        val targetView = overlayView ?: return
        val wm = windowManager ?: return
        val charParams = overlayParams ?: return

        dismissFeedMode()
        wakeUp(resumeMovement = false)
        isManualIdleActive = false
        isCharacterAnimating = true
        characterAnimator?.cancel()

        val density = resources.displayMetrics.density

        fun createHop(jumpHeightDp: Float, tiltDeg: Float, durationScale: Long = 1L): AnimatorSet {
            val squash = AnimatorSet().apply {
                duration = 110L * durationScale
                interpolator = AccelerateDecelerateInterpolator()
                playTogether(
                    ObjectAnimator.ofFloat(targetView, View.SCALE_X, 1f, 1.12f),
                    ObjectAnimator.ofFloat(targetView, View.SCALE_Y, 1f, 0.88f),
                    ObjectAnimator.ofFloat(targetView, View.TRANSLATION_Y, 0f, 5f * density)
                )
            }
            val jump = AnimatorSet().apply {
                duration = 200L * durationScale
                interpolator = DecelerateInterpolator()
                playTogether(
                    ObjectAnimator.ofFloat(targetView, View.SCALE_X, 1.12f, 0.94f),
                    ObjectAnimator.ofFloat(targetView, View.SCALE_Y, 0.88f, 1.07f),
                    ObjectAnimator.ofFloat(targetView, View.TRANSLATION_Y, 5f * density, -jumpHeightDp * density),
                    ObjectAnimator.ofFloat(targetView, View.ROTATION, 0f, tiltDeg)
                )
            }
            val land = AnimatorSet().apply {
                duration = 190L * durationScale
                interpolator = OvershootInterpolator(1.2f)
                playTogether(
                    ObjectAnimator.ofFloat(targetView, View.SCALE_X, 0.94f, 1f),
                    ObjectAnimator.ofFloat(targetView, View.SCALE_Y, 1.07f, 1f),
                    ObjectAnimator.ofFloat(targetView, View.TRANSLATION_Y, -jumpHeightDp * density, 0f),
                    ObjectAnimator.ofFloat(targetView, View.ROTATION, tiltDeg, 0f)
                )
            }
            return AnimatorSet().apply {
                playSequentially(squash, jump, land)
            }
        }

        val hop1 = createHop(jumpHeightDp = 16f, tiltDeg = -8f)
        val hop2 = createHop(jumpHeightDp = 20f, tiltDeg = 8f)
        val hop3 = createHop(jumpHeightDp = 15f, tiltDeg = -6f)
        val wiggle = AnimatorSet().apply {
            duration = 450L
            interpolator = AccelerateDecelerateInterpolator()
            playTogether(
                ObjectAnimator.ofFloat(targetView, View.ROTATION, 0f, -10f, 10f, -6f, 6f, 0f),
                ObjectAnimator.ofFloat(targetView, View.SCALE_X, 1f, 1.06f, 0.96f, 1f),
                ObjectAnimator.ofFloat(targetView, View.SCALE_Y, 1f, 0.95f, 1.05f, 1f)
            )
        }
        val hop4 = createHop(jumpHeightDp = 22f, tiltDeg = 5f)
        val hop5 = createHop(jumpHeightDp = 14f, tiltDeg = 0f)

        val playSequence = AnimatorSet().apply {
            playSequentially(hop1, hop2, hop3, wiggle, hop4, hop5)
            addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationStart(animation: Animator) {
                    filamentRenderer?.setPlayCameraZoom(true)
                    val playClip = when {
                        IS_BLUE_MONKEY -> restingClip()
                        IS_ORANGE_CREATURE -> ORANGE_DEFAULT_CLIP
                        else -> "walk"
                    }
                    filamentRenderer?.playAnimation(playClip, loop = true)
                    showFace(mapOf(MORPH_EYE_WIDE to 1.0f), "Face_Happy", 2400L)
                    filamentRenderer?.setTargetOrientation(-25f, -10f)
                    mainHandler.postDelayed({
                        if (isCharacterAnimating) filamentRenderer?.setTargetOrientation(25f, -10f)
                    }, 550L)
                    mainHandler.postDelayed({
                        if (isCharacterAnimating) filamentRenderer?.setTargetOrientation(-30f, -12f)
                    }, 1100L)
                    mainHandler.postDelayed({
                        if (isCharacterAnimating) filamentRenderer?.setTargetOrientation(30f, -12f)
                    }, 1650L)
                    mainHandler.postDelayed({
                        if (isCharacterAnimating) {
                            filamentRenderer?.setTargetOrientation(0f, -15f)
                            if (overlayView != null) {
                                spawnSparkles(wm, charParams, charParams.width, charParams.height)
                            }
                        }
                    }, 2200L)
                }

                override fun onAnimationEnd(animation: Animator) {
                    filamentRenderer?.setPlayCameraZoom(false)
                    isCharacterAnimating = false
                    characterAnimator = null
                    resetOverlayViewTransforms(targetView)
                    applyOrientationForCurrentState()
                }

                override fun onAnimationCancel(animation: Animator) {
                    filamentRenderer?.setPlayCameraZoom(false)
                    isCharacterAnimating = false
                    characterAnimator = null
                    resetOverlayViewTransforms(targetView)
                    applyOrientationForCurrentState()
                }
            })
        }

        characterAnimator = playSequence
        playSequence.start()
    }

    private fun playLoveAnimation() {
        val targetView = overlayView ?: return
        val wm = windowManager ?: return
        val charParams = overlayParams ?: return

        dismissFeedMode()
        wakeUp(resumeMovement = false)
        isCharacterAnimating = true
        characterAnimator?.cancel()

        val density = resources.displayMetrics.density

        val giggleWiggle = AnimatorSet().apply {
            duration = 1200L
            interpolator = AccelerateDecelerateInterpolator()
            playTogether(
                ObjectAnimator.ofFloat(targetView, View.ROTATION, 0f, -8f, 8f, -6f, 6f, -3f, 3f, 0f),
                ObjectAnimator.ofFloat(targetView, View.SCALE_X, 1f, 1.07f, 0.96f, 1.06f, 0.98f, 1f),
                ObjectAnimator.ofFloat(targetView, View.SCALE_Y, 1f, 0.94f, 1.06f, 0.96f, 1.03f, 1f),
                ObjectAnimator.ofFloat(targetView, View.TRANSLATION_Y, 0f, -8f * density, 2f * density, -6f * density, 0f)
            )
        }

        val settle = AnimatorSet().apply {
            duration = 300L
            interpolator = OvershootInterpolator(1.2f)
            playTogether(
                ObjectAnimator.ofFloat(targetView, View.SCALE_X, 1f, 1.03f, 1f),
                ObjectAnimator.ofFloat(targetView, View.SCALE_Y, 1f, 0.98f, 1f)
            )
        }

        val loveSequence = AnimatorSet().apply {
            playSequentially(giggleWiggle, settle)
            addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationStart(animation: Animator) {
                    playRestingClip()
                    showFace(HAPPY_FACE, "Face_Happy", 1500L)
                    filamentRenderer?.setTargetOrientation(-18f, -8f)
                    spawnLoveHearts(wm, charParams, charParams.width, charParams.height)
                    mainHandler.postDelayed({
                        if (isCharacterAnimating) filamentRenderer?.setTargetOrientation(18f, -8f)
                    }, 300L)
                    mainHandler.postDelayed({
                        if (isCharacterAnimating) filamentRenderer?.setTargetOrientation(-12f, -6f)
                    }, 600L)
                    mainHandler.postDelayed({
                        if (isCharacterAnimating) filamentRenderer?.setTargetOrientation(12f, -6f)
                    }, 900L)
                    mainHandler.postDelayed({
                        if (isCharacterAnimating) filamentRenderer?.setTargetOrientation(0f, -4f)
                    }, 1150L)
                }

                override fun onAnimationEnd(animation: Animator) {
                    isCharacterAnimating = false
                    characterAnimator = null
                    resetOverlayViewTransforms(targetView)
                    applyOrientationForCurrentState()
                }

                override fun onAnimationCancel(animation: Animator) {
                    isCharacterAnimating = false
                    characterAnimator = null
                    resetOverlayViewTransforms(targetView)
                    applyOrientationForCurrentState()
                }
            })
        }

        characterAnimator = loveSequence
        loveSequence.start()
    }

    private fun spawnLoveHearts(
        wm: WindowManager,
        charParams: WindowManager.LayoutParams,
        charWidthPx: Int,
        charHeightPx: Int
    ) {
        val density = resources.displayMetrics.density

        val smallHearts = listOf(
            Triple("💖", 0.08f, 0.18f),
            Triple("💕", 0.78f, 0.22f),
            Triple("💗", 0.22f, 0.05f),
            Triple("💓", 0.65f, 0.08f)
        )

        smallHearts.forEachIndexed { index, (symbol, xRatio, yRatio) ->
            val heartView = TextView(this).apply {
                text = symbol
                textSize = 20f
                alpha = 0f
                scaleX = 0.6f
                scaleY = 0.6f
            }

            val heartParams = WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                        WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                        WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.TRANSLUCENT
            ).apply {
                gravity = Gravity.TOP or Gravity.START
                x = charParams.x + (charWidthPx * xRatio).toInt()
                y = charParams.y + (charHeightPx * yRatio).toInt()
            }

            try {
                wm.addView(heartView, heartParams)
                activeEffectViews.add(heartView)

                val floatUp = ObjectAnimator.ofFloat(heartView, View.TRANSLATION_Y, 0f, -56f * density).setDuration(1100L)
                val driftX = ObjectAnimator.ofFloat(
                    heartView,
                    View.TRANSLATION_X,
                    0f,
                    if (index % 2 == 0) -14f * density else 14f * density
                ).setDuration(1100L)
                val fadeIn = ObjectAnimator.ofFloat(heartView, View.ALPHA, 0f, 1f).setDuration(220L)
                val fadeOut = ObjectAnimator.ofFloat(heartView, View.ALPHA, 1f, 0f).setDuration(380L)
                val popScaleX = ObjectAnimator.ofFloat(heartView, View.SCALE_X, 0.6f, 1.15f, 0.9f).setDuration(1100L)
                val popScaleY = ObjectAnimator.ofFloat(heartView, View.SCALE_Y, 0.6f, 1.15f, 0.9f).setDuration(1100L)

                AnimatorSet().apply {
                    startDelay = (index * 110L)
                    playTogether(floatUp, driftX, popScaleX, popScaleY, fadeIn)
                    play(fadeOut).after(720L)
                    addListener(object : AnimatorListenerAdapter() {
                        override fun onAnimationEnd(animation: Animator) {
                            removeEffectView(wm, heartView)
                        }
                        override fun onAnimationCancel(animation: Animator) {
                            removeEffectView(wm, heartView)
                        }
                    })
                    start()
                }
            } catch (e: Exception) {
                Log.e(TAG, "Failed to add small heart view", e)
            }
        }

        val bigHeart = TextView(this).apply {
            text = "❤️"
            textSize = 42f
            alpha = 0f
            scaleX = 0.25f
            scaleY = 0.25f
        }

        val bigHeartParams = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                    WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = charParams.x + (charWidthPx * 0.36f).toInt()
            y = charParams.y + (charHeightPx * 0.16f).toInt()
        }

        try {
            wm.addView(bigHeart, bigHeartParams)
            activeEffectViews.add(bigHeart)

            val scaleX = ObjectAnimator.ofFloat(bigHeart, View.SCALE_X, 0.25f, 2.3f).setDuration(1200L)
            val scaleY = ObjectAnimator.ofFloat(bigHeart, View.SCALE_Y, 0.25f, 2.3f).setDuration(1200L)
            val rise = ObjectAnimator.ofFloat(bigHeart, View.TRANSLATION_Y, 0f, -28f * density).setDuration(1200L)
            val fadeIn = ObjectAnimator.ofFloat(bigHeart, View.ALPHA, 0f, 0.95f).setDuration(260L)
            val fadeOut = ObjectAnimator.ofFloat(bigHeart, View.ALPHA, 0.95f, 0f).setDuration(420L)

            AnimatorSet().apply {
                startDelay = 220L
                interpolator = DecelerateInterpolator()
                playTogether(scaleX, scaleY, rise, fadeIn)
                play(fadeOut).after(780L)
                addListener(object : AnimatorListenerAdapter() {
                    override fun onAnimationEnd(animation: Animator) {
                        removeEffectView(wm, bigHeart)
                    }
                    override fun onAnimationCancel(animation: Animator) {
                        removeEffectView(wm, bigHeart)
                    }
                })
                start()
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to add foreground big heart view", e)
        }
    }

    private fun spawnSparkles(
        wm: WindowManager,
        charParams: WindowManager.LayoutParams,
        charWidthPx: Int,
        charHeightPx: Int
    ) {
        val density = resources.displayMetrics.density
        val sparkleConfigs = listOf(
            Triple("✨", -0.15f, -0.10f),
            Triple("⭐", 0.85f, -0.05f),
            Triple("✨", 0.40f, -0.20f)
        )

        sparkleConfigs.forEachIndexed { index, (symbol, xRatio, yRatio) ->
            val sparkle = TextView(this).apply {
                text = symbol
                textSize = 18f
                alpha = 0f
            }

            val sparkleParams = WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                        WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                        WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.TRANSLUCENT
            ).apply {
                gravity = Gravity.TOP or Gravity.START
                x = charParams.x + (charWidthPx * xRatio).toInt()
                y = charParams.y + (charHeightPx * yRatio).toInt()
            }

            try {
                wm.addView(sparkle, sparkleParams)
                activeEffectViews.add(sparkle)

                val fadeIn = ObjectAnimator.ofFloat(sparkle, View.ALPHA, 0f, 1f).setDuration(120)
                val fadeOut = ObjectAnimator.ofFloat(sparkle, View.ALPHA, 1f, 0f).setDuration(240)
                val floatUp = ObjectAnimator.ofFloat(sparkle, View.TRANSLATION_Y, 0f, -20f * density).setDuration(360)

                AnimatorSet().apply {
                    startDelay = (index * 45).toLong()
                    play(fadeIn).with(floatUp)
                    play(fadeOut).after(fadeIn)
                    addListener(object : AnimatorListenerAdapter() {
                        override fun onAnimationEnd(animation: Animator) {
                            removeEffectView(wm, sparkle)
                        }
                        override fun onAnimationCancel(animation: Animator) {
                            removeEffectView(wm, sparkle)
                        }
                    })
                    start()
                }
            } catch (e: Exception) {
                Log.e(TAG, "Failed to add sparkle view", e)
            }
        }
    }

    private fun removeEffectView(wm: WindowManager, effectView: View) {
        if (activeEffectViews.remove(effectView)) {
            try {
                wm.removeView(effectView)
            } catch (_: Exception) {
            }
        }
    }

    private fun triggerSingleTapReaction() {
        val reactions = listOf(
            "Woof! 😊" to -20f,
            "Happy! ✨" to 20f,
            "Curious! 👀" to -15f,
            "Hello! 👋" to 15f
        )
        val (message, yawAngle) = reactions[Random.nextInt(reactions.size)]
        Log.d(TAG, "Single Tap reaction: $message")
        if (IS_BLUE_MONKEY) {
            filamentRenderer?.playMouthClip("Face_Happy", 1200L)
        } else {
            Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
        }

        filamentRenderer?.setTargetOrientation(yawAngle, -8f)
        mainHandler.postDelayed({
            if (!isCharacterAnimating && !isSleeping && !isFallingToSleep && !isFeedingModeActive) {
                applyOrientationForCurrentState()
            }
        }, 450L)
    }

    private fun triggerDoubleTapReaction() {
        Log.d(TAG, "Double Tap special reaction triggered!")
        Toast.makeText(this, "Special Spin! 🌟", Toast.LENGTH_SHORT).show()

        filamentRenderer?.setTargetOrientation(-45f, -12f)
        mainHandler.postDelayed({
            if (!isSleeping && !isFallingToSleep) filamentRenderer?.setTargetOrientation(45f, -12f)
        }, 250L)
        mainHandler.postDelayed({
            if (!isCharacterAnimating && !isSleeping && !isFallingToSleep && !isFeedingModeActive) {
                applyOrientationForCurrentState()
            }
        }, 550L)
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun showInteractionMenu(
        wm: WindowManager,
        charParams: WindowManager.LayoutParams,
        charWidthPx: Int,
        charHeightPx: Int
    ) {
        dismissInteractionMenu("replacing with new menu")

        val density = resources.displayMetrics.density
        val slideOffsetPx = 16f * density

        val container = FrameLayout(this).apply {
            clipChildren = false
            clipToPadding = false
            // room for the shadow of the card
            if (IS_BLUE_MONKEY) (14 * density).toInt().let { setPadding(it, it, it, it) }
        }

        val menuLayout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            val padH = (14 * density).toInt()
            val padV = (10 * density).toInt()
            setPadding(padH, padV, padH, padV)
            background = GradientDrawable().apply {
                if (IS_BLUE_MONKEY) {
                    // the same card as the monkey's bubble
                    setColor(if (isNightMode) 0xFF2C2C2E.toInt() else Color.WHITE)
                    cornerRadius = 26 * density
                } else {
                    setColor(Color.parseColor("#F01E1E24"))
                    cornerRadius = 18 * density
                    setStroke((1 * density).toInt(), Color.parseColor("#33FFFFFF"))
                }
            }
            elevation = 10 * density
            alpha = 0f
            scaleX = 0.85f
            scaleY = 0.85f
            translationY = slideOffsetPx
        }

        val options = buildList {
            add("❤️ Love")
            add("🍎 Feed")
            add("😴 Sleep")
            add("🎮 Play")
            if (IS_ORANGE_CREATURE || IS_BLUE_MONKEY) {
                add("😊 Expressions")
            }
            add("▶ Idle")
            if (IS_BLUE_MONKEY) {
                // walks by itself and does not attack
            } else if (!IS_ORANGE_CREATURE) {
                add("▶ Walk")
                add("▶ Attack")
            } else {
                add("▶ Attack")
            }
            add("Hide")
        }

        options.forEach { label ->
            val itemView = TextView(this).apply {
                text = if (IS_BLUE_MONKEY && label == "▶ Idle") "✋ Stay here" else label
                textSize = 15f
                if (IS_BLUE_MONKEY) typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                setTextColor(
                    when {
                        IS_BLUE_MONKEY && label == "Hide" -> 0xFFFF453A.toInt()
                        IS_BLUE_MONKEY -> if (isNightMode) 0xFFF2F2F7.toInt() else 0xFF1C1C1E.toInt()
                        label == "Hide" -> Color.parseColor("#FF8A80")
                        label.startsWith("▶") -> Color.parseColor("#80D8FF")
                        label == "😊 Expressions" -> Color.parseColor("#FFD180")
                        else -> Color.WHITE
                    }
                )
                val itemPadH = (14 * density).toInt()
                val itemPadV = (9 * density).toInt()
                setPadding(itemPadH, itemPadV, itemPadH, itemPadV)
                setOnClickListener {
                    dismissInteractionMenu("option clicked: $label")
                    handleMenuSelection(label)
                }
            }
            menuLayout.addView(itemView)
        }

        container.addView(menuLayout)

        container.measure(
            View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED),
            View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
        )
        val menuWidth = container.measuredWidth
        val menuHeight = container.measuredHeight

        val screenWidth: Int
        val screenHeight: Int
        val topInset: Int
        val bottomInset: Int
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val metrics = wm.currentWindowMetrics
            val insets = metrics.windowInsets.getInsetsIgnoringVisibility(WindowInsets.Type.systemBars())
            screenWidth = metrics.bounds.width()
            screenHeight = metrics.bounds.height()
            topInset = insets.top
            bottomInset = insets.bottom
        } else {
            @Suppress("DEPRECATION")
            val dm = DisplayMetrics().also { wm.defaultDisplay.getMetrics(it) }
            screenWidth = dm.widthPixels
            screenHeight = dm.heightPixels
            topInset = 0
            bottomInset = 0
        }

        val desiredX = charParams.x + (charWidthPx - menuWidth) / 2
        val menuX = desiredX.coerceIn(
            (8 * density).toInt(),
            (screenWidth - menuWidth - (8 * density).toInt()).coerceAtLeast(0)
        )

        val spaceAbove = charParams.y - topInset
        val desiredY = if (spaceAbove >= menuHeight) {
            charParams.y - menuHeight
        } else {
            charParams.y + charHeightPx
        }
        val menuY = desiredY.coerceIn(
            topInset + (8 * density).toInt(),
            (screenHeight - bottomInset - menuHeight - (8 * density).toInt()).coerceAtLeast(topInset)
        )

        val menuParams = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = menuX
            y = menuY
        }

        container.setOnTouchListener { _, event ->
            if (event.action == MotionEvent.ACTION_OUTSIDE) {
                if (SystemClock.elapsedRealtime() - menuOpenedAtMs > 250L) {
                    dismissInteractionMenu("outside touch")
                }
                true
            } else {
                false
            }
        }

        try {
            wm.addView(container, menuParams)
            menuView = container
            menuOpenedAtMs = SystemClock.elapsedRealtime()

            val fadeIn = ObjectAnimator.ofFloat(menuLayout, View.ALPHA, 0f, 1f)
            val scaleX = ObjectAnimator.ofFloat(menuLayout, View.SCALE_X, 0.85f, 1f)
            val scaleY = ObjectAnimator.ofFloat(menuLayout, View.SCALE_Y, 0.85f, 1f)
            val slideUp = ObjectAnimator.ofFloat(menuLayout, View.TRANSLATION_Y, slideOffsetPx, 0f)

            menuAnimator = AnimatorSet().apply {
                duration = 200L
                interpolator = DecelerateInterpolator()
                playTogether(fadeIn, scaleX, scaleY, slideUp)
                start()
            }
        } catch (e: Exception) {
            Log.e(TAG, "showInteractionMenu: Failed to add interaction menu", e)
        }
    }

    private fun handleMenuSelection(option: String) {
        Log.d(TAG, "Menu option selected: $option")
        if (IS_BLUE_MONKEY && handleMonkeyMenu(option)) return
        when (option) {
            "❤️ Love" -> playLoveAnimation()
            "🍎 Feed" -> startFeedMode()
            "😴 Sleep" -> startSleepMode()
            "🎮 Play" -> playPlayfulAnimation()
            "😊 Expressions" -> cycleNextExpressionTest()
            "▶ Idle" -> {
                dismissFeedMode()
                wakeUp(resumeMovement = false)
                isManualIdleActive = true
                filamentRenderer?.setWalking(false)
                filamentRenderer?.setClimbing(false)
                filamentRenderer?.setTargetOrientation(0f, 0f)
                val ok = playRestingClip()
                if (!ok) Toast.makeText(this, "Clip '${restingClip()}' not found", Toast.LENGTH_SHORT).show()
            }
            "▶ Walk" -> {
                dismissFeedMode()
                wakeUp(resumeMovement = false)
                isManualIdleActive = false
                val ok = filamentRenderer?.playAnimation("walk", loop = true) ?: false
                if (!ok) Toast.makeText(this, "Clip 'walk' not found", Toast.LENGTH_SHORT).show()
            }
            "▶ Attack" -> {
                dismissFeedMode()
                wakeUp(resumeMovement = false)
                isManualIdleActive = false
                if (IS_ORANGE_CREATURE && filamentRenderer?.hasAnimationClip("attack") != true) {
                    filamentRenderer?.playAnimation(ORANGE_DEFAULT_CLIP, loop = true)
                    Toast.makeText(this, "No dedicated attack clip on Orange Creature", Toast.LENGTH_SHORT).show()
                } else {
                    val ok = filamentRenderer?.playAnimation("attack", loop = false) ?: false
                    if (!ok) Toast.makeText(this, "Clip 'attack' not found", Toast.LENGTH_SHORT).show()
                }
            }
            "Hide" -> {
                Toast.makeText(this, "Virtual Companion stopped", Toast.LENGTH_SHORT).show()
                stopSelf()
            }
        }
    }

    /** Returns false for the options that work the same for every character. */
    private fun handleMonkeyMenu(option: String): Boolean {
        val m = monkey ?: return false
        when (option) {
            "❤️ Love" -> m.love()
            "🍎 Feed" -> monkeyCompanion?.askForFood()
            "😴 Sleep" -> m.sleep()
            "🎮 Play" -> m.play()
            "▶ Idle" -> m.stay()
            else -> return false
        }
        return true
    }

    private val isNightMode: Boolean
        get() = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES

    private fun monkeyScreen(wm: WindowManager, params: WindowManager.LayoutParams): MonkeyCompanion.Screen {
        val bounds = getUsableScreenBounds(wm, params.width, params.height)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val metrics = wm.currentWindowMetrics
            val top = metrics.windowInsets.getInsetsIgnoringVisibility(WindowInsets.Type.systemBars()).top
            return MonkeyCompanion.Screen(metrics.bounds.width(), metrics.bounds.height(), top, bounds)
        }
        @Suppress("DEPRECATION")
        val dm = DisplayMetrics().also { wm.defaultDisplay.getMetrics(it) }
        return MonkeyCompanion.Screen(dm.widthPixels, dm.heightPixels, 0, bounds)
    }

    private fun pauseWhileScreenIsOff() {
        if (screenReceiver != null) return
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                if (intent.action == Intent.ACTION_SCREEN_OFF) filamentRenderer?.stop()
                else filamentRenderer?.start()
            }
        }
        // both are system messages that no other app can send
        registerReceiver(receiver, IntentFilter(Intent.ACTION_SCREEN_OFF).apply { addAction(Intent.ACTION_SCREEN_ON) })
        screenReceiver = receiver
    }

    private fun dismissInteractionMenu(reason: String) {
        menuAnimator?.cancel()
        menuAnimator = null
        menuView?.let { view ->
            try {
                windowManager?.removeView(view)
            } catch (e: Exception) {
                Log.e(TAG, "Failed to remove interaction menu", e)
            }
        }
        if (menuView != null) {
            menuView = null
            monkeyCompanion?.onMenuClosed()
        }
    }

    private fun getUsableScreenBounds(
        wm: WindowManager,
        windowWidthPx: Int,
        windowHeightPx: Int
    ): MovementBounds {
        // Deeper side inset for Orange Creature v12 so hands/feet reach the left/right screen edges
        val edgePaddingPx = if (IS_BLUE_MONKEY) {
            (windowWidthPx * MonkeyMovementController.SIDE_PADDING).toInt()
        } else if (IS_ORANGE_CREATURE) {
            (windowWidthPx * 0.24f).toInt()
        } else {
            (windowWidthPx * 0.15f).toInt()
        }
        // Smaller bottom lift for Orange Creature v12 so feet sit visually flush with the bottom
        val bottomLiftPx = if (IS_BLUE_MONKEY) {
            -(windowHeightPx * MonkeyMovementController.SPACE_BELOW_FEET).toInt()
        } else if (IS_ORANGE_CREATURE) {
            (4f * resources.displayMetrics.density).toInt()
        } else {
            (16f * resources.displayMetrics.density).toInt()
        }

        // The monkey's head meets the top edge of the screen
        val topPaddingPx = if (IS_BLUE_MONKEY) {
            (windowHeightPx * MonkeyMovementController.SPACE_ABOVE_HEAD).toInt()
        } else {
            edgePaddingPx
        }

        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val metrics = wm.currentWindowMetrics
            val insets = metrics.windowInsets.getInsetsIgnoringVisibility(
                WindowInsets.Type.systemBars()
            )
            val screenWidth = metrics.bounds.width()
            val screenHeight = metrics.bounds.height()

            val minX = -edgePaddingPx
            val maxX = (screenWidth - windowWidthPx + edgePaddingPx).coerceAtLeast(minX)
            val minY = -topPaddingPx
            val maxY = (screenHeight - insets.bottom - windowHeightPx - bottomLiftPx).coerceAtLeast(minY)

            MovementBounds(minX, maxX, minY, maxY)
        } else {
            @Suppress("DEPRECATION")
            val displayMetrics = DisplayMetrics().also {
                wm.defaultDisplay.getMetrics(it)
            }
            val minX = -edgePaddingPx
            val maxX = (displayMetrics.widthPixels - windowWidthPx + edgePaddingPx).coerceAtLeast(minX)
            val minY = -topPaddingPx
            val maxY = (displayMetrics.heightPixels - windowHeightPx - bottomLiftPx).coerceAtLeast(minY)

            MovementBounds(minX, maxX, minY, maxY)
        }
    }

    private fun removeFloatingCharacter() {
        stopMovementLoop()
        dismissFeedMode()
        feedOverlayController = null
        wakeUp(resumeMovement = false)
        characterAnimator?.cancel()
        characterAnimator = null
        isCharacterAnimating = false
        isManualIdleActive = false
        isUserInteracting = false

        dismissInteractionMenu("removeFloatingCharacter")
        mainHandler.removeCallbacksAndMessages(null)

        val wm = windowManager
        if (wm != null) {
            activeEffectViews.toList().forEach { effectView ->
                removeEffectView(wm, effectView)
            }
        }
        activeEffectViews.clear()

        screenReceiver?.let { unregisterReceiver(it) }
        screenReceiver = null
        monkeyCompanion?.detach()
        monkeyCompanion = null

        filamentRenderer?.destroy()
        filamentRenderer = null
        monkeySounds?.release()
        monkeySounds = null

        overlayView?.let { view ->
            try {
                windowManager?.removeView(view)
            } catch (e: Exception) {
                Log.e(TAG, "Failed to remove overlay view", e)
            }
        }
        overlayView = null
        overlayParams = null
        windowManager = null
    }

    override fun onDestroy() {
        isRunning = false
        removeFloatingCharacter()
        stopForeground(STOP_FOREGROUND_REMOVE)
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? {
        return null
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Virtual Companion Service",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Keeps your Virtual Companion active on screen"
            }
            val manager = getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(): Notification {
        val openAppIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            this,
            0,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("Virtual Companion is running")
            .setContentText("Tap to return to Virtual Companion settings")
            .setSmallIcon(R.drawable.ic_companion_notification)
            .setContentIntent(pendingIntent)
            .setOngoing(true)
            .build()
    }
}