package com.example.virtualcompanion.service

import android.content.Context
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.RectF
import android.util.Log
import android.view.Choreographer
import android.view.View
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import kotlin.math.min

/** What the monkey says: shows a [MonkeySpeechCard] above its head in a window of its own. */
internal class MonkeySpeech(private val context: Context, private val windowManager: WindowManager) : Choreographer.FrameCallback {
    private companion object {
        const val TAG = "MonkeySpeech"
        const val WIDTH = 312f

        /** About 30 pictures a second are enough while it only floats a little. */
        const val CALM_NS = 28_000_000L
    }

    private val density = context.resources.displayMetrics.density
    private var card: MonkeySpeechCard? = null

    /** The card before, while it turns into the new one. */
    private var old: MonkeySpeechCard? = null
    private var last = 0L

    /** One card after the other stays at the same place, also if the monkey has moved a little. */
    private class Tip(val x: Float, val above: Float, val below: Float)

    private var tip = Tip(0f, 0f, 0f)

    /** Opens with the pointer at [tipX], [tipAbove], or at [tipBelow] if there is no room above. Replaces what was said before. */
    fun say(
        speech: Speech, tipX: Float, tipAbove: Float, tipBelow: Float, screenWidth: Int, topEdge: Int, onTap: (() -> Unit)?
    ) {
        val before = card?.takeIf { !it.isClosing }
        if (before == null) tip = Tip(tipX, tipAbove, tipBelow)
        show(speech, tip, before, screenWidth, topEdge, onTap)
    }

    private fun show(
        speech: Speech, tip: Tip, before: MonkeySpeechCard?, screenWidth: Int, topEdge: Int, onTap: (() -> Unit)?
    ) {
        val margin = MonkeySpeechCard.MARGIN * density
        val w = min(WIDTH * density + 2 * margin, screenWidth.toFloat()).toInt()
        val left = (tip.x - w / 2f).coerceIn(0f, (screenWidth - w).toFloat())
        val new = MonkeySpeechCard(context, speech, onTap)
        new.measure(
            View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
        )
        val h = new.measuredHeight
        val below = tip.above - h + margin + new.roomAbove < topEdge
        val params = WindowManager.LayoutParams(
            w, h, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                    WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
            PixelFormat.TRANSLUCENT
        ).apply {
            fromScreenCorner()
            x = left.toInt()
            y = (if (below) tip.below - margin - new.roomAbove else tip.above - h + margin).toInt()
            title = "Monkey speech"
        }
        new.point(tip.x - left, below)
        take(old)
        old = null
        // the one can only turn into the other if both are on the same side of the monkey
        val place = before?.layoutParams as? WindowManager.LayoutParams
        val isSameEdge = place != null && (if (below) place.y == params.y else place.y + place.height == params.y + params.height)
        if (isSameEdge) old = before else take(card)
        card = null
        try {
            windowManager.addView(new, params)
            card = new
            new.open(after = old)
            new.sendAccessibilityEvent(AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED)
            last = 0L
            run()
        } catch (e: Exception) {
            Log.e(TAG, "Failed to say something", e)
            take(old)
            old = null
        }
    }

    /** Lets the card shrink back into its pointer. */
    fun close() {
        card?.close()
    }

    fun remove() {
        Choreographer.getInstance().removeFrameCallback(this)
        take(old)
        take(card)
        old = null
        card = null
    }

    private fun take(view: View?) {
        if (view == null) return
        try {
            windowManager.removeView(view)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to remove what was said", e)
        }
    }

    private fun run() {
        Choreographer.getInstance().removeFrameCallback(this)
        Choreographer.getInstance().postFrameCallback(this)
    }

    override fun doFrame(now: Long) {
        if (old == null && card?.isCalm == true && now - last < CALM_NS) return run()
        val dt = if (last == 0L) 0.008f else ((now - last) / 1e9).toFloat().coerceIn(0f, 0.05f)
        last = now
        old?.let {
            it.step(dt)
            if (it.isOver) {
                card?.takeOver()
                old = null
                // not from inside the frame of the view itself
                it.post { take(it) }
            }
        }
        val card = card ?: return
        card.step(dt)
        if (card.isOver) {
            this.card = null
            card.post { take(card) }
            return
        }
        run()
    }
}

/** A card with round corners and a soft pointer at [tipX], on its upper edge if it hangs [below] the monkey. */
internal fun Path.bubble(rect: RectF, tipX: Float, below: Boolean, radius: Float, pointer: Float, density: Float) {
    rewind()
    addRoundRect(rect, radius, radius, Path.Direction.CW)
    val b = 11f * density
    val x = tipX.coerceIn(rect.left + radius + b, rect.right - radius - b)
    val edge = if (below) rect.top else rect.bottom
    val dir = if (below) -1f else 1f
    op(Path().apply {
        moveTo(x - b * 1.35f, edge - dir * density)
        quadTo(x - b * 0.55f, edge, x - b * 0.28f, edge + dir * pointer * 0.72f)
        quadTo(x, edge + dir * pointer * 1.18f, x + b * 0.28f, edge + dir * pointer * 0.72f)
        quadTo(x + b * 0.55f, edge, x + b * 1.35f, edge - dir * density)
        close()
    }, Path.Op.UNION)
}
