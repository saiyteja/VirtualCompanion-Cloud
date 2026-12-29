package com.example.virtualcompanion.service

import android.widget.Toast

/** The blue monkey: connects touch and menu with [MonkeyMovementController] and [MonkeyCompanion]. */
internal class MonkeyCharacter(
    private val window: CompanionWindow,
    onHide: () -> Unit
) : CompanionCharacter {

    private companion object {
        val FACES = listOf("Happy", "Sad", "Surprised", "Angry", "Sleepy", "Dizzy")
    }

    private val params = window.params
    private val renderer = window.renderer
    private val sounds = MonkeySounds(window.context)
    private val movement = MonkeyMovementController(onSound = sounds::play)

    // walks by itself and does not attack
    private val menu = CompanionMenu(
        window,
        listOf(
            MenuOption.LOVE, MenuOption.FEED, MenuOption.SLEEP, MenuOption.PLAY,
            MenuOption.EXPRESSIONS, MenuOption.IDLE, MenuOption.HIDE
        ),
        onOption = { if (it == MenuOption.HIDE) onHide() else onMenuOption(it) },
        onClosed = { companion.onMenuClosed() }
    )

    private val companion: MonkeyCompanion = MonkeyCompanion(
        window.context, window.wm, window.view, params, renderer, movement, sounds,
        screen = ::screen, isMenuOpen = { menu.isOpen }
    )
    private val screenOnOff = ScreenOnOff(window.context) { isOn -> if (isOn) renderer.start() else renderer.stop() }
    private var faceIndex = 0

    override val isBusy = false
    override val movesWhileTouched = true

    override fun prepare() {
        // walks in from outside the screen
        params.x = -params.width
        params.y = window.bounds().maxY
        companion.attach()
        renderer.onFrame = companion::onFrame
        movement.initialize(params.x.toFloat(), params.y.toFloat())
    }

    override fun start() = screenOnOff.start()

    override fun stop() {
        menu.dismiss()
        screenOnOff.stop()
        companion.detach()
        sounds.release()
    }

    // the monkey answers at once, without waiting for a possible second tap
    override fun onTap() = companion.onTap()
    override fun onSingleTap() = Unit
    override fun onDoubleTap() = companion.onDoubleTap()
    override fun onLongPress() = menu.show()

    override fun onDragStart() {
        menu.dismiss()
        companion.onDragStart()
    }

    override fun onDragEnd() = companion.onDragEnd()

    override fun onResized() {
        movement.syncPosition(params.x.toFloat(), params.y.toFloat())
        companion.onResized()
    }

    private fun onMenuOption(option: MenuOption) {
        when (option) {
            MenuOption.LOVE -> movement.love()
            MenuOption.FEED -> companion.askForFood()
            MenuOption.SLEEP -> movement.sleep()
            MenuOption.PLAY -> movement.play()
            MenuOption.EXPRESSIONS -> showNextFace()
            MenuOption.IDLE -> movement.stay()
            else -> Unit
        }
    }

    private fun showNextFace() {
        val face = FACES[faceIndex++ % FACES.size]
        renderer.playMouthClip("Face_$face", 2000L)
        Toast.makeText(window.context, "Expression: $face", Toast.LENGTH_SHORT).show()
    }

    private fun screen(): MonkeyCompanion.Screen {
        val screen = ScreenSize.of(window.wm)
        return MonkeyCompanion.Screen(screen.width, screen.height, screen.topInset, window.bounds())
    }
}
