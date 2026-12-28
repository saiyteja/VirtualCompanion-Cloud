package com.example.virtualcompanion.service

import kotlin.math.abs
import kotlin.random.Random

/**
 * Represents what the companion is currently doing.
 * Future states like Jump and Fall can be added here cleanly.
 */
sealed class MovementState {
    data class Idle(val lookYaw: Float = 0f) : MovementState()
    data class WalkHorizontal(val direction: Int) : MovementState() // 1 = right, -1 = left
    data class ClimbVertical(val direction: Int) : MovementState()  // -1 = up, 1 = down
    data class ReturnToBottom(val lookYaw: Float = 0f) : MovementState() // Recovery state after mid-screen drag
}

/**
 * Configuration for future Settings UI support.
 */
enum class MovementMode {
    WALK_ONLY,
    CLIMB_ONLY,
    WALK_AND_CLIMB,
    RANDOM
}

data class MovementConfig(
    val mode: MovementMode = MovementMode.RANDOM,
    val speedDpPerSec: Float = 55f,
    val fallSpeedDpPerSec: Float = 260f,
    val minIdleDurationMs: Long = 1500L,
    val maxIdleDurationMs: Long = 2500L
)

data class MovementBounds(
    val minX: Int,
    val maxX: Int,
    val minY: Int,
    val maxY: Int
)

/**
 * Manages the fixed screen-edge movement state machine:
 * Bottom-left -> Bottom-right -> Top-right -> Bottom-right -> Bottom-left -> Top-left -> Bottom-left -> Idle -> Repeat.
 */
open class MovementController(
    private val config: MovementConfig = MovementConfig(),
    private val onOrientationChanged: (yawDegrees: Float, pitchDegrees: Float) -> Unit
) {
    companion object {
        private const val EDGE_GRAB_THRESHOLD_PX = 48f
        private const val BOTTOM_THRESHOLD_PX = 12f
    }

    val mode: MovementMode
        get() = config.mode

    var currentState: MovementState = MovementState.Idle()
        private set

    var posX: Float = 0f
        private set
    var posY: Float = 0f
        private set

    private var stateRemainingMs: Long = 0L
    private var resumeAfterDrag: Boolean = false
    private var lastKnownBounds: MovementBounds? = null

    open fun initialize(startX: Float, startY: Float) {
        posX = startX
        posY = startY
        resumeAfterDrag = false

        val initialState = when (config.mode) {
            MovementMode.CLIMB_ONLY -> MovementState.ClimbVertical(direction = -1)
            MovementMode.WALK_ONLY,
            MovementMode.WALK_AND_CLIMB,
            MovementMode.RANDOM -> MovementState.WalkHorizontal(direction = 1)
        }
        enterState(initialState)
    }

    fun syncPosition(x: Float, y: Float) {
        posX = x
        posY = y
    }

    /**
     * Called when the user releases the character after an actual drag.
     * - Middle of screen: enters ReturnToBottom immediately without idle delay (BUG-02).
     * - Side edge or bottom edge: enters Idle and resumes via chooseNextStateAfterDragIdle (BUG-04).
     */
    open fun resetToIdleAfterDrag(newX: Float, newY: Float) {
        posX = newX
        posY = newY

        val bounds = lastKnownBounds
        if (bounds != null) {
            val nearBottom = abs(posY - bounds.maxY) < BOTTOM_THRESHOLD_PX
            val distToLeft = abs(posX - bounds.minX)
            val distToRight = abs(posX - bounds.maxX)
            val nearSideEdge = distToLeft <= EDGE_GRAB_THRESHOLD_PX || distToRight <= EDGE_GRAB_THRESHOLD_PX
            val canGrabSideEdge = nearSideEdge && config.mode != MovementMode.WALK_ONLY

            if (!nearBottom && !canGrabSideEdge) {
                // Dropped in mid-screen (or WALK_ONLY above bottom): fall immediately
                resumeAfterDrag = false
                enterState(MovementState.ReturnToBottom(0f))
                return
            }
        }

        resumeAfterDrag = true
        enterState(MovementState.Idle(0f))
    }

    fun getOrientationForCurrentState(): Pair<Float, Float> {
        return when (val state = currentState) {
            is MovementState.Idle -> Pair(state.lookYaw, 0f)
            is MovementState.WalkHorizontal -> {
                val yaw = if (state.direction >= 0) 65f else -65f
                Pair(yaw, 0f)
            }
            is MovementState.ClimbVertical -> {
                val pitch = if (state.direction < 0) -18f else 18f
                val yaw = if (state.direction < 0) 55f else -55f
                Pair(yaw, pitch)
            }
            is MovementState.ReturnToBottom -> Pair(state.lookYaw, 15f)
        }
    }

    /**
     * Advances position and checks boundaries/idle timers.
     * Returns true if the position changed and WindowManager needs updating.
     */
    open fun update(dtMs: Long, density: Float, bounds: MovementBounds): Boolean {
        lastKnownBounds = bounds
        if (dtMs <= 0L) return false

        val step = config.speedDpPerSec * density * (dtMs / 1000f)
        val oldX = posX
        val oldY = posY

        when (val state = currentState) {
            is MovementState.Idle -> {
                stateRemainingMs -= dtMs
                if (stateRemainingMs <= 0L) {
                    if (resumeAfterDrag) {
                        resumeAfterDrag = false
                        chooseNextStateAfterDragIdle(bounds)
                    } else {
                        chooseNextStateAfterCycleIdle(bounds)
                    }
                }
            }
            is MovementState.WalkHorizontal -> {
                // Keep walking strictly along the bottom edge
                posY = bounds.maxY.toFloat()
                posX += state.direction * step

                if (state.direction > 0 && posX >= bounds.maxX) {
                    posX = bounds.maxX.toFloat()
                    onReachedBottomRight()
                } else if (state.direction < 0 && posX <= bounds.minX) {
                    posX = bounds.minX.toFloat()
                    onReachedBottomLeft()
                }
            }
            is MovementState.ClimbVertical -> {
                posY += state.direction * step

                if (state.direction < 0 && posY <= bounds.minY) {
                    // Reached top of the current edge -> reverse and climb down the SAME edge
                    posY = bounds.minY.toFloat()
                    enterState(MovementState.ClimbVertical(direction = 1))
                } else if (state.direction > 0 && posY >= bounds.maxY) {
                    // Reached bottom of the current edge
                    posY = bounds.maxY.toFloat()
                    onReachedBottomAfterClimb(bounds)
                }
            }
            is MovementState.ReturnToBottom -> {
                // Descend faster using fallSpeedDpPerSec (BUG-03)
                val fallStep = config.fallSpeedDpPerSec * density * (dtMs / 1000f)
                posY += fallStep
                if (posY >= bounds.maxY) {
                    posY = bounds.maxY.toFloat()
                    val nearRight = abs(posX - bounds.maxX) < BOTTOM_THRESHOLD_PX
                    val dir = if (nearRight) -1 else 1
                    enterState(MovementState.WalkHorizontal(direction = dir))
                }
            }
        }

        posX = posX.coerceIn(bounds.minX.toFloat(), bounds.maxX.toFloat())
        posY = posY.coerceIn(bounds.minY.toFloat(), bounds.maxY.toFloat())

        return posX.toInt() != oldX.toInt() || posY.toInt() != oldY.toInt()
    }

    private fun enterState(newState: MovementState) {
        currentState = newState
        stateRemainingMs = if (newState is MovementState.Idle) {
            Random.nextLong(config.minIdleDurationMs, config.maxIdleDurationMs + 1)
        } else {
            0L
        }
        val (yaw, pitch) = getOrientationForCurrentState()
        onOrientationChanged(yaw, pitch)
    }

    private fun onReachedBottomRight() {
        if (config.mode == MovementMode.WALK_ONLY) {
            enterState(MovementState.WalkHorizontal(direction = -1))
        } else {
            enterState(MovementState.ClimbVertical(direction = -1))
        }
    }

    private fun onReachedBottomLeft() {
        if (config.mode == MovementMode.WALK_ONLY) {
            enterState(MovementState.Idle(0f))
        } else {
            enterState(MovementState.ClimbVertical(direction = -1))
        }
    }

    private fun onReachedBottomAfterClimb(bounds: MovementBounds) {
        if (config.mode == MovementMode.CLIMB_ONLY) {
            enterState(MovementState.ClimbVertical(direction = -1))
            return
        }

        val nearRight = abs(posX - bounds.maxX) < abs(posX - bounds.minX)
        if (nearRight) {
            enterState(MovementState.WalkHorizontal(direction = -1))
        } else {
            enterState(MovementState.Idle(0f))
        }
    }

    private fun chooseNextStateAfterCycleIdle(bounds: MovementBounds) {
        when (config.mode) {
            MovementMode.CLIMB_ONLY -> enterState(MovementState.ClimbVertical(direction = -1))
            MovementMode.WALK_ONLY,
            MovementMode.WALK_AND_CLIMB,
            MovementMode.RANDOM -> {
                val nearRight = abs(posX - bounds.maxX) < BOTTOM_THRESHOLD_PX
                val dir = if (nearRight) -1 else 1
                enterState(MovementState.WalkHorizontal(direction = dir))
            }
        }
    }

    private fun chooseNextStateAfterDragIdle(bounds: MovementBounds) {
        val nearBottom = abs(posY - bounds.maxY) < BOTTOM_THRESHOLD_PX
        if (nearBottom) {
            val nearRight = abs(posX - bounds.maxX) < BOTTOM_THRESHOLD_PX
            val dir = if (nearRight) -1 else 1
            enterState(MovementState.WalkHorizontal(direction = dir))
            return
        }

        val distToLeft = abs(posX - bounds.minX)
        val distToRight = abs(posX - bounds.maxX)
        val nearSideEdge = distToLeft <= EDGE_GRAB_THRESHOLD_PX || distToRight <= EDGE_GRAB_THRESHOLD_PX

        if (nearSideEdge && config.mode != MovementMode.WALK_ONLY) {
            // Snap to nearest vertical edge and climb upward (BUG-04)
            posX = if (distToLeft <= distToRight) {
                bounds.minX.toFloat()
            } else {
                bounds.maxX.toFloat()
            }
            enterState(MovementState.ClimbVertical(direction = -1))
        } else {
            // Dropped in the middle of the screen (or WALK_ONLY mode): descend to bottom edge
            enterState(MovementState.ReturnToBottom(0f))
        }
    }
}