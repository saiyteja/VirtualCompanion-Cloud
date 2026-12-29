"""Blue monkey, stage B4: small everyday moves for the behaviour brain (milestone 3 of the app).
Sitting down, sitting, dozing, getting up, stretching, yawning, scratching, looking around, waving and playing with its own tail.
Same rules as b3_clips: nothing stands still, every move winds up and settles, planted hands and feet stay where they are.
  make() -> every B3 clip plus the new ones"""
import math
import numpy as np
import b1_monkey as M, b1_moves as V, b2_clips as K, b3_clips as N
from b1_monkey import A, unit, smooth
from b1_moves import key, rad, Rx, Ry, Rz, PI
from b3_clips import B, mix, feet, hand, squash, osc, ring, look, track, tail, once, ground, FPS, STAND, SITY, SITZ, O, Hy, Zz
CRUMBS = N.CRUMBS; _b3 = N.make; IX, REST, SG = M.IX, V.REST, V.SG
ARMS = ('hand', 'hdir', 'hpal', 'epole', 'shrug')
def take(p, q, names=ARMS, w=1.):
    for n in names: p[n] = p[n] * (1 - w) + q[n] * w
def win(t, a, b, c, d): return float(smooth(a, b, t) * (1 - smooth(c, d, t)))       # rises a..b, falls c..d
def like(p): q = B(p['pos'], p['hip'], p['chest'], p['head']); q['spin'][:] = p['spin']; return q
def at_head(p, i, off, d, pal, pole):
    """hand next to the head, in directions of the head (off from the neck joint, written for the left side)"""
    Rh, Rc, ph, pc = V.body(p); Q = Rc @ V.ypr(p['head']); h = pc + Rc @ (REST[IX['head']] - REST[IX['chest']]) - Rc @ A(0, 0, 0); m = A(SG[i], 1, 1)
    p['hand'][i] = h + Q @ (A(*off) * m); p['hdir'][i] = Q @ (unit(A(*d)) * m); p['hpal'][i] = Q @ (unit(A(*pal)) * m); p['epole'][i] = Rc @ (unit(A(*pole)) * m)
def relaxed(p, t, a=5., out=19., bend=22.):
    for i in (0, 1): V.swingarm(p, i, a + 3 * osc(t, .5, -.6), out + 1.5 * osc(t, .5), bend)
def stand(t=0.):
    b = osc(t, .5); p = B((0, 0, STAND + .004 * b), (0, 1, 0), (0, -2 - 1.6 * b, 0), (0, 0, 0)); feet(p); relaxed(p, t); return p

# ---------------------------------------------------------------- stretching: up on the toes, to one side, to the other side, and let go
def stretch():
    T = 3.7
    def pose(t):
        up = win(t, .42, .98, 2.72, 3.02); tip = win(t, .50, 1.0, 1.36, 1.62); shake = .0045 * osc(t, 8) * win(t, .9, 1.1, 1.3, 1.5); lean = key(t, [(0, 0), (1.35, 0), (1.78, 1), (1.98, 1), (2.42, -1), (2.60, -1), (2.95, 0), (T, 0)])
        z = key(t, [(0, STAND), (.22, .328), (.42, .285), (.95, .338), (1.35, .338), (1.75, .322), (2.65, .322), (2.96, .292), (3.18, .330), (3.42, .318), (T, STAND)]) + .044 * tip
        p = B((-.030 * lean, 0, z), (0, key(t, [(0, 1), (.42, 14), (.95, -5), (1.4, -4), (2.7, -1), (2.98, 9), (3.25, -1), (T, 1)]), 7 * lean), (0, key(t, [(0, -2), (.42, 7), (.95, -13), (1.4, -11), (2.7, -4), (2.98, 9), (3.25, -5), (T, -2)]), 14 * lean))
        p['head'][:] = (0, key(t, [(0, 0), (.42, 12), (1.0, -20), (1.4, -14), (1.8, -4), (2.6, -4), (2.98, 13), (3.24, -5), (T, 0)]), 10 * lean); feet(p, side=.092, pitch=-24 * tip, z=.045 * tip)
        lo, hi = like(p), like(p); [V.swingarm(lo, i, key(t, [(0, 5), (.42, -24), (.7, 25), (2.85, 30), (3.05, -16), (3.3, 12), (T, 5)]), key(t, [(0, 19), (.42, 26), (2.9, 42), (3.2, 24), (T, 19)]), 22) for i in (0, 1)]
        for i in (0, 1): g = max(0., SG[i] * -lean); hi['shrug'][i] = .070 + .012 * g; V.arm(hi, i, (.150 + shake, -.050, .215 + shake), (.42 - .10 * lean * SG[i], -.08, 1), (0, -1, .1), (.8, .3, -.45))
        take(p, mix(lo, hi, up)); p['curl'][:] = .2 * (1 - up) + .45 * win(t, .8, 1.05, 1.3, 1.6) - .25 * up
        squash(p, key(t, [(0, 0), (.42, .045), (.85, -.060), (1.3, -.055), (1.7, -.02), (2.6, -.02), (2.97, .055), (3.18, -.030), (3.40, .012), (T, 0)])); return p
    f = lambda t: track(t, [(-1, O), (.34, look('Z', mouth='S', brow=.6)), (.80, look('Z', mouth='O', mo=.62 + .04 * osc(t, 8), brow=1.3)), (1.62, look('H', mouth='S', brow=.8)), (2.90, look('H', mouth='O', mo=.55, brow=.6)), (3.28, O)], (3.48,))
    return once(T, pose, f, tail([(0, 'stand'), (.9, 'party'), (2.9, 'party'), (T, 'stand')], .8, 6, 9), fx=lambda t, q: ground(q, 0.))

# ---------------------------------------------------------------- yawning: the first part of going to bed, but it stays up
def yawn():
    T = 3.75
    def pose(t):
        p = N.yawn_pose(t); g = float(smooth(3.02, 3.55, t)); q = mix(p, stand(t), g); q['head'][0] += 9 * math.sin(2 * PI * 4.4 * (t - 3.12)) * win(t, 3.10, 3.18, 3.42, 3.62); q['curl'][:] = p['curl'] * (1 - g) + .2 * g; return q
    f = lambda t: track(t, [(-1, O), (.10, look(open=.74, brow=1.2)), (.62, look('Z', mouth='O', mo=1.28 + .04 * osc(t, 7), brow=1.4)), (1.90, look('Z', mouth='O', mo=.45, brow=.6)), (2.12, look('Z', brow=.8)), (3.00, look(open=.80, brow=.9)), (3.45, O)], (3.30,))
    return once(T, pose, f, tail([(0, 'stand')], .45, 4, 7), fx=lambda t, q: ground(q, 0.))

# ---------------------------------------------------------------- scratching
def scratch_head():
    T = 2.75
    def pose(t):
        g = win(t, .10, .46, 2.10, 2.50); s = win(t, .44, .60, 1.98, 2.14); r = osc(t, 4.6); slow = math.sin(2 * PI * (t - .5) / 1.6); p = B((.014 * g, 0, STAND - .006 * g + .004 * osc(t, .7)), (-5 * g, 1, 2 * g), (-5 * g, 1 * g - 2, 4 * g))
        p['head'][:] = (8 * g + 3 * slow * s, 7 * g + 1.5 * r * s + 7 * math.exp(-((t - .12) / .09) ** 2), 15 * g + 3 * slow * s + 1.6 * r * s); feet(p); relaxed(p, t, 5 - 2 * g); h = like(p); h['shrug'][0] = .040
        at_head(h, 0, (.222 - .008 * r * s, -.150, .150 + .020 * r * s), (-.36 + .14 * r * s, .16, .92), (-.75, .60, -.2), (.95, .1, -.45)); w = float(smooth(0, 1, g)); [p[n].__setitem__(0, p[n][0] * (1 - w) + h[n][0] * w) for n in ARMS]
        p['hand'][0] += V.body(p)[1] @ A(.10, -.055, -.01) * math.sin(PI * w) * (1 - s); p['curl'][:] = (.2 + (.30 + .28 * osc(t, 4.6, 1.2)) * s, .2); squash(p, .02 * math.exp(-((t - .14) / .07) ** 2) + .006 * r * s - .02 * ring(t, 2.42)); return p
    f = lambda t: track(t, [(-1, O), (.34, look(open=.82, brow=.9)), (.72, look('H', mouth='S', brow=.8)), (2.16, look(brow=.7, wide=1.03)), (2.55, O)], (2.36,))
    return once(T, pose, f, tail([(0, 'stand')], .9, 6, 11), fx=lambda t, q: ground(q, 0.))
def scratch_belly():
    T = 2.7
    def pose(t):
        g = win(t, .08, .42, 2.05, 2.45); s = win(t, .40, .55, 1.92, 2.08); r = osc(t, 4.2); slow = math.sin(2 * PI * (t - .4) / 1.5); p = B((0, 0, STAND - .006 * g + .004 * osc(t, .7)), (4 * slow * s, 1 - 7 * g, 2 * slow * s), (-2 * slow * s, -2 - 5 * g, 2 * slow * s))
        p['head'][:] = (-4 * slow * s, key(t, [(0, 0), (.30, 12), (.62, 10), (.95, -6), (2.0, -7), (2.35, 3), (T, 0)]) + 1.2 * r * s, -7 * slow * s - 4 * g); feet(p, side=.090); relaxed(p, t); h = like(p)
        V.arm(h, 1, (-.052 + .030 * r * s, -.158, -.190 + .012 * math.cos(2 * PI * 4.2 * t) * s), (-.90, -.18, -.42 + .14 * r * s), (.05, 1, .1), (.75, -.15, -.7)); V.arm(h, 0, (.075, -.020, -.165), (-.40, -.25, -.85), (-.8, .4, 0), (.95, .35, -.1))
        take(p, h, w=g); p['hand'][1] += A(-.05, -.05, .015) * math.sin(PI * g) * (1 - s); p['curl'][:] = (.2 + .2 * g, .2 + (.28 + .25 * osc(t, 4.2, 1.2)) * s); squash(p, .010 * osc(t, 8.4) * s + .015 * g - .02 * ring(t, 2.36)); return p
    f = lambda t: track(t, [(-1, O), (.26, look(open=.86, brow=.6)), (.70, look('H', mouth='S', brow=.8)), (1.30, look('H', mouth='O', mo=.45, brow=.9)), (2.10, O)], (2.32,))
    return once(T, pose, f, tail([(0, 'stand')], .8, 6, 12), fx=lambda t, q: ground(q, 0.))

# ---------------------------------------------------------------- looking far to both sides with a hand above the eyes
def look_around():
    T = 3.7
    def pose(t):
        g = win(t, .14, .52, 3.05, 3.42); y = key(t, [(0, 0), (.30, 0), (.72, 1), (1.42, 1.04), (1.98, -1), (2.78, -1.04), (3.20, 0), (T, 0)]); turn = math.exp(-((t - 1.70) / .16) ** 2); p = B((.020 * y, 0, STAND + .010 * g - .018 * turn + .004 * osc(t, .8)), (15 * y, 5 * g, 3 * y), (9 * y, 1 * g - 2, 2 * y))
        p['head'][:] = (17 * y, -4 * g + 6 * turn + 1.5 * osc(t, .8), 3 * y + 3 * g); feet(p, side=.090); relaxed(p, t); h = like(p); h['shrug'][0] = .075; h['reach'][0] = 1.42
        at_head(h, 0, (.185, -.150, .302 + .003 * osc(t, 1.6)), (-.78, -.60, .16), (.10, .35, -.93), (.95, -.15, -.35)); p['reach'][0] = 1.42; [p[n].__setitem__(0, p[n][0] * (1 - g) + h[n][0] * g) for n in ARMS]; p['hand'][0] += V.body(p)[1] @ A(.09, -.07, 0) * math.sin(PI * g); p['curl'][0] = .2 - .1 * g
        squash(p, -.018 * g + .030 * turn - .02 * ring(t, 3.3)); return p
    f = lambda t: track(t, [(-1, O), (.40, look(open=.90, mouth='O', mo=.42, brow=.4)), (1.52, look(mouth='S', brow=.8)), (2.05, look(mouth='O', mo=.60, brow=1.3, wide=1.06)), (2.95, look(mouth='S', brow=.8)), (3.35, O)], (1.68, 3.16))
    return once(T, pose, f, tail([(0, 'stand')], .7, 7, 14), fx=lambda t, q: ground(q, 0.))

# ---------------------------------------------------------------- hello, look at me
def wave():
    T = 2.35
    def pose(t):
        g = win(t, .10, .42, 1.82, 2.18); w = 2 * PI * 2.25 * (t - .36); s = win(t, .34, .50, 1.75, 1.95); b = math.sin(w / 2 - .4) * s; hop = math.exp(-((t - .16) / .08) ** 2)
        p = B((.012 * b, 0, STAND - .030 * hop + .010 * abs(math.sin(w / 2)) * s), (3 * b, 1 + 5 * hop, 3 * b), (-2 * b, -2 - 4 * g, 3 * b - 3 * g)); p['head'][:] = (0, -4 * g + 5 * hop, 6 * b - 6 * g); feet(p); relaxed(p, t); h = like(p); a = rad(16 + 26 * math.sin(w)); h['shrug'][1] = .050
        V.arm(h, 1, (.175 + .050 * math.sin(a), -.085, .150), (math.sin(a), -.08, math.cos(a)), (0, -1, .05), (.85, .25, -.7)); [p[n].__setitem__(1, p[n][1] * (1 - g) + h[n][1] * g) for n in ARMS]; p['hand'][1] += A(-.04, -.05, 0) * math.sin(PI * g); p['curl'][:] = (.2, .2 - .45 * g)
        squash(p, .05 * hop - .035 * ring(t, .26) - .02 * ring(t, 2.12)); return p
    f = lambda t: track(t, [(-1, O), (.14, look(mouth='O', mo=.70, brow=1.0, wide=1.05)), (.52, look('H', mouth='O', mo=.80 + .12 * osc(t, 2.25), brow=.9)), (1.90, O)], ())
    return once(T, pose, f, tail([(0, 'stand'), (.6, 'party'), (1.9, 'party'), (T, 'stand')], 1.7, 8, 18), fx=lambda t, q: ground(q, 0.))

# ---------------------------------------------------------------- sitting
def sitting(t, sway=0., nod=0.):
    """on the floor, leaning on both hands; the toes play"""
    p = N.sit_pose(0); b = osc(t, .5); p['chest'][:] = (0, 6 - 1.6 * b, 2.5 * sway); p['hip'][:] = (0, 1, 2.0 * sway); p['pos'] += A(.006 * sway, 0, .0015 * b); p['head'][:] = (0, 3 + 1.2 * osc(t, .5, -.8) + nod, 4 * sway); p['sq'][:] = (1 - .003 * b, 1 + .006 * b); p['curl'][:] = -.1; return p
def toes(p, i, turn, up=0.):
    d = SG[i]; p['toe'][i] = unit(A(d * .25 + d * turn, -.32 - up, .95)); p['foot'][i] = p['foot'][i] + A(d * .030 * turn, 0, 0)
def sit():
    T = 8.
    def pose(t):
        w = 2 * PI * t / T; p = sitting(t, math.sin(w)); u = t % T; p['head'] += key(u, [(0, 0, 0, 0), (.9, 0, 0, 0), (1.35, 26, -5, 5), (2.6, 28, -4, 5), (3.05, 0, 3, 0), (3.6, 0, 0, 0), (4.1, -25, -9, -6), (5.2, -27, -10, -6), (5.7, 0, 2, 0), (6.3, 0, -3, 9), (7.1, 0, -3, 9), (7.6, 0, 0, 0), (8, 0, 0, 0)])
        k = .5 - .5 * math.cos(2 * w); toes(p, 0, .34 * k * math.sin(4 * w)); toes(p, 1, .34 * (1 - k) * math.sin(4 * w + 1.2)); return p
    return K.loop(T, FPS, pose, lambda t: dict(track(t, [(-1, look(brow=.3))]), open=K.blink(t, 1.15, 3.2, 5.45, 5.75)), tail([(0, 'sit')], 3 / T, 5, 9), fx=lambda t, q: ground(q, 0., 1.15))
def doze():
    T = 5.6; J = 3.95      # the head sinks, sinks, and comes up with a start
    drop = lambda t: key(t, [(0, 0), (.6, .02), (1.5, .32), (1.9, .27), (2.9, .72), (3.2, .68), (J, 1), (J + .13, -.22), (J + .40, -.02), (J + .75, .04), (T, 0)])
    def pose(t):
        d = drop(t % T); p = sitting(t, .5 * math.sin(2 * PI * t / T)); j = math.exp(-(((t % T) - J - .12) / .10) ** 2); p['head'] += A(0, 30 * d, 9 * d); p['chest'][1] += 9 * d; p['pos'][2] -= .004 * d; squash(p, .02 * d - .035 * j); return p
    def face(t): d = drop(t); return dict(track(t, [(-1, look(brow=.5)), (J + .06, look(mouth='O', mo=.42, brow=1.2)), (J + .75, look(brow=.5))]), open=float(np.clip(.52 - .60 * d, .07, .52)) + .40 * win(t, J + .03, J + .10, J + .45, J + 1.0))
    return K.loop(T, FPS, pose, face, tail([(0, 'sit')], 1 / T, 3, 5), fx=lambda t, q: ground(q, 0., 1.15))
def sit_down():
    T = 1.45; T0, T1 = .20, .82
    def pose(t):
        a, b = stand(t), sitting(t); k = float(np.clip((t - T0) / (T1 - T0), 0, 1)); e = k * k * (3 - 2 * k); p = mix(a, b, float(smooth(0, 1, k))); z = STAND + .006 * math.exp(-((t - .12) / .07) ** 2); p['pos'] = A(0, SITY * float(smooth(0, .8, k)), z + (SITZ - z) * e ** 1.35); s = math.sin(PI * k); p['hip'][1] += 27 * s; p['chest'][1] += 7 * s; p['head'][1] += -15 * s + 10 * math.exp(-((t - T1 - .07) / .07) ** 2); w = float(smooth(.45, 1, k))
        for i in (0, 1): p['foot'][i] = a['foot'][i] * (1 - w) + b['foot'][i] * w; p['toe'][i] = a['toe'][i] * (1 - w) + b['toe'][i] * w; p['hand'][i] += A(SG[i] * .05, .02, .0) * s
        u = t - T1; squash(p, .13 * math.exp(-u * 9) * math.cos(u * 20) if u > 0 else .13 * float(smooth(.86, 1, k)) - .02 * s); return p
    f = lambda t: track(t, [(-1, O), (T1 - .10, look('H', mouth='O', mo=.50, brow=.8)), (T1 + .34, look(brow=.3))], (.22,))
    return once(T, pose, f, tail([(0, 'stand'), (.8, 'sit')], .5, 5, 9), fx=lambda t, q: {**ground(q, 0., 1 + .15 * float(smooth(T0, T1, t))), **{n: v for n, v in N.puff((t - T1 + .03) / .5, 0., .45).items() if int(n[5:]) < 4}})
def sit_up():
    T = 1.35; U = .20
    def pose(t):
        k = float(np.clip((t - U) / .70, 0, 1)); p = mix(sitting(t), stand(t), float(smooth(.05, .85, k))); r = math.exp(-((t - .13) / .08) ** 2); p['pos'][2] = key(k, [(0, SITZ), (.14, SITZ - .012), (.60, .345), (.80, .318), (1, STAND)]) if t > U else SITZ - .004 * r; p['pos'][1] = SITY * (1 - float(smooth(.05, .55, k))); p['hip'][1] += 25 * math.sin(PI * min(1, k * 1.25)) - 6 * r; p['chest'][1] -= 5 * r; p['head'][1] += -10 * r - 8 * math.sin(PI * min(1, k * 1.25))
        squash(p, key(t, [(0, 0), (.13, .03), (U + .10, .05), (U + .42, -.07), (U + .60, .04), (U + .80, -.01), (T, 0)])); return p
    return once(T, pose, lambda t: track(t, [(-1, look(brow=.3)), (U, look(open=.90, mouth='O', mo=.40, brow=.8)), (U + .62, O)], (.12,)), tail([(0, 'sit'), (.8, 'stand')], .8, 5, 9), fx=lambda t, q: ground(q, 0., 1.15 - .15 * float(smooth(U, U + .5, t))))

# ---------------------------------------------------------------- playing with its own tail while it sits
def tail_goals():
    """joint bends that lead the tail around the left side: 'peek' = tip beside the monkey, 'lap' = tip in front of the chest"""
    from scipy.optimize import least_squares
    p = sitting(0); Rh, _, ph, _ = V.body(p); root = ph + Rh @ (M.TAILR - REST[IX['hips']])
    def run(x):
        Q = Rh.copy(); pt = root.copy(); out = []
        for i in range(M.TAILN): Q = Q @ Rx(rad(x[i])) @ Rz(rad(x[i + 9])); pt = pt + Q @ M.TAILD * M.TAILL; out.append(pt)
        return np.array(out)
    def fit(way, start):
        def err(x): P = run(x); e = [(P[i] - np.array(q)) * 10 for i, q in way.items()]; body = np.maximum(0, .165 - np.linalg.norm((P[:7, :2] - p['pos'][:2]) * [1, .9], axis=1)) * 12; return np.concatenate([np.concatenate(e), body, np.maximum(0, .050 - P[:, 2]) * 25, np.diff(x[:9]) * .012, np.diff(x[9:]) * .012, x * .003])
        r = least_squares(err, start); return r.x
    s0 = np.r_[np.full(9, 3.), np.full(9, -20.)]
    return dict(peek=fit({2: (.21, .30, .10), 5: (.36, .16, .24), 8: (.33, .10, .47)}, s0), lap=fit({2: (.17, .26, .075), 4: (.27, .13, .11), 6: (.245, -.03, .21), 8: (.13, -.13, .325)}, s0))
def tail_play():
    T = 5.6; MISS, GRAB, FREE = 1.62, 2.98, 4.72; W = tail_goals(); sitc = np.r_[N.CURL3['sit'], np.zeros(9)]; flip = np.r_[np.ones(9), -np.ones(9)]
    rows = [(0, sitc), (.30, sitc), (.72, W['peek'] * flip), (MISS - .12, W['peek'] * flip), (MISS + .34, W['peek']), (GRAB - .34, W['peek']), (GRAB, W['lap']), (FREE, W['lap']), (FREE + .60, sitc), (T, sitc)]
    def goal(t, i):
        a = b = rows[0][1]; k = 0.
        for (t0, x), (t1, y) in zip(rows, rows[1:]):
            if t0 <= t < t1: a, b, k = x, y, float(smooth(t0, t1, t)); break
        else: a = b = rows[-1][1] if t >= T else rows[0][1]
        c = a * (1 - k) + b * k; g = win(t, .70, .85, MISS - .15, MISS) + win(t, MISS + .30, MISS + .45, GRAB - .36, GRAB - .2); h = win(t, GRAB, GRAB + .2, FREE - .1, FREE + .1); q = 2 * PI * 2.0 * t - .5 * i; fly = win(t, MISS - .10, MISS + .02, MISS + .12, MISS + .36) + win(t, FREE - .02, FREE + .12, FREE + .30, FREE + .62) + .6 * win(t, GRAB - .34, GRAB - .22, GRAB - .12, GRAB); return c[i] + (9 * fly if i < 4 else 0) + (5 * math.sin(q) if i > 4 else 0) * g + 2.0 * math.sin(2 * PI * .5 * t - .6 * i) * (1 - g - h), c[i + 9] + (12 * math.sin(q + .8) if i > 5 else 0) * g + 5 * math.sin(2 * PI * .5 * t - .5 * i) * (1 - g - h)
    y = lambda t: key(t, [(0, 0), (.60, 0), (.92, -1), (MISS + .10, -1.05), (MISS + .42, -.55), (2.18, .1), (2.46, 1), (GRAB - .05, 1.05), (GRAB + .40, .30), (FREE - .1, .25), (FREE + .4, .35), (T - .15, 0), (T, 0)])
    def pose(t, tip=None):
        lunge = math.exp(-((t - MISS) / .13) ** 2); lunge2 = math.exp(-((t - GRAB + .05) / .15) ** 2); h = win(t, GRAB, GRAB + .25, FREE - .15, FREE + .10); sw = math.sin(2 * PI * 1.25 * (t - GRAB)) * h; gig = osc(t, 4.2) * h; p = sitting(t); Y = y(t)
        p['hip'][:] = (10 * Y, 1, 3 * sw - 7 * lunge * -1 * .6 + 0); p['chest'][:] = (15 * Y, 6 + 6 * (lunge + lunge2) + 1.2 * gig, 5 * Y + 5 * sw); p['head'][:] = (17 * Y - 4 * h, 6 + 7 * abs(Y) * (1 - h) + 6 * h + 7 * (lunge + lunge2) + 2 * gig, 5 * Y + 9 * sw + 6 * win(t, MISS + .25, MISS + .45, 2.15, 2.4))
        p['pos'] += A(.010 * sw + .012 * Y, 0, .004 * abs(sw)); squash(p, .035 * (lunge + lunge2) + .010 * gig)
        if tip is None: return p
        for i in (0, 1): toes(p, i, .22 * sw * SG[i] + .25 * gig * .3)
        # first try: both hands reach for the tip on its right side and close on nothing; second try: they hold it
        r = like(p); m = tip(min(t, MISS - .10)); [hand(r, i, m + A(-.02 + .055 * SG[i], -.055, -.055), (.1 * -SG[i] - .45, -.25, .8), (-SG[i], .2, .1), (SG[i] * .8, .1, -.6)) for i in (0, 1)]; r['reach'][0] = 1.36; take(p, r, w=win(t, MISS - .26, MISS - .03, MISS + .16, MISS + .52) * .86)
        g = like(p); v = min(max(t, GRAB + .20), FREE); a, b = tip(v, 7), tip(v, 8);      # the hands wait where the tail will come
        d = unit(b - a)
        for i, c in ((0, a - d * .012), (1, b + d * .030)): hand(g, i, c + A(SG[i] * .030, -.030, -.046), (-SG[i] * .45, .10, .85), (-SG[i] * .55, .8, .1), (SG[i] * .85, .1, -.65))
        w = win(t, GRAB - .24, GRAB, FREE - .06, FREE + .32); take(p, g, w=w); p['reach'][0] = 1.36; p['hand'] += A(0, -.05, .02) * math.sin(PI * w) * (1 - h); p['curl'][:] = -.1 + .75 * h + .75 * win(t, MISS - .04, MISS + .03, MISS + .12, MISS + .3); return p
    first = once(T, pose, lambda t: O, goal); P = np.array([[q['H'][IX[f'tail_{i}']] + q['R'][IX[f'tail_{i}']] @ M.TAILD * M.TAILL * .5 for i in range(9)] for q in first['frames']])
    def tip(t, i=8): x = np.clip(t * FPS, 0, len(P) - 1.001); k = int(x); return P[k, i] * (1 - x + k) + P[k + 1, i] * (x - k)
    f = lambda t: track(t, [(-1, look(brow=.3)), (.86, look(mouth='O', mo=.50, brow=1.3, wide=1.06)), (MISS - .22, look(open=.90, mouth='S', brow=-.2)), (MISS + .10, look(mouth='O', mo=.80, brow=1.5, wide=1.08)), (2.44, look(mouth='S', brow=.8, wide=1.03)), (GRAB - .02, look('H', mouth='O', mo=.85 + .20 * osc(t, 4.2), brow=.9)), (FREE + .06, look(mouth='S', brow=.8)), (T - .30, look(brow=.3))], (.74, 1.95, 2.32, FREE + .30))
    return once(T, lambda t: pose(t, tip), f, goal, fx=lambda t, q: ground(q, 0., 1.15))

NEW = dict(Stretch=stretch, Yawn=yawn, Scratch_Head=scratch_head, Scratch_Belly=scratch_belly, Look_Around=look_around, Wave=wave, Sit_Down=sit_down, Sit=sit, Doze=doze, Tail_Play=tail_play, Sit_Up=sit_up)
def make(only=None):
    out = _b3([n for n in only if n not in NEW] or ['-']) if only else _b3()
    for n, f in NEW.items():
        if not only or n in only: out[n] = f()
    return out
if __name__ == '__main__':
    import sys
    for n, c in make(sys.argv[1:] or list(NEW)).items():
        H = np.array([q['H'] for q in c['frames']]); m = np.array([q['miss'] for q in c['frames']]).max(0); j = np.abs(np.diff(H, 2, axis=0)).max(2); q = np.argsort(-j.max(1))[:3]; sp = np.linalg.norm(np.diff(H[:, [IX['head'], IX['hand_L'], IX['hand_R'], IX['hips']]], axis=0), axis=2).max(1)
        print(f"{n:14s} {c['times'][-1]:.2f} s  out of reach hand {m[:2].max():.3f} foot {m[2:].max():.3f}  tail lowest {H[:, [IX[f'tail_{i}'] for i in range(9)], 2].min():.3f}  slowest {sp.min() * 60:.3f}/s  sharpest", [(round(c['times'][i + 1], 2), M.NAMES[j[i].argmax()], round(float(j[i].max()), 3)) for i in q])
