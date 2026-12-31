package com.example.virtualcompanion.service

import android.content.Context
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.Shader
import android.graphics.Typeface
import android.view.View
import android.view.WindowManager
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

/**
 * One see-through window behind the monkey for everything that floats around it: evening light, Zs, hearts, confetti and
 * the small picture of the battery.
 * It never takes a touch and is hidden while there is nothing to show. Its window stays at 80 % opacity, because
 * Android 12 and newer only lets touches through to the apps below up to that value.
 */
class MonkeySky(private val context: Context, private val windowManager: WindowManager) {
    companion object {
        /** Change to false to keep the screen bright while the monkey sleeps. */
        private const val DIM_WHILE_SLEEPING = true
        private const val NIGHT_SEC = 1.6f
        private const val MAX_OPACITY = 0.8f
        private const val EXTRA = 400
        private const val BADGE_SEC = 4f
        private const val BADGE_FADE_SEC = 0.35f

        /** Space between the picture of the battery and the edges of the screen, in dp. */
        private const val BADGE_EDGE = 6f
    }

    private enum class Kind { HEART, Z, CONFETTI }

    private class Bit(
        val kind: Kind, var x: Float, var y: Float, var vx: Float, var vy: Float,
        val size: Float, val life: Float, val color: Int, var turn: Float, val spin: Float, val phase: Float
    ) {
        var age = 0f
    }

    private val density = context.resources.displayMetrics.density
    private val random = Random.Default
    private val bits = ArrayList<Bit>()
    private var night = 0f
    private var isNight = false

    /** How long the picture of the battery is to be seen already. */
    private var badgeAge = Float.MAX_VALUE
    private var badgePercent = 0
    private var badgeText = ""

    /** Its width compared with its height; "100 %" needs more room than "7%". */
    private var badgeWidth = 1f
    private var badgeCharges = false
    private var badgeX = 0f
    private var badgeY = 0f
    private var badgeSize = 0f
    private val view = SkyView()

    val hasBadge: Boolean
        get() = badgeAge < BADGE_SEC

    val isBusy: Boolean
        get() = bits.isNotEmpty() || night > 0f || isNight || hasBadge

    private var params: WindowManager.LayoutParams? = null

    fun attach(screenWidth: Int, screenHeight: Int) {
        // starts well outside the screen, so that it also covers the parts behind the system bars
        val p = WindowManager.LayoutParams(
            screenWidth + 2 * EXTRA, screenHeight + 2 * EXTRA,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                    WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            fromScreenCorner()
            x = -EXTRA
            y = -EXTRA
            alpha = MAX_OPACITY
            title = "Monkey sky"
        }
        view.visibility = View.GONE
        windowManager.addView(view, p)
        params = p
    }

    fun resize(screenWidth: Int, screenHeight: Int) {
        val p = params ?: return
        p.width = screenWidth + 2 * EXTRA
        p.height = screenHeight + 2 * EXTRA
        windowManager.updateViewLayout(view, p)
    }

    fun detach() {
        if (params == null) return
        params = null
        try {
            windowManager.removeView(view)
        } catch (_: Exception) {
        }
    }

    /** Until the next [step]. */
    fun hide() {
        badgeAge = Float.MAX_VALUE
        view.visibility = View.GONE
    }

    fun setNight(on: Boolean) {
        isNight = on && DIM_WHILE_SLEEPING
        // awake again: the last Zs fade right away
        if (!on) for (b in bits) if (b.kind == Kind.Z) b.age = maxOf(b.age, b.life * 0.66f)
    }

    /** One heart that swings upwards from [x], [y]. */
    fun heart(x: Float, y: Float) = add(
        Kind.HEART, x, y, dp(-12f, 12f), dp(-62f, -48f), dp(17f, 28f), 1.7f,
        if (random.nextBoolean()) 0xFFFF4F79.toInt() else 0xFFFF7FA3.toInt(), 0f, 0f
    )

    fun z(x: Float, y: Float) =
        add(Kind.Z, x, y, dp(9f, 13f), dp(-34f, -28f), dp(26f, 26f), 3.1f, 0xFFFFFFFF.toInt(), -8f, 0f)

    fun confetti(x: Float, y: Float) = repeat(46) {
        val side = if (it % 2 == 0) -1f else 1f
        add(
            Kind.CONFETTI, x + side * dp(10f, 30f), y, side * dp(20f, 190f), dp(-430f, -210f), dp(6f, 10f), 2.6f,
            CONFETTI_COLORS[it % CONFETTI_COLORS.size], random.nextFloat() * 360f, (random.nextFloat() - 0.5f) * 720f
        )
    }

    /** Shows for a few seconds how full the battery is. [placeBadge] must follow with every picture. */
    fun badge(percent: Int, isCharging: Boolean) {
        badgeAge = 0f
        badgePercent = percent
        badgeText = percentText(percent)
        badgeWidth = BADGE_WITHOUT_TEXT + view.widthOf(badgeText)
        badgeCharges = isCharging
    }

    /**
     * Beside the head, whose middle is at [headX], [headY]: at the side with more room, and always inside the screen.
     * [monkeyPx] is the height of the monkey.
     */
    fun placeBadge(headX: Float, headY: Float, monkeyPx: Float, screenWidth: Int) {
        badgeSize = (monkeyPx * 0.15f).coerceIn(20f * density, 30f * density)
        val half = badgeSize * badgeWidth / 2f
        val side = if (headX > screenWidth / 2f) -1f else 1f
        val edge = half + BADGE_EDGE * density
        badgeX = (headX + side * (0.34f * monkeyPx + half)).coerceIn(edge, maxOf(edge, screenWidth - edge)) + EXTRA
        badgeY = headY - 0.20f * monkeyPx + EXTRA
    }

    private fun add(kind: Kind, x: Float, y: Float, vx: Float, vy: Float, size: Float, life: Float, color: Int, turn: Float, spin: Float) {
        bits += Bit(kind, x + EXTRA, y + EXTRA, vx, vy, size, life, color, turn, spin, random.nextFloat() * 6.28f)
    }

    private fun dp(from: Float, to: Float) = (from + (to - from) * random.nextFloat()) * density

    /** Called with every drawn frame of the monkey. */
    fun step(dt: Float) {
        if (!isBusy) {
            if (view.visibility != View.GONE) view.visibility = View.GONE
            return
        }
        if (view.visibility != View.VISIBLE) view.visibility = View.VISIBLE
        if (hasBadge) badgeAge += dt
        night = (night + (if (isNight) dt else -1.6f * dt) / NIGHT_SEC).coerceIn(0f, 1f)
        val all = bits.iterator()
        while (all.hasNext()) {
            val b = all.next()
            b.age += dt
            if (b.age >= b.life) {
                all.remove()
                continue
            }
            if (b.kind == Kind.CONFETTI) {
                val drag = exp(-1.7f * dt)
                b.vx *= drag
                b.vy = b.vy * drag + 520f * density * dt
            }
            b.x += b.vx * dt
            b.y += b.vy * dt
            b.turn += b.spin * dt
        }
        view.invalidate()
    }

    private inner class SkyView : View(context) {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val dim = Paint()
        private val letter = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.create("sans-serif-black", Typeface.NORMAL)
            textAlign = Paint.Align.CENTER
            setShadowLayer(3f * density, 0f, density, 0x66201050)
        }
        private val heart = Path().apply {
            // one unit wide, middle at 0,0
            moveTo(0f, 0.46f)
            cubicTo(-0.20f, 0.28f, -0.50f, 0.10f, -0.50f, -0.16f)
            cubicTo(-0.50f, -0.36f, -0.35f, -0.46f, -0.24f, -0.46f)
            cubicTo(-0.12f, -0.46f, -0.04f, -0.38f, 0f, -0.29f)
            cubicTo(0.04f, -0.38f, 0.12f, -0.46f, 0.24f, -0.46f)
            cubicTo(0.35f, -0.46f, 0.50f, -0.36f, 0.50f, -0.16f)
            cubicTo(0.50f, 0.10f, 0.20f, 0.28f, 0f, 0.46f)
            close()
        }

        override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
            dim.shader = LinearGradient(0f, 0f, 0f, h.toFloat(), 0xFF15103A.toInt(), 0xFF3A2470.toInt(), Shader.TileMode.CLAMP)
        }

        override fun onDraw(canvas: Canvas) {
            if (night > 0f) {
                val k = night * night * (3f - 2f * night)
                dim.alpha = (165f * k).toInt()
                canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), dim)
            }
            for (b in bits) {
                val u = b.age / b.life
                val fade = (1f - (u - 0.65f) / 0.35f).coerceIn(0f, 1f)
                canvas.save()
                when (b.kind) {
                    Kind.HEART -> {
                        // pops up a little too large, then settles
                        val t = b.age / 0.22f
                        val pop = 1f - exp(-3.2f * t) * (1f - 1.6f * t)
                        canvas.translate(b.x + sin(b.age * 3.4f + b.phase) * 7f * density, b.y)
                        canvas.rotate(sin(b.age * 3.4f + b.phase) * 9f)
                        canvas.scale(b.size * pop, b.size * pop)
                        paint.color = b.color
                        paint.alpha = (255 * fade).toInt()
                        canvas.drawPath(heart, paint)
                    }
                    Kind.Z -> {
                        val grow = 0.45f + 0.75f * u
                        canvas.translate(b.x + sin(b.age * 1.9f + b.phase * 0.15f) * 6f * density, b.y)
                        canvas.rotate(b.turn + 7f * sin(b.age * 1.9f))
                        letter.textSize = b.size * grow
                        letter.color = b.color
                        letter.alpha = (255 * fade * (b.age / 0.4f).coerceAtMost(1f)).toInt()
                        canvas.drawText("Z", 0f, letter.textSize * 0.36f, letter)
                    }
                    Kind.CONFETTI -> {
                        canvas.translate(b.x, b.y)
                        canvas.rotate(b.turn)
                        // the paper tumbles, so it looks thin for a moment now and then
                        canvas.scale(1f, 0.25f + 0.75f * kotlin.math.abs(sin(b.age * 2f * PI.toFloat() + b.phase)))
                        paint.color = b.color
                        paint.alpha = (255 * fade).toInt()
                        val s = b.size / 2f
                        canvas.drawRoundRect(-s, -s * 0.62f, s, s * 0.62f, 1.5f * density, 1.5f * density, paint)
                    }
                }
                canvas.restore()
            }
            if (hasBadge) drawBadge(canvas)
        }

        private val frame = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
        private val number = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            color = 0xFF27355F.toInt()
        }
        private val card = Paint(Paint.ANTI_ALIAS_FLAG).apply { setShadowLayer(4f * density, 0f, 1.5f * density, 0x55101840) }
        private val flash = Path().apply {
            // one unit high, middle at 0,0
            moveTo(0.06f, -0.5f)
            lineTo(-0.30f, 0.08f)
            lineTo(-0.04f, 0.08f)
            lineTo(-0.10f, 0.5f)
            lineTo(0.30f, -0.10f)
            lineTo(0.03f, -0.10f)
            close()
        }

        /** Width of the number compared with the height of the label. */
        fun widthOf(text: String): Float {
            number.textSize = 100f
            return number.measureText(text) / 100f * TEXT_SIZE
        }

        /** A white label: a battery as full as the one of the phone, and the number. */
        private fun drawBadge(canvas: Canvas) {
            val t = badgeAge / 0.24f
            val pop = 1f - exp(-3.2f * t) * (1f - 1.6f * t)
            val fade = ((BADGE_SEC - badgeAge) / BADGE_FADE_SEC).coerceIn(0f, 1f)
            val h = badgeSize
            canvas.save()
            canvas.translate(badgeX, badgeY - (1f - fade) * h * 0.4f + sin(badgeAge * 2.4f) * h * 0.05f)
            canvas.scale(pop, pop)
            val alpha = (255 * fade).toInt()
            val w = h * badgeWidth / 2f
            card.color = 0xFFFFFFFF.toInt()
            card.alpha = alpha
            canvas.drawRoundRect(-w, -h / 2f, w, h / 2f, h * 0.42f, h * 0.42f, card)

            // the battery: frame, little head, filling
            val left = -w + h * 0.36f
            val wide = h * 0.78f
            val high = h * 0.20f
            frame.color = 0xFF27355F.toInt()
            frame.alpha = alpha
            frame.strokeWidth = h * 0.07f
            canvas.drawRoundRect(left, -high, left + wide, high, h * 0.11f, h * 0.11f, frame)
            paint.color = 0xFF27355F.toInt()
            paint.alpha = alpha
            canvas.drawRoundRect(left + wide + h * 0.06f, -high * 0.45f, left + wide + h * 0.13f, high * 0.45f, h * 0.03f, h * 0.03f, paint)
            val gap = h * 0.07f
            val grown = 1f - (1f - (badgeAge / 0.7f).coerceAtMost(1f)).let { it * it }
            val full = (badgePercent / 100f).coerceIn(0.10f, 1f) * grown
            paint.color = when {
                badgeCharges || badgePercent > MonkeyBattery.LOW_PERCENT -> 0xFF34C759.toInt()
                badgePercent > MonkeyBattery.VERY_LOW_PERCENT -> 0xFFFF9F0A.toInt()
                else -> 0xFFFF3B30.toInt()
            }
            paint.alpha = alpha
            canvas.drawRoundRect(left + gap, -high + gap, left + gap + (wide - 2 * gap) * full, high - gap, h * 0.05f, h * 0.05f, paint)
            if (badgeCharges) {
                canvas.save()
                canvas.translate(left + wide / 2f, 0f)
                canvas.scale(h * 0.62f, h * 0.62f)
                frame.color = 0xFFFFFFFF.toInt()
                frame.alpha = alpha
                frame.strokeWidth = 0.14f
                canvas.drawPath(flash, frame)
                paint.color = 0xFFFFC400.toInt()
                paint.alpha = alpha
                canvas.drawPath(flash, paint)
                canvas.restore()
            }
            number.textSize = h * TEXT_SIZE
            number.alpha = alpha
            canvas.drawText(badgeText, left + wide + h * 0.24f, number.textSize * 0.36f, number)
            canvas.restore()
        }
    }
}

/** Width of the label with the battery without its number, and size of the number; both compared with its height. */
private const val BADGE_WITHOUT_TEXT = 1.74f
private const val TEXT_SIZE = 0.50f

/** In the way the language of the phone writes it. */
private fun percentText(percent: Int): String = java.text.NumberFormat.getPercentInstance().format(percent / 100.0)

private val CONFETTI_COLORS = intArrayOf(
    0xFFFF5E7A.toInt(), 0xFFFFC83D.toInt(), 0xFF4CD07D.toInt(), 0xFF4DA8FF.toInt(), 0xFFB07CFF.toInt(), 0xFFFF9447.toInt()
)
