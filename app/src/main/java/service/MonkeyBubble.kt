package com.example.virtualcompanion.service

import android.content.Context
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.Typeface
import android.os.SystemClock
import android.util.Log
import android.view.Choreographer
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.widget.Button
import android.widget.FrameLayout
import kotlin.math.max
import kotlin.math.min

/** The foods of the bubble; [file] is also the start of the node names in blue-monkey.glb. */
enum class MonkeyFood(val file: String, val label: String, val tint: Int) {
    BANANA("banana", "Banana", 0xFFFFD84D.toInt()),
    APPLE("apple", "Apple", 0xFFFF6B5E.toInt()),
    MELON("melon", "Melon", 0xFF5FCB71.toInt()),
    COOKIE("cookie", "Cookie", 0xFFD9A066.toInt())
}

/**
 * The small bubble above the monkey. First it offers Food and Sleep; after Food the same bubble grows and shows the
 * foods. It can also open with the foods or with the toys at once ([Kind]). Everything moves on springs, so it can be tapped, changed and closed at any moment.
 */
class MonkeyBubble(
    private val context: Context,
    private val windowManager: WindowManager,
    private val picture: (MonkeyFood) -> Bitmap,
    private val toyPicture: (MonkeyToy?) -> Bitmap,
    private val onSound: (MonkeySound) -> Unit,
    private val listener: Listener
) {
    interface Listener {
        fun onFoodListOpened()

        /** [x] and [y] are the middle of the tapped picture and [size] its height, in window pixels of the overlays. */
        fun onFood(food: MonkeyFood, x: Float, y: Float, size: Float)
        fun onSleep()

        /** Null stands for the tricks. */
        fun onToy(toy: MonkeyToy?)

        /** The bubble closed without a choice. */
        fun onDismissed()
    }

    enum class Kind { HOME, FOODS, TOYS }

    companion object {
        private const val TAG = "MonkeyBubble"
        private const val WINDOW_WIDTH = 324f
        private const val WINDOW_HEIGHT = 156f
        private const val CARD_HEIGHT = 108f
        private const val POINTER = 11f
        private const val MARGIN = 12f
        private const val TILE_WIDTH = 70f
        private const val PADDING = 8f
        private const val EDGE = 8f
        private const val HOME_WIDTH = 2 * TILE_WIDTH + 2 * PADDING
        private const val LIST_WIDTH = 4 * TILE_WIDTH + 2 * PADDING
    }

    private val density = context.resources.displayMetrics.density
    private var root: BubbleView? = null

    val isOpen: Boolean
        get() = root?.closing == false

    /** Opens the bubble with its pointer at [tipX], [tipAbove]; [tipBelow] is used when there is no room above. */
    fun open(tipX: Float, tipAbove: Float, tipBelow: Float, screenWidth: Int, topEdge: Int, kind: Kind = Kind.HOME) {
        remove()
        val w = min(WINDOW_WIDTH * density, screenWidth.toFloat())
        val h = WINDOW_HEIGHT * density
        val below = tipAbove - h + MARGIN * density < topEdge
        val left = (tipX - w / 2f).coerceIn(0f, screenWidth - w)
        val top = if (below) tipBelow - MARGIN * density else tipAbove - h + MARGIN * density
        val params = WindowManager.LayoutParams(
            w.toInt(), h.toInt(),
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                    WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH or
                    WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            fromScreenCorner()
            x = left.toInt()
            y = top.toInt()
            title = "Monkey bubble"
        }
        val view = BubbleView(params, tipX - params.x, below, kind)
        try {
            windowManager.addView(view, params)
            root = view
            view.start()
        } catch (e: Exception) {
            Log.e(TAG, "Failed to show the bubble", e)
        }
    }

    /** Lets the bubble shrink back into its pointer. */
    fun close() {
        root?.close()
    }

    fun remove() {
        val view = root ?: return
        root = null
        view.stop()
        try {
            windowManager.removeView(view)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to remove the bubble", e)
        }
    }

    private inner class BubbleView(
        private val params: WindowManager.LayoutParams,
        private val tipX: Float,
        private val below: Boolean,
        kind: Kind
    ) : FrameLayout(context), Choreographer.FrameCallback {
        private val dark = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
                Configuration.UI_MODE_NIGHT_YES
        private val card = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (dark) 0xFF2C2C2E.toInt() else Color.WHITE
            setShadowLayer(9f * density, 0f, 3f * density, if (dark) 0x80000000.toInt() else 0x33000000)
        }
        private val shape = Path()
        private val rect = RectF()
        private val openness = Spring(0f, 0.36f, 0.72f)
        private val cardWidth = Spring((if (kind == Kind.HOME) HOME_WIDTH else LIST_WIDTH) * density, 0.38f, 0.80f)
        private val home = listOf(
            Tile("Food", 0xFFFF6B5E.toInt(), picture(MonkeyFood.APPLE)) { openFoods() },
            Tile("Sleep", 0xFF7B6CF6.toInt(), null) { listener.onSleep(); close() }
        )
        private val list = if (kind == Kind.TOYS) {
            MonkeyToy.entries.map { toy -> Tile(toy.label, toy.tint, toyPicture(toy)) { listener.onToy(toy); close() } } +
                    Tile("Tricks", 0xFFFFC928.toInt(), toyPicture(null)) { listener.onToy(null); close() }
        } else MonkeyFood.entries.map { food ->
            Tile(food.label, food.tint, picture(food)) { throwFood(food) }
        }
        private var showsList = kind != Kind.HOME
        private var last = 0L
        private val openedAt = SystemClock.elapsedRealtime()
        var closing = false
            private set

        init {
            clipChildren = false
            setWillNotDraw(false)
            importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_YES
            (home + list).forEach { addView(it, LayoutParams((TILE_WIDTH * density).toInt(), (CARD_HEIGHT * density).toInt())) }
            list.forEach { it.visibility = INVISIBLE }
            appear(if (showsList) list else home, 0.05f)
            if (showsList) home.forEach { it.visibility = INVISIBLE }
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
            wake()
        }

        private fun wake() {
            last = 0L
            Choreographer.getInstance().removeFrameCallback(this)
            Choreographer.getInstance().postFrameCallback(this)
        }

        private fun appear(tiles: List<Tile>, delay: Float) = tiles.forEachIndexed { i, tile ->
            tile.visibility = VISIBLE
            tile.shown.jumpTo(0f)
            tile.wait = delay + 0.045f * i
        }

        private fun openFoods() {
            showsList = true
            home.forEach { it.shown.target = 0f; it.wait = 0f }
            cardWidth.target = min(LIST_WIDTH * density, width - 2 * EDGE * density)
            appear(list, 0.08f)
            listener.onFoodListOpened()
            wake()
        }

        private fun throwFood(food: MonkeyFood) {
            val tile = list[food.ordinal]
            listener.onFood(food, params.x + tile.x + tile.width / 2f, params.y + tile.y + tile.pictureY, tile.pictureSize)
            tile.visibility = INVISIBLE
            close()
        }

        override fun doFrame(now: Long) {
            val dt = if (last == 0L) 0.008f else ((now - last) / 1e9).toFloat().coerceIn(0f, 0.05f)
            last = now
            openness.step(dt)
            cardWidth.step(dt)
            var moving = !openness.resting || !cardWidth.resting
            (home + list).forEach { moving = it.step(dt) || moving }
            if (closing && openness.value < 0.12f) {
                // not from inside the frame of the view itself
                post { if (root === this) remove() }
                return
            }
            arrange()
            if (moving) Choreographer.getInstance().postFrameCallback(this)
        }

        private fun arrange() {
            val w = cardWidth.value
            val left = (tipX - w / 2f).coerceIn(EDGE * density, max(EDGE * density, width - w - EDGE * density))
            val top = if (below) (MARGIN + POINTER) * density else height - (MARGIN + POINTER + CARD_HEIGHT) * density
            rect.set(left, top, left + w, top + CARD_HEIGHT * density)
            val tipY = if (below) rect.top - POINTER * density else rect.bottom + POINTER * density
            // the whole bubble grows out of its pointer
            val k = openness.value
            pivotX = tipX
            pivotY = tipY
            val s = 0.35f + 0.65f * k
            scaleX = s
            scaleY = s
            alpha = (k * 1.6f).coerceIn(0f, 1f)
            place(home, HOME_WIDTH)
            place(list, LIST_WIDTH)
            shape.rewind()
            shape.addRoundRect(rect, 26f * density, 26f * density, Path.Direction.CW)
            val b = 11f * density
            val x = tipX.coerceIn(rect.left + 26f * density + b, rect.right - 26f * density - b)
            val edge = if (below) rect.top else rect.bottom
            val dir = if (below) -1f else 1f
            val pointer = Path().apply {
                moveTo(x - b * 1.35f, edge - dir * density)
                quadTo(x - b * 0.55f, edge, x - b * 0.28f, edge + dir * POINTER * density * 0.72f)
                quadTo(x, edge + dir * POINTER * density * 1.18f, x + b * 0.28f, edge + dir * POINTER * density * 0.72f)
                quadTo(x + b * 0.55f, edge, x + b * 1.35f, edge - dir * density)
                close()
            }
            shape.op(pointer, Path.Op.UNION)
            invalidate()
        }

        private fun place(tiles: List<Tile>, fullWidth: Float) {
            // on narrow screens the tiles move a little closer together
            val step = min(TILE_WIDTH * density, (cardWidth.target.coerceAtMost(fullWidth * density) - 2 * PADDING * density) / tiles.size)
            tiles.forEachIndexed { i, tile ->
                tile.x = rect.centerX() + (i - (tiles.size - 1) / 2f) * step - tile.width / 2f
                tile.y = rect.top
            }
        }

        override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
            super.onLayout(changed, l, t, r, b)
            arrange()
        }

        override fun onDraw(canvas: Canvas) {
            canvas.drawPath(shape, card)
        }

        /** While the card grows, the tiles only show inside it. */
        override fun dispatchDraw(canvas: Canvas) {
            canvas.save()
            canvas.clipPath(shape)
            super.dispatchDraw(canvas)
            canvas.restore()
        }

        override fun onInterceptTouchEvent(event: MotionEvent) = closing

        override fun onTouchEvent(event: MotionEvent): Boolean {
            val outside = event.action == MotionEvent.ACTION_OUTSIDE ||
                    (event.action == MotionEvent.ACTION_DOWN && !rect.contains(event.x, event.y))
            if (outside && !closing && SystemClock.elapsedRealtime() - openedAt > 250L) {
                close()
                listener.onDismissed()
            }
            return true
        }

        /** One choice: a soft tinted square with a picture, and its name below. */
        private inner class Tile(
            private val label: String,
            private val tint: Int,
            private val bitmap: Bitmap?,
            private val onChosen: () -> Unit
        ) : View(context) {
            val shown = Spring(0f, 0.34f, 0.68f)
            private val press = Spring(1f, 0.22f, 0.70f)
            var wait = -1f
            private val square = RectF()
            private val target = RectF()
            private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
            private val back = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = (tint and 0x00FFFFFF) or (if (dark) 0x4D000000 else 0x33000000)
            }
            private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = if (dark) 0xFFF2F2F7.toInt() else 0xFF1C1C1E.toInt()
                textAlign = Paint.Align.CENTER
                typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                textSize = min(12.5f * density * resources.configuration.fontScale, 16f * density)
            }
            private val moon = Path()
            val pictureY get() = square.centerY()
            val pictureSize get() = target.height()

            init {
                contentDescription = label
                isClickable = true
                isFocusable = true
                setOnClickListener {
                    if (closing || shown.target == 0f) return@setOnClickListener
                    performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                    onSound(MonkeySound.TAP)
                    onChosen()
                }
            }

            override fun getAccessibilityClassName(): CharSequence = Button::class.java.name

            fun step(dt: Float): Boolean {
                if (wait >= 0f) {
                    wait -= dt
                    if (wait < 0f) shown.target = if (this in home && showsList) 0f else 1f
                }
                shown.step(dt)
                press.step(dt)
                val s = (0.6f + 0.4f * shown.value) * press.value
                scaleX = s
                scaleY = s
                alpha = shown.value.coerceIn(0f, 1f)
                if (shown.resting && shown.target == 0f && wait < 0f) visibility = INVISIBLE
                return wait >= 0f || !shown.resting || !press.resting
            }

            override fun setPressed(pressed: Boolean) {
                super.setPressed(pressed)
                press.target = if (pressed) 0.90f else 1f
                wake()
            }

            override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
                val side = 58f * density
                square.set((w - side) / 2f, 12f * density, (w + side) / 2f, 12f * density + side)
                // the picture shows the food with much room around it
                val ph = side * 1.12f
                val pw = ph * 330f / 304f
                target.set(square.centerX() - pw / 2f, square.centerY() - ph / 2f, square.centerX() + pw / 2f, square.centerY() + ph / 2f)
                val r = side * 0.27f
                moon.rewind()
                moon.addCircle(square.centerX() - r * 0.08f, square.centerY() + r * 0.05f, r, Path.Direction.CW)
                moon.op(Path().apply { addCircle(square.centerX() + r * 0.48f, square.centerY() - r * 0.38f, r * 0.86f, Path.Direction.CW) }, Path.Op.DIFFERENCE)
            }

            override fun onDraw(canvas: Canvas) {
                canvas.drawRoundRect(square, 17f * density, 17f * density, back)
                if (bitmap != null) canvas.drawBitmap(bitmap, null, target, paint)
                else {
                    paint.color = if (dark) 0xFFA79BFF.toInt() else 0xFF6A5AF0.toInt()
                    canvas.drawPath(moon, paint)
                }
                canvas.drawText(label, width / 2f, square.bottom + 20f * density, text)
            }
        }
    }
}
