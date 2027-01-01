package com.example.virtualcompanion.service

import kotlin.math.exp
import kotlin.math.pow
import kotlin.random.Random

/** Everything the blue monkey does by itself when nobody asks it for something. */
enum class MonkeyAct(
    /** The act becomes likely again only slowly within this time, so nothing repeats obviously. */
    val pauseSec: Float,
    val energyCost: Float,
    val isSeated: Boolean = false
) {
    CLIMB(35f, 0.035f),
    STROLL(14f, 0.010f),
    SIT(50f, 0f),
    STRETCH(110f, 0f),
    YAWN(80f, 0f),
    SCRATCH_HEAD(90f, 0f),
    SCRATCH_BELLY(100f, 0f),
    LOOK_AROUND(70f, 0f),
    WAVE(100f, 0f),
    FLIP(90f, 0.020f),
    CARTWHEEL(120f, 0.020f),
    DANCE(100f, 0.020f),
    NAP(240f, 0f),

    /** Only while the phone is charged: plays with a small battery. */
    CHARGE(360f, 0f),

    /** Takes out a toy and plays alone for a short time. */
    TOY(600f, 0.050f),

    // while it sits
    TAIL_PLAY(60f, 0.005f, isSeated = true),
    DOZE(20f, 0f, isSeated = true),
    GET_UP(0f, 0f, isSeated = true)
}

/** What the monkey is doing at the moment, as far as it changes its energy. */
enum class MonkeyEffort { AWAKE, SITTING, DOZING, ASLEEP }

/**
 * Decides what the monkey does next. It has some [energy] and a [mood], knows the time of day and how long nobody has
 * played with it, and remembers when it did what. It only chooses; [MonkeyMovementController] does the moving.
 *
 * Low values only make it calmer: it never suffers and never asks for anything with a notification. Too many taps make it
 * grumpy for a few seconds, nothing more.
 */
class MonkeyBrain(
    private val random: Random = Random.Default,
    private val hourOfDay: () -> Int = { java.time.LocalTime.now().hour }
) {
    enum class DayTime(val activity: Float) {
        MORNING(0.90f), DAY(1f), EVENING(0.60f), NIGHT(0.15f);

        companion object {
            fun of(hour: Int) = when (hour) {
                in 6..9 -> MORNING
                in 10..17 -> DAY
                in 18..21 -> EVENING
                else -> NIGHT
            }
        }
    }

    companion object {
        private const val BORED_AFTER_SEC = 180f
        private const val VERY_BORED_AFTER_SEC = 480f

        /** The mood returns to the middle in about this time. */
        private const val MOOD_FADE_SEC = 2_400f
        private const val LOWEST_MOOD = 0.3f
        private const val TIRED = 0.32f

        /** While the phone is locked or the monkey is hidden, it rests: two hours make it fully awake again. */
        private const val REST_SEC = 7_200f

        /** At night it goes to bed when nobody has touched it for this time: soon after an unlock, later less regularly. */
        private const val FIRST_BED_SEC = 15f
        private const val MOST_BED_SEC = 30f
        private const val LATE_HOUR = 21

        /** Half a minute of petting makes it completely happy. */
        private const val PET_MOOD_PER_SEC = 0.015f
        private const val ANNOYED = 0.35f

        /** What the cable gives back after a nearly empty battery. */
        private const val CHARGED = 0.40f

        /** With a nearly empty battery it sits down and yawns a little more often. It never becomes slower. */
        private const val SITS_MORE = 1.8f
        private const val YAWNS_MORE = 0.5f

        /** With less drive than this it leaves its toys alone. */
        private const val TOY_DRIVE = 0.4f
    }

    /** 0 = very tired, 1 = wide awake. */
    var energy = 0.85f
        private set

    /** 0 = low, 1 = very happy. */
    var mood = 0.6f
        private set

    private var now = 0.0
    private var aloneSec = 0f
    private var bedAfterSec = FIRST_BED_SEC
    private val doneAt = mutableMapOf<MonkeyAct, Double>()
    private var last: MonkeyAct? = null

    /** Only for testing: it believes that it is this time of day. */
    var testTime: DayTime? = null

    /** The phone is being charged. */
    var isCharging = false

    /** The battery of the phone is nearly empty. */
    var isBatteryLow = false

    /** The user allows it to take out a toy by itself. Then [MonkeyPlay] must be there to tell it what to do with it. */
    var mayTakeToys = false

    val dayTime: DayTime
        get() = testTime ?: DayTime.of(hourOfDay())

    val isNight: Boolean
        get() = dayTime == DayTime.NIGHT

    /** It is night and the user has left it alone. */
    val wantsToBed: Boolean
        get() = isNight && aloneSec > bedAfterSec

    /** How much it feels like moving: energy and time of day together. */
    val drive: Float
        get() = energy * dayTime.activity

    /** 0 while someone has played with it lately, 1 after a long time alone. */
    val boredom: Float
        get() = ((aloneSec - BORED_AFTER_SEC) / (VERY_BORED_AFTER_SEC - BORED_AFTER_SEC)).coerceIn(0f, 1f)

    /** Values from the last time, see [MonkeyMemory]; [awaySec] is the time that has passed since. */
    fun restore(energy: Float, mood: Float, awaySec: Float) {
        if (energy.isNaN() || mood.isNaN()) return
        this.energy = energy.coerceIn(0f, 1f)
        this.mood = mood.coerceIn(LOWEST_MOOD, 1f)
        rest(awaySec)
    }

    /** The monkey was not to be seen for a while. */
    fun rest(sec: Float) {
        if (sec <= 0f) return
        energy = (energy + sec / REST_SEC).coerceAtMost(1f)
        fadeMood(sec, 0.55f)
        now += sec
        // it does not count as being left alone: the user could not see it
        aloneSec = 0f
    }

    /** The user has just unlocked the phone. */
    fun onUnlocked() {
        aloneSec = 0f
        bedAfterSec = FIRST_BED_SEC
    }

    /** It goes to bed for the night. If it is woken up, it takes a little longer or shorter the next time. */
    fun onBed() {
        bedAfterSec = FIRST_BED_SEC + (MOST_BED_SEC - FIRST_BED_SEC) * random.nextFloat()
    }

    /** Must be called for every step of time in which the monkey can be seen. */
    fun pass(sec: Float, effort: MonkeyEffort) {
        now += sec
        val perMinute = when (effort) {
            MonkeyEffort.AWAKE -> -0.010f
            MonkeyEffort.SITTING -> 0.045f
            MonkeyEffort.DOZING -> 0.12f
            MonkeyEffort.ASLEEP -> 0.35f
        }
        energy = (energy + perMinute * sec / 60f).coerceIn(0f, 1f)
        if (effort != MonkeyEffort.ASLEEP) aloneSec += sec
        fadeMood(sec, 0.55f - 0.15f * boredom)
    }

    // ------------------------------------------------------------ what the user does

    fun onTouched() = please(0.03f)
    fun onLoved() = please(0.20f)
    fun onPetted(sec: Float) = please(PET_MOOD_PER_SEC * sec)

    /** Too many taps. */
    fun onAnnoyed() {
        aloneSec = 0f
        mood = (mood - ANNOYED).coerceAtLeast(LOWEST_MOOD)
    }

    fun onPlayed() {
        please(0.12f)
        energy = (energy - 0.04f).coerceAtLeast(0f)
    }

    /** The user has hit the toy it plays with. */
    fun onToyTouched() {
        please(0.02f)
        energy = (energy - 0.004f).coerceAtLeast(0f)
    }

    fun onFed() {
        please(0.14f)
        energy = (energy + 0.25f).coerceAtMost(1f)
    }

    /** The cable is in. It is not company, so it does not keep the monkey from its bed. */
    fun onPluggedIn(wasNearlyEmpty: Boolean) {
        // not the small battery right after the big joy
        doneAt[MonkeyAct.CHARGE] = now
        if (!wasNearlyEmpty) return
        energy = (energy + CHARGED).coerceAtMost(1f)
        mood = (mood + 0.15f).coerceAtMost(1f)
    }

    /** Music has started a dance. Dancing makes happy, but it is not company. */
    fun onMusic() {
        mood = (mood + 0.04f).coerceAtMost(1f)
        energy = (energy - 0.04f).coerceAtLeast(0f)
    }

    private fun please(more: Float) {
        aloneSec = 0f
        mood = (mood + more).coerceAtMost(1f)
    }

    // ------------------------------------------------------------ decisions

    /** The next act while it stands. */
    fun nextAct(): MonkeyAct = choose(MonkeyAct.entries.filter { !it.isSeated })

    /** The next act while it sits. */
    fun nextSeatedAct(): MonkeyAct = choose(MonkeyAct.entries.filter { it.isSeated })

    /** How long it stands still before the next act. */
    fun pauseSec(): Float = (1.2f + 2.3f * random.nextFloat()) * (1f + 1.5f * (1f - drive))

    /** How long it sits before it does something else. */
    fun sitSec(): Float = (4f + 6f * random.nextFloat()) * (1f + 2f * (1f - drive))

    fun napSec(): Float = 45f + 45f * random.nextFloat()

    /** Must be called when an act begins, whoever wanted it. */
    fun onAct(act: MonkeyAct) {
        last = act
        doneAt[act] = now
        energy = (energy - act.energyCost).coerceAtLeast(0f)
    }

    /** How likely an act is right now, compared with the others. */
    fun weight(act: MonkeyAct): Float {
        // never twice in a row; getting up is not an act of its own
        if (act == last && act != MonkeyAct.GET_UP) return 0f
        val since = doneAt[act]?.let { (now - it).toFloat() } ?: Float.MAX_VALUE
        val fresh = if (act.pauseSec == 0f) 1f else (since / act.pauseSec).coerceAtMost(1f).pow(2)
        return wish(act) * fresh
    }

    private fun wish(act: MonkeyAct): Float {
        val d = drive
        val calm = 1f - d
        val time = dayTime
        // tricks need a good mood
        val joy = ((mood - 0.35f) / 0.45f).coerceIn(0f, 1f)
        return when (act) {
            MonkeyAct.CLIMB -> 3.2f * d.pow(1.3f)
            MonkeyAct.STROLL -> 0.2f + 1.3f * d
            MonkeyAct.SIT -> (0.35f + 2.6f * calm * calm) * if (isBatteryLow) SITS_MORE else 1f
            MonkeyAct.STRETCH -> if (time == DayTime.MORNING) 1.6f else 0.45f
            MonkeyAct.YAWN -> 1.3f * calm * calm + (if (isBatteryLow) YAWNS_MORE else 0f) +
                    if (time == DayTime.NIGHT || (testTime == null && hourOfDay() >= LATE_HOUR)) 0.8f else 0f
            MonkeyAct.SCRATCH_HEAD -> 0.5f
            MonkeyAct.SCRATCH_BELLY -> 0.45f
            MonkeyAct.LOOK_AROUND -> (0.35f + 0.4f * d) * (1f + boredom)
            MonkeyAct.WAVE -> 1.5f * boredom * (0.3f + 0.7f * d)
            MonkeyAct.FLIP -> 1.6f * d * joy
            MonkeyAct.CARTWHEEL -> 1.1f * d * joy
            MonkeyAct.DANCE -> 1.7f * d * joy
            // at night it goes to bed instead, see wantsToBed
            MonkeyAct.NAP -> if (time == DayTime.NIGHT) 0f else 3f * ((TIRED - energy) / TIRED).coerceAtLeast(0f)
            MonkeyAct.CHARGE -> if (isCharging) 0.8f else 0f
            // only when it is awake and in a good mood
            MonkeyAct.TOY -> if (!mayTakeToys || time == DayTime.NIGHT || d < TOY_DRIVE) 0f else 1.5f * d * joy
            MonkeyAct.TAIL_PLAY -> 0.3f + 0.9f * joy * (0.4f + 0.6f * d)
            MonkeyAct.DOZE -> 2.2f * calm.pow(2)
            MonkeyAct.GET_UP -> 0.35f + 1.8f * d
        }
    }

    private fun choose(acts: List<MonkeyAct>): MonkeyAct {
        val weights = acts.map(::weight)
        var x = random.nextFloat() * weights.sum()
        for (i in acts.indices) {
            x -= weights[i]
            if (x < 0f && weights[i] > 0f) return acts[i]
        }
        return acts[weights.indices.maxBy { weights[it] }]
    }

    private fun fadeMood(sec: Float, toward: Float) {
        mood = (toward + (mood - toward) * exp(-sec / MOOD_FADE_SEC)).coerceIn(LOWEST_MOOD, 1f)
    }
}
