package com.example.virtualcompanion.service

/** Every character the app can show, with its 3D file and the clip it plays when it does nothing. */
enum class CompanionModel(val file: String, val defaultClip: String) {
    CORGI("companion_dog.glb", "idle"),
    ORANGE_V6("orange-creature-mobile-preview-v6.glb", "Gentle_Idle"),
    ORANGE_V12("orange-creature-mobile-preview-v12.glb", "Gentle_Idle"),
    ORANGE_M5("orange-creature-m5.glb", "Gentle_Idle"),
    ORANGE_M6("orange-creature-m6.glb", "Gentle_Idle"),
    ORANGE_M7("orange-creature-m7.glb", "Gentle_Idle"),
    BLUE_MONKEY("blue-monkey.glb", "Idle");

    /** The blue monkey has its own movement class, its faces are clips, and it always looks at the viewer. */
    val isMonkey: Boolean
        get() = this == BLUE_MONKEY

    val isOrange: Boolean
        get() = this != CORGI && this != BLUE_MONKEY

    /** M5, M6 and M7 use the same clip names and the same first 13 morph targets as v12. */
    val hasV12Face: Boolean
        get() = isOrange && this != ORANGE_V6

    /** M7 brings its own walk and climb clips, so the procedural walk and climb stay off. */
    val hasMovementClips: Boolean
        get() = this == ORANGE_M7
}

/** Change this single line to switch between characters anytime. */
internal val ACTIVE_MODEL = CompanionModel.BLUE_MONKEY
