package com.example.virtualcompanion.service

import android.content.Context
import android.content.res.Configuration
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.util.Log
import android.util.TypedValue
import android.view.Choreographer
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.View
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import kotlin.math.max
import kotlin.math.min

/** What the monkey says: a small card with one or two lines above its head, and sometimes a few answers to choose from. */
internal class MonkeySpeech(private val context: Context, private val windowManager: WindowManager) {
    class Answer(val label: String, val onChosen: () -> Unit)

    private companion object {
        const val TAG = "MonkeySpeech"
        const val WIDTH = 300f
        const val MARGIN = 12f
        const val POINTER = 11f
        const val RADIUS = 24f
        const val PADDING = 18f
    }

    private val density = context.resources.displayMetrics.density
    private var card: Card? = null

    val isOpen: Boolean
        get() = card?.closing == false

    /** Opens with the pointer at [tipX], [tipAbove], or at [tipBelow] if there is no room above. Replaces what was said before. */
    fun say(
        title: String, text: String?, answers: List<Answer>, tipX: Float, tipAbove: Float, tipBelow: Float,
        screenWidth: Int, topEdge: Int, onTap: (() -> Unit)?
    ) {
        remove()
        val w = min((WIDTH + 2 * MARGIN) * density, screenWidth.toFloat()).toInt()
        val left = (tipX - w / 2f).coerceIn(0f, (screenWidth - w).toFloat())
        val new = Card(title, text, answers, onTap)
        new.measure(
            View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
        )
        val h = new.measuredHeight
        val below = tipAbove - h + MARGIN * density < topEdge
        new.point(tipX - left, below)
        val params = WindowManager.LayoutParams(
            w, h, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                    WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            fromScreenCorner()
            x = left.toInt()
            y = (if (below) tipBelow - MARGIN * density else tipAbove - h + MARGIN * density).toInt()
            this.title = "Monkey speech"
        }
        try {
            windowManager.addView(new, params)
            card = new
            new.start()
        } catch (e: Exception) {
            Log.e(TAG, "Failed to say something", e)
        }
    }

    /** Lets the card shrink back into its pointer. */
    fun close() {
        card?.close()
    }

    fun remove() {
        val old = card ?: return
        card = null
        old.stop()
        try {
            windowManager.removeView(old)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to remove what was said", e)
        }
    }

    private inner class Card(title: String, text: String?, answers: List<Answer>, onTap: (() -> Unit)?) :
        FrameLayout(context), Choreographer.FrameCallback {
        private val dark = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
                Configuration.UI_MODE_NIGHT_YES
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (dark) 0xFF2C2C2E.toInt() else Color.WHITE
            setShadowLayer(9f * density, 0f, 3f * density, if (dark) 0x80000000.toInt() else 0x33000000)
        }
        private val shape = Path()
        private val rect = RectF()
        private val openness = Spring(0f, 0.36f, 0.72f)
        private val content = LinearLayout(context)
        private var tipX = 0f
        private var below = false
        private var last = 0L
        var closing = false
            private set

        init {
            clipChildren = false
            setWillNotDraw(false)
            content.orientation = LinearLayout.VERTICAL
            content.addView(line(title, 17f, if (dark) 0xFFF2F2F7.toInt() else 0xFF1C1C1E.toInt(), "sans-serif-medium"))
            if (text != null) {
                content.addView(line(text, 15f, if (dark) 0xFFC7C7CC.toInt() else 0xFF48484A.toInt(), "sans-serif"), below(6f))
            }
            if (answers.isNotEmpty()) {
                val row = LinearLayout(context)
                answers.forEachIndexed { i, answer ->
                    row.addView(
                        pill(answer),
                        LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f).apply { if (i > 0) marginStart = px(8f) }
                    )
                }
                content.addView(row, below(14f))
            }
            val side = px(PADDING)
            content.setPadding(side, px(15f), side, px(16f))
            // the same room above and below, whichever side the pointer is on
            val edge = px(MARGIN)
            addView(content, LayoutParams(LayoutParams.MATCH_PARENT, WRAP_CONTENT).apply {
                setMargins(edge, px(MARGIN + POINTER), edge, px(MARGIN + POINTER))
            })
            if (onTap != null) content.setOnClickListener { if (!closing) onTap() }
        }

        private fun px(dp: Float) = (dp * density).toInt()

        private fun below(dp: Float) = LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, WRAP_CONTENT).apply { topMargin = px(dp) }

        private fun line(text: String, size: Float, color: Int, font: String) = TextView(context).apply {
            this.text = text
            setTextColor(color)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, size)
            typeface = Typeface.create(font, Typeface.NORMAL)
            setLineSpacing(0f, 1.08f)
        }

        private fun pill(answer: Answer) = object : TextView(context) {
            override fun getAccessibilityClassName(): CharSequence = Button::class.java.name

            override fun setPressed(pressed: Boolean) {
                super.setPressed(pressed)
                val s = if (pressed) 0.94f else 1f
                animate().scaleX(s).scaleY(s).duration = 90L
            }
        }.apply {
            text = answer.label
            gravity = Gravity.CENTER
            minHeight = px(48f)
            maxLines = 1
            setTextColor(if (dark) 0xFF8FC0FF.toInt() else 0xFF1A5FC8.toInt())
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            background = GradientDrawable().apply {
                cornerRadius = 24f * density
                setColor(if (dark) 0x336FAEFF else 0x1F1F6FE5)
            }
            setOnClickListener {
                if (closing) return@setOnClickListener
                performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                answer.onChosen()
            }
        }

        fun point(tipX: Float, below: Boolean) {
            this.tipX = tipX
            this.below = below
        }

        fun start() {
            openness.target = 1f
            Choreographer.getInstance().postFrameCallback(this)
            sendAccessibilityEvent(AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED)
        }

        fun stop() = Choreographer.getInstance().removeFrameCallback(this)

        fun close() {
            if (closing) return
            closing = true
            openness.target = 0f
            last = 0L
            stop()
            Choreographer.getInstance().postFrameCallback(this)
        }

        override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
            super.onLayout(changed, l, t, r, b)
            rect.set(content.left.toFloat(), content.top.toFloat(), content.right.toFloat(), content.bottom.toFloat())
            shape.bubble(rect, tipX, below, RADIUS * density, POINTER * density, density)
            show()
        }

        private fun show() {
            val k = openness.value
            pivotX = tipX.coerceIn(rect.left, max(rect.left, rect.right))
            pivotY = if (below) rect.top - POINTER * density else rect.bottom + POINTER * density
            scaleX = 0.35f + 0.65f * k
            scaleY = scaleX
            alpha = (k * 1.6f).coerceIn(0f, 1f)
        }

        override fun doFrame(now: Long) {
            val dt = if (last == 0L) 0.008f else ((now - last) / 1e9).toFloat().coerceIn(0f, 0.05f)
            last = now
            openness.step(dt)
            if (closing && openness.value < 0.12f) {
                // not from inside the frame of the view itself
                post { if (card === this) remove() }
                return
            }
            show()
            if (!openness.resting) Choreographer.getInstance().postFrameCallback(this)
        }

        override fun onDraw(canvas: Canvas) = canvas.drawPath(shape, paint)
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
