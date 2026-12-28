"""Blue monkey, stage B3: food, tricks and sleep, plus every B2 clip at 60 steps a second.
Rules: nothing ever stands still, every move winds up, overshoots and settles, planted hands and feet stay where they are, faces close or squeeze before they change.
Each clip is played in screen coordinates first; what the app's window does (PATHS3) is a softened copy of that travel and is taken out of the clip.
  make() -> clip name -> dict(times, frames, loop[, path])"""
import math
import numpy as np
import b1_monkey as M, b1_moves as V, b2_clips as K
from b1_monkey import A, unit, smooth
from b1_moves import key, rad, Rx, Ry, Rz, PI
FPS = 60; IX = M.IX; REST = V.REST; SG = V.SG; STAND = .3215
CRUMBS = 6
for n in ('bite_0', 'bite_1', 'bite_2', *[f'crumb_{i}' for i in range(CRUMBS)]): K.FX[n] = A(0, 0, 0)

# ---------------------------------------------------------------- body: shoulders can lift and arms can stretch a little (short arms, big head)
_shoulder, _limb = V.shoulder, V.limb
def shoulder(p, i):
    R, s = _shoulder(p, i); return (R, s + R @ A(-SG[i] * .10 * p['shrug'][i], 0, p['shrug'][i])) if 'shrug' in p else (R, s)
V.shoulder = shoulder
def solve(p):
    if 'shrug' not in p: return _solve(p)
    grow = {}
    def limb(R, H, a, b, c, target, l1, l2, u0, p0, pole):
        k = float(np.clip(np.linalg.norm(target - H[IX[a]]) / ((l1 + l2) * .985), 1, p['reach'][0 if a[:3] == 'arm' else 1])); grow[a] = grow[b] = k; return _limb(R, H, a, b, c, target, l1 * k, l2 * k, u0, p0, pole)
    V.limb = limb
    try: R, H, S, miss = _solve(p)
    finally: V.limb = _limb
    for b, k in grow.items(): S[IX[b]] = k
    return R, H, S, miss
_solve = V.solve; V.solve = solve
def B(pos, hip=(0, 0, 0), chest=(0, 0, 0), head=(0, 0, 0)): p = V.base(pos, hip, chest, head); p['shrug'] = np.zeros(2); p['reach'] = np.array([1.30, 1.06]); p['curl'][:] = .2; return p
mix = V.mix
def feet(p, x=0., side=.085, turn=13, y=0., **k):
    for i in (0, 1): V.stand_foot(p, i, x, SG[i] * turn, side, **k); p['foot'][i][1] += y
def hand(p, i, at, d, pal, pole, w=1.):
    """hand on a fixed spot of the screen (w = how firmly)"""
    p['hand'][i] = p['hand'][i] * (1 - w) + np.asarray(at, float) * w; p['hdir'][i] = p['hdir'][i] * (1 - w) + unit(A(*d)) * w; p['hpal'][i] = p['hpal'][i] * (1 - w) + unit(A(*pal)) * w; p['epole'][i] = p['epole'][i] * (1 - w) + unit(A(*pole)) * w
def squash(p, s): p['sq'][:] = (1 + .6 * s, 1 - s)
osc = lambda t, hz, ph=0.: math.sin(2 * PI * (hz * t) + ph)
def ring(t, t0, hz=3.2, decay=5.5): u = t - t0; return math.exp(-u * decay) * math.sin(2 * PI * hz * u) if u > 0 else 0.      # settling after a hit

# ---------------------------------------------------------------- faces that move from one to the next
def look(eye='O', open=1., mouth='S', mo=1., brow=0., wide=1.): return dict(eye=eye, open=open, mouth=mouth, mo=mo, brow=brow, wide=wide)
def track(t, rows, blinks=()):
    """rows: (time, look). Eyes squeeze shut before the next kind opens; mouths shrink before the next kind grows; numbers glide."""
    i = max(k for k, r in enumerate(rows) if t >= r[0] or k == 0); t0, b = rows[i]; a = rows[i - 1][1] if i else b; u = max(0, t - t0); g = float(smooth(0, .16, u)); f = {k: a[k] * (1 - g) + b[k] * g for k in ('open', 'mo', 'brow', 'wide')}; pop = 1 + .22 * math.exp(-u * 16) * math.sin(u * 30)
    o = f['open']
    for q in blinks:
        if abs(t - q) < .2: o = min(o, 1 - .93 * math.exp(-((t - q) / .055) ** 4))
    f['eye'], f['mouth'] = b['eye'], b['mouth']; f['open'] = o; f['ek'] = f['mk'] = 1.
    if a['eye'] != b['eye']: f['ek'] = max(.08, 1 - u / .055) if u < .055 else min(1, .08 + (u - .055) / .075) * (pop if u > .13 else 1); f['eye'] = a['eye'] if u < .055 else b['eye']; f['open'] = (a if u < .055 else b)['open']
    if a['mouth'] != b['mouth']: f['mk'] = max(.15, 1 - u / .05) if u < .05 else min(1, .15 + (u - .05) / .08) * (pop if u > .13 else 1); f['mouth'] = a['mouth'] if u < .05 else b['mouth']; f['mo'] = (a if u < .05 else b)['mo']
    return f
_face = V.apply_face
def apply_face(R, H, S, f, t):
    if 'ek' not in f: return _face(R, H, S, f, t)
    g = dict(f, eye='H' if f['eye'] == 'Z' else f['eye']); _face(R, H, S, g, t); Rh = R[IX['head']]
    for s, d in (('L', 1), ('R', -1)):
        if g['eye'] in 'OH': S[IX[f"eye{g['eye']}_{s}"]] = np.broadcast_to(S[IX[f"eye{g['eye']}_{s}"]], 3) * A(1 + .12 * (1 - f['ek']), 1, max(.04, f['ek']))
        if f['eye'] == 'Z':      # sleeping lids: the happy curve turned upside down, a little lower
            n = M.front(M.HC, M.HR, d * M.EYE[0], M.EYE[1], 0.)[1]; q = np.array([[0, -n[2], n[1]], [n[2], 0, -n[0]], [-n[1], n[0], 0]]); R[IX[f'eyeH_{s}']] = Rh @ (np.eye(3) + 2 * q @ q); H[IX[f'eyeH_{s}']] = H[IX[f'eyeH_{s}']] + Rh @ A(0, 0, -.016)
    m = 'mouth' + f['mouth']; S[IX[m]] = np.broadcast_to(S[IX[m]], 3) * A(.55 + .45 * f['mk'], 1, max(.05, f['mk']))
V.apply_face = apply_face
O, Hy, Zz = look(), look('H', mouth='O', mo=.85, brow=.8), look('Z', brow=.3)

# ---------------------------------------------------------------- playing a clip
CURL3 = dict(K.CURL, party=[-58, 10, 26, 32, 32, 28, 20, 12, 6], air=[24, 10, 8, 10, 10, 10, 8, 6, 6], lie=[-66, 4, 8, 14, 20, 26, 30, 32, 32])
def tail(rows, w, up=6., side=10., lag=.55):
    """rows: (time, stance); wag speed w in turns per second"""
    def goal(t, i):
        k = 0.; a = b = rows[0][1]
        for (t0, n0), (t1, n1) in zip(rows, rows[1:]):
            if t >= t1: a = b = n1
            elif t >= t1 - .30: a, b, k = n0, n1, float(smooth(t1 - .30, t1, t)); break
        c = CURL3[a][i] * (1 - k) + CURL3[b][i] * k; q = 2 * PI * w * t - lag * i; return c + up * math.sin(q), side * math.sin(q * 1 + .8)
    return goal
def soft(v, sec):
    """the same curve with rounded corners; start and end stay exact"""
    from scipy.ndimage import gaussian_filter1d
    v = np.asarray(v, float); g = gaussian_filter1d(v, sec * FPS, mode='nearest'); n = len(v); u = np.arange(n) / FPS; T = u[-1]; e = smooth(0, .16, u) * smooth(0, .16, T - u); return g * e + v * (1 - e)
def once(T, posefn, facefn, tailfn, travel=None, fx=None, pivot=None, corner=.05, warm=.5):
    """one-time move. travel(t) -> (x, z) of the window before its corners are rounded"""
    old = V.tail_goal; V.tail_goal = tailfn; F = V.Follow(); n = round(T * FPS); fr = []
    for k in range(-round(warm * FPS), n + 1):
        t = k / FPS; q = K.frame(posefn(max(t, 0)), facefn(max(t, 0)), t, F, 1 / FPS)
        if k >= 0: q['t'] = t; q['piv'] = pivot(q['p'], t) if pivot else q['p']['pos'] * A(1, 1, 0); q['fx'] = fx(t, q) if fx else {}; fr.append(q)
    V.tail_goal = old; out = dict(times=[q['t'] for q in fr], loop=False)
    if travel:
        P = np.array([travel(k / FPS) for k in range(n + 1)], float); P = np.stack([soft(P[:, 0], corner), soft(P[:, 1], corner)], 1); out['path'] = P; fr = [dict(K.shift(q, -A(x, 0, z)), fx={b: (np.asarray(a) - A(x, 0, z), r, s) for b, (a, r, s) in q['fx'].items()}) for q, (x, z) in zip(fr, P)]
    out['frames'] = fr; return out
def ground(q, x=None, k=1.):      # the shadow stays on the floor and shrinks when the body is in the air
    x = q['p']['pos'][0] if x is None else x; return {'shadow': (A(x, -.02, .004), np.eye(3), k)}
def puff(u, x=0., k=1.): return {n: (p + A(x, 0, 0), r, s * k) for n, (p, r, s) in K.dust(u).items()} if 0 <= u < 1 else {}

# ---------------------------------------------------------------- waiting for something nice
def curious():
    T = 4.8
    def pose(t):
        w = 2 * PI * t / T; b = math.sin(4 * w); s = math.sin(w); p = B((.014 * s, 0, STAND + .004 * b), (5 * s, 0, 3 * s), (-3 * s, -4 - 1.5 * b, -4 * s)); p['head'][:] = (6 * s, -13 - 2 * math.sin(4 * w - .8) - 2 * math.sin(2 * w), -8 * math.sin(w - .5)); feet(p)
        for i in (0, 1): V.swingarm(p, i, 4 + 3 * math.sin(4 * w - .6) + 5 * s * SG[i], 20 + 2 * b, 26)
        squash(p, -.006 * b); return p
    return K.loop(T, FPS, pose, lambda t: dict(track(t, [(-1, look(brow=.7, wide=1.03))], (1.3, 3.6))), tail([(0, 'stand')], 5 / T, 7, 15), fx=lambda t, q: ground(q))
def clasp(p, t, up=0.):      # both hands together in front of the chest
    for i in (0, 1): V.arm(p, i, (-.070 + .004 * osc(t, 2), -.150, -.075 + up), (-.35, -.25, .9), (-1, 0, .1), (.8, .35, -.7))
    p['curl'][:] = .35
def hope():
    T = 2.4
    def pose(t):
        w = 2 * PI * t / T; b = abs(math.sin(2 * w)); s = math.sin(w); p = B((.020 * s, 0, STAND - .012 + .024 * b), (6 * s, 3, 4 * s), (-4 * s, -5 - 2 * b, -5 * s)); p['head'][:] = (4 * math.sin(w - .4), -14 - 4 * abs(math.sin(2 * w - .5)), 9 * math.sin(w - .6)); feet(p, side=.080); clasp(p, t, .008 * b); squash(p, .03 * (.5 - b)); return p
    return K.loop(T, FPS, pose, lambda t: track(t, [(-1, look(mouth='O', mo=.52 + .10 * osc(t, 2 / T), brow=1.2, wide=1.08))], (.75, 1.95)), tail([(0, 'party')], 4 / T, 8, 20), fx=lambda t, q: ground(q))

# ---------------------------------------------------------------- eating: look, jump, catch, three bites, mmm
CATCH, UP0, UP1, LEAP = 1.06, .88, 1.30, .235
BITES = (2.02, 2.72, 3.42); GULP = 4.06; EAT = 4.75
def leap(t): s = np.clip((t - UP0) / (UP1 - UP0), 0, 1); return 4 * LEAP * s * (1 - s)
def food_at(t, p):
    """place and turn of the food while the monkey has it"""
    R, H, _, _ = solve(p); m = (H[IX['hand_L']] + H[IX['hand_R']]) / 2 + (R[IX['hand_L']] @ (V.unit(M.ARMD) * .040) + R[IX['hand_R']] @ (V.unit(M.ARMD * A(-1, 1, 1)) * .040)) / 2; return m
def eat_pose(t):
    z = key(t, [(0, STAND), (.14, .328), (.30, .312), (.46, .330), (.60, .300), (.74, .212), (.80, .214), (UP0, .350), (UP1, .345), (1.39, .258), (1.57, .332), (1.72, .318), (1.90, STAND), (EAT, STAND)]) + leap(t)
    bite = sum(math.exp(-((t - b) / .10) ** 2) for b in BITES); chew = max(smooth(b + .10, b + .20, t) * (1 - smooth(b + .50, b + .60, t)) for b in BITES[:2]); mm = float(smooth(3.50, 3.75, t)) * (1 - float(smooth(4.45, 4.75, t))); c = osc(t, 4.4) * chew; hold = float(smooth(1.60, 1.90, t)) * (1 - mm)
    sway = math.sin(2 * PI * (t - 3.55) / 1.05) * mm; gulp = math.exp(-((t - GULP) / .075) ** 2)
    p = B((.006 * osc(t, .6) * hold + .024 * sway, 0, z + .005 * c - .010 * bite + .006 * osc(t, .9) * hold), (4 * osc(t, .35) * hold + 5 * sway, key(t, [(0, 2), (.3, -2), (.60, 5), (.76, 30), (UP0, -2), (1.1, -9), (UP1, 0), (1.40, 12), (1.58, -3), (1.8, 2), (EAT, 1)]), 4 * sway), (-3 * osc(t, .35, .5) * hold, key(t, [(0, -5), (.60, -4), (.76, 10), (UP0, -10), (1.1, -11), (1.40, 5), (1.6, -5), (1.9, 0), (EAT, -2)]) + 3 * bite, 4 * sway))
    p['head'][:] = (0, key(t, [(0, -14), (.18, -26), (.50, -30), (.66, -24), (.78, -34), (1.0, -30), (1.16, -8), (1.34, 0), (1.46, 7), (1.62, 2), (1.80, 10), (3.42, 8), (3.62, -8), (4.0, -4), (4.12, 9), (4.35, -2), (EAT, -2)]) + 9 * bite + 5 * osc(t, 4.4, -.7) * chew, 0); p['head'] += A(-9 * osc(t, 1.0) * float(smooth(0, .15, t) * (1 - smooth(.6, .75, t))) + 5 * osc(t, 2.2) * chew, 0, 6 * math.sin(2 * PI * t / .9) * float(1 - smooth(.55, .7, t)) + 7 * osc(t, .8) * chew + 11 * math.sin(2 * PI * (t - 3.65) / 1.05) * mm)
    feet(p, side=.082); air = float(smooth(UP0, UP0 + .05, t) * (1 - smooth(UP1 - .06, UP1 + .01, t)))
    for i in (0, 1): f = B(p['pos'], p['hip']); V.leg(f, i, (.045, -.02 + .045 * SG[i], -.215), (.15, -.75, -.55), (0, -.5, -.9), (.3, -1, .1)); [p.__setitem__(k, p[k] * 1.) for k in ('foot', 'toe', 'sole', 'kpole')]; [p[k].__setitem__(i, p[k][i] * (1 - air) + f[k][i] * air) for k in ('foot', 'toe', 'sole', 'kpole')]
    # arms: clasped -> swung back -> up for the catch -> food held in front of the chest -> to the mouth -> hands on the cheeks
    a = B(p['pos'], p['hip'], p['chest'], p['head']); clasp(a, t); back = B(p['pos'], p['hip'], p['chest']); [V.swingarm(back, i, key(t, [(.5, 10), (.72, -62), (UP0, 20)]), 24, 20) for i in (0, 1)]
    up = B(p['pos'], p['hip'], p['chest']); up['shrug'][:] = .070; [V.arm(up, i, (-.020, -.120, .245 + .02 * osc(t, 6)), (-.20, -.30, .95), (-.6, -.5, -.3), (.95, .1, -.1)) for i in (0, 1)]
    h = B(p['pos'], p['hip'], p['chest']); lift = float(bite); h['shrug'][:] = .035 * lift + .008; [V.arm(h, i, (-.062, -.196 - .012 * lift, -.040 + .070 * lift + .004 * osc(t, 1.1)), (-.25, -.75, .62), (-1, -.05, .15), (.85, .25, -.6)) for i in (0, 1)]
    ck = B(p['pos'], p['hip'], p['chest']); ck['shrug'][:] = .040; [V.arm(ck, i, (.062, -.155 + .006 * sway * SG[i], .055 + .012 * sway * SG[i]), (-.30, .10, .95), (-1, .45, 0), (.9, -.1, -.5)) for i in (0, 1)]
    end = B(p['pos'], p['hip'], p['chest']); [V.swingarm(end, i, 6, 24, 30) for i in (0, 1)]
    fr_ = B(p['pos'], p['hip'], p['chest']); fr_['shrug'][:] = .045; [V.arm(fr_, i, (-.055, -.285, .120), (-.25, -.55, .80), (-1, -.1, 0), (.95, 0, -.4)) for i in (0, 1)]
    q = a
    for nxt, t0, t1 in ((back, .54, .74), (up, .77, .98), (fr_, 1.10, 1.27), (h, 1.25, 1.56), (ck, 3.46, 3.72), (end, 4.42, 4.72)): q = mix(q, nxt, float(smooth(t0, t1, t)))
    for k in ('hand', 'hdir', 'hpal', 'epole', 'shrug'): p[k] = q[k]
    p['curl'][:] = key(t, [(0, .35), (.7, .1), (.95, -.25), (1.05, -.2), (CATCH + .03, .55), (3.40, .55), (3.62, .10), (EAT, .2)])
    squash(p, key(t, [(0, 0), (.14, -.02), (.30, .02), (.46, -.02), (.62, .02), (.76, .10), (UP0 + .02, -.085), (1.10, -.02), (UP1, -.05), (1.375, .115), (1.54, -.045), (1.68, .025), (1.85, 0), (EAT, 0)]) + .030 * bite + .014 * c + .06 * gulp - .045 * math.exp(-((t - GULP - .16) / .07) ** 2)); return p
def eat():
    def face(t):
        chew = [r for b in BITES[:2] for r in ((b - .15, look(mouth='O', mo=1.02, brow=1.0, wide=1.05)), (b + .06, look('H', mouth='S', brow=.6)))]
        f = track(t, [(-1, look(mouth='O', mo=.52, brow=1.2, wide=1.08)), (.10, look(mouth='O', mo=.80, brow=1.6, wide=1.10)), (1.10, look('H', mouth='O', mo=1.05, brow=1.0)), (1.50, look(mouth='S', brow=1.2, wide=1.06)), *chew, (2.42, look(mouth='S', brow=.9)), (BITES[2] - .15, look(mouth='O', mo=1.12, brow=1.2, wide=1.05)), (BITES[2] + .06, look('H', mouth='S', brow=.8)), (GULP + .12, look('H', mouth='O', mo=.92, brow=1.0))], (.42, 1.72))
        f.update(chew_mouth(t)); return f
    def chew_mouth(t):
        on = [b for b in BITES if b + .14 < t < b + (.58 if b != BITES[2] else .50)]; return dict(mouth='O', mo=.20 + .16 * (1 + osc(t, 4.4)), mk=1.) if on else {}
    def fx(t, q):
        p = q['p']; out = ground(q, 0., 1 - .45 * leap(t) / LEAP)
        if CATCH - .02 <= t < BITES[2] + .03:
            m = (q['H'][IX['hand_L']] + q['H'][IX['hand_R']]) / 2 + (q['R'][IX['hand_L']] @ (M.ARMD * .046) + q['R'][IX['hand_R']] @ (M.ARMD * A(-1, 1, 1) * .046)) / 2; b = sum(math.exp(-((t - x) / .10) ** 2) for x in BITES); rise = float(smooth(1.14, 1.50, t)); mouth = q['H'][IX['mouthO']]; eaten = sum(t >= x for x in BITES); topz = (.118, .040, -.036)[min(eaten, 2)] if t < BITES[2] else -.036
            m = m + A(0, -.022 - .050 * math.exp(-((t - 1.27) / .13) ** 2), .018 * rise); tilt = Ry(rad(-10 * rise + 14 * (1 - rise) + 5 * osc(t, 1.1))) @ Rx(rad(-14 * rise + 22 * b)); goal = mouth + A(0, -.030, 0) - tilt @ A(0, 0, topz * .62); m = m * (1 - .80 * min(b, 1)) + goal * .80 * min(b, 1); pop = 1 + .22 * math.exp(-max(0, t - CATCH) * 11) * math.sin(max(0, t - CATCH) * 34)
            for k in range(3):
                if t < BITES[k] + .015: out[f'bite_{k}'] = (m, tilt, pop)
        for b in BITES:
            u = (t - b) / .55
            if 0 < u < 1:
                c = q['H'][IX['mouthO']] + A(0, -.05, -.02)
                for j in range(CRUMBS): s = (j - 2.5) / 2.5; out[f'crumb_{j}'] = (c + A(.16 * s * u, -.05 * u, (.07 + .03 * (j % 3)) * u - .42 * u * u), Ry(j + 5 * u), (1 - u) ** .5 * (.7 + .15 * (j % 3)))
        out.update(puff((t - UP1) / .6, 0., .7)); return out
    return once(EAT, eat_pose, face, tail([(0, 'party'), (.9, 'air'), (1.4, 'party'), (3.8, 'party')], 2.2, 8, 18), travel=lambda t: (0, leap(t) + 0), fx=fx, pivot=lambda p, t: p['pos'] * A(1, 1, 0) + A(0, 0, leap(t)))
def love():
    T = 2.6
    def pose(t):
        g = float(smooth(.10, .40, t) * (1 - smooth(T - .45, T - .05, t))); s = math.sin(2 * PI * (t - .2) / 1.1) * g; p = B((.026 * s, 0, STAND + .012 * abs(math.sin(2 * PI * (t - .2) / 1.1)) * g - .035 * math.exp(-((t - .16) / .07) ** 2)), (6 * s, 1, 5 * s), (-3 * s, -4 * g, 4 * s)); p['head'][:] = (0, -4 * g, 12 * math.sin(2 * PI * (t - .32) / 1.1) * g); feet(p)
        a, b = B(p['pos'], p['hip'], p['chest']), B(p['pos'], p['hip'], p['chest']); b['shrug'][:] = .040
        for i in (0, 1): V.swingarm(a, i, 5, 20, 22); V.arm(b, i, (.062, -.155, .055 + .012 * s * SG[i]), (-.30, .10, .95), (-1, .45, 0), (.9, -.1, -.5))
        q = mix(a, b, g); [p.__setitem__(k, q[k]) for k in ('hand', 'hdir', 'hpal', 'epole', 'shrug')]; squash(p, .08 * math.exp(-((t - .15) / .07) ** 2) - .05 * ring(t, .2)); return p
    return once(T, pose, lambda t: track(t, [(-1, O), (.12, look('H', mouth='S', brow=.8)), (.55, Hy), (T - .35, O)]), tail([(0, 'stand'), (.4, 'party'), (T, 'stand')], 2.2, 8, 20), fx=lambda t, q: ground(q))

# ---------------------------------------------------------------- dance: four beats, weight from foot to foot
BEAT = .46
def dance():
    T = 4 * BEAT
    def pose(t):
        w = PI * t / BEAT; s = math.sin(w) + .12 * math.sin(3 * w); l = math.sin(w - .42); b = math.cos(2 * w); p = B((.058 * s, 0, STAND - .012 - .020 * b + .006 * math.cos(4 * w)), (9 * l, 3 + 3 * b, 8 * s), (-12 * l, -5 - 3 * b, -15 * s)); p['head'][:] = (7 * math.sin(w - .7), -3 + 5 * math.cos(2 * w - .6), -11 * math.sin(w - .75)); feet(p)
        for i in (0, 1):
            k = max(0., -SG[i] * s) ** 1.4; f = p['foot'][i]; f += A(SG[i] * .115 * k, -.035 * k, .100 * k); p['toe'][i] = unit(p['toe'][i] * (1 - .55 * k) + A(SG[i] * .75, -.25, .60) * k); p['sole'][i] = unit(p['sole'][i] * (1 - .6 * k) + A(SG[i] * .3, -.8, -.45) * k); p['kpole'][i] = p['kpole'][i] + A(SG[i] * .8, 0, .2) * k
            u = .5 + .5 * SG[i] * math.sin(w - .22); lo, hi = B(p['pos'], p['hip'], p['chest']), B(p['pos'], p['hip'], p['chest']); V.arm(lo, i, (.215, -.045, -.075), (.95, -.15, .10 + .3 * math.sin(2 * w)), (0, -.5, -.8), (.1, .7, -.7)); V.arm(hi, i, (.150, -.060, .150), (.25 + .25 * math.sin(2 * w + 1), -.1, .95), (0, -1, .1), (.85, .2, -.5)); hi['shrug'][i] = .03; q = mix(lo, hi, float(smooth(.1, .9, u))); [p[k].__setitem__(i, q[k][i]) for k in ('hand', 'hdir', 'hpal', 'epole', 'shrug')]
        p['curl'][:] = -.1; squash(p, .035 * b); return p
    return K.loop(T, FPS, pose, lambda t: track(t, [(-1, look('H', mouth='O', mo=.86 + .20 * math.cos(2 * PI * t / BEAT), brow=.8))]), tail([(0, 'party')], .5 / BEAT, 8, 26), fx=lambda t, q: ground(q))

# ---------------------------------------------------------------- backflip toward the middle of the screen (written for the right half)
F0, F1, FH, FT = .56, 1.18, .46, 1.72
def flip_rise(t): s = np.clip((t - F0) / (F1 - F0), 0, 1); return 4 * FH * s * (1 - s)
def flip():
    def pose(t):
        k = np.clip((t - F0) / (F1 - F0), 0, 1); a = 2 * PI * key(k, [(0, 0), (.12, .035), (.32, .27), (.70, .80), (.90, .965), (1, 1)]); yaw = key(t, [(0, 0), (.20, -48), (.40, -60), (F1 - .10, -58), (F1 + .20, -14), (F1 + .40, 0)])
        z = key(t, [(0, STAND), (.12, .328), (.40, .212), (.44, .214), (F0, .350), (F1, .345), (F1 + .095, .245), (F1 + .27, .334), (F1 + .41, .316), (FT, STAND)]) + flip_rise(t); air = float(smooth(F0, F0 + .07, t) * (1 - smooth(F1 - .09, F1, t))); tuck = float(smooth(.08, .38, k) * (1 - smooth(.60, .92, k)))
        p = B((0, 0, z), (yaw, key(t, [(0, 1), (.38, 30), (.43, 28), (F0 + .02, -6), (.68, -12), (.86, 18), (F1, 3), (F1 + .10, 12), (F1 + .28, -4), (FT, 0)]), 0), (0, key(t, [(0, 0), (.38, 11), (F0 + .02, -14), (.68, -12), (.86, 20), (F1, 0), (F1 + .1, 5), (FT, -2)]), 0), (-yaw * .42, key(t, [(0, 0), (.38, -16), (F0, -22), (.72, -24), (.90, 12), (F1, -10), (F1 + .13, 6), (F1 + .30, -6), (FT, 0)]), 0)); p['spin'][0] = a; c = Ry(a) @ A(0, 0, .15); p['pos'] += A(0, 0, .15) - c
        feet(p); f = B(p['pos'], p['hip'], p['chest']); f['spin'][0] = a
        for i in (0, 1):
            V.leg(f, i, (.028, -.05 - .10 * tuck, -.232 + .115 * tuck), (.10, -.80, -.45 + .5 * tuck), (0, -.3 - .3 * tuck, -.95), (.30, -1, .35)); [p[n].__setitem__(i, p[n][i] * (1 - air) + f[n][i] * air) for n in ('foot', 'toe', 'sole', 'kpole')]
            sw, hg = B(p['pos'], p['hip'], p['chest']), B(p['pos'], p['hip'], p['chest']); sw['spin'][0] = hg['spin'][0] = a; V.swingarm(sw, i, key(t, [(0, 8), (.34, -70), (.38, -70), (F0 + .06, 125), (F1 - .02, 62), (F1 + .16, -16), (F1 + .36, 14), (FT, 6)]), key(t, [(0, 20), (.4, 26), (F0, 14), (F1, 48), (FT, 20)]), 18); V.arm(hg, i, (.004, -.190, -.140), (-.25, -.55, -.75), (-.8, .5, -.2), (.95, .2, .1)); q = mix(sw, hg, tuck); [p[n].__setitem__(i, q[n][i]) for n in ('hand', 'hdir', 'hpal', 'epole', 'shrug')]
        squash(p, key(t, [(0, 0), (.38, .08), (.44, .07), (F0 + .03, -.09), (.80, .02), (F1 - .03, -.05), (F1 + .075, .125), (F1 + .24, -.045), (F1 + .40, .02), (FT, 0)])); p['curl'][:] = .1; return p
    return once(FT, pose, lambda t: track(t, [(-1, Hy), (.20, look(open=.86, mouth='S', brow=-.2)), (F0 - .02, look(mouth='O', mo=.95, brow=1.4, wide=1.08)), (F1 + .10, Hy)]), tail([(0, 'party'), (F0 + .1, 'air'), (F1 + .1, 'party')], 1.6, 6, 10), travel=lambda t: (0, flip_rise(t) - .105 * math.sin(PI * float(np.clip((t - F0) / (F1 - F0), 0, 1)))), corner=.045, fx=lambda t, q: {**ground(q, 0., 1 - .6 * flip_rise(t) / FH), **puff((t - F1) / .65)}, pivot=lambda p, t: A(0, 0, flip_rise(t)) if t < F0 or t > F1 - .02 else p['pos'])

# ---------------------------------------------------------------- cartwheel and handstand, both travel to the left by STEP
STEP = .70
def wheel(T, turns, sway=lambda t: 0., legs=lambda t, i: (0., 0.), hold=0.):
    """turns: rows (time, degrees). Feet and hands are planted one after the other"""
    th = lambda t: key(t, turns); half = [t for t, d in turns if d == 180]
    when = lambda d: next(k / 240 for k in range(int(T * 240) + 1) if th(k / 240) >= d - 1e-6)
    x1 = {0: (0.085, -.60), 1: (-.085, -.785)}      # feet at the start and at the end (left foot, right foot)
    hx = {1: -.165, 0: -.535}; on = {1: (when(62), when(222)), 0: (when(112), when(276))}; off = {0: (when(24), when(296)), 1: (when(66), when(338))}
    def pose(t):
        d = th(t) + sway(t); a = -rad(d); e = (1 - math.cos(a)) / 2; g = float(smooth(0, 360, d)); z = STAND + .350 * e ** 1.3 + .012 * math.sin(2 * a) + key(t, [(0, 0), (.12, -.045), (.26, .01), (T - .20, .0), (T - .08, -.040), (T, 0)]); x = -STEP * (g * .75 + d / 360 * .25)
        p = B((x, 0, z), (0, 2 * math.sin(a), 0), (0, 3 + 5 * e, 0), (0, -2 + 6 * e, 0)); p['spin'][0] = a; s = float(smooth(20, 70, d) * (1 - smooth(295, 345, d)))
        for i in (0, 1):
            lf, sp = legs(t, i); f = B(p['pos'], p['hip'], p['chest']); f['spin'][0] = a; V.leg(f, i, (.105 + sp - .030 * e, -.02 + lf, -.205), (.55 + sp * 3, -.35 + lf * 2, -.65), (.1, -.65, -.7), (.5, -1, .1)); g0 = B((0, 0, 0)); V.stand_foot(g0, i, 0, SG[i] * 16, 0.); t0, t1 = off[i]; home = A(x1[i][0] if t < (t0 + t1) / 2 else x1[i][1], 0, .045); w = float(smooth(t0, t0 + .10, t) * (1 - smooth(t1 - .10, t1, t)))
            for n in ('foot', 'toe', 'sole', 'kpole'): h = home if n == 'foot' else g0[n][i]; p[n][i] = h * (1 - w) + f[n][i] * w
            r = B(p['pos'], p['hip'], p['chest']); r['spin'][0] = a; u = float(smooth(0, .20, t) * (1 - smooth(T - .25, T, t))); V.arm(r, i, (.120 * u + .10 * (1 - u), -.05, -.20 + .41 * u), (.40, -.10, -.9 + 1.8 * u), (0, -1, 0), (.8, .5, -.4)); t0, t1 = on[i]; w = float(smooth(t0 - (.17 if i == 0 else .28), t0, t) * (1 - smooth(t1, t1 + (.28 if i == 0 else .17), t))); [p[n].__setitem__(i, r[n][i]) for n in ('hand', 'hdir', 'hpal', 'epole')]; hand(p, i, (hx[i], -.150, .045), ((.55 if i == 1 else -.55), -.80, -.12), (0, 0, -1), (0, -.3, 1), w); p['hand'][i][1] += (-.72 if (i == 1) == (t < (t0 + t1) / 2) else .80) * w * (1 - w); p['shrug'][i] = .035 * u + .060 * w; p['reach'][0] = 1.30 + .17 * float(smooth(60, 120, d) * (1 - smooth(240, 300, d)))
        p['curl'][:] = -.15; squash(p, .05 * math.exp(-((t - .12) / .06) ** 2) + .09 * math.exp(-((t - T + .09) / .06) ** 2) - .03 * s); return p
    return pose, th
def cartwheel():
    T = 1.18; pose, th = wheel(T, [(0, 0), (.16, 0), (.32, 22), (.52, 100), (.66, 180), (.80, 260), (.98, 340), (1.10, 360), (T, 360)])
    return once(T, pose, lambda t: track(t, [(-1, Hy)]), tail([(0, 'party')], 1.4, 5, 8), travel=lambda t: (-STEP * (float(smooth(0, 360, th(t))) * .75 + th(t) / 360 * .25) - .13 * math.sin(rad(th(t))), 0.), corner=.05, fx=lambda t, q: {**ground(q, None), **puff((t - T + .12) / .5, -STEP, .5)}, pivot=lambda p, t: A(p['pos'][0], 0, 0))
def handstand():
    a, b = .70, 2.25; T = 3.02; on = lambda t: float(smooth(a - .05, a + .2, t) * (1 - smooth(b - .25, b, t))); w = lambda t: 2 * PI * (t - a)
    pose, th = wheel(T, [(0, 0), (.16, 0), (.32, 22), (.52, 100), (a, 176), (a + .12, 180), (b, 180), (b + .16, 200), (b + .32, 270), (b + .50, 345), (b + .62, 360), (T, 360)], sway=lambda t: on(t) * (4.5 * math.sin(w(t) * 1.15) + 2 * math.sin(w(t) * 2.6 + 1)) + 9 * ring(t, a, 1.9, 4.5) * on(t),
                     legs=lambda t, i: (.105 * math.sin(w(t) * 1.25 + PI * i) * on(t), (.020 + .055 * math.cos(w(t) * 2.5)) * on(t)))
    return once(T, pose, lambda t: track(t, [(-1, Hy), (a + .10, look(open=1, mouth='O', mo=.55, brow=1.2, wide=1.05)), (a + .55, Hy)], ()), tail([(0, 'party')], 1.3, 9, 14), travel=lambda t: (-STEP * (float(smooth(0, 360, th(t))) * .75 + th(t) / 360 * .25) - .13 * math.sin(rad(th(t))), 0.), corner=.05, fx=lambda t, q: {**ground(q, None), **puff((t - T + .12) / .5, -STEP, .5)}, pivot=lambda p, t: A(p['pos'][0], 0, 0))

# ---------------------------------------------------------------- hooray
def cheer():
    T = 2.3; U0, U1, H = .26, .62, .17; hop = lambda t: sum(4 * h * s * (1 - s) for t0, t1, h in ((U0, U1, H), (.90, 1.16, .055), (1.34, 1.58, .045)) for s in [np.clip((t - t0) / (t1 - t0), 0, 1)])
    def pose(t):
        z = key(t, [(0, STAND), (.16, .220), (.20, .220), (U0, .348), (U1, .340), (.70, .255), (.84, .312), (.90, .336), (1.16, .334), (1.24, .285), (1.34, .334), (1.58, .334), (1.67, .295), (1.85, .325), (T, STAND)]) + hop(t); g = float(smooth(.18, .32, t) * (1 - smooth(1.80, 2.2, t))); w = 2 * PI * (t - .3) / .52; p = B((0, 0, z), (4 * math.sin(w / 2) * g, key(t, [(0, 0), (.18, 24), (U0, -5), (.5, -6), (.72, 9), (.9, -2), (T, 0)]), 0), (0, key(t, [(0, 0), (.18, 10), (.3, -13), (.7, 2), (1, -7), (T, -2)]), 4 * math.sin(w / 2) * g), (0, key(t, [(0, 0), (.18, 10), (.32, -20), (.70, 6), (.95, -11), (1.7, -8), (T, 0)]) + 3 * math.sin(w) * g, 7 * math.sin(w / 2 - .5) * g)); feet(p); up = float(np.clip(hop(t) / .03, 0, 1))
        for i in (0, 1):
            f = B(p['pos'], p['hip']); V.leg(f, i, (.060, -.05, -.205), (.30, -.7, -.5), (0, -.5, -.9), (.5, -1, .1)); k = up * min(1, hop(t) / .06); [p[n].__setitem__(i, p[n][i] * (1 - k) + f[n][i] * k) for n in ('toe', 'sole', 'kpole')]; p['foot'][i] = p['foot'][i] + A(0, 0, hop(t)) * (1 - k) + (f['foot'][i] - p['foot'][i]) * k if up > 0 else p['foot'][i]
            lo, hi = B(p['pos'], p['hip'], p['chest']), B(p['pos'], p['hip'], p['chest']); V.swingarm(lo, i, key(t, [(0, 8), (.17, -58), (.30, 40), (1.7, 8), (T, 5)]), 22, 24); q_ = rad(24 + 20 * math.sin(w + (.6 if i else 0))); hi['shrug'][i] = .055; V.arm(hi, i, (.070 + .20 * math.sin(q_) * .6, -.075, .215), (math.sin(q_), -.1, math.cos(q_)), (0, -1, .05), (.9, .2, -.4)); q = mix(lo, hi, g); [p[n].__setitem__(i, q[n][i]) for n in ('hand', 'hdir', 'hpal', 'epole', 'shrug')]
        squash(p, key(t, [(0, 0), (.17, .10), (U0 + .03, -.09), (U1, -.04), (.70, .11), (.84, -.035), (.95, 0), (1.21, .07), (1.32, -.03), (1.64, .06), (1.78, -.02), (T, 0)])); p['curl'][:] = -.25 * g + .2 * (1 - g); return p
    return once(T, pose, lambda t: track(t, [(-1, Hy), (.24, look('H', mouth='O', mo=1.10 + .10 * osc(t, 3.8), brow=1.2)), (1.95, look('H', mouth='S', brow=.6)), (2.1, O)]), tail([(0, 'party'), (T, 'stand')], 2.0, 8, 20), travel=lambda t: (0, hop(t)), fx=lambda t, q: {**ground(q, 0., 1 - .4 * hop(t) / H), **puff((t - U1) / .6, 0., .7)}, pivot=lambda p, t: A(0, 0, hop(t)))

# ---------------------------------------------------------------- bedtime (right half of the screen: the head goes to the left)
SITY, SITZ = .135, .150; LX, LZ = .13, .185; BED, SIT0, SIT1, LIE0, LIE1 = 6.2, 3.05, 3.75, 4.10, 5.35
def yawn_pose(t):
    y = float(smooth(.45, 1.05, t) * (1 - smooth(1.80, 2.30, t))); d = float(smooth(.05, .40, t)); br = osc(t, .45); rub = float(smooth(2.25, 2.50, t) * (1 - smooth(2.88, 3.12, t))); nod = math.exp(-((t - 2.45) / .16) ** 2)
    p = B((.012 * math.sin(2 * PI * t / 2.6), 0, STAND + .010 * y - .010 * d - .010 * float(smooth(1.8, 2.3, t))), (3 * br, 1 - 4 * y, 3 * math.sin(2 * PI * t / 2.6)), (-4 * y, 3 * d - 13 * y + 5 * float(smooth(1.9, 2.4, t)), 6 * y - 2 * math.sin(2 * PI * t / 2.6 - .5))); p['head'][:] = (-5 * y, 8 * d - 24 * y + 8 * nod + 5 * float(smooth(1.9, 2.4, t)), 7 * y - 8 * rub + 4 * math.sin(2 * PI * t / 2.6 - .9)); feet(p); shake = .006 * osc(t, 7) * float(smooth(1.05, 1.25, t) * (1 - smooth(1.6, 1.8, t)))
    lo, hi, rb = (B(p['pos'], p['hip'], p['chest']) for _ in range(3)); hi['shrug'][:] = (.060, .030); rb['shrug'][:] = (0, .045)
    for i in (0, 1): V.swingarm(lo, i, 3 + 3 * br, 17, 18); V.swingarm(rb, i, 3 + 3 * br, 17, 18)
    V.arm(hi, 0, (.105 + shake, -.02, .215 + shake), (.45, .05, .9), (0, -1, .1), (.8, .3, -.5)); V.arm(hi, 1, (-.055, -.205, .070), (-.75, -.10, .65), (-.3, .95, 0), (.9, -.2, -.5)); c = 2 * PI * 2.3 * t; V.arm(rb, 1, (-.022 + .010 * math.cos(c), -.262, .118 + .012 * math.sin(c)), (-.30, -.12, .95), (0, .95, .1), (.9, -.2, -.4))
    q = mix(mix(lo, hi, y), rb, rub); [p.__setitem__(n, q[n]) for n in ('hand', 'hdir', 'hpal', 'epole', 'shrug')]; p['curl'][:] = (.15 - .45 * y, .15 + .5 * rub); squash(p, -.035 * y + .03 * float(smooth(1.8, 2.1, t)) * (1 - float(smooth(2.1, 2.5, t))) + .012 * osc(t, .45, -.6)); return p
def sit_pose(t, w=0.):
    p = B((0, SITY, SITZ), (0, 2, 3 * math.sin(w)), (0, 9 + 2 * math.sin(w), 3 * math.sin(w - .5)), (0, 12 + 4 * math.sin(w - .8), 5 * math.sin(w - .9))); br = 0.
    for i in (0, 1): d = SG[i]; p['foot'][i] = A(d * .092, SITY - .205, .080); p['toe'][i] = unit(A(d * .25, -.32, .95)); p['sole'][i] = A(0, -1, -.25); p['kpole'][i] = A(d * .55, -.1, .9); hand(p, i, (d * .205, SITY - .02, .045), (d * .75, -.6, -.15), (0, 0, -1), (d * .8, .6, .35))
    return p
def lie_pose(t, b=0.):
    """on its right side, chest to the viewer, cheek on the hand; b = breath -1..1"""
    p = B((LX, SITY * .75, LZ), (-6, 4, 0), (-6, 9 - 2.0 * b, -7), (8, 7 + 1.5 * b, 42)); p['spin'][0] = -rad(71 - .6 * b)
    for i, o in ((0, (.030, -.165, -.150)), (1, (-.030, -.120, -.185))): V.leg(p, i, o, (.05, -.85, -.55), (0, .45, -.9), (.25, -1, .25))
    V.arm(p, 0, (-.095, -.185, -.055 + .006 * b), (-.55, -.35, -.75), (-.3, .9, -.2), (.9, -.2, -.1)); V.arm(p, 1, (-.060, -.130, .110), (-.75, -.15, .60), (-.3, .1, .95), (.6, -.8, -.2)); p['shrug'][:] = (0, .03); p['curl'][:] = (.35, .15); p['sq'][:] = (1 - .004 * b, 1 + .010 * b); return p
def bed_pose(t):
    if t <= SIT0: return yawn_pose(t)
    if t < SIT1:
        k = (t - SIT0) / (SIT1 - SIT0); a, b = yawn_pose(t), sit_pose(t); p = mix(a, b, float(smooth(0, 1, k))); e = k * k * (3 - 2 * k); z = STAND + (SITZ - STAND) * e ** 1.3; p['pos'] = A(a['pos'][0] * (1 - e), SITY * float(smooth(0, .8, k)), z); p['hip'][1] += 26 * math.sin(PI * k); p['chest'][1] += 6 * math.sin(PI * k); p['head'][1] -= 14 * math.sin(PI * k); w = float(smooth(.45, 1, k))
        for i in (0, 1): p['foot'][i] = a['foot'][i] * (1 - w) + b['foot'][i] * w; p['toe'][i] = a['toe'][i] * (1 - w) + b['toe'][i] * w
        squash(p, .10 * float(smooth(.82, 1.0, k))); return p
    u = t - SIT1; w = 2 * PI * u / 1.5 * float(smooth(0, .3, u)); a = sit_pose(t, w * (1 - float(smooth(LIE0, LIE0 + .3, t)))); squash(a, .10 * math.exp(-u * 9) * math.cos(u * 20))
    if t < LIE0: return a
    k = (t - LIE0) / (LIE1 - LIE0); e = key(k, [(0, 0), (.12, -.012), (.45, .42), (.80, .96), (.92, 1.012), (1, 1)]); b = lie_pose(t, -math.sin(2 * PI * max(0, t - LIE1) / 4.4) if t > LIE1 else 0.); p = mix(a, b, np.clip(e, -.05, 1.05))
    prop = float(smooth(.05, .28, k) * (1 - smooth(.55, .82, k))); hand(p, 1, (-.235, SITY - .06, .038), (-.8, -.45, -.2), (0, 0, -1), (-.6, .7, .5), prop); lg = float(smooth(.30, .95, k)); f = mix(a, b, lg); [p.__setitem__(n, f[n]) for n in ('foot', 'toe', 'sole', 'kpole')]; p['foot'][:, 2] += .035 * math.sin(PI * lg); hd = mix(a, b, float(smooth(.25, 1, k))); p['head'] = hd['head'] + A(0, 0, 10 * math.sin(PI * np.clip(k, 0, 1))); p['pos'][2] += .012 * math.sin(PI * np.clip(k, 0, 1)); return p
def bedtime():
    f = lambda t: track(t, [(-1, O), (.10, look(open=.74, brow=1.2)), (.62, look('Z', mouth='O', mo=1.28 + .04 * osc(t, 7), brow=1.4)), (1.90, look('Z', mouth='O', mo=.45, brow=.6)), (2.12, look('Z', brow=.8)), (4.30, Zz)])
    return once(BED, bed_pose, f, tail([(0, 'stand'), (3.4, 'sit'), (4.9, 'lie')], .45, 4, 6), fx=lambda t, q: ground(q, None, 1 + .55 * float(smooth(LIE0, LIE1, t))))
def asleep():
    T = 4.4
    def face(t): return track(t % T, [(-1, look('Z', mouth='S', brow=.3))])
    def pose(t): b = -math.sin(2 * PI * t / T) ; p = lie_pose(t, b); p['foot'][0] += A(.012, 0, .008) * math.exp(-(((t % T) - 2.6) / .10) ** 2); return p
    return K.loop(T, FPS, pose, face, tail([(0, 'lie')], 1 / T, 5, 5), fx=lambda t, q: ground(q, None, 1.55))
def wake():
    T = 3.35; UP = 1.85
    def pose(t):
        k = t / 1.05
        if t < 1.05:
            e = key(k, [(0, 0), (.18, .02), (.60, .62), (.88, 1.02), (1, 1)]); a, b = lie_pose(t, 0), sit_pose(t); p = mix(a, b, e); prop = float(smooth(.08, .25, k) * (1 - smooth(.75, .98, k))); hand(p, 1, (-.235, SITY - .06, .038), (-.8, -.45, -.2), (0, 0, -1), (-.6, .7, .5), prop); p['head'][2] -= 9 * math.sin(PI * k); return p
        if t < UP:
            u = t - 1.05; p = sit_pose(t, 0); st = float(smooth(0, .30, u) * (1 - smooth(.50, .78, u))); h = B(p['pos'], p['hip'], p['chest']); h['shrug'][:] = .055; [V.arm(h, i, (.095, -.03, .215 + .005 * osc(t, 7)), (.45, 0, .9), (0, -1, .1), (.8, .3, -.4)) for i in (0, 1)]; q = mix(p, h, st); [p.__setitem__(n, q[n]) for n in ('hand', 'hdir', 'hpal', 'epole', 'shrug')]; p['chest'][1] -= 17 * st; p['head'][1] -= 24 * st; squash(p, -.045 * st); return p
        k = np.clip((t - UP) / .70, 0, 1); p = mix(sit_pose(t), yawn_pose(0), float(smooth(.05, .85, k))); p['pos'][2] = key(k, [(0, SITZ), (.14, SITZ - .012), (.60, .345), (.80, .318), (1, STAND)]); p['pos'][1] = SITY * (1 - float(smooth(.05, .55, k))); p['hip'][1] += 24 * math.sin(PI * min(1, k * 1.25)); s = key(t, [(UP, 0), (UP + .10, .05), (UP + .42, -.07), (UP + .60, .04), (UP + .8, -.01), (T, 0)]); squash(p, s); sh = float(smooth(UP + .75, UP + .85, t) * (1 - smooth(T - .32, T - .10, t))); p['head'][0] += 15 * math.sin(2 * PI * 4.6 * (t - UP)) * sh; return p
    return once(T, pose, lambda t: track(t, [(-1, Zz), (.42, look(open=.74, brow=1.2)), (.95, look('Z', mouth='O', mo=1.05, brow=1.2)), (1.62, look(open=.96, brow=1.6, wide=1.04)), (2.35, look(open=1., brow=.4)), (2.60, look(mouth='S', brow=.8, wide=1.04))], (2.05, 2.62, 2.80)), tail([(0, 'lie'), (.9, 'sit'), (2.5, 'stand')], .8, 5, 9), fx=lambda t, q: ground(q, None, 1.55 - .55 * float(smooth(0, 1, t))))

# ---------------------------------------------------------------- everything together
def flip_path(c): return dict(c, path=c['path'] * [-1, 1]) if 'path' in c else c
def make(only=None):
    new = dict(Curious=curious, Hope=hope, Eat=eat, Love=love, Dance=dance, Cheer=cheer); side = dict(Flip=flip, Cartwheel=cartwheel, Handstand=handstand, Bedtime=bedtime, Asleep=asleep, Wake=wake); out = {}
    if not only:
        loop = K.loop; K.loop = lambda T, fps, *a, **k: loop(T, FPS, *a, **k)
        try: out = K.make()
        finally: K.loop = loop
        out.pop('Sleep')
        for n, c in out.items():      # the fall sits a little higher in the window, so that no toe is cut off
            if n[:4] == 'Fall': T = c['times'][-1]; c['frames'] = [dict(K.shift(q, A(0, 0, .055 * math.sin(PI * q['t'] / T))), fx=q['fx'], t=q['t']) for q in c['frames']]
    for n, f in new.items():
        if not only or n in only: out[n] = f()
    for n, f in side.items():
        if not only or n in only: c = f(); out[n + '_R'] = c; out[n + '_L'] = flip_path(K.mirror(c))
    return out
MARKS = dict(catch=CATCH, bites=BITES, gulp=GULP, step=STEP)
if __name__ == '__main__':
    import sys
    for n, c in make(sys.argv[1:] or ['Curious', 'Hope', 'Eat', 'Love', 'Dance', 'Cheer', 'Flip', 'Cartwheel', 'Handstand', 'Bedtime', 'Asleep', 'Wake']).items():
        if n.endswith('_L'): continue
        H = np.array([q['H'] for q in c['frames']]); m = np.array([q['miss'] for q in c['frames']]).max(0); j = np.abs(np.diff(H, 2, axis=0)).max(2); q = np.argsort(-j.max(1))[:4]; still = np.linalg.norm(np.diff(H[:, [IX['head'], IX['hand_L'], IX['hand_R'], IX['hips']]], axis=0), axis=2).max(1); print(f"{n:12s} {c['times'][-1]:.2f} s  out of reach hand {m[:2].max():.3f} foot {m[2:].max():.3f}  slowest moment {still.min() * 60:.3f}/s  sharpest", [(round(c['times'][i + 1], 2), M.NAMES[j[i].argmax()], round(float(j[i].max()), 3)) for i in q])
