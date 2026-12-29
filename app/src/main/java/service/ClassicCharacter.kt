package com.example.virtualcompanion.service

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.AnimatorSet
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import android.widget.Toast
import kotlin.random.Random

/** The older characters: the orange creature (all versions) and the dog. */
internal class ClassicCharacter(
    private val window: CompanionWindow,
    private val onHide: () -> Unit
) : CompanionCharacter {

    private companion object {
        const val CLIMB_VIEW_YAW = 80f
        const val MOVE_TICK_MS = 33L
        const val SLEEP_ZZZ_INTERVAL_MS = 1800L
    }

    private val context = window.context
    private val model = window.model
    private val params = window.params
    private val renderer = window.renderer
    private val mainHandler = Handler(Looper.getMainLooper())

    private val animations = ClassicAnimations(window)
    private val effects = ClassicEffects(window)
    private val faces = OrangeFaces(model, renderer)
    private val movement: MovementController = MovementController { yaw, pitch -> turnTo(yaw, pitch) }

    private val menu = CompanionMenu(
        window,
        buildList {
            add(MenuOption.LOVE)
            add(MenuOption.FEED)
            add(MenuOption.SLEEP)
            add(MenuOption.PLAY)
            if (model.isOrange) add(MenuOption.EXPRESSIONS)
            add(MenuOption.IDLE)
            if (!model.isOrange) add(MenuOption.WALK)
            add(MenuOption.ATTACK)
            add(MenuOption.HIDE)
        },
        onOption = ::onMenuOption
    )

    private val feeding = FeedOverlayController(
        context = context,
        windowManager = window.wm,
        mainHandler = mainHandler,
        getCharacterParams = { params },
        onFoodDragMoved = { foodCenterX ->
            val charCenterX = params.x + params.width / 2f
            val yaw = ((foodCenterX - charCenterX) / (params.width * 0.8f) * 35f).coerceIn(-35f, 35f)
            renderer.setTargetOrientation(yaw, -6f)
        },
        onFoodEaten = ::eat,
        onTrayClosedWithoutEating = {
            isFeeding = false
            isManualIdle = wasManualIdleBeforeFeed
            applyOrientation()
        }
    )

    // Interaction state (separate from MovementController)
    private var isAnimating = false
    private var isManualIdle = false
    private var isFeeding = false
    private var wasManualIdleBeforeFeed = false
    private var isSleeping = false
    private var isFallingToSleep = false
    private var animator: AnimatorSet? = null
    private var sleepAnimator: AnimatorSet? = null
    private var zzzRunnable: Runnable? = null
    private var isLoopActive = false
    private var lastMoveTimeMs = 0L

    override val isBusy: Boolean
        get() = isAnimating
    override val movesWhileTouched = false

    // ------------------------------------------------------------ life cycle

    override fun prepare() {
        val bounds = window.bounds()
        params.x = when (movement.mode) {
            MovementMode.CLIMB_ONLY -> if (Random.nextBoolean()) bounds.minX else bounds.maxX
            MovementMode.WALK_AND_CLIMB,
            MovementMode.RANDOM,
            MovementMode.WALK_ONLY -> bounds.minX
        }
        params.y = bounds.maxY
        movement.initialize(params.x.toFloat(), params.y.toFloat())
        syncClipWithMovement()
    }

    override fun onShown(awayMs: Long?) {
        sleepAnimator?.resume()
        if (isLoopActive) return
        isLoopActive = true
        lastMoveTimeMs = SystemClock.elapsedRealtime()
        mainHandler.post(movementLoop)
        Log.d(LOG_TAG, "Movement state machine loop started")
    }

    /** It goes on where it was. [effects] shows nothing while the window is hidden. */
    override fun onHidden() {
        isLoopActive = false
        mainHandler.removeCallbacks(movementLoop)
        menu.dismiss()
        if (isFeeding && !isAnimating) {
            stopFeeding()
            applyOrientation()
        }
        sleepAnimator?.pause()
        effects.removeAll()
    }

    override fun stop() {
        isLoopActive = false
        mainHandler.removeCallbacks(movementLoop)
        stopFeeding()
        wakeUp(resumeMovement = false)
        animator?.cancel()
        animator = null
        menu.dismiss()
        mainHandler.removeCallbacksAndMessages(null)
        effects.removeAll()
    }

    // ------------------------------------------------------------ movement

    private val movementLoop = object : Runnable {
        override fun run() {
            if (!isLoopActive) return

            val now = SystemClock.elapsedRealtime()
            val dtMs = (now - lastMoveTimeMs).coerceIn(0L, 100L)
            lastMoveTimeMs = now

            if (window.isVisible && !window.isTouched && !isAnimating && !menu.isOpen) {
                if (isFallingToSleep) {
                    fallToSleep(dtMs)
                } else if (isSleeping || isManualIdle || isFeeding) {
                    standStill()
                } else {
                    walkOn(dtMs)
                }
            }

            mainHandler.postDelayed(this, MOVE_TICK_MS)
        }
    }

    private fun walkOn(dtMs: Long) {
        val moved = movement.update(dtMs, window.density, window.bounds())
        syncClipWithMovement()
        if (moved) {
            params.x = movement.posX.toInt()
            params.y = movement.posY.toInt()
            moveWindow()
        }
    }

    private fun standStill() {
        renderer.setWalking(false)
        renderer.setClimbing(false)
        if (!renderer.isAttackAnimationActive()) playDefaultClip()
    }

    private fun fallToSleep(dtMs: Long) {
        val bounds = window.bounds()
        if (params.y < bounds.maxY) {
            val fallSpeedPxPerSec = 520f * window.density
            val fallStep = (fallSpeedPxPerSec * (dtMs / 1000f)).toInt().coerceAtLeast(1)
            params.y = (params.y + fallStep).coerceAtMost(bounds.maxY)
            movement.syncPosition(params.x.toFloat(), params.y.toFloat())
            renderer.setWalking(false)
            renderer.setClimbing(false)
            playDefaultClip()
            moveWindow()
        } else {
            isFallingToSleep = false
            sleepHere()
        }
    }

    private fun moveWindow() {
        try {
            window.update()
        } catch (e: Exception) {
            Log.e(LOG_TAG, "Failed to update character position", e)
        }
    }

    private fun playDefaultClip(): Boolean = renderer.playAnimation(model.defaultClip, loop = true)

    private fun syncClipWithMovement() {
        if (renderer.isAttackAnimationActive()) return
        val state = movement.currentState

        if (model.hasMovementClips) {
            val clip = when (state) {
                is MovementState.WalkHorizontal -> "Walk"
                is MovementState.ClimbVertical -> if (state.direction < 0) "Climb_Up" else "Climb_Down"
                is MovementState.Idle, is MovementState.ReturnToBottom -> model.defaultClip
            }
            renderer.playAnimation(clip, loop = true)
            return
        }

        if (model.isOrange) {
            playDefaultClip()
            renderer.setWalking(state is MovementState.WalkHorizontal)
            renderer.setClimbing(state is MovementState.ClimbVertical)
            return
        }

        when (state) {
            is MovementState.Idle, is MovementState.ReturnToBottom -> renderer.playAnimation("idle", loop = true)
            is MovementState.WalkHorizontal, is MovementState.ClimbVertical ->
                renderer.playAnimation("walk", loop = true)
        }
    }

    // ------------------------------------------------------------ where it looks

    private fun turnTo(yaw: Float, pitch: Float) {
        if (model.isOrange && movement.currentState is MovementState.ClimbVertical) {
            faceWall(pitch)
        } else {
            renderer.setTargetOrientation(yaw, pitch)
        }
    }

    private fun faceWall(pitch: Float) {
        val bounds = window.bounds()
        val midX = (bounds.minX + bounds.maxX) / 2
        // Left half -> face left wall; right half -> face right wall
        val wallYaw = if (model.hasMovementClips) CLIMB_VIEW_YAW else 90f
        val facingYaw = if (params.x <= midX) -wallYaw else wallYaw
        renderer.setTargetOrientation(facingYaw, if (model.hasMovementClips) 0f else pitch)
    }

    private fun applyOrientation() {
        if (isManualIdle) {
            renderer.setTargetOrientation(0f, 0f)
        } else if (isSleeping) {
            renderer.setTargetOrientation(0f, 12f)
        } else {
            val (yaw, pitch) = movement.getOrientationForCurrentState()
            if (model.hasMovementClips && movement.currentState is MovementState.ClimbVertical) {
                faceWall(pitch)
            } else {
                renderer.setTargetOrientation(yaw, pitch)
            }
        }
    }

    // ------------------------------------------------------------ the user

    override fun onTap() = Unit

    override fun onSingleTap() {
        if (isSleeping || isFallingToSleep) {
            wakeUp(resumeMovement = true)
            toast("Yawn! Awake 😊")
            return
        }
        if (!isAnimating) reactToTap()
    }

    override fun onDoubleTap() {
        if (isSleeping || isFallingToSleep) wakeUp(resumeMovement = true)
        if (!isAnimating) reactToDoubleTap()
    }

    override fun onLongPress() {
        if (isSleeping || isFallingToSleep) menu.show() else popAndOpenMenu()
    }

    override fun onDragStart() = Unit

    override fun onDragEnd() {
        stopFeeding()
        wakeUp(resumeMovement = false)
        isManualIdle = false
        movement.resetToIdleAfterDrag(params.x.toFloat(), params.y.toFloat())
        syncClipWithMovement()
    }

    override fun onResized() = movement.syncPosition(params.x.toFloat(), params.y.toFloat())

    private fun reactToTap() {
        val reactions = listOf(
            "Woof! 😊" to -20f,
            "Happy! ✨" to 20f,
            "Curious! 👀" to -15f,
            "Hello! 👋" to 15f
        )
        val (message, yawAngle) = reactions[Random.nextInt(reactions.size)]
        Log.d(LOG_TAG, "Single Tap reaction: $message")
        toast(message)

        renderer.setTargetOrientation(yawAngle, -8f)
        mainHandler.postDelayed(::lookNormalAgain, 450L)
    }

    private fun reactToDoubleTap() {
        Log.d(LOG_TAG, "Double Tap special reaction triggered!")
        toast("Special Spin! 🌟")

        renderer.setTargetOrientation(-45f, -12f)
        mainHandler.postDelayed({
            if (!isSleeping && !isFallingToSleep) renderer.setTargetOrientation(45f, -12f)
        }, 250L)
        mainHandler.postDelayed(::lookNormalAgain, 550L)
    }

    private fun lookNormalAgain() {
        if (!isAnimating && !isSleeping && !isFallingToSleep && !isFeeding) applyOrientation()
    }

    private fun onMenuOption(option: MenuOption) {
        when (option) {
            MenuOption.LOVE -> love()
            MenuOption.FEED -> startFeeding()
            MenuOption.SLEEP -> goToSleep()
            MenuOption.PLAY -> play()
            MenuOption.EXPRESSIONS -> toast(faces.showNext())
            MenuOption.IDLE -> {
                endCurrentActivity()
                isManualIdle = true
                renderer.setWalking(false)
                renderer.setClimbing(false)
                renderer.setTargetOrientation(0f, 0f)
                if (!playDefaultClip()) toast("Clip '${model.defaultClip}' not found")
            }
            MenuOption.WALK -> {
                endCurrentActivity()
                if (!renderer.playAnimation("walk", loop = true)) toast("Clip 'walk' not found")
            }
            MenuOption.ATTACK -> {
                endCurrentActivity()
                if (model.isOrange && !renderer.hasAnimationClip("attack")) {
                    playDefaultClip()
                    toast("No dedicated attack clip on Orange Creature")
                } else if (!renderer.playAnimation("attack", loop = false)) {
                    toast("Clip 'attack' not found")
                }
            }
            MenuOption.HIDE -> onHide()
        }
    }

    private fun endCurrentActivity() {
        stopFeeding()
        wakeUp(resumeMovement = false)
        isManualIdle = false
    }

    private fun toast(text: String) = Toast.makeText(context, text, Toast.LENGTH_SHORT).show()

    // ------------------------------------------------------------ reactions of the whole window

    /** Runs [animation]; until it ends the character neither moves nor accepts touches. */
    private fun perform(animation: AnimatorSet, onStart: () -> Unit, onDone: () -> Unit, onEnd: () -> Unit = {}) {
        animation.addListener(object : AnimatorListenerAdapter() {
            override fun onAnimationStart(animation: Animator) = onStart()

            // Android also calls this after a cancel
            override fun onAnimationEnd(animation: Animator) {
                finish()
                onEnd()
            }

            override fun onAnimationCancel(animation: Animator) = finish()

            private fun finish() {
                isAnimating = false
                animator = null
                animations.reset()
                onDone()
            }
        })
        animator = animation
        animation.start()
    }

    private fun prepareToPerform() {
        isAnimating = true
        animator?.cancel()
    }

    /** Turns the character at the given times, as long as the reaction still runs. */
    private fun lookDuringReaction(vararg moments: Triple<Long, Float, Float>) {
        for ((delayMs, yaw, pitch) in moments) {
            mainHandler.postDelayed({ if (isAnimating) renderer.setTargetOrientation(yaw, pitch) }, delayMs)
        }
    }

    private fun popAndOpenMenu() {
        isAnimating = true
        menu.dismiss()
        animator?.cancel()
        perform(
            animations.squashAndPop(),
            onStart = { mainHandler.postDelayed({ effects.sparkles() }, 120L) },
            onDone = {},
            onEnd = { menu.show() }
        )
    }

    private fun play() {
        endCurrentActivity()
        prepareToPerform()
        perform(
            animations.play(),
            onStart = {
                renderer.setPlayCameraZoom(true)
                renderer.playAnimation(if (model.isOrange) model.defaultClip else "walk", loop = true)
                faces.wideEyes(2400L)
                renderer.setTargetOrientation(-25f, -10f)
                lookDuringReaction(
                    Triple(550L, 25f, -10f), Triple(1100L, -30f, -12f), Triple(1650L, 30f, -12f),
                    Triple(2200L, 0f, -15f)
                )
                mainHandler.postDelayed({ if (isAnimating) effects.sparkles() }, 2200L)
            },
            onDone = {
                renderer.setPlayCameraZoom(false)
                applyOrientation()
            }
        )
    }

    private fun love() {
        stopFeeding()
        wakeUp(resumeMovement = false)
        prepareToPerform()
        perform(
            animations.love(),
            onStart = {
                playDefaultClip()
                faces.happy(1500L)
                renderer.setTargetOrientation(-18f, -8f)
                effects.hearts()
                lookDuringReaction(
                    Triple(300L, 18f, -8f), Triple(600L, -12f, -6f), Triple(900L, 12f, -6f), Triple(1150L, 0f, -4f)
                )
            },
            onDone = ::applyOrientation
        )
    }

    // ------------------------------------------------------------ feeding

    private fun startFeeding() {
        wakeUp(resumeMovement = false)
        animator?.cancel()
        animator = null
        isAnimating = false

        wasManualIdleBeforeFeed = isManualIdle
        isFeeding = true
        renderer.setWalking(false)
        renderer.setClimbing(false)
        playDefaultClip()
        renderer.setTargetOrientation(0f, -4f)
        feeding.showTray()
    }

    private fun stopFeeding() {
        feeding.dismissAll()
        isFeeding = false
    }

    private fun eat(food: FoodItem) {
        prepareToPerform()
        toast("Yum! Loved the ${food.name}! ${food.emoji}")
        perform(
            animations.eat(),
            onStart = {
                playDefaultClip()
                faces.happy(1200L)
                renderer.setTargetOrientation(0f, 10f)
                effects.sparkles()
                lookDuringReaction(
                    Triple(280L, 0f, -6f), Triple(560L, 0f, 10f), Triple(840L, 0f, -6f), Triple(1080L, 0f, 0f)
                )
            },
            onDone = {
                isFeeding = false
                isManualIdle = wasManualIdleBeforeFeed
                applyOrientation()
            },
            onEnd = ::syncClipWithMovement
        )
    }

    // ------------------------------------------------------------ sleep

    private fun goToSleep() {
        if (isSleeping || isFallingToSleep) return

        stopFeeding()
        isManualIdle = false
        animator?.cancel()
        animator = null
        isAnimating = false
        stopSleepEffects()

        if (params.y < window.bounds().maxY) {
            isFallingToSleep = true
            renderer.setWalking(false)
            renderer.setClimbing(false)
            playDefaultClip()
            renderer.setTargetOrientation(0f, 0f)
        } else {
            sleepHere()
        }
    }

    private fun sleepHere() {
        if (isSleeping) return

        isFallingToSleep = false
        isSleeping = true
        effects.resetZs()

        renderer.setWalking(false)
        renderer.setClimbing(false)
        playDefaultClip()
        renderer.setTargetOrientation(0f, 12f)

        val lieDown = animations.lieDown()
        lieDown.addListener(object : AnimatorListenerAdapter() {
            override fun onAnimationEnd(animation: Animator) {
                if (isSleeping) {
                    sleepAnimator = animations.breatheAsleep().apply { start() }
                    startZs()
                }
            }
        })
        sleepAnimator = lieDown
        lieDown.start()
    }

    private fun startZs() {
        zzzRunnable?.let { mainHandler.removeCallbacks(it) }
        val runnable = object : Runnable {
            override fun run() {
                if (!isSleeping) return
                effects.nextZ()
                mainHandler.postDelayed(this, SLEEP_ZZZ_INTERVAL_MS)
            }
        }
        zzzRunnable = runnable
        mainHandler.post(runnable)
    }

    private fun stopSleepEffects() {
        zzzRunnable?.let { mainHandler.removeCallbacks(it) }
        zzzRunnable = null
        sleepAnimator?.cancel()
        sleepAnimator = null
        effects.removeZs()
    }

    private fun wakeUp(resumeMovement: Boolean) {
        if (!isSleeping && !isFallingToSleep) return

        isFallingToSleep = false
        isSleeping = false
        stopSleepEffects()
        animations.reset()

        if (resumeMovement) {
            isManualIdle = false
            syncClipWithMovement()
        }
        applyOrientation()
    }
}
