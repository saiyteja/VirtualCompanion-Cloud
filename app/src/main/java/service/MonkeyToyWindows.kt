package com.example.virtualcompanion.service

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.SweepGradient
import android.util.Log
import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowManager
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/**
 * Draws what [MonkeyPlay] lets fly. Each thing has a small window of its own, so only the toy itself can be touched and the
 * apps beside it stay usable.
 */
class MonkeyToyWindows(
    private val context: Context,
    private val windowManager: WindowManager,
    private val picture: (MonkeyToy) -> Bitmap,
    private val play: MonkeyPlay
) {
    private companion object {
        const val TAG = "MonkeyToyWindows"

        /** Small toys can be hit within this size, in dp. */
        const val SMALLEST_TOUCH = 44f

        /** A shorter touch than this is a tap and not a throw. */
        const val TAP_MS = 220L
        const val GROWS_SEC = 0.25f
        const val SHREDS = 9
    }

    private val density = context.resources.displayMetrics.density
    private val slop = ViewConfiguration.get(context).scaledTouchSlop
    private val views = mutableMapOf<ToyThing, ToyView>()

    /** Shows everything at its place. [unit] is the height of the monkey in pixels. */
    fun show(things: List<ToyThing>, unit: Float) {
        if (things.isEmpty() && views.isEmpty()) return
        val gone = views.keys.filter { it !in things }
        gone.forEach { remove(it) }
        for (thing in things) (views[thing] ?: add(thing) ?: continue).show(unit)
    }

    fun clear() = views.keys.toList().forEach { remove(it) }

    private fun add(thing: ToyThing): ToyView? {
        val view = ToyView(thing)
        return try {
            windowManager.addView(view, view.params)
            views[thing] = view
            view
        } catch (e: Exception) {
            Log.e(TAG, "Failed to show a toy", e)
            null
        }
    }

    private fun remove(thing: ToyThing) {
        val view = views.remove(thing) ?: return
        view.stop()
        try {
            windowManager.removeView(view)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to remove a toy", e)
        }
    }

    private inner class ToyView(private val thing: ToyThing) : View(context) {
        /** The balloon leans, and the pieces of a burst one need room. */
        private val side = maxOf(
            thing.radius * when (thing.kind) {
                MonkeyToy.BALL -> 2.06f
                MonkeyToy.BALLOON -> 3.0f
                MonkeyToy.BUBBLES -> 2.7f
            }, SMALLEST_TOUCH * density
        ).toInt()
        val params = WindowManager.LayoutParams(
            side, side,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                    WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            fromScreenCorner()
            x = Math.round(thing.x - side / 2f)
            y = Math.round(thing.y - side / 2f)
            title = "Monkey toy"
        }
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        private val target = RectF()
        private val bitmap = if (thing.kind == MonkeyToy.BUBBLES) null else picture(thing.kind)
        private val skin = if (thing.kind == MonkeyToy.BUBBLES) Skin(thing.radius) else null
        private val light = if (thing.kind == MonkeyToy.BALL) Paint(Paint.ANTI_ALIAS_FLAG).apply {
            val r = thing.radius
            shader = RadialGradient(
                0.30f * r, -0.40f * r, 1.50f * r,
                intArrayOf(0x66FFFFFF, 0x1FFFFFFF, 0x00000000, 0x4D10204A), floatArrayOf(0f, 0.22f, 0.50f, 1f), Shader.TileMode.CLAMP
            )
        } else null
        private var drawnTurn = Float.NaN
        private var drawnSize = Float.NaN
        private var tracker: VelocityTracker? = null
        private var downX = 0f
        private var downY = 0f
        private var gripX = 0f
        private var gripY = 0f
        private var unit = 1f

        init {
            contentDescription = thing.kind.label
        }

        fun stop() {
            tracker?.recycle()
            tracker = null
        }

        fun show(unit: Float) {
            this.unit = unit
            val wanted = if (thing.isShown) VISIBLE else GONE
            if (visibility != wanted) visibility = wanted
            val size = when {
                thing.hasBurst -> -thing.goneFor
                thing.isLeaving -> (1f - thing.goneFor / ToyThing.GONE_SEC).coerceAtLeast(0f)
                thing.kind == MonkeyToy.BUBBLES -> 0.35f + 0.65f * (thing.age / GROWS_SEC).coerceAtMost(1f)
                else -> 1f
            }
            if (size != drawnSize || abs(thing.turn - drawnTurn) > 0.3f || drawnTurn.isNaN()) {
                drawnSize = size
                drawnTurn = thing.turn
                invalidate()
            }
            val x = Math.round(thing.x - side / 2f)
            val y = Math.round(thing.y - side / 2f)
            val flags = if (thing.canBeTouched) params.flags and WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE.inv()
            else params.flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
            if (x == params.x && y == params.y && flags == params.flags) return
            params.x = x
            params.y = y
            params.flags = flags
            try {
                windowManager.updateViewLayout(this, params)
            } catch (_: Exception) {
            }
        }

        override fun onDraw(canvas: Canvas) {
            canvas.translate(width / 2f, height / 2f)
            if (thing.hasBurst) return drawPieces(canvas, (thing.goneFor / ToyThing.GONE_SEC).coerceIn(0f, 1f))
            val r = thing.radius
            canvas.scale(drawnSize, drawnSize)
            canvas.save()
            canvas.rotate(thing.turn)
            when (thing.kind) {
                MonkeyToy.BALL -> target.set(-r, -r, r, r)
                MonkeyToy.BALLOON -> target.set(-r, -ToyThing.BALLOON_ABOVE * r, r, ToyThing.BALLOON_BELOW * r)
                MonkeyToy.BUBBLES -> Unit
            }
            bitmap?.let { canvas.drawBitmap(it, null, target, paint) }
            skin?.draw(canvas)
            canvas.restore()
            // the light does not turn with the ball
            light?.let { canvas.drawCircle(0f, 0f, r * 0.995f, it) }
        }

        /** Shreds of the balloon or drops of the bubble. */
        private fun drawPieces(canvas: Canvas, t: Float) {
            val isBalloon = thing.kind == MonkeyToy.BALLOON
            val r = thing.radius
            val out = r * (0.75f + 0.55f * (1f - (1f - t) * (1f - t)))
            paint.color = if (isBalloon) thing.kind.tint else 0xFFBFD9FF.toInt()
            paint.alpha = (255 * (1f - t * t)).toInt()
            for (i in 0 until SHREDS) {
                val a = (2 * PI * i / SHREDS + 0.5 * sin(i * 7.0)).toFloat()
                val far = out * (0.85f + 0.15f * sin(i * 5f))
                canvas.save()
                canvas.translate(cos(a) * far, sin(a) * far + if (isBalloon) 0.35f * r * t * t else 0f)
                if (isBalloon) {
                    canvas.rotate(Math.toDegrees(a.toDouble()).toFloat() + 140f * t)
                    target.set(-0.20f * r, -0.08f * r, 0.20f * r, 0.08f * r)
                    canvas.drawOval(target, paint)
                } else canvas.drawCircle(0f, 0f, 0.07f * r * (1f - 0.5f * t) + 0.5f * density, paint)
                canvas.restore()
            }
        }

        override fun performClick(): Boolean {
            super.performClick()
            play.onTap(thing, 0f)
            return true
        }

        override fun onTouchEvent(event: MotionEvent): Boolean {
            val offset = ((event.x - width / 2f) / thing.radius).coerceIn(-1f, 1f)
            if (thing.kind != MonkeyToy.BALL) {
                // they answer as soon as the finger touches them
                if (event.actionMasked == MotionEvent.ACTION_DOWN) play.onTap(thing, offset)
                return true
            }
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    if (!thing.canBeTouched) return false
                    downX = event.rawX
                    downY = event.rawY
                    gripX = thing.x - downX
                    gripY = thing.y - downY
                    stop()
                    tracker = VelocityTracker.obtain()
                    track(event)
                    play.onHeld(thing)
                }
                MotionEvent.ACTION_MOVE -> {
                    track(event)
                    if (thing.isHeld) {
                        thing.x = event.rawX + gripX
                        thing.y = event.rawY + gripY
                    }
                }
                MotionEvent.ACTION_UP -> {
                    track(event)
                    val isTap = event.eventTime - event.downTime < TAP_MS &&
                            hypot(event.rawX - downX, event.rawY - downY) < slop
                    val v = tracker
                    v?.computeCurrentVelocity(1000)
                    if (isTap) play.onTap(thing, offset)
                    else play.onReleased(thing, (v?.xVelocity ?: 0f) / unit, (v?.yVelocity ?: 0f) / unit)
                    stop()
                }
                MotionEvent.ACTION_CANCEL -> {
                    play.onReleased(thing, 0f, 0f)
                    stop()
                }
            }
            return true
        }

        /** The window moves with the finger, so only places on the screen count. */
        private fun track(event: MotionEvent) {
            val copy = MotionEvent.obtain(event)
            copy.setLocation(event.rawX, event.rawY)
            tracker?.addMovement(copy)
            copy.recycle()
        }
    }

    /** The coloured skin of a soap bubble. */
    private class Skin(private val r: Float) {
        private val body = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                0f, 0f, r, intArrayOf(0x14FFFFFF, 0x1ABFE3FF, 0x52A9C8FF, 0x8CC7B6FF.toInt()),
                floatArrayOf(0f, 0.62f, 0.88f, 1f), Shader.TileMode.CLAMP
            )
        }
        private val rim = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 0.085f * r
            shader = SweepGradient(
                0f, 0f, intArrayOf(
                    0xD9FF9BD2.toInt(), 0xD9FFE08A.toInt(), 0xD98DF0D0.toInt(), 0xD97FC4FF.toInt(), 0xD9B59BFF.toInt(), 0xD9FF9BD2.toInt()
                ), null
            )
        }
        private val shine = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
        private val oval = RectF()

        fun draw(canvas: Canvas) {
            canvas.drawCircle(0f, 0f, r * 0.96f, body)
            canvas.drawCircle(0f, 0f, r * 0.93f, rim)
            canvas.save()
            canvas.rotate(-42f)
            shine.alpha = 225
            oval.set(-0.26f * r, -0.76f * r, 0.26f * r, -0.50f * r)
            canvas.drawOval(oval, shine)
            shine.alpha = 130
            oval.set(-0.13f * r, 0.60f * r, 0.13f * r, 0.72f * r)
            canvas.drawOval(oval, shine)
            canvas.restore()
        }
    }
}
