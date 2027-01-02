package com.example.virtualcompanion.service

/** What [MonkeyTelling] shows; separate from it, so that the order of things can be tested without a screen. */
internal interface TellingStage {
    /** The user does something else with the monkey, or has just unlocked the phone. */
    val isBusy: Boolean

    /** Only the first of these. */
    val userIsBusy: Boolean

    /** Shows the first words of the reminder, with the answers if it is a question. */
    fun say(reminder: Reminder, idea: MonkeyIdea?)

    /** The user wants more time: lets them choose how much. */
    fun askMinutes(reminder: Reminder)
    fun sayThanks(minutes: Int)
    fun closeSpeech()

    /** The user can read it. */
    fun onShown()
    fun onAnswer(minutes: Int)

    /** The user wants to leave the app: shows the home screen. */
    fun onClose()
    fun onNoAnswer()

    /** Nothing more to say. */
    fun onDone()
}

/**
 * Leads the monkey through a [Reminder]: it waits until it has time, comes, speaks, maybe shows its idea, listens to the
 * answer, and goes on with its life.
 */
internal class MonkeyTelling(
    private val monkey: MonkeyMovementController, private val words: ScreenTimeWords, private val show: TellingStage
) {
    companion object {
        /** So long it only speaks before it does what it has proposed. */
        const val MOVE_AFTER_SEC = 2.6f
        const val PROUD_AFTER_SEC = 0.5f
        const val MESSAGE_SEC = 10f
        const val QUESTION_SEC = 45f
        const val PRAISE_SEC = 4.5f
        const val COMPARE_SEC = 6.5f
        const val THANKS_SEC = 3.6f

        /** If it was only there for this, it waves and then goes away. */
        const val GOODBYE_SEC = 2.3f

        /** The home screen should be there long before. */
        const val CLOSING_SEC = 4f
    }

    private enum class Step { NOTHING, WAITING, COMING, SPEAKING, THANKING, CLOSING, LEAVING }

    private var step = Step.NOTHING
    private var reminder: Reminder? = null
    private var idea: MonkeyIdea? = null
    private var isVisiting = false
    private var comesIn = false
    private var hasMoved = false

    /** The hello after the unlock is still going on. */
    private var isGreeting = false

    /** One thing is said and the next comes at once, so it stays where it is and does not go back to bed in between. */
    private var staysForNext = false
    private var sec = 0f

    /** It is coming or speaking, so nothing else should begin now. */
    val isOn: Boolean
        get() = step != Step.NOTHING && step != Step.WAITING

    val isSpeaking: Boolean
        get() = step == Step.SPEAKING || step == Step.THANKING

    /** Something new to say, or null to take it back. */
    fun remind(new: Reminder?, isVisiting: Boolean) {
        if (new == null) {
            if (step != Step.NOTHING) finish()
            return
        }
        // only the minutes have changed while it was waiting or coming
        val isSame = reminder != null && !isSpeaking && step != Step.LEAVING && reminder?.kind == new.kind
        reminder = new
        if (isSame) return
        if (isSpeaking || step == Step.CLOSING) {
            staysForNext = true
            show.closeSpeech()
        } else if (isOn) finish()
        reminder = new
        isGreeting = new.kind.isWelcome && !new.isTest
        this.isVisiting = isVisiting
        comesIn = isVisiting
        step = Step.WAITING
    }

    fun step(dt: Float) {
        val r = reminder ?: return
        sec += dt
        when (step) {
            Step.NOTHING -> Unit
            // for a visit it comes at once, because it must not be seen where it was before
            // good news after an unlock belong to the greeting, so it does not wait any longer than for that
            Step.WAITING -> if (isGreeting && monkey.shortenGreeting()) isGreeting = false
            else if (comesIn || !(if (r.kind.isWelcome) show.userIsBusy else show.isBusy)) {
                val first = if (r.kind == ReminderKind.PRAISE || r.kind == ReminderKind.CLOSED_LESS) MonkeyMovementController.Stage.CHEER else null
                if (monkey.comeToTell(toMiddle = r.kind == ReminderKind.ASK, fromOutside = comesIn, first = first, goesOn = staysForNext)) {
                    comesIn = false
                    staysForNext = false
                    step = Step.COMING
                }
            }
            Step.COMING -> when {
                monkey.mayTell -> {
                    idea = if (r.kind == ReminderKind.BREAK || r.kind == ReminderKind.LEFT_LATE) words.idea(monkey.brain.dayTime) else null
                    hasMoved = false
                    begin(Step.SPEAKING)
                    show.say(r, idea)
                    show.onShown()
                }
                // the user has taken it away, or the keyboard has opened
                !monkey.comesToTell -> step = Step.WAITING
            }
            Step.SPEAKING -> {
                stand()
                val move = when (r.kind) {
                    ReminderKind.PRAISE, ReminderKind.CLOSED_LESS, ReminderKind.OPENED_LESS -> MonkeyMovementController.Stage.LOVE
                    ReminderKind.OPENED_MORE -> MonkeyMovementController.Stage.SALUTE
                    ReminderKind.WELCOME_TODAY, ReminderKind.WELCOME_YESTERDAY -> MonkeyMovementController.Stage.CHEER
                    ReminderKind.BREAK, ReminderKind.ASK, ReminderKind.LEFT_LATE -> idea?.move
                }
                if (move != null && !hasMoved && sec > if (idea == null) PROUD_AFTER_SEC else MOVE_AFTER_SEC) {
                    hasMoved = true
                    monkey.showWhileTelling(move)
                }
                val most = when (r.kind) {
                    ReminderKind.BREAK, ReminderKind.LEFT_LATE -> MESSAGE_SEC
                    ReminderKind.ASK -> QUESTION_SEC
                    ReminderKind.PRAISE -> PRAISE_SEC
                    ReminderKind.OPENED_LESS, ReminderKind.OPENED_MORE, ReminderKind.CLOSED_LESS, ReminderKind.WELCOME_TODAY,
                    ReminderKind.WELCOME_YESTERDAY -> COMPARE_SEC
                }
                if (sec > most || monkey.staysUp) dismiss()
            }
            Step.THANKING -> {
                stand()
                if (sec > THANKS_SEC || monkey.staysUp) leave()
            }
            // on the home screen the reminder is taken back; this is only for the case that it does not come
            Step.CLOSING -> if (sec > CLOSING_SEC) {
                show.onNoAnswer()
                done()
            }
            // the user may still hold it
            Step.LEAVING -> if (sec > GOODBYE_SEC && !show.isBusy) done()
        }
    }

    /** After a tap or a cuddle it turns to the user again. */
    private fun stand() {
        if (monkey.stage == MonkeyMovementController.Stage.IDLE) monkey.waitForUser(hoping = true)
    }

    private fun begin(next: Step) {
        step = next
        sec = 0f
    }

    /** The user wants more time and will say how much. */
    fun onMore() {
        val r = reminder ?: return
        if (step != Step.SPEAKING || r.kind != ReminderKind.ASK) return
        sec = 0f
        show.askMinutes(r)
    }

    fun onAnswer(minutes: Int) {
        if (step != Step.SPEAKING) return
        show.onAnswer(minutes)
        begin(Step.THANKING)
        show.sayThanks(minutes)
        monkey.showWhileTelling(MonkeyMovementController.Stage.SALUTE)
    }

    /** The user wants to stop now. */
    fun onClose() {
        if (step != Step.SPEAKING) return
        begin(Step.CLOSING)
        show.closeSpeech()
        show.onClose()
    }

    /** The user has closed the message, or has begun something else with the monkey. */
    fun dismiss() {
        when (step) {
            Step.SPEAKING -> {
                if (reminder?.kind == ReminderKind.ASK) show.onNoAnswer()
                leave()
            }
            Step.THANKING -> leave()
            Step.COMING -> {
                monkey.endTelling()
                step = Step.WAITING
            }
            else -> Unit
        }
    }

    /** A tap on the monkey: a message goes away, a question stays. */
    fun onTap() {
        if (reminder?.kind != ReminderKind.ASK || step == Step.THANKING) dismiss()
    }

    private fun leave() {
        show.closeSpeech()
        if (!isVisiting) return done()
        monkey.endTelling(MonkeyMovementController.Stage.WAVE)
        begin(Step.LEAVING)
    }

    private fun done() {
        finish()
        show.onDone()
    }

    private fun finish() {
        val wasOn = isOn && step != Step.LEAVING || staysForNext
        staysForNext = false
        step = Step.NOTHING
        reminder = null
        show.closeSpeech()
        if (wasOn) monkey.endTelling()
    }

    /** Nobody can see it any more. */
    fun onHidden() = finish()
}
