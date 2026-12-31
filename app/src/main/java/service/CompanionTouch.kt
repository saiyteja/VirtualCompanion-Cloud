package com.example.virtualcompanion.service

import android.annotation.SuppressLint
import android.os.Build
import android.view.GestureDetector
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.ViewConfiguration
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.hypot

/** Turns fingers on the character window into dragging, pinching, taps and long presses. */
internal class CompanionTouch(
    private val window: CompanionWindow,
    private val size: CompanionSize,
    private val character: CompanionCharacter
) {
    private companion object {
        const val CATCH_UP_MS = 70f
    }

    private val params = window.params
    private val touchSlop = ViewConfiguration.get(window.context).scaledTouchSlop

    private var initialX = 0
    private var initialY = 0
    private var initialTouchX = 0f
    private var initialTouchY = 0f
    private var isDragging = false

    /** One finger has picked the character up, and it was not put down yet; maybe two fingers change its size now. */
    private var isHeld = false

    /** So far the character still is behind the finger that picked it up after leaving its body. */
    private var lagX = 0f
    private var lagY = 0f
    private var draggedAt = 0L

    private val scaleDetector = ScaleGestureDetector(
        window.context,
        object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
            override fun onScale(detector: ScaleGestureDetector): Boolean {
                if (character.isBusy) return false
                if (size.scaleBy(detector.scaleFactor)) resize()
                return true
            }

            override fun onScaleEnd(detector: ScaleGestureDetector) = size.save()
        }
    ).apply {
        // else a tap with a stroke after it, as in petting, would change the size with one finger
        isQuickScaleEnabled = false
    }

    private val gestureDetector = GestureDetector(
        window.context,
        object : GestureDetector.SimpleOnGestureListener() {
            override fun onSingleTapUp(e: MotionEvent): Boolean {
                character.onTap()
                return true
            }

            override fun onSingleTapConfirmed(e: MotionEvent): Boolean {
                character.onSingleTap()
                return true
            }

            override fun onDoubleTap(e: MotionEvent): Boolean {
                character.onDoubleTap()
                return true
            }

            override fun onLongPress(e: MotionEvent) {
                if (character.isBusy) return
                isDragging = false
                character.onLongPress()
            }
        }
    )

    @SuppressLint("ClickableViewAccessibility")
    fun attach() = window.view.setOnTouchListener { _, event ->
        onTouch(event)
        true
    }

    /** A size chosen on the settings page: the feet stay where they are. */
    fun applySize() {
        if (!size.load()) return
        params.y -= size.heightPx - params.height
        params.x -= (size.widthPx - params.width) / 2
        params.width = size.widthPx
        params.height = size.heightPx
        keepOnScreen(params.x, params.y)
        character.onResized()
        window.update()
    }

    /** The new size grows around the middle of the window and stays on the screen. */
    private fun resize() {
        val oldWidthPx = params.width
        val oldHeightPx = params.height
        params.width = size.widthPx
        params.height = size.heightPx
        params.x -= (params.width - oldWidthPx) / 2
        params.y -= (params.height - oldHeightPx) / 2
        keepOnScreen(params.x, params.y)
        character.onResized()
        window.update()
    }

    private fun keepOnScreen(x: Int, y: Int) {
        val bounds = window.bounds()
        params.x = x.coerceIn(bounds.minX, bounds.maxX)
        params.y = y.coerceIn(bounds.minY, bounds.maxY)
    }

    private fun onTouch(event: MotionEvent) {
        // counted on the screen, because the window moves and changes its width under the finger
        val onScreen = MotionEvent.obtain(event)
        onScreen.offsetLocation(event.rawX - event.x, event.rawY - event.y)
        scaleDetector.onTouchEvent(onScreen)
        if (event.pointerCount == 1 && !scaleDetector.isInProgress) gestureDetector.onTouchEvent(onScreen)
        onScreen.recycle()

        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                window.isTouched = true
                initialX = params.x
                initialY = params.y
                initialTouchX = event.rawX
                initialTouchY = event.rawY
                isDragging = false
                isHeld = false
                character.onTouchDown(event.rawX - params.x, event.rawY - params.y)
            }
            MotionEvent.ACTION_POINTER_DOWN -> {
                // two fingers change the size; without this the first one would still count as a long press
                cancelTap(event)
                character.onTouchEnd()
                window.isTouched = true
                isDragging = false
            }
            MotionEvent.ACTION_MOVE -> {
                if (!character.isBusy && !scaleDetector.isInProgress && event.pointerCount == 1) {
                    val deltaX = event.rawX - initialTouchX
                    val deltaY = event.rawY - initialTouchY
                    if (isDragging || !character.onRub(event.rawX - params.x, event.rawY - params.y, hypot(deltaX, deltaY))) {
                        drag(deltaX, deltaY, event.eventTime)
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
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> release()
        }
    }

    /** The finger is gone, or the character disappears under it. */
    fun release() {
        val wasHeld = isHeld
        isDragging = false
        isHeld = false
        window.isTouched = false
        character.onTouchEnd()
        if (wasHeld) character.onDragEnd()
    }

    private fun cancelTap(event: MotionEvent) {
        val cancel = MotionEvent.obtain(event)
        cancel.action = MotionEvent.ACTION_CANCEL
        gestureDetector.onTouchEvent(cancel)
        cancel.recycle()
    }

    private fun drag(deltaX: Float, deltaY: Float, time: Long) {
        if (!isDragging && (abs(deltaX) > touchSlop || abs(deltaY) > touchSlop)) {
            isDragging = true
            isHeld = true
            if (character.movesWhileTouched) {
                // it may have walked on since the finger came down, and the finger may have rubbed it first: it catches up
                initialX = params.x
                initialY = params.y
                lagX = deltaX
                lagY = deltaY
                draggedAt = time
            }
            character.onDragStart()
        }
        if (isDragging) {
            val left = exp(-(time - draggedAt) / CATCH_UP_MS)
            draggedAt = time
            lagX *= left
            lagY *= left
            keepOnScreen(initialX + (deltaX - lagX).toInt(), initialY + (deltaY - lagY).toInt())
            window.update()
        }
    }
}
