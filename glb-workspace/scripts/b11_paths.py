"""Writes MonkeyToyPaths.kt: where the toys are in the window at the moments at which they change hands.   b11_paths.py OUT.kt"""
import sys, os, math
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import numpy as np, b11_clips as N, b11_model as P, b2_glb as G, b1_monkey as M
from b1_monkey import A
cy, h = G.CENTRE[1], G.HALF; eye = np.array([0, cy + .15 * h, h * 2.8 * .92]); fw = np.array([0, cy, 0]) - eye; fw /= np.linalg.norm(fw); rt = np.array([1., 0, 0]); up = np.cross(rt, fw); f = 1 / math.tan(math.radians(22.5))
def see(p): p = np.asarray(p) @ G.C.T * G.SC; d = (p - eye) @ fw; return .5 + (p - eye) @ rt / d * f * .92 / 2, .5 - (p - eye) @ up / d * f / 2, f / d * G.SC / 2      # x, y, and how large 1 is there; shares of the window
C = N.make(['Ball_Pick', 'Ball_Throw_R', 'Header', 'Balloon_Blow', 'Bubble_Blow', 'Kick_R']); at = lambda n, t: min(C[n]['frames'], key=lambda q: abs(q['t'] - t)); rows = []
def put(doc, name, p, r=0.):
    x, y, k = see(p); rows.append(f'    /** {doc} */\n    val {name} = Spot({x:.4f}f, {y:.4f}f, {r * k:.4f}f)\n')
put('The ball in front of its feet when it appears in the clip.', 'PICK', at('Ball_Pick', N.TAKE + .01)['fx']['ball'][0], P.BALL_R); put('The ball when it leaves the hands.', 'THROW', at('Ball_Throw_R', N.THROW)['fx']['ball'][0], P.BALL_R)
put('The ball beside its foot when it kicks.', 'KICK', N.KICK_AT, P.BALL_R); q = at('Balloon_Blow', N.RELEASE); put('The balloon when it lets go.', 'BALLOON', q['fx']['balloon'][0], P.BALLOON_R)
q = at('Header', N.HEAD); put('The crown when something hits it.', 'CROWN', q['H'][M.IX['hair']] + A(0, -.03, .035)); q = at('Bubble_Blow', N.BLOWS[0]); c, R, _ = q['fx']['wand']; put('The ring of the wand.', 'RING', c + R @ P.RING, P.RING_R)
p = C['Header']['path']; t = np.array(C['Header']['times']); u = np.arange(0, t[-1] + 1 / 30 - 1e-6, 1 / 30); Z = np.interp(u, t, p[:, 1]); v = [f'{x:.4f}f' for x in Z]; path = '\n'.join('            ' + ', '.join(v[i:i + 10]) + ',' for i in range(0, len(v), 10))
open(sys.argv[1], 'w').write(f'''package com.example.virtualcompanion.service

/**
 * Where the toys are at the moments at which the monkey takes them, hits them or lets go of them. Written by
 * glb-workspace/scripts/b11_paths.py together with the clips of blue-monkey.glb. Do not edit by hand.
 * The places belong to the "_R" clips; in the "_L" clips left and right are exchanged.
 */
object MonkeyToyPaths {{
    /** Place in the window as shares of its width and height, and radius of the toy as a share of the height. */
    class Spot(val x: Float, val y: Float, val radius: Float)

    /** Seconds after the start of the clip. */
    const val PICK_SEC = {N.TAKE:.2f}f
    const val KICK_SEC = {N.KICK:.2f}f
    const val THROW_SEC = {N.THROW:.2f}f
    const val HEADER_SEC = {N.HEAD:.2f}f
    const val BALLOON_SEC = {N.RELEASE:.2f}f
    val BUBBLES_SEC = floatArrayOf({', '.join(f'{x:.2f}f' for x in N.BLOWS)})

''' + '\n'.join(rows) + f'''
    /** Travel of the window during "Header". */
    val HEADER = MonkeyPaths.Path(
        x = null,
        z = floatArrayOf(
{path}
        )
    )
}}
'''); print(''.join(rows))
