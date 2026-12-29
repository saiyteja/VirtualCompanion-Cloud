package com.example.virtualcompanion.service

import android.animation.AnimatorSet
import android.animation.ObjectAnimator
import android.annotation.SuppressLint
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.SystemClock
import android.util.Log
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.animation.DecelerateInterpolator
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView

internal enum class MenuOption(val label: String) {
    LOVE("❤️ Love"),
    FEED("🍎 Feed"),
    SLEEP("😴 Sleep"),
    PLAY("🎮 Play"),
    EXPRESSIONS("😊 Expressions"),
    IDLE("▶ Idle"),
    WALK("▶ Walk"),
    ATTACK("▶ Attack"),
    HIDE("Hide")
}

/** The long-press menu next to the character. The monkey has its own look, a card like its bubble. */
internal class CompanionMenu(
    private val window: CompanionWindow,
    private val options: List<MenuOption>,
    private val onOption: (MenuOption) -> Unit,
    private val onClosed: () -> Unit = {}
) {
    private val context = window.context
    private val wm = window.wm
    private val isMonkey = window.model.isMonkey

    private var view: View? = null
    private var animator: AnimatorSet? = null
    private var openedAtMs = 0L

    val isOpen: Boolean
        get() = view != null

    private val isNightMode: Boolean
        get() = (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
                Configuration.UI_MODE_NIGHT_YES

    @SuppressLint("ClickableViewAccessibility")
    fun show() {
        dismiss()
        if (!window.isVisible) return

        val density = window.density
        val slideOffsetPx = 16f * density

        val container = FrameLayout(context).apply {
            clipChildren = false
            clipToPadding = false
            // room for the shadow of the card
            if (isMonkey) (14 * density).toInt().let { setPadding(it, it, it, it) }
        }
        val card = createCard(density).apply {
            alpha = 0f
            scaleX = 0.85f
            scaleY = 0.85f
            translationY = slideOffsetPx
        }
        options.forEach { card.addView(createItem(it, density)) }
        container.addView(card)

        container.setOnTouchListener { _, event ->
            if (event.action == MotionEvent.ACTION_OUTSIDE) {
                if (SystemClock.elapsedRealtime() - openedAtMs > 250L) dismiss()
                true
            } else {
                false
            }
        }

        try {
            wm.addView(container, createParams(container, density))
            view = container
            openedAtMs = SystemClock.elapsedRealtime()

            val fadeIn = ObjectAnimator.ofFloat(card, View.ALPHA, 0f, 1f)
            val scaleX = ObjectAnimator.ofFloat(card, View.SCALE_X, 0.85f, 1f)
            val scaleY = ObjectAnimator.ofFloat(card, View.SCALE_Y, 0.85f, 1f)
            val slideUp = ObjectAnimator.ofFloat(card, View.TRANSLATION_Y, slideOffsetPx, 0f)

            animator = AnimatorSet().apply {
                duration = 200L
                interpolator = DecelerateInterpolator()
                playTogether(fadeIn, scaleX, scaleY, slideUp)
                start()
            }
        } catch (e: Exception) {
            Log.e(LOG_TAG, "Failed to add interaction menu", e)
        }
    }

    fun dismiss() {
        animator?.cancel()
        animator = null
        val old = view ?: return
        try {
            wm.removeView(old)
        } catch (e: Exception) {
            Log.e(LOG_TAG, "Failed to remove interaction menu", e)
        }
        view = null
        onClosed()
    }

    private fun createCard(density: Float) = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        val padH = (14 * density).toInt()
        val padV = (10 * density).toInt()
        setPadding(padH, padV, padH, padV)
        background = GradientDrawable().apply {
            if (isMonkey) {
                // the same card as the monkey's bubble
                setColor(if (isNightMode) 0xFF2C2C2E.toInt() else Color.WHITE)
                cornerRadius = 26 * density
            } else {
                setColor(Color.parseColor("#F01E1E24"))
                cornerRadius = 18 * density
                setStroke((1 * density).toInt(), Color.parseColor("#33FFFFFF"))
            }
        }
        elevation = 10 * density
    }

    private fun createItem(option: MenuOption, density: Float) = TextView(context).apply {
        text = if (isMonkey && option == MenuOption.IDLE) "✋ Stay here" else option.label
        textSize = 15f
        if (isMonkey) typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        setTextColor(textColor(option))
        val padH = (14 * density).toInt()
        val padV = (9 * density).toInt()
        setPadding(padH, padV, padH, padV)
        setOnClickListener {
            dismiss()
            Log.d(LOG_TAG, "Menu option selected: ${option.label}")
            onOption(option)
        }
    }

    private fun textColor(option: MenuOption): Int = when {
        isMonkey && option == MenuOption.HIDE -> 0xFFFF453A.toInt()
        isMonkey -> if (isNightMode) 0xFFF2F2F7.toInt() else 0xFF1C1C1E.toInt()
        option == MenuOption.HIDE -> Color.parseColor("#FF8A80")
        option.label.startsWith("▶") -> Color.parseColor("#80D8FF")
        option == MenuOption.EXPRESSIONS -> Color.parseColor("#FFD180")
        else -> Color.WHITE
    }

    /** Above the character if there is room, otherwise below it, and always inside the screen. */
    private fun createParams(container: View, density: Float): WindowManager.LayoutParams {
        val unlimited = View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
        container.measure(unlimited, unlimited)
        val menuWidth = container.measuredWidth
        val menuHeight = container.measuredHeight
        val screen = ScreenSize.of(wm)
        val character = window.params
        val margin = (8 * density).toInt()

        val desiredX = character.x + (character.width - menuWidth) / 2
        val menuX = desiredX.coerceIn(margin, (screen.width - menuWidth - margin).coerceAtLeast(0))

        val spaceAbove = character.y - screen.topInset
        val desiredY = if (spaceAbove >= menuHeight) character.y - menuHeight else character.y + character.height
        val menuY = desiredY.coerceIn(
            screen.topInset + margin,
            (screen.height - screen.bottomInset - menuHeight - margin).coerceAtLeast(screen.topInset)
        )

        return WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = menuX
            y = menuY
        }
    }
}
