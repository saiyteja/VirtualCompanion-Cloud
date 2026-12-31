package com.example.virtualcompanion.service

import android.animation.AnimatorSet
import android.animation.ObjectAnimator
import android.animation.ValueAnimator
import android.view.View
import android.view.animation.AccelerateDecelerateInterpolator
import android.view.animation.DecelerateInterpolator
import android.view.animation.OvershootInterpolator

/**
 * Squash, stretch and wiggle of the whole window for the orange creature and the dog, whose files have no clips for
 * these moments. Every function only builds the animation.
 */
internal class ClassicAnimations(private val window: CompanionWindow) {

    private val view: View = window.picture
    private val density: Float
        get() = window.density

    /** Puts the window back to its normal shape. */
    fun reset() {
        view.scaleX = 1f
        view.scaleY = 1f
        view.translationY = 0f
        view.rotation = 0f
    }

    fun eat() = AnimatorSet().apply {
        duration = 1200L
        interpolator = AccelerateDecelerateInterpolator()
        playTogether(
            ObjectAnimator.ofFloat(view, View.TRANSLATION_Y, 0f, 5f * density, -6f * density, 4f * density, -5f * density, 0f),
            ObjectAnimator.ofFloat(view, View.SCALE_X, 1f, 1.06f, 0.96f, 1.05f, 0.98f, 1f),
            ObjectAnimator.ofFloat(view, View.SCALE_Y, 1f, 0.94f, 1.05f, 0.96f, 1.03f, 1f),
            ObjectAnimator.ofFloat(view, View.ROTATION, 0f, -4f, 4f, -3f, 3f, 0f)
        )
    }

    fun lieDown() = AnimatorSet().apply {
        duration = 350L
        interpolator = DecelerateInterpolator()
        playTogether(
            ObjectAnimator.ofFloat(view, View.TRANSLATION_Y, view.translationY, 6f * density),
            ObjectAnimator.ofFloat(view, View.SCALE_X, view.scaleX, 1.04f),
            ObjectAnimator.ofFloat(view, View.SCALE_Y, view.scaleY, 0.94f),
            ObjectAnimator.ofFloat(view, View.ROTATION, view.rotation, 0f)
        )
    }

    /** Runs until it is cancelled. */
    fun breatheAsleep(): AnimatorSet {
        val breathY = ObjectAnimator.ofFloat(view, View.SCALE_Y, 0.94f, 0.98f).apply {
            duration = 2400L
            repeatCount = ValueAnimator.INFINITE
            repeatMode = ValueAnimator.REVERSE
            interpolator = AccelerateDecelerateInterpolator()
        }
        val breathX = ObjectAnimator.ofFloat(view, View.SCALE_X, 1.04f, 1.01f).apply {
            duration = 2400L
            repeatCount = ValueAnimator.INFINITE
            repeatMode = ValueAnimator.REVERSE
            interpolator = AccelerateDecelerateInterpolator()
        }
        return AnimatorSet().apply { playTogether(breathX, breathY) }
    }

    /** The answer to a long press, just before the menu opens. */
    fun squashAndPop(): AnimatorSet {
        val squashX = ObjectAnimator.ofFloat(view, View.SCALE_X, 1f, 1.15f).setDuration(120)
        val squashY = ObjectAnimator.ofFloat(view, View.SCALE_Y, 1f, 0.85f).setDuration(120)
        val dipDown = ObjectAnimator.ofFloat(view, View.TRANSLATION_Y, 0f, 8f * density).setDuration(120)
        val stage1 = AnimatorSet().apply {
            interpolator = AccelerateDecelerateInterpolator()
            playTogether(squashX, squashY, dipDown)
        }

        val stretchX = ObjectAnimator.ofFloat(view, View.SCALE_X, 1.15f, 0.94f).setDuration(150)
        val stretchY = ObjectAnimator.ofFloat(view, View.SCALE_Y, 0.85f, 1.08f).setDuration(150)
        val jumpUp = ObjectAnimator.ofFloat(view, View.TRANSLATION_Y, 8f * density, -14f * density).setDuration(150)
        val wobble = ObjectAnimator.ofFloat(view, View.ROTATION, 0f, -6f, 6f, 0f).setDuration(260)
        val stage2Up = AnimatorSet().apply {
            interpolator = DecelerateInterpolator()
            playTogether(stretchX, stretchY, jumpUp, wobble)
        }

        val settleX = ObjectAnimator.ofFloat(view, View.SCALE_X, 0.94f, 1f).setDuration(160)
        val settleY = ObjectAnimator.ofFloat(view, View.SCALE_Y, 1.08f, 1f).setDuration(160)
        val settleYPos = ObjectAnimator.ofFloat(view, View.TRANSLATION_Y, -14f * density, 0f).setDuration(160)
        val stage2Settle = AnimatorSet().apply {
            interpolator = OvershootInterpolator(1.4f)
            playTogether(settleX, settleY, settleYPos)
        }

        return AnimatorSet().apply { playSequentially(stage1, stage2Up, stage2Settle) }
    }

    fun play(): AnimatorSet {
        val hop1 = hop(heightDp = 16f, tiltDeg = -8f)
        val hop2 = hop(heightDp = 20f, tiltDeg = 8f)
        val hop3 = hop(heightDp = 15f, tiltDeg = -6f)
        val wiggle = AnimatorSet().apply {
            duration = 450L
            interpolator = AccelerateDecelerateInterpolator()
            playTogether(
                ObjectAnimator.ofFloat(view, View.ROTATION, 0f, -10f, 10f, -6f, 6f, 0f),
                ObjectAnimator.ofFloat(view, View.SCALE_X, 1f, 1.06f, 0.96f, 1f),
                ObjectAnimator.ofFloat(view, View.SCALE_Y, 1f, 0.95f, 1.05f, 1f)
            )
        }
        val hop4 = hop(heightDp = 22f, tiltDeg = 5f)
        val hop5 = hop(heightDp = 14f, tiltDeg = 0f)
        return AnimatorSet().apply { playSequentially(hop1, hop2, hop3, wiggle, hop4, hop5) }
    }

    private fun hop(heightDp: Float, tiltDeg: Float): AnimatorSet {
        val squash = AnimatorSet().apply {
            duration = 110L
            interpolator = AccelerateDecelerateInterpolator()
            playTogether(
                ObjectAnimator.ofFloat(view, View.SCALE_X, 1f, 1.12f),
                ObjectAnimator.ofFloat(view, View.SCALE_Y, 1f, 0.88f),
                ObjectAnimator.ofFloat(view, View.TRANSLATION_Y, 0f, 5f * density)
            )
        }
        val jump = AnimatorSet().apply {
            duration = 200L
            interpolator = DecelerateInterpolator()
            playTogether(
                ObjectAnimator.ofFloat(view, View.SCALE_X, 1.12f, 0.94f),
                ObjectAnimator.ofFloat(view, View.SCALE_Y, 0.88f, 1.07f),
                ObjectAnimator.ofFloat(view, View.TRANSLATION_Y, 5f * density, -heightDp * density),
                ObjectAnimator.ofFloat(view, View.ROTATION, 0f, tiltDeg)
            )
        }
        val land = AnimatorSet().apply {
            duration = 190L
            interpolator = OvershootInterpolator(1.2f)
            playTogether(
                ObjectAnimator.ofFloat(view, View.SCALE_X, 0.94f, 1f),
                ObjectAnimator.ofFloat(view, View.SCALE_Y, 1.07f, 1f),
                ObjectAnimator.ofFloat(view, View.TRANSLATION_Y, -heightDp * density, 0f),
                ObjectAnimator.ofFloat(view, View.ROTATION, tiltDeg, 0f)
            )
        }
        return AnimatorSet().apply { playSequentially(squash, jump, land) }
    }

    fun love(): AnimatorSet {
        val giggleWiggle = AnimatorSet().apply {
            duration = 1200L
            interpolator = AccelerateDecelerateInterpolator()
            playTogether(
                ObjectAnimator.ofFloat(view, View.ROTATION, 0f, -8f, 8f, -6f, 6f, -3f, 3f, 0f),
                ObjectAnimator.ofFloat(view, View.SCALE_X, 1f, 1.07f, 0.96f, 1.06f, 0.98f, 1f),
                ObjectAnimator.ofFloat(view, View.SCALE_Y, 1f, 0.94f, 1.06f, 0.96f, 1.03f, 1f),
                ObjectAnimator.ofFloat(view, View.TRANSLATION_Y, 0f, -8f * density, 2f * density, -6f * density, 0f)
            )
        }
        val settle = AnimatorSet().apply {
            duration = 300L
            interpolator = OvershootInterpolator(1.2f)
            playTogether(
                ObjectAnimator.ofFloat(view, View.SCALE_X, 1f, 1.03f, 1f),
                ObjectAnimator.ofFloat(view, View.SCALE_Y, 1f, 0.98f, 1f)
            )
        }
        return AnimatorSet().apply { playSequentially(giggleWiggle, settle) }
    }
}
