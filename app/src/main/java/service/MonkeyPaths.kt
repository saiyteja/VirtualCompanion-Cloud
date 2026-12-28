package com.example.virtualcompanion.service

/**
 * Travel of the overlay window during single moves, in monkey heights: x to the right, z up, [RATE] values a second.
 * Written by glb-workspace/scripts/b3_paths.py together with the clips of blue-monkey.glb. Do not edit by hand.
 * The x values belong to the "_R" clips; the "_L" clips travel the other way.
 */
object MonkeyPaths {
    const val RATE = 30f

    /** The food is caught this long after "Eat" starts, at this place of the window and with this tilt in degrees. */
    const val CATCH_SEC = 1.060f
    const val CATCH_X = 0.5000f
    const val CATCH_Y = 0.2247f
    const val CATCH_TILT = 18.4f

    /** Height of a whole picture from assets/monkey_food as a share of the window height, when it is as large as the food in the hands. */
    const val CATCH_SIZE = 0.2618f

    /** Distance that a cartwheel and a handstand need. */
    const val WHEEL_LENGTH = 0.70f

    class Path(private val x: FloatArray?, private val z: FloatArray?) {
        fun x(sec: Float) = at(x, sec)
        fun z(sec: Float) = at(z, sec)

        private fun at(v: FloatArray?, sec: Float): Float {
            if (v == null) return 0f
            val p = (sec * RATE).coerceIn(0f, (v.size - 1).toFloat())
            val i = p.toInt().coerceAtMost(v.size - 2)
            return v[i] + (v[i + 1] - v[i]) * (p - i)
        }
    }

    val EAT = Path(
        x = null,
        z = floatArrayOf(
            0.0000f, 0.0000f, 0.0000f, 0.0000f, 0.0000f, 0.0000f, 0.0000f, 0.0000f, 0.0000f, 0.0000f,
            0.0000f, 0.0000f, 0.0000f, 0.0000f, 0.0000f, 0.0000f, 0.0000f, 0.0000f, 0.0000f, 0.0000f,
            0.0000f, 0.0000f, 0.0000f, 0.0004f, 0.0024f, 0.0094f, 0.0270f, 0.0584f, 0.0999f, 0.1427f,
            0.1788f, 0.2046f, 0.2188f, 0.2212f, 0.2117f, 0.1905f, 0.1582f, 0.1172f, 0.0740f, 0.0376f,
            0.0146f, 0.0041f, 0.0008f, 0.0001f, 0.0000f, 0.0000f, 0.0000f, 0.0000f, 0.0000f, 0.0000f,
            0.0000f, 0.0000f, 0.0000f, 0.0000f, 0.0000f, 0.0000f, 0.0000f, 0.0000f, 0.0000f, 0.0000f,
            0.0000f, 0.0000f, 0.0000f, 0.0000f, 0.0000f, 0.0000f, 0.0000f, 0.0000f, 0.0000f, 0.0000f,
            0.0000f, 0.0000f, 0.0000f, 0.0000f, 0.0000f, 0.0000f, 0.0000f, 0.0000f, 0.0000f, 0.0000f,
            0.0000f, 0.0000f, 0.0000f, 0.0000f, 0.0000f, 0.0000f, 0.0000f, 0.0000f, 0.0000f, 0.0000f,
            0.0000f, 0.0000f, 0.0000f, 0.0000f, 0.0000f, 0.0000f, 0.0000f, 0.0000f, 0.0000f, 0.0000f,
            0.0000f, 0.0000f, 0.0000f, 0.0000f, 0.0000f, 0.0000f, 0.0000f, 0.0000f, 0.0000f, 0.0000f,
            0.0000f, 0.0000f, 0.0000f, 0.0000f, 0.0000f, 0.0000f, 0.0000f, 0.0000f, 0.0000f, 0.0000f,
            0.0000f, 0.0000f, 0.0000f, 0.0000f, 0.0000f, 0.0000f, 0.0000f, 0.0000f, 0.0000f, 0.0000f,
            0.0000f, 0.0000f, 0.0000f, 0.0000f, 0.0000f, 0.0000f, 0.0000f, 0.0000f, 0.0000f, 0.0000f,
            0.0000f, 0.0000f, 0.0000f, 0.0000f,
        )
    )

    val CHEER = Path(
        x = null,
        z = floatArrayOf(
            0.0000f, 0.0000f, 0.0000f, 0.0000f, 0.0001f, 0.0011f, 0.0048f, 0.0153f, 0.0364f, 0.0670f,
            0.1005f, 0.1293f, 0.1486f, 0.1567f, 0.1532f, 0.1383f, 0.1129f, 0.0805f, 0.0476f, 0.0222f,
            0.0078f, 0.0020f, 0.0004f, 0.0001f, 0.0003f, 0.0014f, 0.0050f, 0.0127f, 0.0240f, 0.0358f,
            0.0443f, 0.0470f, 0.0431f, 0.0337f, 0.0217f, 0.0110f, 0.0042f, 0.0013f, 0.0012f, 0.0037f,
            0.0095f, 0.0186f, 0.0284f, 0.0355f, 0.0373f, 0.0332f, 0.0246f, 0.0146f, 0.0067f, 0.0022f,
            0.0005f, 0.0001f, 0.0000f, 0.0000f, 0.0000f, 0.0000f, 0.0000f, 0.0000f, 0.0000f, 0.0000f,
            0.0000f, 0.0000f, 0.0000f, 0.0000f, 0.0000f, 0.0000f, 0.0000f, 0.0000f, 0.0000f, 0.0000f,
        )
    )

    val FLIP = Path(
        x = null,
        z = floatArrayOf(
            0.0000f, 0.0000f, 0.0000f, 0.0000f, 0.0000f, 0.0000f, 0.0000f, 0.0000f, 0.0000f, 0.0000f,
            0.0000f, 0.0000f, 0.0000f, 0.0001f, 0.0007f, 0.0044f, 0.0173f, 0.0467f, 0.0931f, 0.1476f,
            0.2001f, 0.2454f, 0.2822f, 0.3106f, 0.3309f, 0.3433f, 0.3480f, 0.3449f, 0.3340f, 0.3153f,
            0.2885f, 0.2534f, 0.2098f, 0.1585f, 0.1036f, 0.0545f, 0.0214f, 0.0058f, 0.0010f, 0.0001f,
            0.0000f, -0.0000f, -0.0000f, -0.0000f, -0.0000f, -0.0000f, -0.0000f, -0.0000f, -0.0000f, -0.0000f,
            -0.0000f, -0.0000f, -0.0000f,
        )
    )

    val CARTWHEEL = Path(
        x = floatArrayOf(
            -0.0000f, -0.0000f, -0.0000f, -0.0003f, -0.0014f, -0.0047f, -0.0113f, -0.0221f, -0.0374f, -0.0569f,
            -0.0810f, -0.1102f, -0.1439f, -0.1804f, -0.2171f, -0.2513f, -0.2812f, -0.3058f, -0.3251f, -0.3399f,
            -0.3523f, -0.3654f, -0.3819f, -0.4038f, -0.4323f, -0.4671f, -0.5067f, -0.5479f, -0.5872f, -0.6215f,
            -0.6494f, -0.6707f, -0.6869f, -0.6968f, -0.6996f, -0.7000f, -0.7000f,
        ),
        z = null
    )

    val HANDSTAND = Path(
        x = floatArrayOf(
            -0.0000f, -0.0000f, -0.0000f, -0.0003f, -0.0014f, -0.0047f, -0.0113f, -0.0221f, -0.0375f, -0.0573f,
            -0.0820f, -0.1121f, -0.1469f, -0.1839f, -0.2200f, -0.2528f, -0.2810f, -0.3040f, -0.3217f, -0.3341f,
            -0.3419f, -0.3462f, -0.3483f, -0.3493f, -0.3497f, -0.3499f, -0.3500f, -0.3500f, -0.3500f, -0.3500f,
            -0.3500f, -0.3500f, -0.3500f, -0.3500f, -0.3500f, -0.3500f, -0.3500f, -0.3500f, -0.3500f, -0.3500f,
            -0.3500f, -0.3500f, -0.3500f, -0.3500f, -0.3500f, -0.3500f, -0.3500f, -0.3500f, -0.3500f, -0.3500f,
            -0.3500f, -0.3500f, -0.3500f, -0.3500f, -0.3500f, -0.3500f, -0.3500f, -0.3500f, -0.3500f, -0.3500f,
            -0.3500f, -0.3500f, -0.3500f, -0.3500f, -0.3500f, -0.3500f, -0.3501f, -0.3503f, -0.3508f, -0.3518f,
            -0.3535f, -0.3561f, -0.3603f, -0.3672f, -0.3784f, -0.3952f, -0.4183f, -0.4477f, -0.4829f, -0.5224f,
            -0.5634f, -0.6017f, -0.6339f, -0.6587f, -0.6765f, -0.6883f, -0.6952f, -0.6987f, -0.6998f, -0.7000f,
            -0.7000f, -0.7000f,
        ),
        z = null
    )
}
