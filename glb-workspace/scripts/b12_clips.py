"""Blue monkey, stage B12: more faces, and answers to the phone (milestone 9 of the app).
  Listen        something was plugged into the ears: looks up, pats both ears, grins
  Wobble        loop: the floor shakes, it rows with its arms and keeps its balance
  Hold_On_R/L   loop: the same at the wall, it clings on with wide eyes
  Dizzy         after a strong shake: staggers, falls on its bottom, shakes it off, laughs; ends like Sit
  Face_Grin, Face_Silly, Face_Pout, Face_Whistle      new faces; Face_Sad, Face_Angry and Face_Eat get better mouths
The mouths of older clips are exchanged by REMOUTH after the clips are made, so the scripts of the older stages stay as they are.
  make() -> every B11 clip plus the new ones"""
import math
import numpy as np
import b12_model as P12                  # first: adds the bones of mouths and cheeks
import b11_clips as N11
import b6_clips as N6, b4_clips as N4, b2_clips as K, b3_clips as N
import b1_monkey as M, b1_moves as V
from b1_monkey import A, unit, smooth
from b1_moves import key, rad, Rx, Ry, Rz, PI
from b3_clips import B, mix, feet, squash, osc, ring, look, tail, once, ground, STAND, SITY, SITZ, O
from b4_clips import take, win, like, at_head, stand, relaxed, sitting, ARMS
from b8_clips import faced, loop
from b10_clips import bump
IX, REST, SG = M.IX, V.REST, V.SG; _b11 = N6.make; K.FACE_BONES += list(P12.PUFF)
MIN = 1e-4; ALL_MOUTHS = ('mouthS', 'mouthO') + P12.NEW

# ---- a face may now also say mouth = 'G' | 'F' | 'P' | 'W' | 'T', puff = (left, right) 0..1 and lips = (sideways, up) in metres
_face = V.apply_face
def apply_face(R, H, S, f, t):
    _face(R, H, S, f, t); m = 'mouth' + f['mouth']; Rh = R[IX['head']]; ph = H[IX['head']]
    for n in ALL_MOUTHS:
        if n != m: S[IX[n]] = MIN
    if f.get('lips'): H[IX[m]] = H[IX[m]] + Rh @ A(f['lips'][0], 0, f['lips'][1])
    if m[5:] in 'GFPWT': S[IX[m]] = np.broadcast_to(S[IX[m]], 3) * A(1, 1, f.get('mo', 1.))
    for n, k in zip(P12.PUFF, f.get('puff', (0., 0.))): b = IX[n]; R[b] = Rh; H[b] = ph + Rh @ (REST[b] - REST[IX['head']]); S[b] = max(MIN, k)
V.apply_face = apply_face

# ---------------------------------------------------------------- other mouths for finished clips
def chew(t): return dict(size=(.62 + .16 * osc(t, 4.4), .55 + .45 * osc(t, 4.4, 1.2)), at=(.0085 * osc(t, 2.2), .0045 * osc(t, 4.4)), puff=(.62 + .38 * osc(t, 2.2), .62 - .38 * osc(t, 2.2)))
def remouth(c, rows):
    """rows: (from, to, mouth, how): in this time this mouth is shown instead of the one of the clip; how(t) may give size, at and puff"""
    T = c['times'][-1]
    for q in c['frames']:
        t = q['t']
        for a, b, m, how in rows:
            # a mouth that is there at the end of the clip does not go away before it
            g0 = 1. if a <= 0 else float(np.clip((t - a + .05) / .05, 0, 1)); g1 = 1. if b >= T else float(np.clip((b + .05 - t) / .05, 0, 1)); g = min(g0, g1)
            if g <= 0: continue
            R, H, S = q['R'], q['H'], q['S']; Rh, ph = R[IX['head']], H[IX['head']]; sq = np.broadcast_to(S[IX['head']], 3); inside = (a <= 0 or t >= a) and (b >= T or t <= b); h = how(t) if how else {}
            if inside:
                u = 9. if a <= 0 else t - a; v = 9. if b >= T else b - t; k = min(1., .25 + min(u, v) / .07) * (1 + .18 * math.exp(-u * 15) * math.sin(u * 30)); x = IX['mouth' + m]
                for n in ALL_MOUTHS: S[IX[n]] = MIN
                R[x] = Rh; dx, dz = h.get('at', (0., 0.)); H[x] = ph + Rh @ ((REST[x] - REST[IX['head']]) * sq + A(dx, 0, dz)); sx, sz = h.get('size', (1., 1.)); S[x] = A(sx * (.5 + .5 * k), 1, sz * k) * sq
            else:
                for n in ALL_MOUTHS:
                    if np.max(S[IX[n]]) > .01: S[IX[n]] = np.broadcast_to(S[IX[n]], 3) * A(1, 1, max(.2, 1 - g))
            for n, k in zip(P12.PUFF, h.get('puff', (0., 0.))): S[IX[n]] = np.maximum(S[IX[n]], max(MIN, k * g))
    return c
tremble = lambda t: dict(at=(.0016 * osc(t, 7.5), 0.), size=(1., 1 + .10 * osc(t, 3.1)))
blowing = lambda t: dict(size=(1 + .07 * osc(t, 6), 1 + .07 * osc(t, 6, 1)), puff=(.75 + .10 * osc(t, 5), .75 + .10 * osc(t, 5)))
whistle = lambda t: dict(size=(1 + .10 * osc(t, 3), 1 + .14 * osc(t, 3)))
huffy = lambda t: dict(puff=(.70, .70))
lick = lambda t: dict(size=(1 + .03 * osc(t, 2.6), 1 + .08 * osc(t, 2.6)))
bites = [(b + .07, b + .60, 'S', chew) for b in N.BITES[:2]] + [(N.BITES[2] + .07, N.GULP + .02, 'S', chew)]
REMOUTH = dict(
    Eat=bites,
    Battery_Low=[(1.96, 5.22, 'F', tremble)],
    Sulk_In=[(.16, 9, 'P', lambda t: dict(puff=(.70 * win(t, .5, .9, 90, 91),) * 2))], Sulk=[(0, 99, 'P', huffy)], Sulk_Out=[(0, .98, 'P', lambda t: dict(puff=(.70 * (1 - float(smooth(.1, .8, t))),) * 2))],
    Balloon_Blow=[(a, b, 'W', blowing) for a, b in N11.PUFF], Bubble_Blow=[(x, y, 'W', blowing) for x, y in ((1.10, 1.58), (2.10, 2.58), (3.10, 3.58))],
    Cheer=[(.62, 1.94, 'G', None)], Ball_Pick=[(1.04, 1.74, 'G', None)], Header=[(.60, 1.04, 'G', None)], Charge_In=[(1.24, 2.20, 'G', None)],
    Handstand=[(.95, 2.15, 'T', lick)], Peek_Boo=[(1.74, 2.90, 'T', lick)])
for n in ('Handstand', 'Peek_Boo'): r = REMOUTH.pop(n); REMOUTH[n + '_R'] = REMOUTH[n + '_L'] = r

# ---------------------------------------------------------------- answers to the phone
def listen():
    T = 2.65; PAT = (.66, .96, 1.26)
    def pose(t):
        g = win(t, .14, .50, 1.55, 1.92); hit = sum(bump(t, x, .05) for x in PAT); out = g * (1 - hit); nod = sum(bump(t, x, .07) for x in (1.98, 2.24)); up = win(t, .02, .22, .44, .70); s = osc(t, 1.65) * win(t, .6, .75, 1.4, 1.6)
        p = stand(t); p['pos'] += A(.006 * s, 0, .010 * up - .006 * hit - .006 * nod); p['hip'][2] += 2 * s; p['chest'][1] += -5 * up - 2 * g + 2 * hit; p['head'][:] = (0, -17 * up - 7 * g + 4 * hit + 9 * nod, 7 * s); h = like(p); h['shrug'][:] = .045 + .010 * hit; h['reach'][:] = 1.45; p['reach'][:] = 1.45
        for i in (0, 1): at_head(h, i, (.252 + .050 * (1 - hit), -.095, .165), (-.10, -.12, .98), (-1, .15, 0), (.95, .1, -.35))
        take(p, h, w=g)
        for i in (0, 1): p['hand'][i] += A(SG[i] * .060, -.05, 0) * math.sin(PI * g)
        p['curl'][:] = .2 - .2 * g; squash(p, -.020 * up + .018 * hit + .012 * nod); return p
    f = faced([(-1, O), (.05, look(mouth='O', mo=.55, brow=1.5, wide=1.09)), (.56, look('H', mouth='S', brow=.9)), (1.50, look(mouth='S', brow=1.1, wide=1.06)), (2.52, O)], (1.80,), blush=lambda t: .5 * win(t, .6, .9, 2.0, 2.5)); return once(T, pose, f, tail([(0, 'stand'), (.6, 'party'), (T, 'stand')], 1.7, 8, 16), fx=lambda t, q: ground(q, 0.))
REMOUTH['Listen'] = [(1.52, 2.50, 'G', None)]

def wobble():
    T = 1.2
    def pose(t):
        w = 2 * PI * t / T; s, c = math.sin(w), math.cos(w); d = math.sin(2 * w + .5); p = B((.034 * s, .012 * d, .300 + .008 * math.cos(2 * w)), (4 * c, 5 + 4 * d, -8 * s), (-4 * c, 2 - 7 * d, 13 * math.sin(w + .35))); p['head'][:] = (5 * c, -4 + 5 * d, -15 * math.sin(w + .15)); feet(p, side=.104)
        for i in (0, 1):
            k = max(0., SG[i] * math.sin(w + .2)); p['foot'][i] += A(0, 0, .032 * k); a = w * 2 + PI * i; V.arm(p, i, (.150, -.040 + .045 * math.cos(a), .010 - SG[i] * .085 * math.sin(w + .3) + .030 * math.sin(a)), (.92, -.15, .10 - SG[i] * .5 * s), (0, -.3, -1), (.5, .5, -.7))
        p['curl'][:] = -.15; squash(p, .018 * math.cos(2 * w)); return p
    return loop(T, pose, lambda t: dict(look(mouth='O', mo=.60 + .14 * osc(t, 2 / T), brow=1.5, wide=1.10)), tail([(0, 'air')], 2 / T, 12, 20), fx=lambda t, q: ground(q, 0.))

def hold_on():
    T = .8
    def pose(t):
        w = 2 * PI * t / T; p = V.P_climb(0, K.C0); d = A(-K.CX, 0, K.HIPZ - V.climb_z(K.C0)); p['pos'] += d; p['foot'] += d; p['hand'] += d; s = math.sin(w); q = math.sin(3 * w); p['pos'] += A(-.004 + .010 * s, 0, -.030 + .005 * q); p['chest'][1] += 7 + 2 * q; p['hip'][0] -= 6; p['hip'][2] += 3 * s; p['chest'][2] += 3 * s; p['head'][:] = (-34 + 4 * s, 7 + 2 * q, 7 * math.sin(w - .6)); squash(p, .015 + .006 * q); return p
    return K.loop(T, 60, pose, lambda t: look(mouth='F', mo=1 + .12 * osc(t, 4 / T), brow=1.7, wide=1.10), K.tail('hang', 10, 14, lambda t: 2 * PI * 2 * t / T), pivot=lambda p: A(K.EDGE, 0, p['pos'][2]))

def dizzy():
    T = 5.30; S0, S1, SH = 1.34, 1.92, 3.42      # starts to fall, sits, shakes its head
    def stars(t, q):
        g = min(1, (t - .15) / .25, (SH + .30 - t) / .15); c = q['H'][IX['head']] + q['R'][IX['head']] @ A(0, 0, .43)
        return {f'star_{j}': (c + A(.27 * math.cos(a) * g, .25 * math.sin(a) * g, .02 * math.sin(2 * a)), Rz(t * 3 + j) @ Ry(.3 * math.sin(t * 5 + j)), g) for j in range(K.STARS) for a in [t * 4.4 + j * PI / 3]} if g > .01 else {}
    def pose(t):
        a = 2 * PI * .78 * t; g = float(smooth(0, .18, t)) * (1 - float(smooth(S1 + 1.0, SH + .1, t))); x, y = math.sin(a), math.cos(a); k = float(np.clip((t - S0) / (S1 - S0), 0, 1)); lift = [max(0., math.sin(2 * a + PI * i)) for i in (0, 1)]
        u = stand(t); u['pos'] += A(.050 * x, .012 * y, -.014) * g; u['hip'][:] += A(8 * y, 5 * y, 9 * x) * g; u['chest'][:] += A(-8 * y, -4 * y, 8 * math.sin(a - .5)) * g; u['head'][:] += A(0, -2 + 11 * math.cos(a - .9), 15 * math.sin(a - .9)) * g
        for i in (0, 1): u['foot'][i] += A(.030 * x, 0, .034 * lift[i]) * g; V.swingarm(u, i, 8 + 14 * y * g, 30 + 16 * g + 10 * x * SG[i] * g, 20)
        sh = win(t, SH, SH + .08, SH + .42, SH + .55); la = win(t, SH + .62, SH + .82, T - .62, T - .25); w = math.sin(2 * PI * 4.3 * t) * la; s = sitting(t); s['head'] += A(0, 3 + 8 * math.cos(a - .9), 13 * math.sin(a - .9)) * g + A(26 * math.sin(2 * PI * 4.6 * (t - SH)) * sh, 4 * sh, 0) + A(0, -11 * la + 4 * w, 5 * osc(t, .9) * la); s['chest'][:] += A(0, 2 * y, 4 * x) * g + A(0, 3 * la + 2.5 * w, 2 * osc(t, .9) * la); s['pos'][2] += .003 * max(0, w)
        if t <= S0: p = u
        else:
            e = k * k * (3 - 2 * k); p = mix(u, s, float(smooth(0, 1, k))); z = STAND - .010; p['pos'][1] = SITY * float(smooth(0, .8, k)) + .012 * y * g * (1 - k); p['pos'][2] = z + (s['pos'][2] - z) * e ** 1.5; m = math.sin(PI * k); p['hip'][1] += 24 * m; p['chest'][1] += 6 * m; p['head'][1] += -13 * m + 12 * math.exp(-((t - S1 - .07) / .07) ** 2)
            for i in (0, 1): p['hand'][i] += A(SG[i] * .07, 0, .05) * m
        v = t - S1; squash(p, (.15 * math.exp(-v * 8) * math.cos(v * 20) if v > 0 else .15 * float(smooth(.86, 1, k))) + .010 * w); return p
    f = faced([(-1, look('S', mouth='O', mo=.45, brow=.9)), (S1 - .05, look('S', mouth='O', mo=.95, brow=1.2)), (S1 + .35, look('S', mouth='O', mo=.42, brow=.8)), (SH - .02, look('Z', mouth='S', brow=-.3)), (SH + .52, look(mouth='S', brow=1.1, wide=1.05)), (SH + .78, look('H', mouth='O', mo=1.0, brow=1.1)), (T - .50, look('H', mouth='S', brow=.8)), (T - .16, look(brow=.3))], (SH + .62,), blush=lambda t: .7 * win(t, SH + .7, SH + 1.0, T - .5, T - .1))
    return once(T, pose, f, tail([(0, 'stand'), (1.8, 'sit')], .9, 7, 12), fx=lambda t, q: {**ground(q, None, 1 + .15 * float(smooth(S0, S1, t))), **stars(t, q), **{n: v for n, v in N.puff((t - S1 + .03) / .5, 0., .55).items() if int(n[5:]) < 4}})
REMOUTH['Dizzy'] = [(.10, 1.80, 'F', lambda t: dict(at=(.006 * osc(t, 1.3), 0), size=(1 + .10 * osc(t, 1.9), 1 + .25 * osc(t, 1.3)))), (4.36, 4.84, 'T', lick)]

# ---------------------------------------------------------------- faces
def face(T, f, angry=False):
    k = round(T * 30); fr = []
    for i in range(k + 1):
        t = T * i / k; R, H, S, _ = V.solve(K.idle0()); V.apply_face(R, H, S, {**K.OPEN, **f(t)}, t)
        if angry:      # brows pressed down toward the nose, as before
            for s_, g in (('L', 1), ('R', -1)): b = IX[f'brow_{s_}']; h = R[IX['head']]; R[b] = h @ Ry(-g * .55); H[b] = H[b] + h @ A(-g * .010, -.016, -.026)
        fr.append(dict(t=t, R=R, H=H, S=S, p=K.idle0(), piv=A(0, 0, 0), fx={}))
    return dict(times=[q['t'] for q in fr], frames=fr, loop=True, face=True)
def chewing(t): h = chew(t); return dict(eye='H', mouth='S', brow=.5, lips=h['at'], puff=h['puff'])
FACES = dict(
    Face_Grin=lambda: face(1., lambda t: dict(mouth='G', mo=1 + .05 * osc(t, 2), brow=1.1, wide=1.05)), Face_Silly=lambda: face(1., lambda t: dict(eye='H', mouth='T', mo=1 + .10 * osc(t, 2), brow=.9)),
    Face_Pout=lambda: face(1., lambda t: dict(mouth='P', open=.62, brow=-1.5)), Face_Whistle=lambda: face(1., lambda t: dict(mouth='W', mo=1 + .14 * osc(t, 3), open=.80, brow=1.0)),
    Face_Sad=lambda: face(1., lambda t: dict(mouth='F', mo=1 + .10 * osc(t, 3), lips=(.0015 * osc(t, 7), 0.), open=.72, brow=1.7)), Face_Angry=lambda: face(1., lambda t: dict(mouth='P', mo=1.1, open=.60, brow=-1.3, puff=(.85, .85)), True), Face_Eat=lambda: face(10 / 11, lambda t: chewing(t)))

PLAIN = dict(Listen=listen, Wobble=wobble, Dizzy=dizzy); SIDED = dict(Hold_On=hold_on); NEW = [*PLAIN, *(f'{n}_{s}' for n in SIDED for s in 'RL'), 'Face_Grin', 'Face_Silly', 'Face_Pout', 'Face_Whistle']
def make(only=None):
    out = _b11([n for n in only if n not in NEW] or ['-']) if only else _b11()
    for n, f in PLAIN.items():
        if not only or n in only: out[n] = N6.rest(f())
    for n, f in SIDED.items():
        if only and not any(f'{n}_{s}' in only for s in 'RL'): continue
        c = N6.rest(f()); out[n + '_R'] = c; out[n + '_L'] = N6.mirror(c)
    for n, f in FACES.items():
        if not only or n in only: out[n] = f()
    for n, rows in REMOUTH.items():
        if n in out: remouth(out[n], rows)
    return out
N6.make = make
if __name__ == '__main__':
    import sys
    for n, c in make(sys.argv[1:] or ['Listen', 'Wobble', 'Dizzy', 'Hold_On_R']).items():
        H = np.array([q['H'] for q in c['frames']]); m = np.array([q['miss'] for q in c['frames']]).max(0); ix = [i for b, i in IX.items() if b[:3] in ('hip', 'che', 'hea', 'arm', 'leg', 'foo', 'han', 'tai')]; j = np.abs(np.diff(H[:, ix], 2, axis=0)).max(2); q = np.argsort(-j.max(1))[:3]
        print(f"{n:13s} {c['times'][-1]:.2f} s  out of reach hand {m[:2].max():.3f} foot {m[2:].max():.3f}  sharpest", [(round(c['times'][i + 1], 2), M.NAMES[ix[j[i].argmax()]], round(float(j[i].max()), 3)) for i in q])
