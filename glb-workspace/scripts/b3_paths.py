"""Writes MonkeyPaths.kt: how the app's window travels during the moves that leave their place.   b3_paths.py OUT.kt"""
import sys, os, math
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import numpy as np, b1_monkey as M, b2_glb as G, b3_clips as N
C = N.make(['Eat', 'Cheer', 'Flip', 'Cartwheel', 'Handstand']); row = lambda v: ', '.join(f'{x:.4f}f' for x in v)
wrap = lambda s: '\n'.join('            ' + ', '.join(s.split(', ')[i:i + 10]) + ',' for i in range(0, len(s.split(', ')), 10))
q = min(C['Eat']['frames'], key=lambda f: abs(f['t'] - N.CATCH)); p = np.asarray(q['fx']['bite_0'][0]) @ G.C.T * G.SC; cy, h = G.CENTRE[1], G.HALF; eye = np.array([0, cy + .15 * h, h * 2.8 * .92]); fw = np.array([0, cy, 0]) - eye; fw /= np.linalg.norm(fw); rt = np.array([1., 0, 0]); up = np.cross(rt, fw); f = 1 / math.tan(math.radians(22.5)); d = (p - eye) @ fw; cx, cyy = .5 + (p - eye) @ rt / d * f * .92 / 2, .5 - (p - eye) @ up / d * f / 2; s = q['fx']['bite_0'][1]; tilt = math.degrees(math.atan2(s[0, 2], s[2, 2])); size = .27 * q['fx']['bite_0'][2] * h * 2.8 * .92 / d / h
o = f'''package com.example.virtualcompanion.service

/**
 * Travel of the overlay window during single moves, in monkey heights: x to the right, z up, [RATE] values a second.
 * Written by glb-workspace/scripts/b3_paths.py together with the clips of blue-monkey.glb. Do not edit by hand.
 * The x values belong to the "_R" clips; the "_L" clips travel the other way.
 */
object MonkeyPaths {{
    const val RATE = 30f

    /** The food is caught this long after "Eat" starts, at this place of the window and with this tilt in degrees. */
    const val CATCH_SEC = {N.CATCH:.3f}f
    const val CATCH_X = {cx:.4f}f
    const val CATCH_Y = {cyy:.4f}f
    const val CATCH_TILT = {tilt:.1f}f

    /** Height of a whole picture from assets/monkey_food as a share of the window height, when it is as large as the food in the hands. */
    const val CATCH_SIZE = {size:.4f}f

    /** Distance that a cartwheel and a handstand need. */
    const val WHEEL_LENGTH = {N.STEP:.2f}f

    class Path(private val x: FloatArray?, private val z: FloatArray?) {{
        fun x(sec: Float) = at(x, sec)
        fun z(sec: Float) = at(z, sec)

        private fun at(v: FloatArray?, sec: Float): Float {{
            if (v == null) return 0f
            val p = (sec * RATE).coerceIn(0f, (v.size - 1).toFloat())
            val i = p.toInt().coerceAtMost(v.size - 2)
            return v[i] + (v[i + 1] - v[i]) * (p - i)
        }}
    }}
'''
for n in ('Eat', 'Cheer', 'Flip', 'Cartwheel', 'Handstand'):
    c = C.get(n) or C[n + '_R']; P = c['path']; t = np.array(c['times']); u = np.arange(0, t[-1] + 1 / 30 - 1e-6, 1 / 30); X, Z = np.interp(u, t, P[:, 0]), np.interp(u, t, P[:, 1]); v = lambda a: 'null' if np.abs(a).max() < 1e-4 else 'floatArrayOf(\n' + wrap(row(a)) + '\n        )'
    o += f'\n    val {n.upper()} = Path(\n        x = {v(X)},\n        z = {v(Z)}\n    )\n'
open(sys.argv[1], 'w').write(o + '}\n'); print('catch at', round(cx, 3), round(cyy, 3), 'tilt', round(tilt, 1), 'size', round(size, 3))
