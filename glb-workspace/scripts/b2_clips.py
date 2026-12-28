"""Blue monkey, stage B2: the B1 performance cut into clips for the app.
Every clip is seen from the front (the app does not turn the monkey), so the monkey can look at the viewer while it walks or climbs; a mirrored copy serves the other side.
What the app's window does (walk along, rise, fall) is taken out of the clip:   PATHS lists it in monkey heights for the Kotlin side.
  make() -> dict clip name -> dict(times, frames, loop)     frame = world pose per bone (R, H, S), squash (piv, sq)"""
import math, copy
import numpy as np
import b1_monkey as M, b1_moves as V
from b1_monkey import A, unit, smooth
from b1_moves import key, rad, Rx, Ry, Rz, PI
EDGE = .42                       # window centre to screen edge while climbing
HIPZ = .395                       # hip height in the window while climbing or falling
CX = V.WALL - EDGE
V.XS = CX + V.STRIDE / V.T * .175; V.XE = V.walk_x(V.STOP); V.XF = CX      # stops with its middle in the middle of the window, lands there too
C0, CB = V.climb_c(V.REST0), V.climb_c(V.BONK)
JUMP_RISE = V.climb_z(0) - HIPZ
PATHS = dict(walk_speed=V.STRIDE / V.T, climb_speed=V.CS / V.CT, edge=EDGE, jump_start=V.JUMP - V.STOP - .02, jump_end=V.GRAB - V.STOP, jump_rise=JUMP_RISE, fall_seconds=V.LAND - V.FALL, head_top=HIPZ + .715, step_seconds=V.T / 2, pull_seconds=V.CT / 2)
STARS, DUST, LINES = 6, 8, 5
FX = {'shadow': A(0, 0, 0), **{f'star_{i}': A(0, 0, 0) for i in range(STARS)}, **{f'dust_{i}': A(0, 0, 0) for i in range(DUST)}, **{f'line_{i}': A(0, 0, 0) for i in range(LINES)}}
OPEN = dict(eye='O', open=1., mouth='S', mo=1., brow=0., wide=1.)
def blink(t, *at): o = 1.; [o := min(o, 1 - .93 * math.exp(-((t - b) / .055) ** 4)) for b in at if abs(t - b) < .2]; return o

# ---- tail wishes for the loops (the springs do the rest); w = phase of the loop
CURL = dict(stand=[-34, 6, 30, 38, 34, 26, 16, 8, 4], hang=[-46, 2, 16, 26, 28, 26, 22, 16, 10], air=[20, 8, 6, 8, 8, 8, 6, 6, 6], sit=[-8, 2, 2, 5, 8, 12, 12, 10, 8])
def tail(kind, up, side, w, lag=.55, turn=0.): return lambda t, i: (CURL[kind][i] + up * math.sin(w(t) - lag * i), turn + side * math.sin(w(t) / 1 - lag * i + .8))

def frame(p, f, t, F, dt):
    R, H, S, miss = V.solve(p); V.apply_face(R, H, S, f, t); F.step(R, H, t, dt); return dict(t=t, p=p, R=R, H=H, S=S, miss=miss, face=f, fx={})
def loop(T, fps, posefn, facefn, tailfn, warm=3, pivot=None, fx=None):
    """a clip that ends exactly as it starts: the springs run for a few rounds first"""
    old = V.tail_goal; V.tail_goal = tailfn; F = V.Follow(); n = round(T * fps); dt = T / n; out = []
    for k in range(-warm * n, n + 1):
        t = k * dt; q = frame(posefn(t), facefn(t % T if k < n else 0.), t, F, dt)
        if k >= 0: q['t'] = t; q['piv'] = pivot(q['p']) if pivot else q['p']['pos'] * A(1, 1, 0); q['fx'] = fx(t % T, q) if fx else {}; out.append(q)
    V.tail_goal = old
    for k in ('R', 'H', 'S'): out[-1][k] = out[0][k]      # differences are below what can be seen (checked by b2_check)
    gap = max(np.abs(out[-1]['H'] - out[0]['H']).max(), 0); out[-1]['fx'] = out[0]['fx']; out[-1]['p'], out[-1]['piv'] = out[0]['p'], out[0]['piv']; return dict(times=[q['t'] for q in out], frames=out, loop=True)
def shadow(q, k=1.): x = q['p']['pos'][0]; return {'shadow': (A(x, -.02, .004), np.eye(3), k)}

def shift(q, d):
    q = dict(q); q['H'] = q['H'] + d; q['p'] = dict(q['p'], pos=q['p']['pos'] + d); q['piv'] = q['piv'] + d; return q
def mirror(clip):
    X = np.diag([-1., 1, 1]); sw = [M.IX[n[:-1] + dict(L='R', R='L')[n[-1]]] if n[-2:] in ('_L', '_R') else i for i, n in enumerate(M.NAMES)]
    def one(q): return dict(q, R=(X @ q['R'] @ X)[sw], H=(q['H'] @ X)[sw], S=q['S'][sw], piv=q['piv'] @ X, fx={k: (p @ X, X @ r @ X, s) for k, (p, r, s) in q['fx'].items()}, side='L')
    return dict(clip, frames=[one(q) for q in clip['frames']])

# ---------------------------------------------------------------- the loops
def walk_loop():
    T = 4 * V.T; v = V.STRIDE / V.T; n0 = 12.; t0 = V.STOP - .35 - (V.walk_x(V.STOP - .36) - V.XE) * 0 - 0; t0 = (n0 * V.STRIDE - 40.5 * V.STRIDE + V.XE - V.XS) / v + V.STOP      # c = 12 at clip time 0: a foot lands
    def pose(t): p = V.P_walk(t + t0); d = A(-V.walk_x(t + t0), 0, 0); p['pos'] += d; p['foot'] += d; p['hand'] += d; return p
    def fx(t, q):
        out = shadow(q)
        for s in range(8):
            u = ((t - s * V.T / 2) % T) / .36
            if u < 1:
                for j in range(2): k = math.sin(PI * min(1, u * 1.02)) ** .7; out[f'dust_{(s * 2 + j) % 4}'] = (A(.10 - v * u * .36 - .07 * j - .05 * u, -.02 + .05 * j, .022 + .05 * u * (1 + j)), np.eye(3), .62 * k * (1 - .25 * j))
        return out
    return loop(T, 30, pose, lambda t: dict(OPEN, open=blink(t, 1.9)), tail('stand', 5, 9, lambda t: 4 * PI * t / V.T), fx=fx)
def climb_loop(down=False):
    T = 4 * V.CT; g = -1 if down else 1
    def pose(t):
        c = g * t / V.CT; p = V.P_climb(0, c); d = A(-CX, 0, HIPZ - V.ZG - V.CS * c); p['pos'] += d; p['foot'] += d; p['hand'] += d
        if down: p['head'][:] += (10, 15, 0); p['pos'][0] -= .022
        return p
    return loop(T, 30, pose, lambda t: dict(OPEN, open=blink(t, 1.5)), tail('hang', 11, 5, lambda t: 2 * PI * g * t / V.CT, .60), pivot=lambda p: A(EDGE, 0, p['pos'][2]))
def cling_loop():
    T = 5.
    def pose(t):
        b = math.sin(2 * PI * t / T * 2); s = math.sin(2 * PI * t / T); p = V.P_climb(0, C0); d = A(-CX, 0, HIPZ - V.climb_z(C0)); p['pos'] += d; p['foot'] += d; p['hand'] += d
        p['pos'] += A(-.022, 0, -.014 + .005 * b); p['chest'][1] += 2 * b; p['hip'][0] -= 10; p['head'][:] = (-46 + 9 * s, -4 + 2 * b, 5 * s); return p
    return loop(T, 30, pose, lambda t: dict(OPEN, open=blink(t, .9, 3.1)), tail('hang', 9, 7, lambda t: 2 * PI * t / T * 3), pivot=lambda p: A(EDGE, 0, p['pos'][2]))
def idle_loop():
    T = 8.
    def pose(t):
        w = 2 * PI * t / T; b = math.sin(4 * w); s = math.sin(w); p = V.base((.012 * s, 0, .3215 + .004 * b), (7 * s, 1, 2.2 * s), (-3 * s, -2 - 1.6 * b, -2.4 * s), (0, 0, 0))
        p['head'][:] = key(t % T, [(0, 0, 0, 0), (1.2, 0, 1, 0), (1.55, 30, -5, 5), (2.7, 31, -4, 5), (3.05, -2, 2, 0), (3.7, 0, 0, 0), (4.05, -29, -12, -6), (5.1, -30, -13, -6), (5.5, 2, 3, 0), (6.4, 0, 0, 9), (7.1, 0, 0, 9), (7.5, 0, 1, 0), (8, 0, 0, 0)]); p['head'][1] += 1.2 * math.sin(4 * w - .8)
        for i in (0, 1): V.stand_foot(p, i, 0, V.SG[i] * 13, .085); V.swingarm(p, i, 5 + 3 * math.sin(4 * w - .6) + 4 * s * V.SG[i], 19 + 1.5 * b, 22)
        p['curl'][:] = .2; return p
    return loop(T, 30, pose, lambda t: dict(OPEN, open=blink(t, 1.38, 3.9, 6.2, 6.5)), tail('stand', 9, 16, lambda t: 2 * PI * t / T * 4), fx=lambda t, q: shadow(q))
def drop_loop():
    T = .8
    def pose(t):
        a = 2 * PI * t / T; p = V.base((0, 0, HIPZ), (14, -4, 5 * math.sin(a)), (4 * math.sin(2 * a), -9, 0), (0, 4 * math.sin(a), 6 * math.sin(a + .6)))
        for i in (0, 1):
            q = 2 * a + PI * i; V.arm(p, i, (.185 + .02 * math.sin(q), -.03 + .06 * math.cos(q), .095 + .085 * math.sin(q)), (.75, -.1, .6 + .5 * math.sin(q)), (0, -1, 0), (.3, .8, -.5)); q = 2 * a + PI * i + 1
            V.leg(p, i, (.055 + .02 * math.cos(q), -.10 + .06 * math.sin(q), -.19 + .04 * math.cos(q)), (.25, -.75, .5), (0, -.7, -.8), (.35, -.9, .3))
        p['sq'][:] = (.955, 1.07); p['curl'][:] = -.35; return p
    return loop(T, 30, pose, lambda t: dict(OPEN, mouth='O', mo=1.12, brow=1.4, wide=1.08), tail('air', 10, 8, lambda t: 2 * PI * 2 * t / T), pivot=lambda p: p['pos'] + A(0, 0, .2), fx=lambda t, q: lines(1., t))
def held_loop():      # dangling from the finger that drags it
    T = 1.8
    def pose(t):
        a = 2 * PI * t / T; p = V.base((.03 * math.sin(a), 0, HIPZ - .02), (6 * math.sin(a), 3, 11 * math.sin(a)), (0, -5, -4 * math.sin(a - .5)), (0, -6 + 3 * math.sin(2 * a), -9 * math.sin(a - .6)))
        for i in (0, 1):
            q = a + PI * i; V.arm(p, i, (.10, -.05, .215 + .012 * math.sin(2 * a)), (-.12, -.1, 1), (0, -1, 0), (.9, .2, -.2)); V.leg(p, i, (.02, -.035 + .05 * math.sin(q), -.232), (.1, -.8, -.45), (0, .4, -.9), (.3, -1, 0))
        p['sq'][:] = (.975, 1.04); p['curl'][:] = .5; return p
    return loop(T, 30, pose, lambda t: dict(OPEN, mouth='O', mo=.55, brow=.9, wide=1.05, open=blink(t, 1.2)), tail('air', 12, 14, lambda t: 2 * PI * t / T), pivot=lambda p: p['pos'] + A(0, 0, .3))
def sleep_loop():
    T = 4.
    def pose(t):
        b = math.sin(2 * PI * t / T); p = V.base((0, 0, V.ZL), (6, 4, 0), (0, 13 - 2.5 * b, 3), (4, 17 + 2.5 * b, 9))
        for i in (0, 1):
            d = V.SG[i]; p['hand'][i] = A(d * .115, -.155, .150 + .004 * b); p['hdir'][i] = unit(A(-d * .5, -.7, -.35)); p['hpal'][i] = A(0, 0, -1); p['epole'][i] = A(d * .9, .2, -.1); p['foot'][i] = A(d * .092, -.205, .080); p['toe'][i] = unit(A(d * .20, -.32, .95)); p['sole'][i] = A(0, -1, -.25); p['kpole'][i] = A(d * .55, -.1, .9)
        p['sq'][:] = (1 - .008 * b, 1 + .014 * b); p['curl'][:] = .4; return p
    return loop(T, 30, pose, lambda t: dict(OPEN, open=.07), tail('sit', 3, 4, lambda t: 2 * PI * t / T, turn=15), fx=lambda t, q: shadow(q, 1.15))

# ---------------------------------------------------------------- the one-time moves
def lines(k, t): return {f'line_{j}': (A(-.36 + .18 * j, .28, 1.02 + .10 * ((j * 3) % 5) / 5 + .05 * math.sin(2 * PI * t / .8 + j * 2)), np.eye(3), k) for j in range(LINES)} if k > .01 else {}
def stars(t, q):
    g = min(1, (t - V.LAND - .22) / .25, (V.WAKE + .02 - t) / .12); c = q['H'][M.IX['head']] + q['R'][M.IX['head']] @ A(0, 0, .43)
    return {f'star_{j}': (c + A(.27 * math.cos(a) * g, .25 * math.sin(a) * g, .02 * math.sin(2 * a)), Rz(t * 3 + j) @ Ry(.3 * math.sin(t * 5 + j)), g) for j in range(STARS) for a in [t * 4.4 + j * PI / 3]} if g > .01 else {}
def dust(u):
    if not 0 <= u < 1: return {}
    e = 1 - (1 - u) ** 2.6; k = min(1, u * 9) * (1 - smooth(.35, 1, u)); return {f'dust_{j}': (A((1 if j % 2 else -1) * (.20 + e * (.24 + .075 * (j // 2))), (-.10, .12, -.02, .16)[j // 2], .045 + .035 * ((j * 5) % 4) / 2 + .09 * u), np.eye(3), (.75 + .85 * e) * (1 - .12 * (j // 2)) * k) for j in range(DUST)}
def cut(a, b, fps=60):
    """a piece of the B1 performance, still in screen coordinates"""
    fr = cut.c.get(fps) or cut.c.setdefault(fps, V.perform(fps)); out = []
    for q in fr[round(a * fps):round(b * fps) + 1]:
        q = dict(q); p, t = q['p'], q['t']; hold = V.GRAB - .2 < t < V.FALL; q['piv'] = p['pos'] * A(1, 1, 0) if not hold else A(V.WALL, 0, V.TOP - .01 if t > V.BONK - .05 else p['pos'][2])
        if V.FALL - 1e-6 <= t < V.LAND - .035: q['piv'] = p['pos'] + A(0, 0, .2)
        q['fx'] = {}; out.append(q)
    return out
cut.c = {}
def moved(fr, path, fx=None):
    out = []; t0 = fr[0]['t']
    for q in fr:
        s = shift(q, -A(CX, 0, path(q['t']))); s['t'] = q['t'] - t0; s['fx'] = fx(q['t'], s) if fx else {}; out.append(s)
    return dict(times=[q['t'] for q in out], frames=out, loop=False)
def jump_rise(t): return JUMP_RISE * float(smooth(V.STOP + PATHS['jump_start'], V.STOP + PATHS['jump_end'], t))
def jump(): return moved(cut(V.STOP, V.GRAB), jump_rise, lambda t, q: shadow(q, max(0, 1 - jump_rise(t) / JUMP_RISE * 1.6)))
def rest(): z = V.climb_z(C0) - HIPZ; return moved(cut(V.REST0, V.REST1 - .02), lambda t: z)
ZB = V.TOP - .715 - HIPZ
def bonk(): return moved(cut(V.BONK - 1 / 60, V.FALL), lambda t: ZB)
def fall_k(k): return .10 * k + .90 * k * k
def fall(): return moved(cut(V.FALL, V.LAND), lambda t: ZB * (1 - fall_k(min(1, (t - V.FALL) / PATHS['fall_seconds']))) - .16 * math.sin(PI * min(1, (t - V.FALL) / PATHS['fall_seconds'])),      # a little higher in the window, so that nothing is cut off
                          lambda t, q: lines(float(smooth(.25, .5, t - V.FALL)), t))
def land(): return moved(cut(V.LAND, 21.2), lambda t: 0., lambda t, q: {**shadow(q, 1.2 if t < V.RISE else 1.), **dust((t - V.LAND) / .95), **stars(t, q)})
def land_soft():
    T = .75; F = V.Follow(); old = V.tail_goal; V.tail_goal = tail('stand', 0, 0, lambda t: 0.); out = []; n = round(T * 60)
    for k in range(-12, n + 1):
        t = k / 60; u = max(0, t); z = key(u, [(0, .335), (.09, .205), (.17, .205), (.36, .338), (.52, .318), (.75, .3215)]); p = V.base((0, 0, z), (0, key(u, [(0, -4), (.09, 26), (.18, 26), (.38, -3), (.75, 1)]), 0), (0, key(u, [(0, -6), (.1, 6), (.4, -4), (.75, -2)]), 0), (0, key(u, [(0, -8), (.10, 14), (.2, -14), (.42, -4), (.75, 0)]), 0))
        for i in (0, 1): V.stand_foot(p, i, 0, V.SG[i] * 13, .085); V.swingarm(p, i, key(u, [(0, 35), (.12, -25), (.22, -25), (.42, 14), (.75, 5)]), key(u, [(0, 95), (.12, 48), (.4, 26), (.75, 19)]), 24)
        s = key(u, [(0, -.05), (.07, .16), (.16, .08), (.34, -.05), (.5, .03), (.75, 0)]); p['sq'][:] = (1 + .7 * s, 1 - s); q = frame(p, dict(OPEN, open=1 if u > .2 else .25 + .75 * abs(u - .1) / .1, mouth='O' if u < .15 else 'S', mo=.5), t, F, 1 / 60)
        if k >= 0: q['piv'] = p['pos'] * A(1, 1, 0); q['fx'] = {**shadow(q), **{n_: v for n_, v in dust(u / .6).items() if int(n_[5:]) < 4}}; out.append(q)
    V.tail_goal = old; return dict(times=[q['t'] for q in out], frames=out, loop=False)

# ---------------------------------------------------------------- faces: only eyes, brows and mouth, laid over any movement
def faces():
    s = lambda t, h: math.sin(2 * PI * h * t); D = dict(
        Face_Happy=(1., lambda t: dict(OPEN, eye='H', mouth='O', mo=.82 + .16 * s(t, 3), brow=.8)), Face_Sad=(1., lambda t: dict(OPEN, open=.72, mouth='O', mo=.34, brow=1.7)), Face_Surprised=(1., lambda t: dict(OPEN, mouth='O', mo=1.12, brow=1.6, wide=1.10)),
        Face_Angry=(1., lambda t: dict(OPEN, open=.66, mouth='O', mo=.42, brow=-1.3)), Face_Blink=(1., lambda t: dict(OPEN, open=.07)), Face_Sleepy=(1., lambda t: dict(OPEN, open=.36, brow=.4)), Face_Eat=(.4, lambda t: dict(OPEN, eye='H', mouth='O', mo=.62 + .34 * s(t, 2.5), brow=.4)), Face_Dizzy=(2 * PI / 7.5, lambda t: dict(OPEN, eye='S', mouth='O', mo=.5, brow=.7)))
    out = {}
    for n, (T, f) in D.items():
        k = round(T * 30); fr = []
        for i in range(k + 1):
            t = T * i / k; R, H, S, _ = V.solve(idle0()); V.apply_face(R, H, S, f(t), t)
            if n == 'Face_Angry':      # brows pressed down toward the nose
                for s_, g in (('L', 1), ('R', -1)): b = M.IX[f'brow_{s_}']; h = R[M.IX['head']]; R[b] = h @ Ry(-g * .55); H[b] = H[b] + h @ A(-g * .010, -.016, -.026)
            fr.append(dict(t=t, R=R, H=H, S=S, p=idle0(), piv=A(0, 0, 0), fx={}))
        out[n] = dict(times=[q['t'] for q in fr], frames=fr, loop=True, face=True)
    return out
def idle0():
    p = V.base((0, 0, .3215)); [(V.stand_foot(p, i, 0, 0, .085), V.swingarm(p, i, 5, 19, 22)) for i in (0, 1)]; return p
FACE_BONES = [n for n in M.NAMES if n[:3] == 'eye' or n[:5] in ('brow_', 'mouth')]
def make():
    side = dict(Walk=walk_loop(), Jump=jump(), Climb_Up=climb_loop(), Climb_Down=climb_loop(True), Cling=cling_loop(), Rest=rest(), Bonk=bonk(), Fall=fall()); out = dict(Idle=idle_loop())
    for n, c in side.items(): out[n + '_R'] = c; out[n + '_L'] = mirror(c)
    out.update(Land=land(), Drop=drop_loop(), Land_Soft=land_soft(), Held=held_loop(), Sleep=sleep_loop()); out.update(faces()); return out
if __name__ == '__main__':
    c = make(); print({k: round(v, 4) for k, v in PATHS.items()}); [print(f"{n:16s} {v['times'][-1]:.2f} s  {len(v['times'])} keys  hip x {min(q['p']['pos'][0] for q in v['frames']):.2f}..{max(q['p']['pos'][0] for q in v['frames']):.2f} z {min(q['p']['pos'][2] for q in v['frames']):.2f}..{max(q['p']['pos'][2] for q in v['frames']):.2f}  reach {max([q['miss'].max() for q in v['frames'] if 'miss' in q], default=0):.3f}") for n, v in c.items()]
