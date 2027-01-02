package com.example.virtualcompanion.service

import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.drawable.Drawable
import android.util.Log
import android.view.WindowManager
import com.example.virtualcompanion.R
import com.example.virtualcompanion.renderer.FilamentRenderer
import kotlin.math.abs

/**
 * Brings the parts of the blue monkey together: movement, clips, sounds, touch, bubble, flying food, toys and sky. All of it advances
 * in [onFrame], which the renderer calls once for every picture it draws, so window, body and effects share one clock.
 */
internal class MonkeyCompanion(
    private val window: CompanionWindow,
    private val monkey: MonkeyMovementController,
    private val sounds: MonkeySounds,
    private val screen: () -> Screen,
    private val isMenuOpen: () -> Boolean,
    private val closeMenu: () -> Unit,
    private val isMusicPlaying: () -> Boolean,
    private val battery: MonkeyBattery,
    private val senses: MonkeySenses,
    private val screenTime: ScreenTimeKeeper
) : MonkeyBubble.Listener {

    /** Size of the screen, height of the status bar and the places the monkey window may take. */
    class Screen(val width: Int, val height: Int, val topInset: Int, val bounds: MovementBounds)

    companion object {
        private const val TAG = "MonkeyCompanion"

        /** Part of blue-monkey.glb that carries the headphones; no clip changes it. */
        private const val PHONES = "phones_on"

        /** The parts for the night, and the tuft of hair that has no room under the cap. */
        private const val CAP = "cap_on"
        private const val BLANKET = "blanket_on"
        private const val HAIR = "hair_on"

        /** If its sleep ends in the middle, cap and blanket shrink within this time. */
        private const val UNDRESS_SEC = 0.28f
        /** So long after the change to a new move the window becomes narrower. */
        private const val CUT_AFTER_SEC = 0.2f
        private const val SCREEN_CHECK_SEC = 0.5f

        /** The crown is this much lower while the monkey sits, as a share of the window height. */
        private const val SEATED_LOWER = 0.13f
        private const val LYING_LOWER = 0.27f

        /** A bubble points here while it stands. */
        private const val CROWN = 0.10f

        /** Middle of the head while it stands. */
        private const val HEAD_Y = 0.31f

        /** The picture stays this long after the catch, until the food in the hands has surely reached the screen. */
        private const val HAND_OVER_SEC = 0.05f

        /** A double tap asks for a trick; if a third tap follows within this time, it was not meant like that. */
        private const val TRICK_AFTER_SEC = 0.30f

        /** The head leans so far toward the finger that pets it, in degrees, and follows it at this speed. */
        private const val LEAN_ROLL = 11f
        private const val LEAN_PITCH = 9f
        private const val LEAN_RATE = 7f

        /** The same toward a toy. */
        private const val LOOK_ROLL = 10f
        private const val LOOK_PITCH = 15f
        private const val EDGE_SLACK = 0.02f

        /** After it has appeared the user first sees where it is, then it answers to the battery. */
        private const val BATTERY_AFTER_SEC = 0.8f

        /** What the user can answer to the question how much longer, in minutes. */
        private val MORE_MINUTES = listOf(5, 10, 15)

        /** The tired look comes in this time and goes twice as fast. */
        private const val TIRED_IN_SEC = 0.4f

        /** The upper eyelids hang and the outer ends of the eyebrows sink. */
        private val TIRED = listOf(
            FilamentRenderer.JointTweak("eyeO_L", height = 0.6f, down = 0.036f),
            FilamentRenderer.JointTweak("eyeO_R", height = 0.6f, down = 0.036f),
            FilamentRenderer.JointTweak("brow_L", down = 0.02f, turn = -16f),
            FilamentRenderer.JointTweak("brow_R", down = 0.02f, turn = 16f)
        )

        /** At a low battery it is tired only for this long. */
        private const val TIRED_ONCE_SEC = 9f

        /** Share of the change time for each joint: body 1, face a short moment, effects none. */
        fun jointBlend(name: String): Float = when {
            name.startsWith("eye") || name.startsWith("brow") || name.startsWith("mouth") || name.startsWith("blush") || name.startsWith("puff") -> 0.4f
            name == "cap" || name == CAP || name == HAIR || name.startsWith("blanket") -> 0f
            name.startsWith("star") || name.startsWith("dust") || name.startsWith("line") ||
                    name.startsWith("phones") || name.startsWith("spark") || name.startsWith("bite") || name.startsWith("crumb") ||
                    MonkeyFood.entries.any { name.startsWith(it.file) } -> 0f
            // if it is disturbed, what it holds shrinks away
            name == "ball" || name == "balloon" || name == "wand" || name == "cell" || name.startsWith("bar_") || name == "bolt" -> 0.5f
            else -> 1f
        }
    }

    private val context: Context = window.context
    private val windowManager: WindowManager = window.wm
    private val params: WindowManager.LayoutParams = window.params
    private val renderer: FilamentRenderer = window.renderer

    private val pictures: Map<MonkeyFood, Bitmap> = MonkeyFood.entries.associateWith { food ->
        context.assets.open("monkey_food/${food.file}.webp").use { BitmapFactory.decodeStream(it) }
    }
    private val play = MonkeyPlay(monkey, playSound = sounds::play)
    private val toys = MonkeyToyWindows(context, windowManager, { toyPicture("${it.file}_fly") }, play)
    private val toyPictures = mutableMapOf<String, Bitmap>()
    private val sky = MonkeySky(context, windowManager)
    private val flight = MonkeyFoodFlight(context, windowManager)
    private val bubble = MonkeyBubble(context, windowManager, { pictures.getValue(it) }, { toyPicture(it?.file ?: "tricks") }, sounds::play, this)

    private val speech = MonkeySpeech(context, windowManager)
    private val speaking = object : TellingStage {
        override val userIsBusy get() = this@MonkeyCompanion.userIsBusy
        override val isBusy get() = userIsBusy || shownSec < BATTERY_AFTER_SEC

        override fun say(reminder: Reminder, idea: MonkeyIdea?) {
            speak(reminder, idea)
            if (!monkey.brain.isNight) sounds.play(MonkeySound.POP)
        }

        override fun askMinutes(reminder: Reminder) = open(
            Speech(
                SpeechLook.MORE_TIME, context.getString(words.more(reminder)), context.getString(R.string.more_how_long),
                minutes = MORE_MINUTES, onMinutes = {
                    sounds.play(MonkeySound.TAP)
                    telling.onAnswer(it)
                },
                buttons = listOf(closeButton(reminder, isMain = false))
            )
        )

        override fun sayThanks(minutes: Int) = open(
            Speech(SpeechLook.MORE_TIME, context.getString(R.string.thanks, minutesText(minutes)), context.getString(R.string.thanks_back))
        )

        override fun closeSpeech() = speech.close()
        override fun onShown() = screenTime.onShown()
        override fun onAnswer(minutes: Int) = screenTime.onAnswer(minutes)
        override fun onClose() {
            screenTime.onClose()
            goHome(context)
        }

        override fun onNoAnswer() = screenTime.onNoAnswer()
        override fun onDone() = screenTime.end()
    }
    private val screenTimeSettings = ScreenTimeSettings(context)
    private val words = ScreenTimeWords(choice = screenTimeSettings::ideas)
    private val telling: MonkeyTelling = MonkeyTelling(monkey, words, speaking)

    private var place = screen()
    private var screenAge = 0f
    private var shownStage = -1
    private var stageTime = 0f
    private var wantedList: MonkeyBubble.Kind? = null
    private var dismissedAt = 0L
    private var showsPhones: Boolean? = null
    private var nightSize = -1f
    private var showsHair: Boolean? = null
    private var isFresh = false
    private var turnedSec = 0f
    private var needed = WindowCut.WHOLE

    private val fingers = MonkeyFingers()
    private val body = MonkeyBodyMap { name -> renderer.placeOf(name)?.let { it[0] * params.width to it[1] * params.height } }
    private var tapSpot: MonkeySpot? = null
    private var farthestPx = 0f
    private var trickIn = Float.NaN
    private var fingerX = 0f
    private var fingerY = 0f
    private var leanRoll = 0f
    private var leanPitch = 0f
    private var shownSec = 0f
    private var tiredForSec = 0f
    private var tiredLook = 0f

    /** The keyboard has opened or closed. */
    fun onKeyboard(isOpen: Boolean) {
        monkey.staysUp = isOpen
    }

    /** Must be called before the monkey's own window is added, because the sky belongs behind it. */
    fun attach() = sky.attach(place.width, place.height)

    /** While the monkey is hidden [onFrame] is not called, so everything waits where it was. */
    fun onHidden() {
        wantedList = null
        play.clear()
        toys.clear()
        trickIn = Float.NaN
        fingers.stop()
        if (monkey.isPetted) monkey.endPet()
        if (bubble.isOpen) monkey.goOn()
        bubble.remove()
        telling.onHidden()
        speech.remove()
        flight.setVisible(false)
        sky.hide()
    }

    /** Returns true if it gives the [greeting]. */
    fun onShown(greeting: MonkeyGreeting, isTest: Boolean = false): Boolean {
        refreshScreen()
        flight.setVisible(true)
        monkey.windowHeightPx = params.height.toFloat()
        monkey.music.isPlaying = isMusicPlaying()
        isFresh = true
        shownSec = 0f
        return monkey.onSeenAgain(place.bounds, greeting, isTest)
    }

    fun detach() {
        renderer.onFrame = null
        bubble.remove()
        speech.remove()
        flight.remove()
        toys.clear()
        sky.detach()
    }

    // ------------------------------------------------------------ every picture

    fun onFrame(dt: Float) {
        screenAge += dt
        if (screenAge > SCREEN_CHECK_SEC) refreshScreen()
        monkey.music.isPlaying = isMusicPlaying()
        monkey.windowHeightPx = params.height.toFloat()
        if (isMenuOpen() && !monkey.isWaiting && !monkey.isAsleep) monkey.waitForUser()
        wantedList?.let { if (monkey.isCalm) openList(it) }
        touch(dt)
        followBattery(dt)
        followPhone(dt)
        telling.step(dt)
        monkey.step(dt, place.bounds)
        playWithToys(dt)

        val started = shownStage != monkey.stageCount
        if (started) {
            shownStage = monkey.stageCount
            stageTime = 0f
            // at the first sight after a while nothing has to change softly
            renderer.playAnimation(monkey.clip, monkey.stage.loop, if (isFresh) 0f else monkey.stage.blendSec, restart = true)
            if (!monkey.isWaiting) bubble.close()
            renderer.maxFps = when (monkey.stage) {
                MonkeyMovementController.Stage.ASLEEP, MonkeyMovementController.Stage.DOZE -> 30
                MonkeyMovementController.Stage.SLEEP_EYE, MonkeyMovementController.Stage.SLEEP_TURN,
                MonkeyMovementController.Stage.IDLE, MonkeyMovementController.Stage.CURIOUS,
                MonkeyMovementController.Stage.HOPE, MonkeyMovementController.Stage.CLING,
                MonkeyMovementController.Stage.SIT, MonkeyMovementController.Stage.MUSIC_WAIT,
                MonkeyMovementController.Stage.CHILL, MonkeyMovementController.Stage.CHILL_PEEK,
                MonkeyMovementController.Stage.CHILL_WAIT, MonkeyMovementController.Stage.PET_HEAD,
                MonkeyMovementController.Stage.PET_CHEEK, MonkeyMovementController.Stage.PET_SIT,
                MonkeyMovementController.Stage.PET_CHILL, MonkeyMovementController.Stage.PET_CLING,
                MonkeyMovementController.Stage.PET_SLEEP, MonkeyMovementController.Stage.SULK -> 60
                else -> 0
            }
        }
        isFresh = false
        dressForNight(dt)
        if (showsPhones != monkey.wearsPhones) {
            showsPhones = monkey.wearsPhones
            renderer.setNodeVisible(PHONES, monkey.wearsPhones)
        }
        renderer.clipTimeSec = monkey.clipTime
        cutWindow(started, dt)
        moveWindow()
        effects(stageTime, monkey.clipTime)
        stageTime = monkey.clipTime
        turnedSec += dt
        fly(dt)
        if (sky.hasBadge) {
            val lower = if (monkey.isLying || monkey.isAsleep) LYING_LOWER else if (monkey.isSeated) SEATED_LOWER else 0f
            sky.placeBadge(
                params.x + params.width * 0.5f, params.y + params.height * (HEAD_Y + lower), monkeyPx, place.width
            )
        }
        sky.step(dt)
    }

    /** The toy goes at once when the user wants something else. */
    private fun playWithToys(dt: Float) {
        if (play.isPlaying && (telling.isOn || isMenuOpen() || bubble.isOpen || wantedList != null)) play.stop()
        val h = params.height
        val spot = MonkeyToyPaths.KICK
        play.step(
            dt, ToyRoom(0f, place.topInset.toFloat(), place.width.toFloat(), place.bounds.maxY + h * (spot.y + spot.radius), monkeyPx),
            place.bounds, params.width.toFloat()
        )
        toys.show(play.things, monkeyPx)
    }

    private fun toyPicture(file: String) = toyPictures.getOrPut(file) {
        context.assets.open("monkey_toys/$file.webp").use { BitmapFactory.decodeStream(it) }
    }

    /** Lets the monkey answer to the cable and to a full or empty battery, but never while the user is doing something with it. */
    private fun followBattery(dt: Float) {
        battery.step(dt)
        shownSec += dt
        tiredForSec -= dt
        monkey.brain.isCharging = battery.isCharging
        monkey.brain.isBatteryLow = battery.isTired
        val event = battery.event
        if (event != null && shownSec > BATTERY_AFTER_SEC && !userIsBusy && !telling.isOn && monkey.react(event) != BatteryAnswer.LATER) {
            battery.onTold(event)
            if (event.isCable) sky.badge(battery.percent, isCharging = battery.isPlugged)
            tiredForSec = if (event == BatteryEvent.LOW) TIRED_ONCE_SEC else 0f
        }
        val isTired = (battery.isTired || tiredForSec > 0f) && monkey.mayLookTired
        tiredLook = (tiredLook + (if (isTired) dt else -2f * dt) / TIRED_IN_SEC).coerceIn(0f, 1f)
        renderer.tweak(TIRED, tiredLook)
    }

    private val userIsBusy: Boolean
        get() = window.isTouched || fingers.isPetting || isMenuOpen() || bubble.isOpen || wantedList != null || !trickIn.isNaN()

    /** The same with what happens to the phone in the hand: shaken, laid on its face, or something plugged into it. */
    private fun followPhone(dt: Float) {
        senses.step(dt)
        val isBusy = userIsBusy || telling.isOn || shownSec < BATTERY_AFTER_SEC
        monkey.feelShake(if (isBusy) Shake.NONE else senses.shake)
        val event = senses.event
        if (event != null && !isBusy && monkey.react(event)) senses.onTold(event)
    }

    // ------------------------------------------------------------ the screen time

    /** It has something to say, or nothing any more. */
    fun remind(reminder: Reminder?, isVisiting: Boolean) = telling.remind(reminder, isVisiting)

    private fun speak(reminder: Reminder, idea: MonkeyIdea?) {
        // if it compares two days, what matters is the difference
        val isDifference = reminder.kind.isWelcome || reminder.kind == ReminderKind.OPENED_LESS || reminder.kind == ReminderKind.OPENED_MORE
        val time = minutesText(if (isDifference) abs(reminder.minutes - reminder.before) else reminder.minutes)
        val isQuestion = reminder.kind == ReminderKind.ASK
        val look = when (reminder.kind) {
            ReminderKind.BREAK, ReminderKind.LEFT_LATE -> idea?.look ?: SpeechLook.PLANT
            ReminderKind.ASK -> SpeechLook.TIME_OVER
            ReminderKind.PRAISE, ReminderKind.OPENED_LESS, ReminderKind.WELCOME_TODAY, ReminderKind.WELCOME_YESTERDAY -> SpeechLook.PROUD
            ReminderKind.OPENED_MORE -> SpeechLook.MORE_TIME
            ReminderKind.CLOSED_LESS -> SpeechLook.PLANT
        }
        val below = when (reminder.kind) {
            ReminderKind.BREAK, ReminderKind.LEFT_LATE -> idea?.text(context)
            ReminderKind.ASK -> context.getString(words.stop())
            ReminderKind.PRAISE -> null
            else -> context.getString(words.below(reminder), minutesText(reminder.before))
        }
        open(
            Speech(
                look, context.getString(words.title(reminder), appName(reminder.app), time), below,
                icon = appIcon(reminder.app), marked = time,
                buttons = if (!isQuestion) emptyList() else listOf(
                    closeButton(reminder, isMain = true),
                    Speech.Button(context.getString(R.string.add_time), isMain = false) {
                        sounds.play(MonkeySound.TAP)
                        telling.onMore()
                    }
                )
            )
        )
    }

    private fun closeButton(reminder: Reminder, isMain: Boolean) =
        Speech.Button(context.getString(R.string.close_app, appName(reminder.app)), isMain) {
            sounds.play(MonkeySound.TAP)
            telling.onClose()
        }

    private fun open(words: Speech) {
        refreshScreen()
        speech.say(
            words, params.x + params.width / 2f, params.y + params.height * CROWN,
            params.y + params.height * 0.97f, place.width, place.topInset,
            onTap = if (words.buttons.isEmpty()) telling::dismiss else null
        )
    }

    private fun appIcon(app: String): Drawable? = try {
        context.packageManager.getApplicationIcon(app)
    } catch (_: PackageManager.NameNotFoundException) {
        null
    }

    private fun appName(app: String): String = try {
        val packages = context.packageManager
        packages.getApplicationLabel(packages.getApplicationInfo(app, 0)).toString()
    } catch (_: PackageManager.NameNotFoundException) {
        context.getString(R.string.this_app)
    }

    private fun minutesText(minutes: Int) = minutesText(context, minutes)

    private fun dressForNight(dt: Float) {
        val size = if (monkey.isTucked) 1f else (nightSize - dt / UNDRESS_SEC).coerceAtLeast(0f)
        if (size != nightSize) {
            // the clip has already put them away when it ends by itself, so then this cannot be seen
            nightSize = size
            renderer.setNodeSize(CAP, size)
            renderer.setNodeSize(BLANKET, size)
        }
        val hair = !monkey.hidesHair && (monkey.isTucked || size < 0.5f)
        if (showsHair != hair) {
            showsHair = hair
            renderer.setNodeVisible(HAIR, hair)
        }
    }

    /** The window is only as large as the body in this move, so that the screen beside it can be touched. */
    private fun cutWindow(started: Boolean, dt: Float) {
        val isUndressing = !monkey.isTucked && nightSize > 0f
        // two fingers find more room on the whole window
        val room = if (window.isTouched || isUndressing) WindowCut.WHOLE else MonkeyRoom.of(monkey.clip, monkey.wearsPhones)
        // at the start of a move it is still in the pose of the move before
        if (started) turnedSec = 0f
        needed = if (turnedSec < monkey.stage.blendSec + CUT_AFTER_SEC) needed + room else room
        window.cut.step(needed, dt)
        window.isTouchable = !monkey.isInTheWay
    }

    private fun moveWindow() {
        if (monkey.stage != MonkeyMovementController.Stage.HELD) {
            params.x = Math.round(monkey.posX)
            params.y = Math.round(monkey.posY)
        }
        try {
            window.update()
        } catch (e: Exception) {
            Log.e(TAG, "Failed to move the monkey", e)
        }
    }

    fun refreshScreen() {
        screenAge = 0f
        val now = screen()
        if (now.width != place.width || now.height != place.height) {
            bubble.remove()
            play.clear()
            sky.resize(now.width, now.height)
        }
        place = now
    }

    private fun fly(dt: Float) {
        if (!flight.isFlying) return
        val t = monkey.clipTime
        if (monkey.stage == MonkeyMovementController.Stage.EAT) {
            if (t >= MonkeyPaths.CATCH_SEC + HAND_OVER_SEC) return flight.remove()
            val endY = place.bounds.maxY - MonkeyPaths.EAT.z(MonkeyPaths.CATCH_SEC) * monkey.monkeyPx
            flight.fly(
                t / MonkeyPaths.CATCH_SEC,
                params.x + params.width * MonkeyPaths.CATCH_X, endY + params.height * MonkeyPaths.CATCH_Y,
                params.height * MonkeyPaths.CATCH_SIZE, MonkeyPaths.CATCH_TILT
            )
        } else if (monkey.willEat) flight.hover(dt)
        else flight.remove()
    }

    private fun effects(before: Float, now: Float) {
        val stage = monkey.stage
        val w = params.width
        val h = params.height
        val middle = params.x + w * 0.5f
        fun every(sec: Float, from: Float, to: Float) =
            now in from..to && ((before - from) / sec).toInt() != ((now - from) / sec).toInt()
        when (stage) {
            MonkeyMovementController.Stage.LOVE ->
                if (every(0.24f, 0.2f, 2.0f)) heart(middle, h)
            MonkeyMovementController.Stage.JOY ->
                if (every(0.24f, 0.9f, 3.4f)) heart(middle, h)
            MonkeyMovementController.Stage.EAT ->
                if (every(0.17f, 3.6f, 4.6f)) heart(middle, h)
            MonkeyMovementController.Stage.CHEER ->
                if (before < 0.3f && now >= 0.3f) sky.confetti(middle, params.y + h * 0.42f)
            MonkeyMovementController.Stage.ASLEEP ->
                if (every(1.45f, 0f, Float.MAX_VALUE)) sky.z(middle - monkey.side * w * 0.20f, params.y + h * 0.50f)
            else -> Unit
        }
        // a nap is the monkey's own idea, so the screen stays as bright as it is
        sky.setNight(
            !monkey.isNapping && when (stage) {
                MonkeyMovementController.Stage.ASLEEP, MonkeyMovementController.Stage.SLEEP_EYE,
                MonkeyMovementController.Stage.SLEEP_TURN, MonkeyMovementController.Stage.PET_SLEEP -> true
                MonkeyMovementController.Stage.BEDTIME, MonkeyMovementController.Stage.NIGHT_DOWN -> now > 1.6f
                else -> false
            }
        )
    }

    private fun heart(middle: Float, h: Int) {
        val side = if (heartCount++ % 2 == 0) -1f else 1f
        sky.heart(middle + side * h * (0.14f + 0.10f * Math.random().toFloat()), params.y + h * 0.26f)
    }

    private var heartCount = 0

    // ------------------------------------------------------------ the user

    fun onTouchDown(x: Float, y: Float) {
        fingers.onDown()
        farthestPx = 0f
        tapSpot = body.spotAt(x, y, monkeyPx, EDGE_SLACK)
    }

    /** The finger moves, [wayPx] from where it came down. Returns true while it only rubs, false when it may pick the monkey up. */
    fun onRub(x: Float, y: Float, wayPx: Float): Boolean {
        farthestPx = maxOf(farthestPx, wayPx)
        val spot = body.spotAt(x, y, monkeyPx, MonkeyFingers.SLIP_OFF)
        if (fingers.picksUp(spot != null, wayPx / monkeyPx, density / monkeyPx)) return false
        fingerX = x / monkeyPx
        fingerY = y / monkeyPx
        if (monkey.mayBePetted) fingers.onRub(fingerX, fingerY, spot)
        return true
    }

    fun onTouchEnd() = fingers.onUp()

    /** The finger rests on it. Returns false if it rather rubs, so that the menu must not open. */
    fun onLongPress(): Boolean {
        if (isRubbed || telling.isOn) return false
        fingers.onLongPress()
        return true
    }

    /** True while it is petted, also between two strokes, and as soon as a finger does more than tap or press. */
    private val isRubbed: Boolean
        get() = fingers.isPetting || farthestPx > MonkeyFingers.REST_DP * density

    private val density: Float
        get() = window.density

    private val monkeyPx: Float
        get() = params.height * MonkeyMovementController.HEIGHT_IN_WINDOW

    /** Petting, and what follows a tap a moment later. */
    private fun touch(dt: Float) {
        val heartIsDue = fingers.step(dt)
        val spot = fingers.spot
        if (fingers.isPetting && spot != null) {
            if (bubble.isOpen) bubble.close()
            if (isMenuOpen()) closeMenu()
            monkey.pet(spot, dt)
            if (heartIsDue && monkey.isPetted) heart(params.x + params.width * 0.5f, params.height)
        } else if (monkey.isPetted) monkey.endPet()
        leanHead(dt)
        trickIn -= dt
        if (trickIn <= 0f) {
            trickIn = Float.NaN
            monkey.trick()
        }
    }

    /** The clips of petting move the head by themselves; on top of that it follows the finger. With a toy it follows the toy. */
    private fun leanHead(dt: Float) {
        var roll = 0f
        var pitch = 0f
        val nose = if (fingers.isPetting && fingers.isDown && monkey.isPetted) renderer.placeOf("nose") else null
        if (nose != null) {
            roll = ((fingerX - nose[0] * params.width / monkeyPx) / 0.2f).coerceIn(-1f, 1f) * LEAN_ROLL
            pitch = ((nose[1] * params.height / monkeyPx - fingerY) / 0.25f).coerceIn(-0.5f, 1f) * LEAN_PITCH
        }
        val toy = play.watched
        if (nose == null && toy != null) {
            val awayX = (toy.x - params.x - params.width * 0.5f) / monkeyPx
            val above = (params.y + params.height * HEAD_Y - toy.y) / monkeyPx
            roll = (awayX / 0.6f).coerceIn(-1f, 1f) * LOOK_ROLL
            pitch = (above / 1.2f).coerceIn(-1f, 1f) * LOOK_PITCH
        }
        val k = 1f - kotlin.math.exp(-LEAN_RATE * dt)
        leanRoll += (roll - leanRoll) * k
        leanPitch += (pitch - leanPitch) * k
        renderer.lean("head", leanRoll, leanPitch)
    }

    fun onTap() {
        // a very short stroke
        if (isRubbed) return
        val spot = tapSpot
        trickIn = Float.NaN
        if (telling.isSpeaking) return telling.onTap()
        if (fingers.onTap()) {
            bubble.close()
            return monkey.sulk()
        }
        if (monkey.isSulking) return monkey.sulkMore()
        monkey.brain.onTouched()
        when {
            // this tap has just closed the bubble or the menu
            android.os.SystemClock.uptimeMillis() - dismissedAt < 400L -> Unit
            bubble.isOpen -> {
                bubble.close()
                monkey.goOn()
            }
            monkey.isAsleep -> monkey.tapAsleep()
            spot != null && !monkey.answerTap(spot) -> {
                renderer.playMouthClip("Face_Happy", 1200L)
                sounds.play(MonkeySound.GIGGLE)
            }
        }
    }

    fun onDoubleTap() {
        if (isRubbed) return
        trickIn = Float.NaN
        if (telling.isOn) return
        if (fingers.onTap()) {
            bubble.close()
            return monkey.sulk()
        }
        if (monkey.isAsleep || monkey.isSulking) return
        bubble.close()
        trickIn = TRICK_AFTER_SEC
    }

    fun onMenuClosed() {
        dismissedAt = android.os.SystemClock.uptimeMillis()
        monkey.goOn()
    }

    fun onDragStart() {
        fingers.stop()
        wantedList = null
        trickIn = Float.NaN
        bubble.remove()
        flight.remove()
        telling.dismiss()
        monkey.onHeld()
    }

    fun onDragEnd() {
        refreshScreen()
        monkey.windowHeightPx = params.height.toFloat()
        monkey.resetToIdleAfterDrag(params.x.toFloat(), params.y.toFloat())
    }

    fun onResized() {
        fingers.stop()
        play.stop()
        bubble.remove()
        telling.dismiss()
        refreshScreen()
        monkey.windowHeightPx = params.height.toFloat()
        monkey.place(params.x.toFloat(), params.y.toFloat())
    }

    /** Opens the list of foods as soon as the monkey has time for it. */
    fun askForFood() = askFor(MonkeyBubble.Kind.FOODS)

    /** The same with the toys and tricks. */
    fun askForToy() = askFor(MonkeyBubble.Kind.TOYS)

    private fun askFor(list: MonkeyBubble.Kind) {
        if (monkey.isAsleep) monkey.wakeUp()
        wantedList = list
    }

    private fun openList(list: MonkeyBubble.Kind) {
        wantedList = null
        if (!monkey.waitForUser(hoping = true)) return
        refreshScreen()
        val h = params.height
        val crown = CROWN + if (monkey.isLying) LYING_LOWER else if (monkey.isSeated) SEATED_LOWER else 0f
        bubble.open(
            params.x + params.width / 2f, params.y + h * crown,
            params.y + h * 0.97f,
            place.width, place.topInset, list
        )
    }

    override fun onFoodListOpened() {
        monkey.waitForUser(hoping = true)
    }

    override fun onFood(food: MonkeyFood, x: Float, y: Float, size: Float) {
        // blue-monkey.glb holds every food in three pieces, all in the same place
        for (f in MonkeyFood.entries) for (piece in 0..2) renderer.setNodeVisible("${f.file}_$piece", f == food)
        flight.begin(pictures.getValue(food), x, y, size, params.height * MonkeyPaths.CATCH_SIZE)
        sounds.play(MonkeySound.WHOOSH)
        monkey.eat()
    }

    override fun onSleep() = monkey.sleep()

    override fun onToy(toy: MonkeyToy?) = if (toy == null) monkey.play() else monkey.playWith(toy)

    override fun onDismissed() {
        dismissedAt = android.os.SystemClock.uptimeMillis()
        monkey.goOn()
    }
}
