package com.example.virtualcompanion.service

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.AnimatorSet
import android.animation.ObjectAnimator
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.util.Log
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.view.animation.DecelerateInterpolator
import android.widget.TextView

/** Hearts, sparkles and Zs that float around the orange creature and the dog, each in a small window of its own. */
internal class ClassicEffects(private val window: CompanionWindow) {

    private val context = window.context
    private val wm = window.wm
    private val active = mutableListOf<View>()
    private val activeZs = mutableListOf<View>()
    private var zStep = 0

    fun hearts() {
        val density = window.density

        val smallHearts = listOf(
            Triple("💖", 0.08f, 0.18f),
            Triple("💕", 0.78f, 0.22f),
            Triple("💗", 0.22f, 0.05f),
            Triple("💓", 0.65f, 0.08f)
        )

        smallHearts.forEachIndexed { index, (symbol, xRatio, yRatio) ->
            val heartView = TextView(context).apply {
                text = symbol
                textSize = 20f
                alpha = 0f
                scaleX = 0.6f
                scaleY = 0.6f
            }
            float(heartView, xRatio, yRatio, active) {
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

                startDelay = (index * 110L)
                playTogether(floatUp, driftX, popScaleX, popScaleY, fadeIn)
                play(fadeOut).after(720L)
            }
        }

        val bigHeart = TextView(context).apply {
            text = "❤️"
            textSize = 42f
            alpha = 0f
            scaleX = 0.25f
            scaleY = 0.25f
        }
        float(bigHeart, 0.36f, 0.16f, active) {
            val scaleX = ObjectAnimator.ofFloat(bigHeart, View.SCALE_X, 0.25f, 2.3f).setDuration(1200L)
            val scaleY = ObjectAnimator.ofFloat(bigHeart, View.SCALE_Y, 0.25f, 2.3f).setDuration(1200L)
            val rise = ObjectAnimator.ofFloat(bigHeart, View.TRANSLATION_Y, 0f, -28f * density).setDuration(1200L)
            val fadeIn = ObjectAnimator.ofFloat(bigHeart, View.ALPHA, 0f, 0.95f).setDuration(260L)
            val fadeOut = ObjectAnimator.ofFloat(bigHeart, View.ALPHA, 0.95f, 0f).setDuration(420L)

            startDelay = 220L
            interpolator = DecelerateInterpolator()
            playTogether(scaleX, scaleY, rise, fadeIn)
            play(fadeOut).after(780L)
        }
    }

    fun sparkles() {
        val density = window.density
        val sparkleConfigs = listOf(
            Triple("✨", -0.15f, -0.10f),
            Triple("⭐", 0.85f, -0.05f),
            Triple("✨", 0.40f, -0.20f)
        )

        sparkleConfigs.forEachIndexed { index, (symbol, xRatio, yRatio) ->
            val sparkle = TextView(context).apply {
                text = symbol
                textSize = 18f
                alpha = 0f
            }
            float(sparkle, xRatio, yRatio, active) {
                val fadeIn = ObjectAnimator.ofFloat(sparkle, View.ALPHA, 0f, 1f).setDuration(120)
                val fadeOut = ObjectAnimator.ofFloat(sparkle, View.ALPHA, 1f, 0f).setDuration(240)
                val floatUp = ObjectAnimator.ofFloat(sparkle, View.TRANSLATION_Y, 0f, -20f * density).setDuration(360)

                startDelay = (index * 45).toLong()
                play(fadeIn).with(floatUp)
                play(fadeOut).after(fadeIn)
            }
        }
    }

    /** The next sleep starts with the first Z again. */
    fun resetZs() {
        zStep = 0
    }

    fun nextZ() {
        val density = window.density
        val labels = listOf("Z", "z", "Z")
        val label = labels[zStep % labels.size]
        val textSp = when (zStep % labels.size) {
            0 -> 24f
            1 -> 30f
            else -> 36f
        }
        zStep++

        val zView = TextView(context).apply {
            text = label
            textSize = textSp
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.parseColor("#E3F2FD"))
            setShadowLayer(6f * density, 0f, 2f * density, Color.parseColor("#CC000000"))
            alpha = 0f
            scaleX = 0.8f
            scaleY = 0.8f
        }
        float(zView, 0.62f, 0.24f, activeZs) {
            val floatUp = ObjectAnimator.ofFloat(zView, View.TRANSLATION_Y, 0f, -64f * density).setDuration(2200L)
            val driftRight = ObjectAnimator.ofFloat(zView, View.TRANSLATION_X, 0f, 24f * density).setDuration(2200L)
            val scaleX = ObjectAnimator.ofFloat(zView, View.SCALE_X, 0.8f, 1.35f).setDuration(2200L)
            val scaleY = ObjectAnimator.ofFloat(zView, View.SCALE_Y, 0.8f, 1.35f).setDuration(2200L)
            val fadeIn = ObjectAnimator.ofFloat(zView, View.ALPHA, 0f, 1.0f).setDuration(400L)
            val fadeOut = ObjectAnimator.ofFloat(zView, View.ALPHA, 1.0f, 0f).setDuration(650L)

            playTogether(floatUp, driftRight, scaleX, scaleY, fadeIn)
            play(fadeOut).after(1550L)
        }
    }

    fun removeZs() = activeZs.toList().forEach { remove(it, activeZs) }

    fun removeAll() {
        removeZs()
        active.toList().forEach { remove(it, active) }
    }

    /** Adds [view] at a place relative to the character, runs the animation and removes the view afterwards. */
    private fun float(
        view: View, xRatio: Float, yRatio: Float, list: MutableList<View>, animation: AnimatorSet.() -> Unit
    ) {
        if (!window.isVisible) return
        val character = window.params
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                    WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = character.x + (character.width * xRatio).toInt()
            y = character.y + (character.height * yRatio).toInt()
        }

        try {
            wm.addView(view, params)
            list.add(view)
            AnimatorSet().apply {
                animation()
                addListener(object : AnimatorListenerAdapter() {
                    override fun onAnimationEnd(animation: Animator) = remove(view, list)
                })
                start()
            }
        } catch (e: Exception) {
            Log.e(LOG_TAG, "Failed to add effect view", e)
        }
    }

    private fun remove(view: View, list: MutableList<View>) {
        if (list.remove(view)) {
            try {
                wm.removeView(view)
            } catch (_: Exception) {
            }
        }
    }
}
