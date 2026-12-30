"""Blue monkey, stage B7: Slip, losing its grip somewhere on the wall. Goes on with Fall of stage B2.
A hand slips off, it dangles from the other one and kicks, grabs twice in vain, sees the viewer, and lets go.
  make() -> every B6 clip plus Slip_R and Slip_L (wall on the right and on the left)"""
import math
import numpy as np
import b6_clips as N6
import b1_monkey as M, b1_moves as V, b2_clips as K
from b1_monkey import A, unit, smooth
from b1_moves import key, rad, PI
_b6 = N6.make
SECONDS = 1.30
OFF, LET, END = .10, .86, SECONDS         # the first hand is off, the second lets go, the clip ends in the first pose of Fall
UP = A(-K.CX, 0, K.HIPZ - V.climb_z(K.C0))

def moved(p, d):
    p['pos'] = p['pos'] + d; p['foot'] = p['foot'] + d; p['hand'] = p['hand'] + d; return p
def holding(): return moved(V.P_climb(0, K.C0), UP)
def falling(): return moved(V.P_flail(V.FALL), -A(K.CX, 0, K.ZB))
def dangling(t):
    """hangs from hand 0, the body swings away from the wall like a bell"""
    p = holding(); u = max(0, t - OFF); w = math.exp(-1.1 * u) * math.sin(2 * PI * 1.25 * u); hold = p['hand'][0].copy(); g = smooth(.30, .40, t) - smooth(.44, .52, t) + smooth(.58, .66, t) - smooth(.70, .78, t)      # two grabs in vain
    p['pos'] = p['pos'] + A(-.030 - .035 * w, 0, -.050 + .008 * math.sin(2 * PI * 2.5 * u)); tip = -5 - 9 * w
    p['hip'][:] = (key(t, [(0, 60), (.35, 40), (LET, 26)]), 2, tip); p['chest'][:] = (-6, -8, tip * .5); p['head'][:] = (key(t, [(0, -34), (.30, -4), (.62, -8), (LET, -20)]), key(t, [(0, 0), (.28, 14), (.60, -8), (LET, -2)]), -tip * .6)
    p['hand'][0] = hold + A(0, 0, -.030 * smooth(.62, LET, t)); p['curl'][0] = .5
    a = rad(-20 + 14 * math.sin(2 * PI * 3.1 * u)); V.arm(p, 1, A(.200 + .02 * math.sin(a), -.09, -.03 + .05 * math.sin(a)) * (1 - g) + A(.095, -.115, .215) * g, A(.8, -.2, .25) * (1 - g) + A(.35, -.1, .95) * g, (0, -1, .1), (.8, .3, -.7)); p['curl'][1] = -.3
    for i in (0, 1):
        q = 2 * PI * 2.6 * u + PI * i; V.leg(p, i, (.050 + .015 * math.cos(q), -.075 + .085 * math.sin(q), -.205 + .035 * math.cos(q)), (.22, -.80, .25 + .3 * math.sin(q)), (0, -.5, -.85), (.32, -1, .3))
    p['sq'][:] = (.975, 1.035); return p
def pose(t):
    p = V.mix(holding(), dangling(t), float(smooth(0, .20, t)))
    e = dangling(LET) if t > LET else None
    if e is None: return p
    u = (t - LET) / (END - LET); f = falling(); q = V.mix(e, f, float(smooth(0, .75, u)))
    # one short moment in the air with whirling arms before it drops
    k = math.sin(PI * min(1, u)); q['pos'] = q['pos'] + A(-.010 * k, 0, .022 * k)
    for i in (0, 1):
        a = 2 * PI * (2.6 * u + .5 * i); V.arm(q, i, (.175 + .025 * math.cos(a), -.07 + .05 * math.sin(a), .075 + .085 * math.sin(a)), (.5 + .3 * math.cos(a), -.1, .8), (0, -1, 0), (.7, .5, -.6))
    return V.mix(V.mix(e, q, float(smooth(0, .22, u))), f, float(smooth(.72, 1, u)))
def face(t):
    if t < .07: return dict(K.OPEN)
    return dict(K.OPEN, mouth='O', mo=key(t, [(.07, .35), (.20, 1.0), (.50, .55), (.70, .6), (LET, .85), (END, 1.0)]), brow=1.5, wide=key(t, [(.07, 1.), (.18, 1.10), (END, 1.09)]), open=K.blink(t, .52))
def tail(t, i):
    s = float(smooth(.05, .5, t)); hang = A(*K.tail('hang', 6, 5, lambda t: 9 * t, .6)(t, i), 0); air = A(*K.tail('air', 12, 9, lambda t: 11 * t)(t, i), 0); return tuple((hang * (1 - s) + air * s)[:2])
def slip():
    F = V.Follow(); old = V.tail_goal; V.tail_goal = tail
    out = []; n = round(END * 60)
    for k in range(-24, n + 1):
        t = k / 60; u = max(0., t); q = K.frame(pose(u), face(u), t, F, 1 / 60)
        if k >= 0: q['t'] = t; q['piv'] = q['p']['pos'] + A(0, 0, .2); q['fx'] = {}; out.append(q)
    V.tail_goal = old; return dict(times=[q['t'] for q in out], frames=out, loop=False)

NEW = ['Slip_R', 'Slip_L']
def make(only=None):
    out = _b6([n for n in only if n not in NEW] or ['-']) if only else _b6()
    if not only or set(only) & set(NEW): c = N6.rest(slip()); out['Slip_R'] = c; out['Slip_L'] = N6.mirror(c)
    return out
N6.make = make
if __name__ == '__main__':
    c = slip(); H = np.array([q['H'] for q in c['frames']]); m = np.array([q['miss'] for q in c['frames']]).max(0); ix = [i for n, i in M.IX.items() if n[:3] in ('hip', 'che', 'hea', 'arm', 'leg', 'foo', 'han')]; j = np.abs(np.diff(H[:, ix], 2, axis=0)).max(2); q = np.argsort(-j.max(1))[:5]
    print('out of reach', m.round(3), 'sharpest', [(round((i + 1) / 60, 2), M.NAMES[ix[j[i].argmax()]], round(float(j[i].max()), 3)) for i in q])
    f = K.fall()['frames'][0]['H']; b = K.climb_loop()['frames'][0]['H']; print('gap to Fall %.3f, to Climb_Up %.3f' % (np.abs(H[-1][ix] - f[ix]).max(), np.abs(H[0][ix] - b[ix]).max()))
