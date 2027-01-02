package com.example.virtualcompanion.service

import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.exp
import kotlin.math.min
import kotlin.random.Random

/**
 * How the blue monkey moves on the screen: walk to an edge, look up, jump on, climb, take a break, bump its head at the
 * top, slip, fall, land on its bottom, shake it off and wave; sit, stretch, scratch and play with its tail. What it does
 * next by itself is decided by [MonkeyBrain]. On request it eats, shows its tricks, or goes to sleep. While music plays
 * ([music]) it wears headphones and takes turns between a dance and a rest on its back. After an unlock it greets the
 * user ([onSeenAgain]), and at night it sleeps with cap and blanket. It enjoys being petted ([pet]), answers a tap on each
 * part of its body differently ([answerTap]), and after too many taps it turns away for a while ([sulk]). It also answers
 * to the battery of the phone ([react]), but never becomes slower with it. With a toy ([playWith]) it waits for orders of
 * [MonkeyPlay], which knows where the toy is. It feels when the phone is shaken ([feelShake]) and answers when headphones
 * are connected or the phone is laid on its face. If it has something to say ([comeToTell]), it comes and looks at the user.
 *
 * Each stage names one clip of blue-monkey.glb. The clips stand still inside the window; this class moves the window.
 * [step] is called once per drawn picture, and [clipTime] is the only clock, so clip and window always belong together.
 * All speeds are in monkey heights, so the feet and hands stay put at every size. The numbers come from
 * glb-workspace/scripts/b2_clips.py (PATHS), b3_paths.py, b4_clips.py, b5_clips.py, b6_clips.py, b7_clips.py,
 * b8_clips.py, b10_clips.py, b11_clips.py and b12_clips.py and must change together with the clips.
 */
class MonkeyMovementController(
    config: MovementConfig = MovementConfig(),
    private val random: Random = Random.Default,
    val brain: MonkeyBrain = MonkeyBrain(random),
    private val playSound: (MonkeySound) -> Unit = {}
) : MovementController(config, onOrientationChanged = { _, _ -> }) {

    /** [blendSec] is the time in which the pose of the stage before runs out. */
    enum class Stage(
        val clipName: String,
        val sided: Boolean,
        val loop: Boolean,
        val blendSec: Float,
        val seconds: Float = 0f
    ) {
        IDLE("Idle", false, true, 0.45f),
        WALK("Walk", true, true, 0.45f),
        JUMP("Jump", true, false, 0.30f, 2.05f),
        CLIMB_UP("Climb_Up", true, true, 0.35f),
        REST("Rest", true, false, 0.35f, 1.13f),
        CLIMB_DOWN("Climb_Down", true, true, 0.40f),
        CLING("Cling", true, true, 0.45f),
        BONK("Bonk", true, false, 0.12f, 0.91f),
        SLIP("Slip", true, false, 0.12f, 1.28f),
        FALL("Fall", true, false, 0.12f, 1.0f),
        LAND("Land", false, false, 0.05f, 4.45f),
        DROP("Drop", false, true, 0.30f),
        LAND_SOFT("Land_Soft", false, false, 0.10f, 0.75f),
        HELD("Held", false, true, 0.35f),
        CURIOUS("Curious", false, true, 0.50f),
        HOPE("Hope", false, true, 0.45f),
        EAT("Eat", false, false, 0.30f, 4.70f),
        LOVE("Love", false, false, 0.35f, 2.55f),
        DANCE("Dance", false, true, 0.40f, 3.68f),
        FLIP("Flip", true, false, 0.30f, 1.60f),
        CARTWHEEL("Cartwheel", true, false, 0.30f, 1.13f),
        HANDSTAND("Handstand", true, false, 0.30f, 2.96f),
        CHEER("Cheer", false, false, 0.30f, 2.25f),
        BEDTIME("Bedtime", true, false, 0.45f, 6.18f),
        ASLEEP("Asleep", true, true, 0.60f),
        WAKE("Wake", true, false, 0.35f, 3.30f),
        STRETCH("Stretch", false, false, 0.35f, 3.65f),
        YAWN("Yawn", false, false, 0.35f, 3.70f),
        SCRATCH_HEAD("Scratch_Head", false, false, 0.35f, 2.70f),
        SCRATCH_BELLY("Scratch_Belly", false, false, 0.35f, 2.65f),
        LOOK_AROUND("Look_Around", false, false, 0.35f, 3.65f),
        WAVE("Wave", false, false, 0.35f, 2.30f),
        SIT_DOWN("Sit_Down", false, false, 0.30f, 1.42f),
        SIT("Sit", false, true, 0.45f),
        TAIL_PLAY("Tail_Play", false, false, 0.40f, 5.55f),
        DOZE("Doze", false, true, 0.60f),
        SIT_UP("Sit_Up", false, false, 0.30f, 1.32f),
        PHONES_ON("Phones_On", false, false, 0.35f, 3.0f),
        PHONES_OFF("Phones_Off", false, false, 0.30f, 1.72f),
        MUSIC_GROOVE("Music_Groove", false, false, 0.18f, 4.0f),
        MUSIC_STEP("Music_Step", false, false, 0.18f, 4.0f),
        MUSIC_ARMS("Music_Arms", false, false, 0.18f, 4.0f),
        MUSIC_DISCO("Music_Disco", false, false, 0.18f, 4.0f),
        MUSIC_HOP("Music_Hop", false, false, 0.18f, 4.0f),
        MUSIC_TWIST("Music_Twist", false, false, 0.18f, 4.0f),
        MUSIC_SPIN("Music_Spin", false, false, 0.18f, 4.0f),
        MUSIC_END("Music_End", false, false, 0.18f, 4.0f),
        MUSIC_WAIT("Music_Wait", false, true, 0.35f),
        CHILL_DOWN("Chill_Down", false, false, 0.30f, 2.30f),
        CHILL("Chill", false, true, 0.35f),
        CHILL_PEEK("Chill_Peek", false, false, 0.30f, 4.0f),
        CHILL_WAIT("Chill_Wait", false, true, 0.35f),
        CHILL_OFF("Chill_Off", false, false, 0.30f, 1.58f),
        CHILL_UP("Chill_Up", false, false, 0.25f, 1.75f),
        HELLO("Hello", false, false, 0.30f, 2.12f),
        HELLO_HOP("Hello_Hop", false, false, 0.30f, 2.17f),
        PEEK("Peek", true, false, 0f, 3.48f),
        PEEK_BOO("Peek_Boo", true, false, 0f, 3.88f),
        RUN("Run", true, true, 0.15f),
        JOY("Joy", true, false, 0.12f, 4.17f),
        NIGHT_DOWN("Night_Down", true, false, 0.45f, 8.87f),
        SLEEP_EYE("Sleep_Eye", true, false, 0.35f, 3.38f),
        SLEEP_TURN("Sleep_Turn", true, false, 0.35f, 4.38f),
        NIGHT_RISE("Night_Rise", true, false, 0.35f, 6.73f),
        PET_HEAD("Pet_Head", false, true, 0.40f),
        PET_CHEEK("Pet_Cheek", true, true, 0.40f),
        TICKLE("Tickle", false, true, 0.25f),
        PET_SIT("Pet_Sit", false, true, 0.45f),
        PET_CHILL("Pet_Chill", false, true, 0.45f),
        PET_CLING("Pet_Cling", true, true, 0.45f),
        PET_SLEEP("Pet_Sleep", true, true, 0.60f),
        PET_END("Pet_End", false, false, 0.35f, 1.87f),
        NOSE_TAP("Nose_Tap", false, false, 0.08f, 1.12f),
        EAR_TAP("Ear_Tap", true, false, 0.10f, 1.12f),
        BELLY_TAP("Belly_Tap", false, false, 0.10f, 1.32f),
        FOOT_TAP("Foot_Tap", true, false, 0.12f, 1.37f),
        TAIL_TAP("Tail_Tap", false, false, 0.10f, 1.92f),
        SULK_IN("Sulk_In", false, false, 0.15f, 1.67f),
        SULK("Sulk", false, true, 0.25f),
        SULK_OUT("Sulk_Out", false, false, 0.25f, 2.27f),
        CHARGE_IN("Charge_In", false, false, 0.25f, 2.72f),
        CHARGE_TOY("Charge_Toy", false, false, 0.35f, 5.32f),
        BATTERY_LOW("Battery_Low", false, false, 0.35f, 5.52f),
        SALUTE("Salute", false, false, 0.25f, 1.72f),
        READY("Ready", false, true, 0.25f),
        KICK("Kick", true, false, 0.14f, 1.23f),
        BALL_PICK("Ball_Pick", false, false, 0.18f, 1.88f),
        BALL_CARRY("Ball_Carry", true, true, 0.25f),
        BALL_THROW("Ball_Throw", true, false, 0.15f, 1.28f),
        HEADER("Header", false, false, 0.14f, 1.18f),
        BALLOON_BLOW("Balloon_Blow", false, false, 0.30f, 3.98f),
        BUBBLE_BLOW("Bubble_Blow", false, false, 0.30f, 4.43f),
        STARTLE("Startle", false, false, 0.06f, 2.73f),
        LISTEN("Listen", false, false, 0.25f, 2.62f),
        WOBBLE("Wobble", false, true, 0.15f),
        HOLD_ON("Hold_On", true, true, 0.15f),
        DIZZY("Dizzy", false, false, 0.20f, 5.27f)
    }

    companion object {
        /** Height of the monkey (feet to crown) as a share of the window height. */
        const val HEIGHT_IN_WINDOW = 0.745f

        /** Share of the window width that may leave the screen while the hands hold the edge. */
        const val SIDE_PADDING = 0.185f

        /** Share of the window height above the crown while climbing. */
        const val SPACE_ABOVE_HEAD = 0.083f

        /** Share of the window height that may sink below the bottom, so that the feet stand on it. */
        const val SPACE_BELOW_FEET = 0.05f

        private const val WALK_SPEED = 0.5437f
        private const val CLIMB_SPEED = 0.6226f
        private const val RUN_SPEED = 1.4348f
        private const val RUN_STEP_SEC = 0.23f
        private const val JUMP_RISE = 0.3372f
        private const val JUMP_START = 1.63f
        private const val JUMP_END = 2.05f
        private const val GRAVITY = 9.5f
        private const val HARD_LANDING_SPEED = 5.0f
        private const val EDGE_GRAB_SHARE = 0.12f

        /** How a climb ends: it loses its grip on the way, or it bumps its head at the top and falls, or it climbs down. */
        private const val SLIP_CHANCE = 0.60f
        private const val BONK_CHANCE = 0.25f

        /** It slips off somewhere between these shares of the wall, and sometimes it takes a rest before that. */
        private const val SLIP_LOWEST = 0.50f
        private const val SLIP_HIGHEST = 0.92f
        private const val REST_CHANCE = 0.55f
        private const val STEP_SEC = 0.4f
        private const val PULL_SEC = 0.3f
        private const val BED_ROOM = 0.30f
        private const val DOZE_LOOP_SEC = 5.6f

        /** A stroll leads at least this far, in monkey heights. */
        private const val STROLL = 0.7f

        /** It runs out softly after a stroll and needs this much room before the edge. */
        private const val RUN_OUT = 0.1f

        /** The rest between two dances. It ends with a whole turn of the clip, so it lasts 90 to 120 seconds. */
        private const val CHILL_SEC = 90f
        private const val CHILL_MORE_SEC = 22f
        private const val CHILL_LOOP_SEC = 8f

        /** Added when the monkey is tired or at night. */
        private const val CHILL_TIRED_SEC = 40f
        private const val PEEK_CHANCE = 0.35f

        /** It stands still for this moment before it dances again, for example after a meal. */
        private const val BREATH_SEC = 0.6f
        private const val GLIDE_RATE = 9f

        /** At [MovementBounds.minX] the monkey stands this far from the edge of the screen; in the peeking clips it is less. */
        private const val EDGE = 0.42f
        private const val PEEK_EDGE = 0.08f

        /** This far behind its place it stands at the end of a peeking clip, where nothing of it can be seen. */
        private const val PEEK_BACK = 0.40f

        /** So far outside it starts to run in. */
        private const val RUN_FROM = 0.80f

        /** After an unlock the user first sees where it is, then it greets. */
        private const val GREET_AFTER_SEC = 0.35f
        private const val EYE_AFTER_SEC = 0.9f
        private const val MORNING_SLEEP_SEC = 1.8f
        private const val NIGHT_SLEEP_SEC = 0.9f

        /** A second tap within this time wakes it up. */
        private const val SECOND_TAP_SEC = 15f

        /** In the clip of going to bed at night: until then it stands, until then it sits, and from then on it is covered. */
        private const val STANDS_SEC = 3f
        private const val SITS_SEC = 5.3f
        private const val COVERED_SEC = 8.1f

        /** The hair is under the cap from here on, and free again from there on. */
        private const val CAP_ON_SEC = 4.74f
        private const val CAP_OFF_SEC = 4.98f

        /** With the moves before and after, it is grumpy for about ten seconds. A tap meanwhile makes it last longer. */
        private const val SULK_SEC = 7f
        private const val SULK_MORE_SEC = 2.5f
        private const val SULK_MOST_SEC = 14f

        /** When the phone is shaken it rows with its arms or clings to the wall at least this long, and not for ever. */
        private const val WOBBLE_SEC = 0.9f
        private const val WOBBLE_MOST_SEC = 3.2f

        /** From here on it sits after a strong shake and can do something else. */
        private const val DIZZY_SEC = 3.9f

        /** Length of the two sounds that go on while it is petted or tickled. */
        private const val PURR_SEC = 1.6f
        private const val LAUGH_SEC = 1.25f

        /** Sounds inside single moves: seconds after the start. */
        private val CUES: Map<Stage, List<Pair<Float, MonkeySound>>> = mapOf(
            Stage.EAT to listOf(
                0.86f to MonkeySound.JUMP, 1.06f to MonkeySound.POP, 1.31f to MonkeySound.STEP,
                2.02f to MonkeySound.MUNCH, 2.26f to MonkeySound.CHEW, 2.48f to MonkeySound.CHEW,
                2.72f to MonkeySound.MUNCH, 2.96f to MonkeySound.CHEW, 3.18f to MonkeySound.CHEW,
                3.42f to MonkeySound.MUNCH, 3.70f to MonkeySound.YUM, 4.06f to MonkeySound.POP
            ),
            Stage.LOVE to listOf(0.30f to MonkeySound.YUM),
            Stage.DANCE to (0..7).map { (0.02f + 0.46f * it) to MonkeySound.STEP },
            Stage.FLIP to listOf(0.56f to MonkeySound.WHOOSH, 1.19f to MonkeySound.LAND),
            Stage.CARTWHEEL to listOf(0.34f to MonkeySound.WHOOSH, 0.96f to MonkeySound.STEP, 1.06f to MonkeySound.STEP),
            Stage.HANDSTAND to listOf(0.34f to MonkeySound.WHOOSH, 0.62f to MonkeySound.STEP, 1.30f to MonkeySound.GIGGLE, 2.86f to MonkeySound.STEP),
            Stage.CHEER to listOf(0.28f to MonkeySound.TADA, 0.63f to MonkeySound.LAND),
            Stage.BEDTIME to listOf(0.70f to MonkeySound.YAWN, 3.72f to MonkeySound.STEP),
            Stage.WAKE to listOf(1.10f to MonkeySound.YAWN),
            Stage.STRETCH to listOf(0.45f to MonkeySound.STRETCH),
            Stage.YAWN to listOf(0.60f to MonkeySound.YAWN),
            Stage.SCRATCH_HEAD to (0..6).map { (0.52f + 0.217f * it) to MonkeySound.SCRATCH },
            Stage.SCRATCH_BELLY to (0..5).map { (0.50f + 0.238f * it) to MonkeySound.SCRATCH },
            Stage.WAVE to listOf(0.35f to MonkeySound.HELLO),
            Stage.SIT_DOWN to listOf(0.84f to MonkeySound.LAND),
            Stage.TAIL_PLAY to listOf(1.62f to MonkeySound.WHOOSH, 3.05f to MonkeySound.GIGGLE),
            Stage.SIT_UP to listOf(0.25f to MonkeySound.STEP),
            // while music plays the monkey is silent; these are heard when it has just stopped
            Stage.PHONES_OFF to listOf(0.86f to MonkeySound.POP),
            Stage.CHILL_OFF to listOf(0.86f to MonkeySound.POP),
            Stage.HELLO to listOf(0.45f to MonkeySound.HELLO),
            Stage.HELLO_HOP to listOf(0.35f to MonkeySound.HELLO, 0.66f to MonkeySound.LAND),
            Stage.PEEK to listOf(1.25f to MonkeySound.HELLO),
            Stage.PEEK_BOO to listOf(1.72f to MonkeySound.GIGGLE),
            Stage.JOY to listOf(0.64f to MonkeySound.TADA, 1.00f to MonkeySound.LAND, 2.95f to MonkeySound.YUM),
            Stage.NIGHT_DOWN to listOf(0.70f to MonkeySound.YAWN, 3.72f to MonkeySound.STEP, 4.76f to MonkeySound.POP, 7.05f to MonkeySound.WHOOSH),
            Stage.NIGHT_RISE to listOf(0.62f to MonkeySound.WHOOSH, 3.10f to MonkeySound.YAWN, 5.00f to MonkeySound.POP, 5.60f to MonkeySound.STEP),
            Stage.NOSE_TAP to listOf(0.02f to MonkeySound.POP),
            Stage.EAR_TAP to listOf(0.02f to MonkeySound.TAP),
            Stage.BELLY_TAP to listOf(0.10f to MonkeySound.GIGGLE),
            Stage.FOOT_TAP to listOf(0.03f to MonkeySound.JUMP, 0.50f to MonkeySound.GIGGLE, 1.16f to MonkeySound.STEP),
            Stage.TAIL_TAP to listOf(0.06f to MonkeySound.JUMP, 0.37f to MonkeySound.LAND, 1.20f to MonkeySound.GIGGLE),
            Stage.SULK_IN to listOf(0.41f to MonkeySound.LAND, 1.02f to MonkeySound.HUFF),
            Stage.SULK_OUT to listOf(1.36f to MonkeySound.HELLO),
            Stage.CHARGE_IN to listOf(0.28f to MonkeySound.POWER, 1.20f to MonkeySound.LAND),
            Stage.CHARGE_TOY to listOf(
                0.45f to MonkeySound.POP, 1.35f to MonkeySound.TAP, 1.80f to MonkeySound.TAP, 2.25f to MonkeySound.TAP,
                2.74f to MonkeySound.YUM
            ),
            Stage.BATTERY_LOW to listOf(1.62f to MonkeySound.SIGH, 2.32f to MonkeySound.POP),
            Stage.SALUTE to listOf(0.34f to MonkeySound.HELLO),
            Stage.BALL_PICK to listOf(1.05f to MonkeySound.YUM),
            Stage.BALL_THROW to listOf(0.40f to MonkeySound.WHOOSH),
            Stage.HEADER to listOf(0.28f to MonkeySound.JUMP, 0.68f to MonkeySound.STEP),
            Stage.BALLOON_BLOW to listOf(
                0.62f to MonkeySound.BLOW, 1.30f to MonkeySound.BLOW, 1.98f to MonkeySound.BLOW, 3.20f to MonkeySound.HELLO
            ),
            Stage.BUBBLE_BLOW to listOf(1.10f to MonkeySound.BLOW, 2.10f to MonkeySound.BLOW, 3.10f to MonkeySound.BLOW),
            Stage.STARTLE to listOf(0.10f to MonkeySound.JUMP, 1.12f to MonkeySound.LAUGH),
            Stage.LISTEN to listOf(
                0.66f to MonkeySound.TAP, 0.96f to MonkeySound.TAP, 1.26f to MonkeySound.TAP, 1.55f to MonkeySound.HELLO
            ),
            Stage.WOBBLE to listOf(0.05f to MonkeySound.JUMP),
            Stage.DIZZY to listOf(1.90f to MonkeySound.THUD, 4.10f to MonkeySound.LAUGH)
        )

        /** How much faster than usual it makes room for the keyboard. */
        private val HURRY: Map<Stage, Float> = mapOf(
            Stage.JUMP to 1.8f, Stage.CLIMB_UP to 2f, Stage.SIT_UP to 2f, Stage.CHILL_UP to 2f, Stage.WAKE to 2.4f,
            Stage.NIGHT_RISE to 3f, Stage.LAND to 2.5f, Stage.LAND_SOFT to 1.5f,
            // only when it is just coming in from the side
            Stage.WALK to 2.2f
        )
        private val WAY_UP = HURRY.keys + Stage.RUN

        /** How far the monkey walks in, in monkey heights, before it does what the user wished for meanwhile. */
        private const val WALK_IN = 0.6f

        /** With less drive than this it does not start with a climb, see [MonkeyBrain.drive]. */
        private const val SLEEPY = 0.35f

        private val ON_WALL = setOf(Stage.CLIMB_UP, Stage.CLIMB_DOWN, Stage.CLING, Stage.REST, Stage.PET_CLING, Stage.HOLD_ON)
        private val SEATED = setOf(Stage.SIT_DOWN, Stage.SIT, Stage.TAIL_PLAY, Stage.DOZE, Stage.PET_SIT, Stage.DIZZY)
        private val DANCING = setOf(
            Stage.MUSIC_GROOVE, Stage.MUSIC_STEP, Stage.MUSIC_ARMS, Stage.MUSIC_DISCO, Stage.MUSIC_HOP,
            Stage.MUSIC_TWIST, Stage.MUSIC_SPIN, Stage.MUSIC_END
        )
        private val BEDS = setOf(Stage.BEDTIME, Stage.NIGHT_DOWN)
        private val ASLEEP = setOf(Stage.ASLEEP, Stage.SLEEP_EYE, Stage.SLEEP_TURN, Stage.PET_SLEEP)
        private val LYING = setOf(Stage.CHILL_DOWN, Stage.CHILL, Stage.CHILL_PEEK, Stage.CHILL_WAIT, Stage.CHILL_OFF, Stage.PET_CHILL)
        private val MUSICAL = DANCING + LYING +
                setOf(Stage.PHONES_ON, Stage.PHONES_OFF, Stage.MUSIC_WAIT, Stage.CHILL_UP)

        /** Petted while it stands. */
        private val CUDDLED = setOf(Stage.PET_HEAD, Stage.PET_CHEEK, Stage.TICKLE)

        /** All that lasts as long as the finger rubs. */
        private val PETTED = CUDDLED + setOf(Stage.PET_SIT, Stage.PET_CHILL, Stage.PET_CLING, Stage.PET_SLEEP)
        private val TAPPED = setOf(Stage.NOSE_TAP, Stage.EAR_TAP, Stage.BELLY_TAP, Stage.FOOT_TAP, Stage.TAIL_TAP)
        private val SULKING = setOf(Stage.SULK_IN, Stage.SULK, Stage.SULK_OUT)

        /** What it does by itself and leaves at once when music starts. */
        private val FREE = setOf(
            Stage.IDLE, Stage.WALK, Stage.STRETCH, Stage.YAWN, Stage.SCRATCH_HEAD, Stage.SCRATCH_BELLY,
            Stage.LOOK_AROUND, Stage.WAVE, Stage.HELLO, Stage.HELLO_HOP, Stage.SIT, Stage.TAIL_PLAY, Stage.DOZE,
            Stage.CLIMB_UP, Stage.CLIMB_DOWN, Stage.REST
        )

        /** What it does because of the battery. Like everyday life, all of it can be interrupted at once. */
        private val POWERED = setOf(Stage.CHARGE_IN, Stage.CHARGE_TOY, Stage.BATTERY_LOW, Stage.SALUTE)

        /** What it does because the phone is moved or something was connected to it. */
        private val PHONED = setOf(Stage.LISTEN, Stage.WOBBLE, Stage.HOLD_ON, Stage.DIZZY)

        /** From here it answers to the battery at once; everything else it finishes first. */
        private val HAS_TIME = setOf(
            Stage.IDLE, Stage.WALK, Stage.STRETCH, Stage.YAWN, Stage.SCRATCH_HEAD, Stage.SCRATCH_BELLY,
            Stage.LOOK_AROUND, Stage.SIT, Stage.TAIL_PLAY, Stage.DOZE, Stage.CHARGE_TOY
        )

        /** With these it begins to play. */
        private val PLAY_STARTS = setOf(Stage.READY, Stage.BALLOON_BLOW, Stage.BUBBLE_BLOW)
        private val PLAYING = PLAY_STARTS +
                setOf(Stage.KICK, Stage.BALL_PICK, Stage.BALL_CARRY, Stage.BALL_THROW, Stage.HEADER, Stage.STARTLE)

        /** A toy nearer than this is not worth running, in monkey heights. */
        private const val RUN_AFTER = 0.55f

        /** From here it need not come nearer to the middle to say something. */
        private const val NEAR_MIDDLE = 0.25f

        private val CLIMBING = setOf(Stage.CLIMB_UP, Stage.CLIMB_DOWN, Stage.REST)

        /** Here the floor shakes under its feet. */
        private val STANDING = setOf(
            Stage.IDLE, Stage.WALK, Stage.STRETCH, Stage.YAWN, Stage.SCRATCH_HEAD, Stage.SCRATCH_BELLY, Stage.LOOK_AROUND,
            Stage.WAVE, Stage.HELLO, Stage.HELLO_HOP, Stage.LISTEN, Stage.PET_END, Stage.CHARGE_TOY, Stage.SALUTE
        )

        /** With a nearly empty battery its eyelids hang here; whatever is fun or needs big eyes keeps the usual look. */
        private val HEAVY_EYED = setOf(
            Stage.IDLE, Stage.WALK, Stage.STRETCH, Stage.YAWN, Stage.SCRATCH_HEAD, Stage.SCRATCH_BELLY, Stage.LOOK_AROUND,
            Stage.SIT_DOWN, Stage.SIT, Stage.TAIL_PLAY, Stage.DOZE, Stage.SIT_UP,
            Stage.JUMP, Stage.CLIMB_UP, Stage.CLIMB_DOWN, Stage.REST, Stage.CLING, Stage.LAND_SOFT
        )

        /** It stands on the floor and has its whole body free to answer a tap. */
        private val UPRIGHT = TAPPED + CUDDLED + POWERED + setOf(
            Stage.IDLE, Stage.WALK, Stage.CURIOUS, Stage.HOPE, Stage.LOVE, Stage.STRETCH, Stage.YAWN, Stage.SCRATCH_HEAD,
            Stage.SCRATCH_BELLY, Stage.LOOK_AROUND, Stage.WAVE, Stage.HELLO, Stage.HELLO_HOP, Stage.PET_END, Stage.READY, Stage.LISTEN
        )
        private val CALM = DANCING + UPRIGHT + setOf(
            Stage.MUSIC_WAIT, Stage.CHILL, Stage.CHILL_PEEK, Stage.CHILL_WAIT,
            Stage.BALLOON_BLOW, Stage.BUBBLE_BLOW, Stage.BALL_PICK, Stage.BALL_CARRY,
            Stage.RUN, Stage.JOY, Stage.SIT, Stage.TAIL_PLAY, Stage.DOZE, Stage.PET_SIT, Stage.PET_CHILL
        ) + ON_WALL
        private val IN_THE_AIR = setOf(Stage.FALL, Stage.DROP, Stage.HELD, Stage.BONK, Stage.SLIP, Stage.JUMP) + ON_WALL
    }

    var stage: Stage = Stage.IDLE
        private set

    /** Counts every start of a stage, also when the same one starts again. */
    var stageCount: Int = 0
        private set

    /** 1 = right edge, -1 = left edge. */
    var side: Int = 1
        private set

    /** Seconds since the stage began. */
    var clipTime: Float = 0f
        private set

    /** Must be set before [step]; the size can change at any time by pinching. */
    var windowHeightPx: Float = 1f

    val monkeyPx: Float
        get() = windowHeightPx * HEIGHT_IN_WINDOW

    val clip: String
        get() = if (stage.sided) stage.clipName + (if (side > 0) "_R" else "_L") else stage.clipName

    /** True while the monkey can react to a tap at once. */
    val isCalm: Boolean
        get() = stage in CALM && !entering

    val isAsleep: Boolean
        get() = stage in BEDS || stage in ASLEEP || plan.any { it in BEDS }

    /** True while it takes a nap by its own choice; it wakes up by itself. */
    val isNapping: Boolean
        get() = isAsleep && naps

    /** True while the monkey stands or sits and waits for the user (bubble or menu). */
    val isWaiting: Boolean
        get() = stage == Stage.CURIOUS || stage == Stage.HOPE || stage == Stage.CLING || waitsSeated || looksUpNext != null

    /** True while a finger pets it. */
    val isPetted: Boolean
        get() = stage in PETTED

    /** Too many taps: it has turned away, or will as soon as it stands. */
    val isSulking: Boolean
        get() = stage in SULKING || Stage.SULK_IN in plan

    /** Rubbing it now is petting; else, for example in the air, a moving finger simply picks it up. */
    val mayBePetted: Boolean
        get() = isCalm || isPetted || stage in SULKING || stage in ASLEEP || stage in BEDS

    /** The eyelids may hang a little now, if there is a reason to be tired. */
    val mayLookTired: Boolean
        get() = stage in HEAVY_EYED

    val isSeated: Boolean
        get() = stage in SEATED

    val isLying: Boolean
        get() = stage in LYING

    /** What the monkey hears. [MusicEar.isPlaying] must be kept up to date. */
    val music = MusicEar()

    /** The headphones are on its head; [Stage.PHONES_ON] and the two clips that take them off move them. */
    var wearsPhones: Boolean = false
        private set

    /** It lies in its bed for the night: cap and blanket are to be seen. The clips bring them and take them away. */
    var isTucked: Boolean = false
        private set

    /** The hair is under the cap. */
    val hidesHair: Boolean
        get() = isTucked && !(stage == Stage.NIGHT_DOWN && clipTime < CAP_ON_SEC) &&
                !(stage == Stage.NIGHT_RISE && clipTime >= CAP_OFF_SEC)

    /** True from the choice of a food until the monkey starts to jump for it. */
    val willEat: Boolean
        get() = plan.contains(Stage.EAT)

    /** The toy it plays with at the moment. It ends by itself as soon as the monkey does anything else. */
    var toy: MonkeyToy? = null
        private set

    /** True if it has taken out the toy by itself. */
    var playsAlone: Boolean = false
        private set
    private var wantedToy: MonkeyToy? = null

    private val plan = ArrayDeque<Stage>()

    /** The keyboard is open: it hurries up the nearest wall and stays at the top until the keyboard is closed again. */
    var staysUp: Boolean = false
        set(value) {
            if (field == value) return
            field = value
            if (value) leaveTheFloor() else if (stage == Stage.CLING) enter(Stage.CLIMB_DOWN)
        }

    /** On its way up from the keyboard: the user may already be typing, so it lets the fingers through. */
    val isInTheWay: Boolean
        get() = staysUp && stage in WAY_UP && plan.isEmpty()
    private var stays = false

    /** It has come to say something, and afterwards it goes back to bed or stays again where it is. */
    private var comesToMiddle = false
    private var backToBed = false
    private var backToStay = false
    private var wakesSoon = false
    private var naps = false
    private var waitsSeated = false

    /** While it answers a tap: how it looks up afterwards, because the bubble is open. */
    private var looksUpNext: Stage? = null
    private var sulkSec = 0f
    private var shake = Shake.NONE

    /** It was shaken so much that it cannot stand any more. */
    private var isDizzy = false

    /** It naps because the phone lies on its face, and only until it is turned round again. */
    private var liesFaceDown = false
    private var purrIn = 0f
    private var laughIn = 0f
    private var baseX = 0f
    private var baseY = 0f
    private var glideX = 0f
    private var glideSpeedX = 0f
    private var glideY = 0f
    private var glideSpeedY = 0f
    private var lastX = 0f
    private var lastY = 0f
    private var speedX = 0f
    private var speedY = 0f
    private var idleSec = 0f
    private var sitSec = 0f
    private var napSec = 0f
    private var eyeAtSec = Float.NaN
    private var sinceSleepTap = Float.MAX_VALUE
    private var chillSec = 0f
    private var chillLoops = 1
    private val dance = MonkeyDance(random)
    private var fallSpeed = 0f
    private var fallFrom = 0f
    private var restAtY = Float.NaN
    private var slipAtY = Float.NaN
    private var walkTo = Float.NaN
    private var bonksAtTop = true
    private var wakesAtSec = Float.NaN

    /** After an unlock at night it makes no sound until the user plays with it. */
    private var isQuiet = false
    private var entering = false
    private var bounds: MovementBounds? = null

    /** The monkey walks in from outside the left edge. */
    override fun initialize(startX: Float, startY: Float) {
        place(startX, startY)
        plan.clear()
        side = 1
        entering = true
        wearsPhones = false
        enter(Stage.WALK)
    }

    // ------------------------------------------------------------ wishes of the user

    /** A bubble or menu opens: stop and look up at it. Returns false while a move must not be interrupted. */
    fun waitForUser(hoping: Boolean = false): Boolean {
        if (!isCalm) return false
        if (stage in TAPPED) {
            // the answer to the tap is finished first
            looksUpNext = if (hoping) Stage.HOPE else Stage.CURIOUS
            return true
        }
        if (stage in SEATED || stage in LYING) {
            // it stays on the floor and only looks up
            if (waitsSeated) return true
            val calm = if (stage in LYING) Stage.CHILL_WAIT else Stage.SIT
            if (stage != calm) enter(calm)
            waitsSeated = true
            onSound(MonkeySound.HELLO)
            return true
        }
        val next = when {
            stage in ON_WALL -> Stage.CLING
            hoping -> Stage.HOPE
            else -> Stage.CURIOUS
        }
        if (stage != next) enter(next)
        return true
    }

    /** The bubble or menu closed without a choice. */
    fun goOn() {
        looksUpNext = null
        if (waitsSeated) {
            waitsSeated = false
            sitSec = clipTime + brain.sitSec()
            return
        }
        when (stage) {
            // it may have been in the middle of a dance
            Stage.CURIOUS, Stage.HOPE -> next()
            Stage.CLING -> if (!stays) startClimb()
            else -> Unit
        }
    }

    fun eat() {
        brain.onFed()
        perform(Stage.EAT, Stage.DANCE, Stage.FLIP, Stage.CARTWHEEL, Stage.HANDSTAND, Stage.CHEER)
    }

    fun play() {
        brain.onPlayed()
        perform(Stage.DANCE, Stage.FLIP, Stage.CARTWHEEL, Stage.HANDSTAND, Stage.CHEER)
    }

    /** Plays with this toy as soon as it stands on the floor; from then on [MonkeyPlay] tells it what to do. */
    fun playWith(toy: MonkeyToy) {
        brain.onPlayed()
        // the same toy once more starts from the beginning
        this.toy = null
        perform(toy.start)
        playsAlone = false
        wantedToy = toy
        if (stage == toy.start) this.toy = toy
    }

    fun love() {
        brain.onLoved()
        perform(Stage.LOVE)
    }

    fun trick() {
        brain.onPlayed()
        perform(if (random.nextBoolean()) Stage.FLIP else Stage.CARTWHEEL)
    }

    /** Stays where it is until the next wish. */
    fun stay() {
        plan.clear()
        stays = true
        when {
            stage in ASLEEP || stage in BEDS -> wakeUp()
            stage in ON_WALL -> if (stage != Stage.CLING) enter(Stage.CLING)
            stage in SEATED -> if (isCalm && stage != Stage.SIT) enter(Stage.SIT)
            stage in LYING -> if (isCalm) enter(Stage.CHILL_UP)
            // still outside the screen: it comes in first
            isCalm && stage != Stage.IDLE -> enter(Stage.IDLE)
        }
    }

    fun sleep() {
        naps = false
        if (!isAsleep) perform(bed())
    }

    private fun bed() = if (brain.isNight) Stage.NIGHT_DOWN else Stage.BEDTIME

    /** A tap on the sleeping monkey: it opens one eye and turns over. The second one wakes it up. */
    fun tapAsleep() {
        isQuiet = false
        if (stage !in ASLEEP) return wakeUp()
        if (sinceSleepTap > SECOND_TAP_SEC) {
            sinceSleepTap = 0f
            return enter(Stage.SLEEP_TURN)
        }
        sinceSleepTap = Float.MAX_VALUE
        val night = brain.isNight
        enter(if (isTucked) Stage.NIGHT_RISE else Stage.WAKE)
        // at night it is still sleepy, by day it is cheerful
        plan.addAll(if (night) listOf(Stage.YAWN) else listOf(Stage.STRETCH, Stage.HELLO))
    }

    fun wakeUp() {
        when (stage) {
            in ASLEEP -> enter(Stage.WAKE)
            // still standing or sitting: just carry on
            in BEDS -> if (clipTime < STANDS_SEC) enter(Stage.IDLE) else wakesSoon = true
            else -> plan.removeAll(BEDS)
        }
    }

    // ------------------------------------------------------------ when it has something to say

    /** It stands there, looks at the user and can speak. */
    val mayTell: Boolean
        get() = stage == Stage.HOPE && !entering

    /** It is on its way to the place where it speaks, or does [first] before. */
    val comesToTell: Boolean
        get() = Stage.HOPE in plan

    /**
     * Comes to say something to the user, if it likes after the move [first]; then [mayTell] becomes true. It comes to the
     * middle of the screen if [toMiddle], and runs in from the side if [fromOutside]. Returns false while it has no time:
     * the user is doing something with it, or is typing. Afterwards [endTelling] must be called.
     * [goesOn] means that it has just said something else and still stands there.
     */
    fun comeToTell(toMiddle: Boolean, fromOutside: Boolean = false, first: Stage? = null, goesOn: Boolean = false): Boolean {
        val b = bounds ?: return false
        if (fromOutside) {
            if (staysUp) return false
            backToBed = isAsleep && (!naps || brain.isNight)
            backToStay = stays
            stays = false
            comesToMiddle = false
            comeFromOutside(b, RUN_FROM)
            plan.clear()
            plan.add(Stage.HOPE)
            walkTo = (b.minX + b.maxX) / 2f
            enter(Stage.RUN)
        } else {
            val isBusy = plan.isNotEmpty() && stage !in MUSICAL && !isAsleep
            val stands = goesOn && stage == Stage.HOPE && !entering && !isPetted && !staysUp
            if (!stands && hasNoTime || isBusy || (toy != null && !playsAlone) || stage == Stage.HELD) return false
            // also if it says one thing after the other
            val slept = isAsleep && (!naps || brain.isNight) || stands && backToBed
            val stayed = stays || stands && backToStay
            perform(*listOfNotNull(first, Stage.HOPE).toTypedArray(), toMiddle = toMiddle)
            if (stands && stage == Stage.HOPE && plan.isNotEmpty()) next()
            backToBed = slept
            backToStay = stayed
        }
        if (brain.isNight) isQuiet = true
        return true
    }

    /**
     * It has something to tell right after an unlock: of its greeting it only ends what it has begun. Returns false while
     * it is still coming in or getting up.
     */
    fun shortenGreeting(): Boolean {
        if (entering || isAsleep || plan.isNotEmpty() && stage == Stage.IDLE) return false
        plan.clear()
        return true
    }

    /** Does this move while it speaks. */
    fun showWhileTelling(move: Stage) {
        if (stage == Stage.HOPE) doNow(move)
    }

    /** Everything is said, or not wanted any more. If it likes it does [last], and then goes on with what it did before. */
    fun endTelling(last: Stage? = null) {
        comesToMiddle = false
        plan.remove(Stage.HOPE)
        if (last != null) plan.add(last)
        if (backToBed) {
            naps = brain.isNight
            plan.add(bed())
        }
        val stay = backToStay
        backToBed = false
        backToStay = false
        if (stage == Stage.HOPE || stage == Stage.IDLE) next()
        if (stay && stage !in ON_WALL) stays = true
    }

    // ------------------------------------------------------------ orders while it plays

    /** It can take the next order at once. */
    val awaitsOrder: Boolean
        get() = toy != null && (stage == Stage.READY || ((stage == Stage.RUN || stage == Stage.WALK) && !walkTo.isNaN()))

    /** Runs or walks to this place of the window, also if it is already on its way to another one. */
    fun playRunTo(x: Float, keepsPace: Boolean = false) {
        val way = x - baseX
        val dir = if (way < 0f) -1 else 1
        val next = if (keepsPace && stage == Stage.WALK) Stage.WALK else if (stage == Stage.RUN || abs(way) > RUN_AFTER * monkeyPx) Stage.RUN else Stage.WALK
        walkTo = x
        if (stage == next && side == dir) return
        side = dir
        enter(next)
        walkTo = x
    }

    fun playCarryTo(x: Float) {
        side = if (x < baseX) -1 else 1
        walkTo = x
        enter(Stage.BALL_CARRY)
    }

    /** One of the moves with a toy; [side] says to where, if it has a side. */
    fun playMove(move: Stage, side: Int = this.side) {
        this.side = side
        walkTo = Float.NaN
        enter(move)
    }

    /** The toy is gone. What it does at the moment is finished, and then everyday life goes on with [last]. */
    fun endPlay(last: Stage? = null) {
        if (toy == null) return
        toy = null
        wantedToy = null
        if (last != null) plan.add(last)
        if (stage in PLAY_STARTS || stage == Stage.RUN || stage == Stage.WALK || stage == Stage.BALL_CARRY) next()
    }

    // ------------------------------------------------------------ the battery of the phone

    /**
     * Something has happened to the battery. Answers with a short move if it has time now. It is never woken up by this, does
     * not stop dancing, and stays where the user has told it to stay.
     */
    fun react(event: BatteryEvent): BatteryAnswer {
        if (entering || isPetted || isSulking || isWaiting && stage != Stage.CLING) return BatteryAnswer.LATER
        // the user is typing
        if (staysUp) return BatteryAnswer.LATER
        val answer = when {
            stage in ASLEEP && plan.isEmpty() && !wakesAtSec.isFinite() -> BatteryAnswer.QUIET
            stage in DANCING || stage in LYING || stage == Stage.MUSIC_WAIT -> BatteryAnswer.QUIET
            stage == Stage.CLING -> if (stays) BatteryAnswer.QUIET else BatteryAnswer.LATER
            stage in HAS_TIME && plan.isEmpty() && !wearsPhones -> BatteryAnswer.MOVE
            // the user has just held the cable in the hand and should not wait for the end of a climb
            stage in CLIMBING && event.isCable -> BatteryAnswer.MOVE
            else -> return BatteryAnswer.LATER
        }
        // without a move there is nothing to see of the others, so they wait until it has time
        if (answer == BatteryAnswer.QUIET && !event.isCable) return BatteryAnswer.LATER
        if (event == BatteryEvent.PLUGGED_IN || event == BatteryEvent.RELIEVED) brain.onPluggedIn(event == BatteryEvent.RELIEVED)
        if (answer != BatteryAnswer.MOVE) return answer
        // late in the evening nobody wants to hear that
        if (brain.isNight) isQuiet = true
        when (event) {
            BatteryEvent.PLUGGED_IN -> plan.add(Stage.CHARGE_IN)
            BatteryEvent.RELIEVED -> plan.addAll(listOf(Stage.CHARGE_IN, Stage.FLIP))
            BatteryEvent.FULL -> plan.add(Stage.CHEER)
            BatteryEvent.UNPLUGGED -> plan.add(Stage.SALUTE)
            BatteryEvent.LOW -> plan.add(Stage.YAWN)
            BatteryEvent.VERY_LOW -> plan.add(Stage.BATTERY_LOW)
        }
        if (stage in CLIMBING) enter(Stage.DROP) else next()
        return answer
    }

    // ------------------------------------------------------------ the phone in the hand of the user

    /** The user is doing something with it, so the phone does not matter now. */
    private val hasNoTime: Boolean
        get() = entering || isPetted || isSulking || staysUp || isWaiting && stage != Stage.CLING

    /**
     * Something was connected, or the phone was laid down or taken up. Returns true if that is done with, also if the monkey
     * has decided to do nothing about it, and false if it should be asked again.
     */
    fun react(event: PhoneEvent): Boolean {
        when (event) {
            PhoneEvent.HEADPHONES_IN, PhoneEvent.HEADPHONES_OUT -> {
                if (isAsleep || stage == Stage.CLING && stays) return true
                // it has its own already
                if (event == PhoneEvent.HEADPHONES_IN && wearsPhones) return true
                // its own game can wait, the one of the user not
                val isFree = if (toy == null) stage in HAS_TIME else playsAlone && awaitsOrder
                if (hasNoTime || !isFree || plan.isNotEmpty() || wearsPhones) return false
                if (brain.isNight) isQuiet = true
                doNow(if (event == PhoneEvent.HEADPHONES_IN) Stage.LISTEN else Stage.WAVE)
            }
            PhoneEvent.FACE_DOWN -> {
                // nobody can see it now, but it is asleep when the phone is taken up again
                if (isAsleep || stays || music.isOn) return true
                if (hasNoTime || !isCalm) return false
                perform(bed())
                naps = true
                isQuiet = brain.isNight
                liesFaceDown = true
            }
            PhoneEvent.FACE_UP -> {
                if (!liesFaceDown) return true
                liesFaceDown = false
                brain.onUnlocked()
                if (stage in ASLEEP) {
                    enter(if (isTucked) Stage.NIGHT_RISE else Stage.WAKE)
                    plan.add(Stage.HELLO)
                } else wakeUp()
            }
        }
        return true
    }

    /** How much the phone is shaken at the moment; must be told again and again. */
    fun feelShake(now: Shake) {
        val isNews = now > shake
        shake = now
        if (now == Shake.HARD && (stage == Stage.WOBBLE || stage == Stage.HOLD_ON)) isDizzy = true
        // what the user has asked for goes on
        if (!isNews || hasNoTime || plan.isNotEmpty()) return
        when {
            stage == Stage.ASLEEP && !wakesAtSec.isFinite() -> enter(Stage.SLEEP_EYE)
            stage in CLIMBING || stage == Stage.CLING -> enter(Stage.HOLD_ON)
            wearsPhones -> Unit
            stage in STANDING && toy == null -> enter(Stage.WOBBLE)
            // it sits safely, and a toy is more interesting, as long as it is not too much
            now == Shake.HARD && isCalm && (stage in SEATED || toy != null) -> doNow(Stage.DIZZY)
        }
    }

    // ------------------------------------------------------------ being touched

    /** A finger rubs it. Must be called again and again while it does, with the part that is rubbed most. */
    fun pet(spot: MonkeySpot, dt: Float) {
        if (!mayBePetted) return
        brain.onPetted(dt)
        plan.remove(Stage.SULK_IN)
        if (stage in BEDS || stage == Stage.SULK_OUT) return
        // petting makes up for all the taps; if the finger goes on, the cuddle follows
        if (stage in SULKING) return enter(Stage.SULK_OUT)
        val next = when {
            stage in ASLEEP -> Stage.PET_SLEEP
            stage in SEATED -> Stage.PET_SIT
            stage in LYING -> Stage.PET_CHILL
            stage in ON_WALL -> Stage.PET_CLING
            spot.part == MonkeyPart.CHEEK -> Stage.PET_CHEEK
            spot.part == MonkeyPart.BELLY || spot.part == MonkeyPart.FOOT -> Stage.TICKLE
            else -> Stage.PET_HEAD
        }
        if (stage == next && (next != Stage.PET_CHEEK || side == spot.side)) return
        if (next == Stage.PET_CHEEK) side = spot.side
        enter(next)
    }

    /** The finger is gone. */
    fun endPet() {
        when (stage) {
            in CUDDLED -> enter(Stage.PET_END)
            Stage.PET_SIT -> enter(Stage.SIT)
            Stage.PET_CHILL -> enter(Stage.CHILL)
            Stage.PET_CLING -> if (stays) enter(Stage.CLING) else startClimb()
            Stage.PET_SLEEP -> enter(Stage.ASLEEP)
            else -> Unit
        }
    }

    /** One tap on this part of the body. Returns false if it is not standing free, so that only its face can answer. */
    fun answerTap(spot: MonkeySpot): Boolean {
        if (stage !in UPRIGHT || !isCalm) return false
        val answer = when (spot.part) {
            MonkeyPart.NOSE, MonkeyPart.HEAD, MonkeyPart.CHEEK -> Stage.NOSE_TAP
            MonkeyPart.EAR -> Stage.EAR_TAP
            MonkeyPart.BELLY -> Stage.BELLY_TAP
            MonkeyPart.FOOT -> Stage.FOOT_TAP
            MonkeyPart.TAIL -> Stage.TAIL_TAP
        }
        if (answer.sided) side = spot.side
        enter(answer)
        return true
    }

    /** Too many taps: it stamps its foot and turns away, as soon as it stands on the floor. */
    fun sulk() {
        if (isSulking) return sulkMore()
        brain.onAnnoyed()
        plan.clear()
        when (stage) {
            in ASLEEP -> enter(if (isTucked) Stage.NIGHT_RISE else Stage.WAKE)
            in ON_WALL -> enter(Stage.DROP)
            else -> Unit
        }
        plan.add(Stage.SULK_IN)
        if (isCalm) next()
    }

    /** A tap while it is grumpy does not help. */
    fun sulkMore() {
        if (stage != Stage.SULK) return
        sulkSec = min(sulkSec + SULK_MORE_SEC, SULK_MOST_SEC)
        onSound(MonkeySound.HUFF)
    }

    private fun perform(vararg stages: Stage, toMiddle: Boolean = false) {
        isQuiet = false
        comesToMiddle = toMiddle
        backToBed = false
        backToStay = false
        plan.clear()
        wantedToy = null
        plan.addAll(stages)
        stays = false
        waitsSeated = false
        if (stages.first() !in BEDS) naps = false
        liesFaceDown = false
        // neither in bed nor while it plays; if there is still music afterwards, it puts them on again
        if (wearsPhones && (stages.first() in BEDS || stages.first() in PLAY_STARTS)) plan.addFirst(Stage.PHONES_OFF)
        // a move that has begun is finished first
        if (stage in ON_WALL) enter(Stage.DROP)
        else if (isCalm || (stage == Stage.LAND && clipTime > 1.5f) || (stage == Stage.DIZZY && clipTime > DIZZY_SEC)) next()
    }

    /** The user has started to drag the monkey. */
    fun onHeld() {
        isQuiet = false
        plan.clear()
        comesToMiddle = false
        backToBed = false
        backToStay = false
        stays = false
        entering = false
        liesFaceDown = false
        enter(Stage.HELD)
    }

    override fun resetToIdleAfterDrag(newX: Float, newY: Float) {
        place(newX, newY)
        val b = bounds ?: return enter(Stage.IDLE)
        val nearLeft = newX - b.minX
        val nearRight = b.maxX - newX
        when {
            b.maxY - newY < monkeyPx * 0.05f -> enter(Stage.LAND_SOFT)
            mode != MovementMode.WALK_ONLY && minOf(nearLeft, nearRight) < windowHeightPx * EDGE_GRAB_SHARE -> {
                side = if (nearRight <= nearLeft) 1 else -1
                val gap = newX - edgeX(b)
                baseX = edgeX(b)
                glideX = gap
                startClimb()
            }
            else -> enter(Stage.DROP)
        }
    }

    /**
     * The user sees the monkey again after a while. If music plays, it is already dancing, and the turns of dance and rest
     * start from the beginning. If the music has ended meanwhile, the headphones are simply gone. Else it gives the
     * [greeting]. If the user has told it to stay, it says hello where it is; if the user has sent it to sleep, it only
     * opens one eye. A test ends both. Returns true if it greets.
     */
    fun onSeenAgain(
        bounds: MovementBounds, greeting: MonkeyGreeting = MonkeyGreeting.NONE, isTest: Boolean = false
    ): Boolean {
        this.bounds = bounds
        liesFaceDown = false
        if (isTest) {
            stays = false
            naps = true
        }
        if (entering && greeting == MonkeyGreeting.NONE) return false
        music.startAfresh()
        val mayDance = !stays && (naps || !isAsleep)
        if (music.isOn && mayDance) {
            val room = roomToLie(bounds)
            plan.clear()
            naps = false
            entering = false
            wearsPhones = true
            place(posX.coerceIn(bounds.minX + room, bounds.maxX - room), bounds.maxY.toFloat())
            enter(Stage.IDLE)
            startDance()
        } else if (!music.isOn && (wearsPhones || stage in MUSICAL)) {
            plan.clear()
            wearsPhones = false
            place(posX, bounds.maxY.toFloat())
            enter(Stage.IDLE)
        }
        if (greeting == MonkeyGreeting.NONE || (music.isOn && mayDance)) return false
        isQuiet = brain.isNight
        if (mayDance) greet(bounds, greeting) else greetInPlace(bounds)
        return true
    }

    /** The user has told it to sleep or to stay, and it does so also while it greets. */
    private fun greetInPlace(b: MovementBounds) {
        when {
            stage in ASLEEP -> eyeAtSec = clipTime + EYE_AFTER_SEC
            isAsleep || entering || stage == Stage.HELD || stage in IN_THE_AIR && stage != Stage.CLING -> Unit
            stage == Stage.CLING -> enter(Stage.REST)
            else -> {
                plan.clear()
                place(posX.coerceIn(b.minX.toFloat(), b.maxX.toFloat()), b.maxY.toFloat())
                plan.add(Stage.HELLO)
                enter(Stage.IDLE)
                idleSec = GREET_AFTER_SEC
            }
        }
    }

    private fun greet(b: MovementBounds, greeting: MonkeyGreeting) {
        val floor = b.maxY.toFloat()
        val napped = stage in ASLEEP
        plan.clear()
        entering = false
        when (greeting) {
            MonkeyGreeting.SHORT -> {
                if (napped) {
                    // it gets up for the user
                    if (isTucked) {
                        enter(Stage.ASLEEP)
                        wakesAtSec = EYE_AFTER_SEC
                    } else plan.add(Stage.HELLO)
                    return
                }
                place(posX.coerceIn(b.minX.toFloat(), b.maxX.toFloat()), floor)
                plan.add((if (brain.isNight) listOf(Stage.HELLO, Stage.WAVE) else listOf(Stage.HELLO, Stage.HELLO_HOP, Stage.WAVE)).random(random))
                enter(Stage.IDLE)
                idleSec = GREET_AFTER_SEC
            }
            MonkeyGreeting.PEEK -> {
                comeFromOutside(b, EDGE + PEEK_EDGE)
                plan.add(listOf(Stage.WAVE, Stage.HELLO_HOP).random(random))
                enter(if (random.nextBoolean()) Stage.PEEK else Stage.PEEK_BOO)
            }
            MonkeyGreeting.JOY -> {
                comeFromOutside(b, RUN_FROM)
                plan.add(Stage.JOY)
                if (random.nextBoolean()) plan.add(listOf(Stage.LOVE, Stage.FLIP).random(random))
                walkTo = (b.minX + b.maxX) / 2f
                enter(Stage.RUN)
            }
            MonkeyGreeting.MORNING, MonkeyGreeting.NIGHT -> {
                val room = roomToLie(b)
                place(posX.coerceIn(b.minX + room, b.maxX - room), floor)
                side = roomySide(b)
                naps = true
                isTucked = true
                enter(Stage.ASLEEP)
                wakesAtSec = if (greeting == MonkeyGreeting.NIGHT) NIGHT_SLEEP_SEC else MORNING_SLEEP_SEC
            }
            MonkeyGreeting.NONE -> Unit
        }
    }

    /** Puts it outside the left or right edge, [far] monkey heights before its place at the edge. */
    private fun comeFromOutside(b: MovementBounds, far: Float) {
        side = if (random.nextBoolean()) 1 else -1
        place(edgeBehind(b) - side * far * monkeyPx, b.maxY.toFloat())
        naps = false
        entering = true
    }

    /** While dragged or resized the window is moved from outside. */
    fun place(x: Float, y: Float) {
        baseX = x
        baseY = y
        lastX = x
        lastY = y
        glideX = 0f
        glideY = 0f
        glideSpeedX = 0f
        glideSpeedY = 0f
        speedX = 0f
        speedY = 0f
        syncPosition(x, y)
    }

    // ------------------------------------------------------------ one step per drawn picture

    override fun update(dtMs: Long, density: Float, bounds: MovementBounds): Boolean {
        val x = posX
        val y = posY
        step(dtMs / 1000f, bounds)
        return x != posX || y != posY
    }

    fun step(passed: Float, bounds: MovementBounds) {
        this.bounds = bounds
        if (passed <= 0f) return
        if (staysUp) makeRoom(bounds)
        val dt = passed * if (staysUp && plan.isEmpty()) HURRY[stage] ?: 1f else 1f
        val before = clipTime
        clipTime += dt
        brain.pass(
            passed, when (stage) {
                in ASLEEP -> MonkeyEffort.ASLEEP
                Stage.DOZE -> MonkeyEffort.DOZING
                Stage.SIT, Stage.TAIL_PLAY, Stage.CHILL, Stage.CHILL_PEEK, Stage.CHILL_WAIT -> MonkeyEffort.SITTING
                else -> MonkeyEffort.AWAKE
            }
        )
        val floor = bounds.maxY.toFloat()
        val top = bounds.minY.toFloat()
        val m = monkeyPx
        var travelX = 0f
        var travelY = 0f
        glide(dt)
        cues(before)
        purr(dt)
        followMusic(dt)
        if (plan.isNotEmpty()) {
            if (stage in ON_WALL) enter(Stage.DROP)
            else if (stage in ASLEEP) enter(Stage.WAKE)
        }
        sinceSleepTap += dt
        if (stage in BEDS && (wakesSoon || plan.isNotEmpty())) {
            // it still sits, or it lies already; in between it has to finish lying down
            if (stage == Stage.NIGHT_DOWN && clipTime in STANDS_SEC + 0.8f..SITS_SEC) enter(Stage.SIT_UP)
            else if (clipTime > if (stage == Stage.BEDTIME) 5f else COVERED_SEC) enter(Stage.WAKE)
        }
        when (stage) {
            Stage.IDLE -> {
                baseY = floor
                // with headphones on it only waits for the music
                if (clipTime >= idleSec && plan.isNotEmpty()) next()
                else if ((clipTime >= idleSec || brain.wantsToBed) && !stays && !wearsPhones) afterIdle(bounds)
            }
            Stage.SIT -> if ((clipTime >= sitSec || brain.wantsToBed) && !stays && !waitsSeated) afterSitting()
            Stage.DOZE -> {
                if (brain.wantsToBed) sitSec = min(sitSec, ceil(clipTime / DOZE_LOOP_SEC) * DOZE_LOOP_SEC)
                if (clipTime >= sitSec) enter(Stage.SIT)
            }
            Stage.CHILL -> if (!waitsSeated && clipTime >= CHILL_LOOP_SEC * chillLoops) when {
                chillSec <= 0f -> enter(Stage.CHILL_UP)
                random.nextFloat() < PEEK_CHANCE -> enter(Stage.CHILL_PEEK)
                else -> chillLoops++
            }
            Stage.ASLEEP -> if (clipTime >= eyeAtSec) enter(Stage.SLEEP_EYE)
            else if (clipTime >= wakesAtSec || (naps && !liesFaceDown && clipTime >= napSec && !(isTucked && brain.isNight))) {
                enter(if (isTucked) Stage.NIGHT_RISE else Stage.WAKE)
                if (stage == Stage.NIGHT_RISE) plan.add(Stage.WAVE)
            }
            Stage.WALK, Stage.RUN, Stage.BALL_CARRY -> {
                val runs = stage == Stage.RUN
                baseY = floor
                baseX += side * (if (runs) RUN_SPEED else WALK_SPEED) * m * dt
                if (beat(before, if (runs) RUN_STEP_SEC else STEP_SEC)) onSound(MonkeySound.STEP)
                if (entering && walkTo.isNaN() && (stays || plan.isNotEmpty() || brain.drive < SLEEPY)) {
                    walkTo = (edgeBehind(bounds) + side * WALK_IN * m).coerceIn(bounds.minX.toFloat(), bounds.maxX.toFloat())
                }
                if ((baseX - edgeBehind(bounds)) * side > 0f) entering = false
                val target = if (walkTo.isNaN()) edgeX(bounds) else walkTo
                if (!entering && (baseX - target) * side >= 0f) {
                    // in the middle of the floor nothing stops it dead, so it keeps the last part of its step
                    baseX = if (walkTo.isNaN()) target else baseX.coerceIn(bounds.minX.toFloat(), bounds.maxX.toFloat())
                    when {
                        !walkTo.isNaN() || plan.isNotEmpty() -> next()
                        mode == MovementMode.WALK_ONLY -> enter(Stage.IDLE)
                        else -> enter(Stage.JUMP)
                    }
                }
            }
            Stage.JUMP -> {
                baseX = edgeX(bounds)
                if (before < JUMP_START && clipTime >= JUMP_START) onSound(MonkeySound.JUMP)
                baseY = floor - JUMP_RISE * m * smooth((clipTime - JUMP_START) / (JUMP_END - JUMP_START))
                if (clipTime >= stage.seconds) {
                    onSound(MonkeySound.GRAB)
                    startClimb()
                }
            }
            Stage.CLIMB_UP -> {
                baseX = edgeX(bounds)
                baseY -= CLIMB_SPEED * m * dt
                if (beat(before, PULL_SEC)) onSound(MonkeySound.GRAB)
                if (baseY <= top) {
                    baseY = top
                    enter(if (staysUp) Stage.CLING else if (bonksAtTop) Stage.BONK else Stage.CLIMB_DOWN)
                } else if (baseY <= slipAtY) {
                    slipAtY = Float.NaN
                    enter(Stage.SLIP)
                } else if (baseY <= restAtY) {
                    restAtY = Float.NaN
                    enter(Stage.REST)
                } else if (brain.wantsToBed && !staysUp) enter(Stage.CLIMB_DOWN)
            }
            Stage.CLIMB_DOWN -> {
                baseX = edgeX(bounds)
                baseY += CLIMB_SPEED * m * dt
                if (beat(before, PULL_SEC)) onSound(MonkeySound.GRAB)
                if (baseY >= floor - JUMP_RISE * m) enter(Stage.DROP)
            }
            Stage.REST -> if (brain.wantsToBed && !staysUp) enter(Stage.CLIMB_DOWN) else if (clipTime >= stage.seconds) enter(if (stays) Stage.CLING else Stage.CLIMB_UP)
            Stage.BONK, Stage.SLIP -> if (clipTime >= stage.seconds) {
                fallFrom = baseY
                enter(Stage.FALL)
            }
            Stage.FALL -> {
                val k = (clipTime / stage.seconds).coerceAtMost(1f)
                baseY = fallFrom + (floor - fallFrom) * (0.1f * k + 0.9f * k * k)
                if (k >= 1f) land(hard = true)
            }
            Stage.DROP -> {
                fallSpeed += GRAVITY * dt
                baseY += fallSpeed * m * dt
                if (baseY >= floor) {
                    baseY = floor
                    land(hard = fallSpeed > HARD_LANDING_SPEED)
                }
            }
            Stage.WOBBLE -> if (clipTime >= WOBBLE_SEC && shake == Shake.NONE || clipTime >= WOBBLE_MOST_SEC) {
                if (isDizzy) enter(Stage.DIZZY) else next()
            }
            Stage.HOLD_ON -> {
                baseX = edgeX(bounds)
                when {
                    clipTime < WOBBLE_SEC -> Unit
                    // the user has told it to stay there
                    stays -> if (shake == Shake.NONE) enter(Stage.CLING)
                    isDizzy -> enter(Stage.SLIP)
                    shake == Shake.NONE || clipTime >= WOBBLE_MOST_SEC -> startClimb()
                }
            }
            Stage.SULK -> if (clipTime >= sulkSec || plan.isNotEmpty()) enter(Stage.SULK_OUT)
            Stage.EAT -> travelY = MonkeyPaths.EAT.z(clipTime)
            Stage.CHEER -> travelY = MonkeyPaths.CHEER.z(clipTime)
            Stage.FLIP -> travelY = MonkeyPaths.FLIP.z(clipTime)
            Stage.CARTWHEEL -> travelX = MonkeyPaths.CARTWHEEL.x(clipTime)
            Stage.HANDSTAND -> travelX = MonkeyPaths.HANDSTAND.x(clipTime)
            Stage.HEADER -> travelY = MonkeyToyPaths.HEADER.z(clipTime)
            Stage.HELD, Stage.CLING, Stage.CURIOUS, Stage.HOPE, Stage.LAND, Stage.LAND_SOFT, Stage.LOVE,
            Stage.DANCE, Stage.BEDTIME, Stage.WAKE, Stage.STRETCH, Stage.YAWN, Stage.SCRATCH_HEAD,
            Stage.SCRATCH_BELLY, Stage.LOOK_AROUND, Stage.WAVE, Stage.SIT_DOWN, Stage.TAIL_PLAY, Stage.SIT_UP,
            Stage.PHONES_ON, Stage.PHONES_OFF, Stage.MUSIC_GROOVE, Stage.MUSIC_STEP, Stage.MUSIC_ARMS,
            Stage.MUSIC_DISCO, Stage.MUSIC_HOP, Stage.MUSIC_TWIST, Stage.MUSIC_SPIN, Stage.MUSIC_END,
            Stage.MUSIC_WAIT, Stage.CHILL_DOWN, Stage.CHILL_PEEK, Stage.CHILL_WAIT, Stage.CHILL_OFF,
            Stage.CHILL_UP, Stage.HELLO, Stage.HELLO_HOP, Stage.PEEK, Stage.PEEK_BOO, Stage.JOY,
            Stage.NIGHT_DOWN, Stage.SLEEP_EYE, Stage.SLEEP_TURN, Stage.NIGHT_RISE, Stage.PET_HEAD, Stage.PET_CHEEK,
            Stage.TICKLE, Stage.PET_SIT, Stage.PET_CHILL, Stage.PET_CLING, Stage.PET_SLEEP, Stage.PET_END, Stage.NOSE_TAP,
            Stage.EAR_TAP, Stage.BELLY_TAP, Stage.FOOT_TAP, Stage.TAIL_TAP, Stage.SULK_IN, Stage.SULK_OUT,
            Stage.CHARGE_IN, Stage.CHARGE_TOY, Stage.BATTERY_LOW, Stage.SALUTE, Stage.READY, Stage.KICK, Stage.BALL_PICK,
            Stage.BALL_THROW, Stage.BALLOON_BLOW, Stage.BUBBLE_BLOW, Stage.STARTLE, Stage.LISTEN, Stage.DIZZY -> Unit
        }

        if (stage == Stage.HELD) return
        if (stage !in IN_THE_AIR) baseY = floor
        var x = baseX + side * travelX * m
        val y = baseY - travelY * m
        if (stage in SINGLE && clipTime >= stage.seconds) {
            baseX = x
            when {
                stage in BEDS || stage in ASLEEP -> enter(Stage.ASLEEP)
                stage in TAPPED && looksUpNext != null -> enter(looksUpNext!!)
                stage == Stage.SULK_IN -> enter(Stage.SULK)
                stage == Stage.PEEK || stage == Stage.PEEK_BOO -> {
                    // nothing of it can be seen now, so it can start to walk from there
                    place(baseX - side * PEEK_BACK * m, floor)
                    x = baseX
                    enter(Stage.WALK)
                }
                stage in SEATED && plan.isEmpty() -> enter(Stage.SIT)
                stage in MUSICAL && plan.isEmpty() -> afterMusical()
                else -> next()
            }
        }
        speedX = (x - lastX) / dt
        speedY = (y - lastY) / dt
        lastX = x
        lastY = y
        x += glideX
        val outside = if (entering) 2f * m else 0f
        syncPosition(x.coerceIn(bounds.minX - outside, bounds.maxX + outside), (y + glideY).coerceIn(top - 0.05f * m, maxOf(floor, top)))
    }

    // ------------------------------------------------------------ inside

    /** The window has weight: a change of speed runs out softly instead of happening at once. */
    private fun glide(dt: Float) {
        val e = exp(-GLIDE_RATE * dt)
        var c = glideSpeedX + GLIDE_RATE * glideX
        glideX = (glideX + c * dt) * e
        glideSpeedX = c * e - GLIDE_RATE * glideX
        c = glideSpeedY + GLIDE_RATE * glideY
        glideY = (glideY + c * dt) * e
        glideSpeedY = c * e - GLIDE_RATE * glideY
    }

    private fun edgeX(b: MovementBounds) = (if (side > 0) b.maxX else b.minX).toFloat()

    /** The edge from which it comes. */
    private fun edgeBehind(b: MovementBounds) = (if (side > 0) b.minX else b.maxX).toFloat()

    /** The right-hand clips travel or lie to the left, so this is the side with more room behind it. */
    private fun roomySide(b: MovementBounds) = if (baseX - b.minX >= b.maxX - baseX) 1 else -1

    private fun afterIdle(b: MovementBounds) {
        if (mode == MovementMode.WALK_ONLY) return walkToEdge(b)
        if (brain.wantsToBed) {
            naps = true
            return doNow(Stage.NIGHT_DOWN)
        }
        val act = brain.nextAct()
        brain.onAct(act)
        when (act) {
            MonkeyAct.CLIMB -> walkToEdge(b)
            MonkeyAct.STROLL -> stroll(b)
            MonkeyAct.SIT -> enter(Stage.SIT_DOWN)
            MonkeyAct.STRETCH -> enter(Stage.STRETCH)
            MonkeyAct.YAWN -> enter(Stage.YAWN)
            MonkeyAct.SCRATCH_HEAD -> enter(Stage.SCRATCH_HEAD)
            MonkeyAct.SCRATCH_BELLY -> enter(Stage.SCRATCH_BELLY)
            MonkeyAct.LOOK_AROUND -> enter(Stage.LOOK_AROUND)
            MonkeyAct.WAVE -> enter(Stage.WAVE)
            MonkeyAct.CHARGE -> enter(Stage.CHARGE_TOY)
            MonkeyAct.TOY -> {
                wantedToy = MonkeyToy.entries.random(random)
                playsAlone = true
                enter(wantedToy!!.start)
            }
            MonkeyAct.FLIP -> doNow(Stage.FLIP)
            MonkeyAct.CARTWHEEL -> doNow(Stage.CARTWHEEL)
            MonkeyAct.DANCE -> doNow(Stage.DANCE)
            MonkeyAct.NAP -> {
                naps = true
                doNow(Stage.BEDTIME)
            }
            MonkeyAct.TAIL_PLAY, MonkeyAct.DOZE, MonkeyAct.GET_UP -> Unit
        }
    }

    private fun afterSitting() {
        if (brain.wantsToBed) return enter(Stage.SIT_UP)
        val act = brain.nextSeatedAct()
        brain.onAct(act)
        enter(
            when (act) {
                MonkeyAct.TAIL_PLAY -> Stage.TAIL_PLAY
                MonkeyAct.DOZE -> Stage.DOZE
                else -> Stage.SIT_UP
            }
        )
    }

    // ------------------------------------------------------------ the keyboard

    /** The keyboard has just opened: only a meal that has begun is finished first. */
    private fun leaveTheFloor() {
        toy = null
        wantedToy = null
        if (!willEat) plan.clear()
        restAtY = Float.NaN
        slipAtY = Float.NaN
        bonksAtTop = false
        when (stage) {
            Stage.ASLEEP, Stage.SLEEP_EYE, Stage.SLEEP_TURN, Stage.PET_SLEEP ->
                enter(if (isTucked) Stage.NIGHT_RISE else Stage.WAKE)
            in BEDS -> wakeUp()
            Stage.CLIMB_DOWN, Stage.REST -> enter(Stage.CLIMB_UP)
            Stage.CLING -> if (stays) startClimb()
            else -> Unit
        }
    }

    /** Whatever it does on the floor, it soon stops and runs to the nearest wall. */
    private fun makeRoom(b: MovementBounds) {
        if (plan.isNotEmpty() || entering || waitsSeated || mode == MovementMode.WALK_ONLY) return
        when {
            stage in ON_WALL || stage in PETTED || stage in TAPPED || stage in ASLEEP -> Unit
            stage == Stage.CURIOUS || stage == Stage.HOPE || (stage == Stage.RUN && walkTo.isNaN()) -> Unit
            !isCalm && stage != Stage.SULK -> Unit
            stage in SEATED -> enter(Stage.SIT_UP)
            stage in LYING -> enter(Stage.CHILL_UP)
            else -> {
                side = if (baseX - b.minX < b.maxX - baseX) -1 else 1
                walkTo = Float.NaN
                enter(if (abs(edgeX(b) - baseX) < 0.05f * monkeyPx) Stage.JUMP else Stage.RUN)
            }
        }
    }

    // ------------------------------------------------------------ music

    private fun followMusic(dt: Float) {
        music.pass(dt)
        when (stage) {
            in DANCING -> if (music.isPaused || !music.isOn) {
                // the piece starts again when the music goes on
                plan.addFirst(stage)
                enter(Stage.MUSIC_WAIT)
            }
            Stage.MUSIC_WAIT -> if (!music.isOn) {
                plan.clear()
                enter(Stage.PHONES_OFF)
            } else if (!music.isPaused) next()
            Stage.CHILL, Stage.CHILL_PEEK -> {
                chillSec -= dt
                if (!waitsSeated && (music.isPaused || !music.isOn)) enter(Stage.CHILL_WAIT)
            }
            Stage.CHILL_WAIT -> if (!waitsSeated) {
                if (!music.isOn) enter(Stage.CHILL_OFF) else if (!music.isPaused) enter(Stage.CHILL)
            }
            in FREE, in ASLEEP -> changeForMusic()
            else -> Unit
        }
    }

    /** Leaves everyday life when music starts, and takes the headphones off if they are still on afterwards. */
    private fun changeForMusic() {
        if (entering || waitsSeated || plan.isNotEmpty() || (stage in ASLEEP && !naps) || staysUp) return
        if (stays) {
            if (wearsPhones && !music.isOn && stage == Stage.IDLE) enter(Stage.PHONES_OFF)
            return
        }
        when {
            wearsPhones && !music.isOn -> plan.add(Stage.PHONES_OFF)
            !music.isOn || music.isPaused -> return
            !wearsPhones -> plan.add(Stage.PHONES_ON)
            stage == Stage.IDLE && clipTime < BREATH_SEC -> return
            else -> return startDance()
        }
        // from the wall and from its nap it comes by itself, see step()
        if (stage !in ON_WALL && stage !in ASLEEP) next()
    }

    private fun startDance() {
        plan.addAll(dance.pieces())
        plan.add(Stage.CHILL_DOWN)
        brain.onMusic()
        if (stage !in ON_WALL) next()
    }

    /** One musical move has ended and nothing else is planned. */
    private fun afterMusical() = when (stage) {
        Stage.CHILL_DOWN, Stage.CHILL_PEEK -> enter(if (chillSec > 0f) Stage.CHILL else Stage.CHILL_UP)
        Stage.CHILL_OFF -> enter(Stage.CHILL_UP)
        Stage.PHONES_ON, Stage.CHILL_UP -> when {
            !wearsPhones || stays || staysUp -> enter(Stage.IDLE)
            !music.isOn -> enter(Stage.PHONES_OFF)
            else -> startDance()
        }
        else -> next()
    }

    /** Lying down needs some room to both sides. */
    private fun roomToLie(b: MovementBounds) = (BED_ROOM * monkeyPx).coerceAtMost((b.maxX - b.minX) / 2f)

    private fun doNow(move: Stage) {
        plan.add(move)
        next()
    }

    private fun walkToEdge(b: MovementBounds) {
        if (abs(baseX - b.maxX) < monkeyPx * 0.1f) side = -1
        else if (abs(baseX - b.minX) < monkeyPx * 0.1f) side = 1
        walkTo = Float.NaN
        enter(Stage.WALK)
    }

    /** Walks to some other place on the floor. */
    private fun stroll(b: MovementBounds) {
        val least = STROLL * monkeyPx
        val from = b.minX + RUN_OUT * monkeyPx
        val to = b.maxX - RUN_OUT * monkeyPx
        val left = (baseX - least - from).coerceAtLeast(0f)
        val right = (to - baseX - least).coerceAtLeast(0f)
        if (left + right <= 0f) return walkToEdge(b)
        val way = random.nextFloat() * (left + right)
        side = if (way < left) -1 else 1
        walkTo = if (way < left) from + way else to - (way - left)
        enter(Stage.WALK)
    }

    private fun land(hard: Boolean) = enter(if (hard && plan.isEmpty()) Stage.LAND else Stage.LAND_SOFT)

    /** Goes on with the next planned move that has enough room, else rests a moment. */
    private fun next() {
        val b = bounds
        walkTo = Float.NaN
        if (stage in SEATED && plan.isNotEmpty()) return enter(Stage.SIT_UP)
        if (stage in LYING && plan.isNotEmpty()) return enter(Stage.CHILL_UP)
        while (plan.isNotEmpty() && b != null) {
            val s = plan.first()
            if (s == Stage.CARTWHEEL || s == Stage.HANDSTAND || s == Stage.FLIP || s in BEDS) {
                side = roomySide(b)
                val room = if (side > 0) baseX - b.minX else b.maxX - baseX
                if ((s == Stage.CARTWHEEL || s == Stage.HANDSTAND) && room < MonkeyPaths.WHEEL_LENGTH * monkeyPx) {
                    plan.removeFirst()
                    continue
                }
            }
            // the dance ends lying down, and its big steps should not leave the screen either
            if (s in BEDS || s in DANCING) {
                val need = roomToLie(b)
                val x = baseX.coerceIn(b.minX + need, b.maxX - need)
                if (abs(x - baseX) > 0.04f * monkeyPx) {
                    side = if (x > baseX) 1 else -1
                    walkTo = x
                    return enter(Stage.WALK)
                }
            }
            if (s == Stage.HOPE && comesToMiddle) {
                val way = (b.minX + b.maxX) / 2f - baseX
                if (abs(way) > NEAR_MIDDLE * monkeyPx) {
                    side = if (way < 0f) -1 else 1
                    walkTo = baseX + way
                    return enter(if (abs(way) > RUN_AFTER * monkeyPx) Stage.RUN else Stage.WALK)
                }
                comesToMiddle = false
            }
            plan.removeFirst()
            return enter(s)
        }
        enter(if (toy != null) Stage.READY else Stage.IDLE)
    }

    /** No climb is like the one before: how it ends, how high it comes and whether it rests on the way are left to chance. */
    private fun startClimb() {
        val b = bounds
        val way = if (b == null) 0f else baseY - b.minY
        restAtY = Float.NaN
        slipAtY = Float.NaN
        if (staysUp) {
            bonksAtTop = false
            return enter(Stage.CLIMB_UP)
        }
        val end = random.nextFloat()
        bonksAtTop = end < SLIP_CHANCE + BONK_CHANCE
        // on a low wall there is no room for all this
        if (b != null && way > monkeyPx * 2f) {
            var highest = 1f
            if (end < SLIP_CHANCE) {
                highest = SLIP_LOWEST + (SLIP_HIGHEST - SLIP_LOWEST) * random.nextFloat()
                slipAtY = baseY - way * highest
            }
            if (random.nextFloat() < REST_CHANCE) restAtY = baseY - way * highest * (0.3f + 0.45f * random.nextFloat())
        }
        enter(Stage.CLIMB_UP)
    }

    private fun enter(next: Stage) {
        val old = stage
        stage = next
        stageCount++
        clipTime = 0f
        waitsSeated = false
        looksUpNext = null
        if (next in PLAY_STARTS) toy = toy ?: wantedToy
        else if (next !in PLAYING && next !in TAPPED && next != Stage.RUN && next != Stage.WALK) toy = null
        eyeAtSec = Float.NaN
        wakesAtSec = Float.NaN
        if (next == Stage.NIGHT_DOWN) isTucked = true
        else if (next !in ASLEEP && next != Stage.NIGHT_RISE) isTucked = false
        if (next == Stage.PHONES_ON) wearsPhones = true
        else if (old == Stage.PHONES_OFF || old == Stage.CHILL_OFF) wearsPhones = false
        // carry the speed of the window over into the new stage; falls, jumps and landings keep their own timing
        if (next == Stage.HELD || old == Stage.HELD) { glideSpeedX = 0f; glideSpeedY = 0f }
        else {
            val m = monkeyPx
            val vx = when (next) {
                Stage.WALK, Stage.BALL_CARRY -> side * WALK_SPEED * m
                Stage.RUN -> side * RUN_SPEED * m
                else -> 0f
            }
            val vy = when (next) {
                Stage.CLIMB_UP -> -CLIMB_SPEED * m
                Stage.CLIMB_DOWN -> CLIMB_SPEED * m
                else -> 0f
            }
            if (next != Stage.JUMP) glideSpeedX += speedX - vx
            if (next in ON_WALL && old in ON_WALL) glideSpeedY += speedY - vy
            if (next !in ON_WALL) { glideY = 0f; glideSpeedY = 0f }
        }
        when (next) {
            Stage.IDLE -> idleSec = brain.pauseSec()
            Stage.SIT -> sitSec = brain.sitSec()
            // whole loops, so that it never stops with its head down
            Stage.DOZE -> sitSec = DOZE_LOOP_SEC * (1 + random.nextInt(3))
            Stage.ASLEEP -> napSec = brain.napSec()
            Stage.DROP -> fallSpeed = 0f
            Stage.CHILL_DOWN -> chillSec = CHILL_SEC + CHILL_MORE_SEC * random.nextFloat() +
                    if (brain.drive < SLEEPY) CHILL_TIRED_SEC else 0f
            Stage.CHILL -> chillLoops = 1
            Stage.BEDTIME, Stage.NIGHT_DOWN -> {
                wakesSoon = false
                if (next == Stage.NIGHT_DOWN) brain.onBed()
            }
            Stage.SULK -> sulkSec = SULK_SEC
            Stage.WOBBLE, Stage.HOLD_ON -> isDizzy = shake == Shake.HARD
            Stage.REST -> onSound(MonkeySound.GIGGLE)
            Stage.BONK -> onSound(MonkeySound.BONK)
            Stage.SLIP -> onSound(MonkeySound.WHOOSH)
            Stage.FALL -> onSound(MonkeySound.WHISTLE)
            Stage.LAND -> onSound(MonkeySound.THUD)
            Stage.LAND_SOFT -> onSound(MonkeySound.LAND)
            Stage.CURIOUS, Stage.CLING -> if (!staysUp) onSound(MonkeySound.HELLO)
            else -> Unit
        }
    }

    private fun onSound(sound: MonkeySound) {
        if (brain.isNight && (isQuiet || stage in PETTED || stage in TAPPED || stage in SULKING || stage in POWERED || stage in PHONED)) return
        playSound(sound)
    }

    /** Purrs or laughs on and on while it is petted, also when the finger moves from one part to another. */
    private fun purr(dt: Float) {
        purrIn -= dt
        laughIn -= dt
        if (stage !in PETTED) return
        if (stage == Stage.TICKLE) {
            if (laughIn > 0f) return
            laughIn = LAUGH_SEC
            onSound(MonkeySound.LAUGH)
        } else if (purrIn <= 0f) {
            purrIn = PURR_SEC
            onSound(MonkeySound.PURR)
        }
    }

    private fun cues(before: Float) {
        // late at night, alone, it goes to bed without waking anybody
        if (stage == Stage.NIGHT_DOWN && naps) return
        CUES[stage]?.forEach { (at, sound) -> if (before < at && clipTime >= at) onSound(sound) }
        if (stage == Stage.ASLEEP && !naps && ((before + 2.2f) / 4.4f).toInt() != ((clipTime + 2.2f) / 4.4f).toInt()) onSound(MonkeySound.SNORE)
    }

    private fun beat(before: Float, every: Float) =
        before == 0f || (before / every).toInt() != (clipTime / every).toInt()

    private fun smooth(v: Float): Float {
        val t = v.coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }
}

private val SINGLE = MonkeyMovementController.Stage.entries.filter {
    it.seconds > 0f && it.name !in setOf("JUMP", "REST", "BONK", "SLIP", "FALL")
}.toSet()
