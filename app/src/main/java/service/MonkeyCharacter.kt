package com.example.virtualcompanion.service

import android.os.SystemClock
import android.widget.Toast
import java.time.LocalDate

/** The blue monkey: connects touch and menu with [MonkeyMovementController] and [MonkeyCompanion]. */
internal class MonkeyCharacter(
    private val window: CompanionWindow,
    private val screenTime: ScreenTimeKeeper,
    onHide: () -> Unit
) : CompanionCharacter {

    private companion object {
        const val TEST_NIGHT_MS = 8 * 3_600_000L
        val FACES = listOf("Happy", "Grin", "Silly", "Surprised", "Whistle", "Sad", "Pout", "Angry", "Sleepy", "Dizzy")
    }

    private val params = window.params
    private val renderer = window.renderer
    private val sounds = MonkeySounds(window.context)
    private val movement = MonkeyMovementController(playSound = sounds::play)
    private val settings = CompanionSettings(window.context)
    private val musicWatcher = MusicWatcher(window.context)
    private val keyboard = KeyboardWatcher(window.context, window.wm) { companion.onKeyboard(it) }
    private val memory = MonkeyMemory(window.context)
    private val battery = MonkeyBattery(memory.battery) { memory.battery = it }
    private val batteryWatcher = BatteryWatcher(window.context, ::onBattery)

    private val senses = MonkeySenses()
    private val phoneWatcher = PhoneWatcher(window.context, senses)

    // one instance can watch for one thing only
    private val batterySettings = CompanionSettings(window.context)
    private val toySettings = CompanionSettings(window.context)
    private val phoneSettings = CompanionSettings(window.context)
    private var realBattery: BatteryReading? = null
    private var hiddenAtMs = 0L
    private var isShown = false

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
        window, movement, sounds,
        screen = ::screen, isMenuOpen = { menu.isOpen }, closeMenu = { menu.dismiss() },
        isMusicPlaying = { musicWatcher.isPlaying && settings.dancesToMusic },
        battery = battery, senses = senses, screenTime = screenTime
    )
    private var faceIndex = 0

    override val isBusy = false
    override val movesWhileTouched = true

    override fun prepare() {
        // walks in from outside the screen
        memory.load(movement.brain)
        movement.brain.testTime = settings.testTime
        settings.watchTest(::onTest)
        battery.isOn = settings.reactsToBattery
        batterySettings.watchBattery(onSwitch = { battery.isOn = settings.reactsToBattery }, onTest = ::onBatteryTest)
        movement.brain.mayTakeToys = settings.takesToys
        toySettings.watchToys(onSwitch = { movement.brain.mayTakeToys = settings.takesToys }, onTest = ::onToyTest)
        senses.isOn = settings.reactsToPhone
        phoneSettings.watchPhone(onSwitch = ::onPhoneSwitch, onTest = ::onPhoneTest)
        params.x = -params.width
        params.y = window.bounds().maxY
        companion.attach()
        renderer.onFrame = companion::onFrame
        movement.initialize(params.x.toFloat(), params.y.toFloat())
    }

    override fun onShown(awayMs: Long?) {
        val hiddenSec = if (hiddenAtMs > 0L) (SystemClock.elapsedRealtime() - hiddenAtMs) / 1000f else Float.MAX_VALUE
        if (hiddenAtMs > 0L) movement.brain.rest(hiddenSec)
        battery.onSeenAgain(hiddenSec)
        batteryWatcher.start()
        hiddenAtMs = 0L
        musicWatcher.start()
        keyboard.start()
        isShown = true
        if (senses.isOn) phoneWatcher.start()
        if (awayMs != null) movement.brain.onUnlocked()
        val today = LocalDate.now().toEpochDay()
        val greeting = if (awayMs == null || !settings.greets) MonkeyGreeting.NONE
        else greetingAfter(awayMs, hadMorning = memory.lastMorning == today)
        val isRealMorning = greeting == MonkeyGreeting.MORNING && settings.testTime == null
        if (companion.onShown(greeting) && isRealMorning) memory.lastMorning = today
    }

    private fun greetingAfter(awayMs: Long, hadMorning: Boolean): MonkeyGreeting {
        val testTime = settings.testTime
        val testMs = settings.testAwayMin * 60_000L
        return MonkeyGreeting.after(
            awayMs = when {
                testMs > 0L -> testMs
                // a morning only comes after a night
                testTime == MonkeyBrain.DayTime.MORNING -> TEST_NIGHT_MS
                else -> awayMs
            },
            movement.brain.dayTime, hadMorning = hadMorning && testTime == null, sleeps = movement.isAsleep
        )
    }

    /** The user has chosen something in the test section: it acts at once as if the phone was just unlocked. */
    private fun onTest() {
        movement.brain.testTime = settings.testTime
        if (!isShown) return
        movement.brain.onUnlocked()
        companion.onShown(greetingAfter(0L, hadMorning = false), isTest = true)
    }

    private fun onBattery(reading: BatteryReading) {
        realBattery = reading
        val test = settings.testBattery
        battery.onReading(if (test == null) reading else pretended(test))
    }

    private fun pretended(test: BatteryTest) =
        BatteryReading(test.percent ?: battery.percent.takeIf { it >= 0 } ?: realBattery?.percent ?: 50, test.isPlugged)

    /** The user has chosen something for the battery in the test section. */
    private fun onBatteryTest() {
        val test = settings.testBattery
        if (test != null) battery.pretend(pretended(test), test.event)
        else realBattery?.let {
            battery.onSeenAgain(Float.MAX_VALUE)
            battery.onReading(it)
        }
    }

    /** The user has tapped a toy in the test section: the monkey takes it at once. */
    private fun onToyTest() {
        if (isShown) settings.testToy?.let { companion.onToy(it) }
    }

    /** While the switch is off, the sensor is off too. */
    private fun onPhoneSwitch() {
        senses.isOn = settings.reactsToPhone
        if (senses.isOn && isShown) phoneWatcher.start() else phoneWatcher.stop()
        // nobody would tell it any more that the phone was turned round
        if (!senses.isOn) movement.react(PhoneEvent.FACE_UP)
    }

    private fun onPhoneTest() {
        if (isShown) settings.testPhone?.let(senses::pretend)
    }

    override fun onHidden() {
        isShown = false
        phoneWatcher.stop()
        batteryWatcher.stop()
        menu.dismiss()
        companion.onHidden()
        musicWatcher.stop()
        keyboard.stop()
        hiddenAtMs = SystemClock.elapsedRealtime()
        memory.save(movement.brain)
    }

    override fun stop() {
        settings.stopWatching()
        batterySettings.stopWatching()
        toySettings.stopWatching()
        phoneSettings.stopWatching()
        phoneWatcher.stop()
        batteryWatcher.stop()
        menu.dismiss()
        companion.detach()
        musicWatcher.stop()
        keyboard.stop()
        sounds.release()
        // while it is hidden the values were saved already
        if (hiddenAtMs == 0L) memory.save(movement.brain)
    }

    override fun onTouchDown(x: Float, y: Float) = companion.onTouchDown(x, y)
    override fun onRub(x: Float, y: Float, wayPx: Float) = companion.onRub(x, y, wayPx)
    override fun onTouchEnd() = companion.onTouchEnd()

    // the monkey answers at once, without waiting for a possible second tap
    override fun onTap() = companion.onTap()
    override fun onSingleTap() = Unit
    override fun onDoubleTap() = companion.onDoubleTap()
    override fun onLongPress() {
        if (companion.onLongPress()) menu.show()
    }

    override fun onDragStart() {
        menu.dismiss()
        companion.onDragStart()
    }

    override fun onDragEnd() = companion.onDragEnd()

    override fun remind(reminder: Reminder?, isVisiting: Boolean) = companion.remind(reminder, isVisiting)

    override fun onResized() {
        menu.dismiss()
        movement.syncPosition(params.x.toFloat(), params.y.toFloat())
        companion.onResized()
    }

    private fun onMenuOption(option: MenuOption) {
        when (option) {
            MenuOption.LOVE -> movement.love()
            MenuOption.FEED -> companion.askForFood()
            MenuOption.SLEEP -> movement.sleep()
            MenuOption.PLAY -> companion.askForToy()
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
