package com.example.virtualcompanion.service

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.content.res.Configuration
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.text.SpannableString
import android.text.Spanned
import android.text.TextUtils
import android.text.style.ForegroundColorSpan
import android.util.TypedValue
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.res.ResourcesCompat
import androidx.core.graphics.ColorUtils
import com.example.virtualcompanion.R
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/** Picture and colours of a card: the background runs from [top] to [bottom], and [accent] is for what matters most. */
enum class SpeechLook(val picture: String, val top: Int, val bottom: Int, val accent: Int, val isNight: Boolean = false) {
    STRETCH("stretch", 0xFFFFF0F6.toInt(), 0xFFFFC9E0.toInt(), 0xFFC2246F.toInt()),
    WATER("water", 0xFFEDF8FF.toInt(), 0xFFB9E0FF.toInt(), 0xFF0F66C4.toInt()),
    WINDOW("window", 0xFFEDFBF5.toInt(), 0xFFB4EBD9.toInt(), 0xFF0A7460.toInt()),
    PLANT("plant", 0xFFF3FBEA.toInt(), 0xFFC9EDB3.toInt(), 0xFF3A7A1F.toInt()),
    WALK("walk", 0xFFFFF3EF.toInt(), 0xFFFFCFC2.toInt(), 0xFFC23A22.toInt()),
    TEA("tea", 0xFFFFF6EA.toInt(), 0xFFFFD9B0.toInt(), 0xFFA84E12.toInt()),
    EYES("eyes", 0xFFF6F1FF.toInt(), 0xFFD8C9FF.toInt(), 0xFF6238D1.toInt()),
    BED("moon", 0xFF454AA0.toInt(), 0xFF1D2054.toInt(), 0xFFFFD978.toInt(), isNight = true),
    TIME_OVER("clock", 0xFFF1F4FF.toInt(), 0xFFC6D3FF.toInt(), 0xFF3B55E0.toInt()),
    MORE_TIME("sand", 0xFFF1F4FF.toInt(), 0xFFC6D3FF.toInt(), 0xFF3B55E0.toInt()),
    IDEA("bulb", 0xFFFFFBE2.toInt(), 0xFFFFE89A.toInt(), 0xFF8A5A00.toInt()),
    PROUD("trophy", 0xFFFFF9DF.toInt(), 0xFFFFDF85.toInt(), 0xFF8A5600.toInt());

    fun top(dark: Boolean): Int = if (dark && !isNight) ColorUtils.blendARGB(accent, 0xFF17181F.toInt(), 0.62f) else top

    fun bottom(dark: Boolean): Int = if (dark && !isNight) ColorUtils.blendARGB(accent, 0xFF101116.toInt(), 0.82f) else bottom

    fun accent(dark: Boolean): Int = if (dark && !isNight) ColorUtils.blendARGB(accent, Color.WHITE, 0.62f) else accent
}

/** What is on a card: a picture, one or two lines, sometimes [minutes] to choose from, and [buttons]. */
internal class Speech(
    val look: SpeechLook, val title: String, val text: String?,
    /** Of the app it is about, as a small sign on the picture. */
    val icon: Drawable? = null,
    /** These words of the [title] are coloured. */
    val marked: String? = null,
    val minutes: List<Int> = emptyList(), val onMinutes: (Int) -> Unit = {},
    val buttons: List<Button> = emptyList()
) {
    /** [isMain] is for the one that the monkey hopes for. */
    class Button(val label: String, val isMain: Boolean, val onClick: () -> Unit)
}

/**
 * The card itself. It grows out of its pointer, then the picture jumps in and the rest follows one after the other. All
 * movement comes from [step], which has to be called for every frame.
 */
@SuppressLint("ViewConstructor")
internal class MonkeySpeechCard(context: Context, private val speech: Speech, onTap: (() -> Unit)?) : FrameLayout(context) {
    companion object {
        /** Room around the card for its shadow and for what hangs over its edge, in dp. */
        const val MARGIN = 14f
        const val POINTER = 12f

        /** The confetti needs more room above. */
        const val CONFETTI_ROOM = 56f
        private const val RADIUS = 30f
        private const val PICTURE = 96f
        private const val OVER_THE_EDGE = 20f
        private const val PICTURE_AT = 0.03f
        private const val FIRST_AT = 0.07f
        private const val NEXT_AFTER = 0.055f
        private const val CONFETTI_AT = 0.16f
        private const val CONFETTI_SEC = 2.2f
        private val CONFETTI = intArrayOf(
            0xFFFF5D7A.toInt(), 0xFFFFC531.toInt(), 0xFF39A9F7.toInt(), 0xFF7A5CF0.toInt(), 0xFF48C774.toInt(), 0xFFFF8A3D.toInt()
        )
    }

    /** Something that comes in from below after [at] seconds. */
    private inner class Part(val view: View, val at: Float) {
        val spring = Spring(0f, 0.42f, 0.74f)

        fun show() {
            view.alpha = (spring.value * 1.3f).coerceIn(0f, 1f) * contentAlpha
            view.translationY = (1f - spring.value) * 18f * density
        }
    }

    /** Everything that stays as it is. It is drawn once and then kept as a picture, because the shadow is much work. */
    private inner class Back(context: Context) : View(context) {
        override fun onDraw(canvas: Canvas) {
            canvas.drawPath(shape, body)
            canvas.save()
            canvas.clipPath(shape)
            canvas.drawPaint(light)
            canvas.drawPath(shape, edge)
            canvas.restore()
        }
    }

    /** Stars at night, otherwise a few soft bubbles that rise slowly. */
    private inner class Dots(context: Context) : View(context) {
        override fun onDraw(canvas: Canvas) {
            canvas.clipPath(shape)
            for (dot in dots) {
                val glow = 0.5f + 0.5f * sin(sec * 1.7f + dot.phase)
                val y = if (look.isNight || !moves) dot.y else ((dot.y - sec * 0.035f) % 1f + 1f) % 1f
                dotPaint.color = ColorUtils.setAlphaComponent(
                    if (isDeep) Color.WHITE else look.accent, if (look.isNight) (50 + 170 * glow).toInt() else 20
                )
                canvas.drawCircle(
                    rect.left + dot.x * rect.width(), rect.top + y * rect.height(),
                    dot.size * density * if (look.isNight) 0.55f else 3.6f, dotPaint
                )
            }
        }
    }

    private class Dot(val x: Float, val y: Float, val size: Float, val phase: Float)
    private class Flake(val vx: Float, val vy: Float, val spin: Float, val size: Float, val color: Int, val isRound: Boolean)

    private val density = resources.displayMetrics.density
    private val look = speech.look
    private val dark = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
    private val isDeep = dark || look.isNight
    private val top = look.top(dark)
    private val bottom = look.bottom(dark)
    private val ink = if (isDeep) Color.WHITE else 0xFF1B2140.toInt()

    private val accent = look.accent(dark)

    /** For what can be tapped but is not the main thing. */
    private val softly = if (isDeep) 0x2EFFFFFF else 0xD9FFFFFF.toInt()

    private val medium = font(R.font.fredoka_medium)
    private val bold = font(R.font.fredoka_semibold)
    private val parts = mutableListOf<Part>()
    private val back = Back(context)
    private val dotView = Dots(context)
    private val content = LinearLayout(context)
    private val picture = ImageView(context)
    private val openness = Spring(0f, 0.40f, 0.66f)
    private val pictureSize = Spring(0f, 0.46f, 0.50f)
    private val moves = ValueAnimator.areAnimatorsEnabled()

    private val body = Paint(Paint.ANTI_ALIAS_FLAG)
    private val edge = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.5f * density
    }
    private val light = Paint(Paint.ANTI_ALIAS_FLAG)
    private val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val shape = Path()
    private val rect = RectF()
    private val flake = RectF()
    private val dots: List<Dot>
    private val flakes: List<Flake>

    private var tipX = 0f
    private var below = false
    private var sec = 0f
    private var contentAlpha = 1f

    /** While it turns into the next card: how high that one is, and how far this one is on the way. */
    private var nextHeight = 0f
    private val becoming = Spring(0f, 0.34f, 0.86f)

    var isClosing = false
        private set
    var isLeaving = false
        private set

    private val showsConfetti: Boolean
        get() = flakes.isNotEmpty() && !isClosing && sec - CONFETTI_AT in 0f..CONFETTI_SEC + 0.1f

    /** Nothing is going on but the slow movement of the picture and the dots. */
    val isCalm: Boolean
        get() = !isClosing && !isLeaving && !showsConfetti && ringing == 0f && openness.resting && pictureSize.resting &&
                parts.all { it.spring.resting && it.spring.target == 1f }

    /** It has shrunk, or the next card has taken over, so it can be taken away. */
    val isOver: Boolean
        get() = if (isLeaving) becoming.resting && sec > 0f else isClosing && openness.value < 0.1f

    /** More than the usual margin, in pixels. */
    val roomAbove = if (look == SpeechLook.PROUD) px(CONFETTI_ROOM) else 0

    init {
        clipChildren = false
        clipToPadding = false
        val random = Random(look.ordinal)
        dots = List(if (look.isNight) 22 else 7) {
            Dot(random.nextFloat(), random.nextFloat(), 1f + 2f * random.nextFloat(), random.nextFloat() * 6.28f)
        }
        flakes = if (look != SpeechLook.PROUD || !moves) emptyList() else List(34) {
            val a = (-90 + random.nextInt(-62, 63)) * PI.toFloat() / 180f
            val v = 130f + 190f * random.nextFloat()
            Flake(cos(a) * v, sin(a) * v, random.nextInt(-420, 421).toFloat(), 4.5f + 4f * random.nextFloat(), CONFETTI[it % CONFETTI.size], it % 3 == 0)
        }
        back.setLayerType(LAYER_TYPE_HARDWARE, null)
        addView(back, LayoutParams(0, 0))
        addView(dotView, LayoutParams(0, 0))
        fill()
        val side = px(MARGIN)
        addView(content, LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply {
            // the same room above and below, whichever side the pointer is on
            setMargins(side, px(MARGIN + POINTER) + roomAbove, side, px(MARGIN + POINTER))
        })
        if (onTap != null) content.setOnClickListener { if (!isClosing && !isLeaving) onTap() }
    }

    private fun px(dp: Float) = (dp * density).toInt()

    private fun font(id: Int): Typeface = ResourcesCompat.getFont(context, id) ?: Typeface.DEFAULT_BOLD

    // ------------------------------------------------------------ what is on it

    private fun fill() {
        content.orientation = LinearLayout.VERTICAL
        content.clipChildren = false
        content.clipToPadding = false
        content.setPadding(px(10f), px(14f), px(16f), px(16f))
        val head = LinearLayout(context).apply {
            gravity = Gravity.CENTER_VERTICAL
            clipChildren = false
            clipToPadding = false
        }
        head.addView(picture(), LinearLayout.LayoutParams(px(PICTURE), px(PICTURE)).apply { topMargin = -px(OVER_THE_EDGE) })
        val texts = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        texts.addView(part(line(title(), 18f, ink, bold)))
        if (speech.text != null) texts.addView(
            part(line(speech.text, 15.5f, ColorUtils.setAlphaComponent(ink, if (isDeep) 215 else 190), medium)), under(5f)
        )
        head.addView(texts, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f).apply { marginStart = px(10f) })
        content.addView(head)
        if (speech.minutes.isNotEmpty()) {
            val row = LinearLayout(context).apply { clipChildren = false }
            speech.minutes.forEachIndexed { i, m ->
                row.addView(part(tile(m)), LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f).apply { if (i > 0) marginStart = px(8f) })
            }
            content.addView(row, under(14f).apply { marginStart = px(6f) })
        }
        speech.buttons.forEachIndexed { i, button ->
            content.addView(part(button(button)), under(if (i == 0 && speech.minutes.isEmpty()) 14f else 8f).apply { marginStart = px(6f) })
        }
    }

    private fun title(): CharSequence {
        val at = speech.marked?.let { speech.title.indexOf(it) } ?: -1
        if (at < 0) return speech.title
        return SpannableString(speech.title).apply {
            setSpan(ForegroundColorSpan(accent), at, at + speech.marked.orEmpty().length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
    }

    private fun under(dp: Float) = LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = px(dp) }

    private fun <T : View> part(view: T): T = view.also { parts += Part(it, FIRST_AT + NEXT_AFTER * parts.size) }

    private fun picture() = FrameLayout(context).apply {
        clipChildren = false
        picture.setImageBitmap(context.assets.open("screen_time/${look.picture}.webp").use { BitmapFactory.decodeStream(it) })
        addView(picture, LayoutParams(MATCH_PARENT, MATCH_PARENT))
        if (speech.icon != null) addView(part(ImageView(context).apply {
            setImageDrawable(speech.icon)
            val edge = px(2.5f)
            setPadding(edge, edge, edge, edge)
            background = GradientDrawable().apply {
                cornerRadius = 10f * density
                setColor(Color.WHITE)
            }
            elevation = 3f * density
        }), LayoutParams(px(31f), px(31f), Gravity.BOTTOM or Gravity.END))
    }

    private fun line(text: CharSequence, size: Float, color: Int, font: Typeface) = TextView(context).apply {
        this.text = text
        setTextColor(color)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, size)
        typeface = font
        includeFontPadding = false
        setLineSpacing(1.5f * density, 1f)
    }

    /** Gives way under the finger and springs back. */
    private inner class Press(context: Context) : LinearLayout(context) {
        override fun getAccessibilityClassName(): CharSequence = android.widget.Button::class.java.name

        override fun setPressed(pressed: Boolean) {
            super.setPressed(pressed)
            val s = if (pressed) 0.93f else 1f
            animate().scaleX(s).scaleY(s).setDuration(if (pressed) 80L else 160L).start()
        }
    }

    private fun press(color: Int, radius: Float, onClick: () -> Unit) = Press(context).apply {
        gravity = Gravity.CENTER
        background = GradientDrawable().apply {
            cornerRadius = radius * density
            setColor(color)
        }
        setOnClickListener {
            if (isClosing || isLeaving) return@setOnClickListener
            performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
            onClick()
        }
    }

    private fun tile(minutes: Int) = press(softly, 20f) { speech.onMinutes(minutes) }.apply {
        orientation = LinearLayout.VERTICAL
        minimumHeight = px(60f)
        setPadding(0, px(7f), 0, px(8f))
        contentDescription = "$minutes ${context.getString(R.string.more_unit)}"
        addView(line("$minutes", 23f, accent, bold).apply { gravity = Gravity.CENTER })
        addView(line(context.getString(R.string.more_unit), 12.5f, ColorUtils.setAlphaComponent(ink, 185), medium).apply { gravity = Gravity.CENTER })
    }

    private fun button(button: Speech.Button) = press(if (button.isMain) look.accent else softly, 25f, button.onClick).apply {
        minimumHeight = px(50f)
        setPadding(px(16f), 0, px(16f), 0)
        addView(line(button.label, 16.5f, if (button.isMain) Color.WHITE else accent, bold).apply {
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        })
    }

    // ------------------------------------------------------------ its movement

    fun point(tipX: Float, below: Boolean) {
        this.tipX = tipX
        this.below = below
    }

    val cardHeight: Float
        get() = content.measuredHeight.toFloat()

    /** [after] is the card that turns into this one. */
    fun open(after: MonkeySpeechCard?) {
        openness.target = 1f
        if (after != null) {
            openness.jumpTo(1f)
            back.visibility = INVISIBLE
            dotView.visibility = INVISIBLE
            after.become(cardHeight)
        }
        if (!moves) {
            openness.jumpTo(1f)
            pictureSize.jumpTo(1f)
            parts.forEach { it.spring.jumpTo(1f) }
        }
        show()
    }

    private fun become(height: Float) {
        isLeaving = true
        // now it changes with every frame
        back.setLayerType(LAYER_TYPE_NONE, null)
        nextHeight = height
        becoming.target = 1f
        if (!moves) becoming.jumpTo(1f)
    }

    /** The card before has reached the same form. */
    fun takeOver() {
        back.visibility = VISIBLE
        dotView.visibility = VISIBLE
    }

    fun close() {
        if (isClosing) return
        isClosing = true
        openness.target = 0f
        if (!moves) openness.jumpTo(0f)
    }

    fun step(dt: Float) {
        sec += dt
        openness.step(dt)
        becoming.step(dt)
        if (!isClosing && !isLeaving) {
            if (sec > PICTURE_AT) pictureSize.target = 1f
            for (part in parts) if (sec > part.at) part.spring.target = 1f
        }
        pictureSize.step(dt)
        for (part in parts) part.spring.step(dt)
        if (isLeaving) form()
        show()
        if (moves) dotView.invalidate()
        if (showsConfetti) invalidate()
    }

    private fun show() {
        contentAlpha = when {
            isLeaving -> (1f - becoming.value * 2.4f).coerceIn(0f, 1f)
            isClosing -> ((openness.value - 0.35f) / 0.5f).coerceIn(0f, 1f)
            else -> 1f
        }
        val k = openness.value
        pivotX = tipX.coerceIn(rect.left, max(rect.left, rect.right))
        pivotY = if (below) rect.top - POINTER * density else rect.bottom + POINTER * density
        // first narrow and then wide, like something soft
        scaleX = 0.25f + 0.75f * k
        scaleY = 0.45f + 0.55f * min(1.06f, k * 1.12f - 0.12f * k * k)
        alpha = (k * 2.2f).coerceIn(0f, 1f)
        for (part in parts) part.show()
        val p = pictureSize.value
        val life = if (moves) 1f else 0f
        picture.scaleX = p
        picture.scaleY = p
        picture.alpha = contentAlpha
        picture.rotation = (1f - p) * -32f + life * (2.4f * sin(sec * 1.9f) + ringing)
        picture.translationY = life * 2.2f * density * sin(sec * 2.3f)
    }

    /** The alarm clock rings for a moment, and again every few seconds. */
    private val ringing: Float
        get() {
            val t = (sec - 0.55f) % 4.5f
            return if (look == SpeechLook.TIME_OVER && t in 0f..0.8f) 11f * sin(t * 52f) * (1f - t / 0.8f) else 0f
        }

    // ------------------------------------------------------------ its background

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        super.onLayout(changed, l, t, r, b)
        back.layout(0, 0, r - l, b - t)
        dotView.layout(0, 0, r - l, b - t)
        form()
        show()
    }

    /** The side with the pointer stays where it is. */
    private fun form() {
        rect.set(content.left.toFloat(), content.top.toFloat(), content.right.toFloat(), content.bottom.toFloat())
        if (isLeaving) {
            val h = rect.height() + (nextHeight - rect.height()) * becoming.value
            if (below) rect.bottom = rect.top + h else rect.top = rect.bottom - h
        }
        shape.bubble(rect, tipX, below, RADIUS * density, POINTER * density, density)
        body.shader = LinearGradient(rect.left, rect.top, rect.right, rect.bottom, top, bottom, Shader.TileMode.CLAMP)
        body.setShadowLayer(11f * density, 0f, 4f * density, ColorUtils.setAlphaComponent(if (isDeep) Color.BLACK else look.accent, if (isDeep) 120 else 70))
        edge.shader = LinearGradient(
            0f, rect.top, 0f, rect.bottom, if (isDeep) 0x50FFFFFF else 0xE6FFFFFF.toInt(), if (isDeep) 0x10FFFFFF else 0x40FFFFFF,
            Shader.TileMode.CLAMP
        )
        val x = rect.left + (10f + PICTURE / 2f) * density
        val y = rect.top + (14f - OVER_THE_EDGE + PICTURE / 2f) * density
        light.shader = RadialGradient(
            x, y, 104f * density, if (isDeep) 0x3DFFFFFF else 0xF2FFFFFF.toInt(), 0x00FFFFFF, Shader.TileMode.CLAMP
        )
        back.invalidate()
    }

    override fun dispatchDraw(canvas: Canvas) {
        super.dispatchDraw(canvas)
        val t = sec - CONFETTI_AT
        if (flakes.isEmpty() || t !in 0f..CONFETTI_SEC || isClosing) return
        val x = rect.left + (10f + PICTURE / 2f) * density
        val y = rect.top + (14f - OVER_THE_EDGE + PICTURE / 2f) * density
        for (f in flakes) {
            // the air slows it down, then it sinks
            val k = (1f - kotlin.math.exp(-2.6f * t)) / 2.6f
            val fx = x + f.vx * 1.25f * k * density
            val fy = y + (f.vy * k + 62f * t * t) * density
            dotPaint.color = ColorUtils.setAlphaComponent(f.color, (255 * ((CONFETTI_SEC - t) / 0.7f).coerceIn(0f, 1f)).toInt())
            canvas.save()
            canvas.translate(fx, fy)
            canvas.rotate(f.spin * t)
            val w = f.size * density / 2f
            val h = w * if (f.isRound) 1f else 0.55f + 0.45f * sin(t * 9f + f.spin)
            flake.set(-w, -h, w, h)
            if (f.isRound) canvas.drawOval(flake, dotPaint) else canvas.drawRoundRect(flake, density, density, dotPaint)
            canvas.restore()
        }
    }}
