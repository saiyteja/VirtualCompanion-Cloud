package com.example.virtualcompanion.service

import com.example.virtualcompanion.renderer.FilamentRenderer

/** Faces of the orange creature, made of its morph sliders and mouth clips. */
internal class OrangeFaces(private val model: CompanionModel, private val renderer: FilamentRenderer) {

    private companion object {
        // Morph target indices since v12 (verified from GLB extras.targetNames)
        const val EYE_WIDE = 0
        const val BROW_HAPPY = 1
        const val BROW_SAD = 2
        const val BROW_ANGRY = 3
        const val EAR_TWITCH_L = 4
        const val EAR_TWITCH_R = 5
        const val BLINK_LEFT_FULL = 8
        const val BLINK_RIGHT_FULL = 9
        const val MOUTH_CLOSE = 10
        const val MOUTH_SEAL_CORRECTIVE = 11
        const val MOUTH_OPEN_ORIGINAL = 12

        // Whole faces of the new character (sliders 13 to 19 do not exist on v12)
        val SAD_FACE = mapOf(BROW_SAD to 1.0f, 14 to 1.0f, 18 to 1.0f)
        val ANGRY_FACE = mapOf(BROW_ANGRY to 1.0f, 15 to 1.0f, 19 to 1.0f)
    }

    private val hasWholeFaces = model.hasMovementClips
    private val happyFace =
        if (hasWholeFaces) mapOf(BROW_HAPPY to 1.0f, 13 to 1.0f, 17 to 1.0f) else mapOf(BROW_HAPPY to 1.0f)
    private var testIndex = 0

    fun happy(durationMs: Long) = show(happyFace, durationMs)
    fun wideEyes(durationMs: Long) = show(mapOf(EYE_WIDE to 1.0f), durationMs)

    /** The dog has no face sliders. */
    private fun show(weights: Map<Int, Float>, durationMs: Long) {
        if (model.isOrange) renderer.triggerMorphExpression(weights, durationMs)
    }

    /** Shows the next expression of the menu entry "Expressions" and returns the text to display. */
    fun showNext(): String {
        if (renderer.getMorphTargetCount() <= 0) return "No facial morph targets on this model"

        if (!model.hasV12Face) {
            val expressions = listOf(
                "Happy Eyebrows" to mapOf(BROW_HAPPY to 1.0f),
                "Full Blink" to mapOf(BLINK_LEFT_FULL to 1.0f, BLINK_RIGHT_FULL to 1.0f),
                "Wide Eyes" to mapOf(EYE_WIDE to 1.0f),
                "Left Ear Twitch" to mapOf(EAR_TWITCH_L to 1.0f),
                "Right Ear Twitch" to mapOf(EAR_TWITCH_R to 1.0f)
            )
            val (label, weights) = expressions[testIndex++ % expressions.size]
            renderer.triggerMorphExpression(weights, durationMs = 1800L)
            return "Expression: $label"
        }

        val steps = listOf(
            "Happy (Brows + Smile)" to {
                renderer.triggerMorphExpression(happyFace, 2000L)
                if (!hasWholeFaces) renderer.playMouthClip("Mouth_Smile", 2000L)
            },
            "Sad (Brows + Corners Down)" to {
                if (hasWholeFaces) {
                    renderer.triggerMorphExpression(SAD_FACE, 2000L)
                } else {
                    renderer.triggerMorphExpression(mapOf(BROW_SAD to 1.0f), 2000L)
                    renderer.playMouthClip("Mouth_CornersDown", 2000L)
                }
            },
            "Surprised (Wide Eyes + Open Mouth)" to {
                renderer.triggerMorphExpression(
                    mapOf(
                        EYE_WIDE to 1.0f,
                        MOUTH_OPEN_ORIGINAL to 1.0f,
                        MOUTH_CLOSE to 0.0f,
                        MOUTH_SEAL_CORRECTIVE to 0.0f
                    ),
                    2000L
                )
            },
            "Angry (Angry Brows)" to {
                renderer.triggerMorphExpression(
                    if (hasWholeFaces) ANGRY_FACE else mapOf(BROW_ANGRY to 1.0f),
                    2000L
                )
            },
            "Blink (Full)" to {
                renderer.triggerMorphExpression(
                    mapOf(BLINK_LEFT_FULL to 1.0f, BLINK_RIGHT_FULL to 1.0f),
                    450L
                )
            },
            "Sleepy (Closed Mouth)" to {
                renderer.clearMouthClip()
                renderer.triggerMorphExpression(
                    mapOf(
                        BLINK_LEFT_FULL to 0.65f,
                        BLINK_RIGHT_FULL to 0.65f,
                        MOUTH_CLOSE to 1.0f,
                        MOUTH_SEAL_CORRECTIVE to 1.0f
                    ),
                    2000L
                )
            },
            "Viseme A" to { renderer.playMouthClip("Viseme_A", 1400L) },
            "Viseme E" to { renderer.playMouthClip("Viseme_E", 1400L) },
            "Viseme I" to { renderer.playMouthClip("Viseme_I", 1400L) },
            "Viseme O" to { renderer.playMouthClip("Viseme_O", 1400L) },
            "Viseme U" to { renderer.playMouthClip("Viseme_U", 1400L) }
        )

        val (label, action) = steps[testIndex++ % steps.size]
        action()
        return "v12: $label"
    }
}
