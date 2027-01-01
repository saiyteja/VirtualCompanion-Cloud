package com.example.virtualcompanion.service

/**
 * Where the toys are at the moments at which the monkey takes them, hits them or lets go of them. Written by
 * glb-workspace/scripts/b11_paths.py together with the clips of blue-monkey.glb. Do not edit by hand.
 * The places belong to the "_R" clips; in the "_L" clips left and right are exchanged.
 */
object MonkeyToyPaths {
    /** Place in the window as shares of its width and height, and radius of the toy as a share of the height. */
    class Spot(val x: Float, val y: Float, val radius: Float)

    /** Seconds after the start of the clip. */
    const val PICK_SEC = 0.30f
    const val KICK_SEC = 0.42f
    const val THROW_SEC = 0.46f
    const val HEADER_SEC = 0.47f
    const val BALLOON_SEC = 3.16f
    val BUBBLES_SEC = floatArrayOf(1.20f, 1.45f, 2.20f, 2.45f, 3.20f, 3.45f)

    /** The ball in front of its feet when it appears in the clip. */
    val PICK = Spot(0.5000f, 0.8590f, 0.1063f)

    /** The ball when it leaves the hands. */
    val THROW = Spot(0.6018f, 0.4018f, 0.1063f)

    /** The ball beside its foot when it kicks. */
    val KICK = Spot(0.7415f, 0.8354f, 0.0951f)

    /** The balloon when it lets go. */
    val BALLOON = Spot(0.6801f, 0.3141f, 0.1346f)

    /** The crown when something hits it. */
    val CROWN = Spot(0.5000f, 0.1623f, 0.0000f)

    /** The ring of the wand. */
    val RING = Spot(0.7190f, 0.4274f, 0.0460f)

    /** Travel of the window during "Header". */
    val HEADER = MonkeyPaths.Path(
        x = null,
        z = floatArrayOf(
            0.0000f, 0.0000f, 0.0000f, 0.0000f, 0.0000f, 0.0001f, 0.0007f, 0.0033f, 0.0116f, 0.0299f,
            0.0582f, 0.0910f, 0.1205f, 0.1413f, 0.1514f, 0.1503f, 0.1380f, 0.1153f, 0.0848f, 0.0524f,
            0.0258f, 0.0096f, 0.0026f, 0.0005f, 0.0001f, 0.0000f, 0.0000f, 0.0000f, 0.0000f, 0.0000f,
            0.0000f, 0.0000f, 0.0000f, 0.0000f, 0.0000f, 0.0000f, 0.0000f,
        )
    )
}
