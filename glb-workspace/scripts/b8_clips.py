"""Blue monkey, stage B8: being touched (milestone 6 of the app).
  Pet_Head, Pet_Cheek, Tickle     loops while a finger rubs its head, a cheek or the belly
  Pet_Sit, Pet_Cling, Pet_Sleep, Pet_Chill   the same while it sits, holds the wall, sleeps, or lies on its back with music
  Pet_End                         opens its eyes and looks at the viewer happily
  Nose_Tap, Ear_Tap, Belly_Tap, Foot_Tap, Tail_Tap   short answers to a tap
  Sulk_In, Sulk (loop), Sulk_Out  too many taps: crosses its arms and turns away, later forgives
"_R" clips: the touched side is the right one on the screen (Pet_Cling: wall on the right; Pet_Sleep: head on the left, like Asleep).
  make() -> every B7 clip plus the new ones"""
import math
import numpy as np
import b8_model as P8                     # first: adds the bones of nose and cheeks
import b7_clips as N7, b6_clips as N6, b5_clips as N5
import b1_monkey as M, b1_moves as V, b2_clips as K, b3_clips as N
from b1_monkey import A, unit, smooth
from b1_moves import key, rad, Rx, Ry, Rz, PI
from b3_clips import B, mix, feet, hand, squash, osc, ring, look, track, tail, once, ground, FPS, STAND, SITY, SITZ, O, Zz
from b4_clips import take, win, like, at_head, stand, relaxed, ARMS
CRUMBS = N.CRUMBS; IX, REST, SG = M.IX, V.REST, V.SG; _b7 = N7.make
LEGS = ('foot', 'toe', 'sole', 'kpole')
# a face may also ask for: blush 0..1, pout 0..1 (the corners of the mouth go down), nose = (sideways, up, size), ear = degrees of the two ears (L, R)
_face = V.apply_face
def apply_face(R, H, S, f, t):
    _face(R, H, S, f, t); Rh, ph = R[IX['head']], H[IX['head']]; x, z, k = f.get('nose', (0., 0., 1.)); R[IX['nose']] = Rh; H[IX['nose']] = ph + Rh @ (REST[IX['nose']] - REST[IX['head']] + A(x, 0, z)); S[IX['nose']] = k
    if f.get('pout', 0) > 0:
        k = 1 - 2 * f['pout']; b = IX['mouthS']; S[b] = np.broadcast_to(S[b], 3) * A(1 - .25 * f['pout'], 1, max(abs(k), .12))
        if k < 0: n = M.front(M.MC, M.MR, 0., .645, 0.)[1].reshape(3); R[b] = Rh @ (2 * np.outer(n, n) - np.eye(3)); H[b] = H[b] + Rh @ A(0, 0, .012 * -k)
    for s in 'LR': b = IX[f'blush_{s}']; R[b] = Rh; H[b] = ph + Rh @ (REST[b] - REST[IX['head']]); S[b] = max(1e-4, f.get('blush', 0.))
V.apply_face = apply_face
class Follow(V.Follow):      # the ears still swing by themselves; a touched one gets a push
    push = None
    def step(s, R, H, t, dt):
        super().step(R, H, t, dt)
        if Follow.push:
            Rh = R[IX['head']]
            for n, a in zip(('ear_L', 'ear_R'), Follow.push(t)): g = 1 if n[-1] == 'L' else -1; R[IX[n]] = R[IX[n]] @ Ry(rad(-g * a)) @ Rz(rad(g * a * .5))
V.Follow = Follow
def loop(T, pose, face, tl, **k): return K.loop(T, FPS, pose, face, tl, **k)
def faced(rows, blinks=(), blush=lambda t: 0., nose=None, pout=lambda t: 0.):
    def f(t):
        r = track(t, rows, blinks); r['blush'] = float(blush(t)); r['pout'] = float(pout(t))
        if nose: r['nose'] = nose(t)
        return r
    return f

# ---------------------------------------------------------------- petting
BLISS = look('H', mouth='S', brow=.7)
def pet_head():      # closed eyes, the head rises into the hand and rolls under it, shoulders up, toes in
    T = 2.4
    def pose(t):
        w = 2 * PI * t / T; s, c = math.sin(w), math.cos(w); r = math.sin(2 * w); p = B((.022 * s, 0, STAND + .006 + .008 * r), (6 * s, -1, 4.5 * s), (-3 * s, -5 - 2 * r, 5 * s)); p['head'][:] = (9 * math.sin(w - .5), -10 - 4 * math.sin(2 * w - .5), 13 * math.sin(w - .35)); feet(p, turn=6, side=.078)
        h = like(p); h['shrug'][:] = .030 + .012 * r
        for i in (0, 1): V.arm(p, i, (.085, -.105 - .008 * r, -.150 + .012 * r + .010 * s * SG[i]), (.35, -.75, -.25), (-.2, -.2, -1), (.9, .4, -.2))
        p['shrug'][:] = h['shrug']; p['curl'][:] = .35 + .20 * r; squash(p, .020 * -r); return p
    return loop(T, pose, faced([(-1, BLISS)], blush=lambda t: .80 + .10 * math.sin(4 * PI * t / T)), tail([(0, 'party')], 2 / T, 9, 22), fx=lambda t, q: ground(q))
def pet_cheek():     # leans its cheek to the right side of the screen, one hand comes up as if to hold the finger there
    T = 2.4
    def pose(t):
        w = 2 * PI * t / T; s = math.sin(w); r = math.sin(2 * w); p = B((.030 + .012 * s, 0, STAND - .004 + .006 * r), (3 + 3 * s, 0, 7 + 2 * s), (-2 + 2 * s, -4 - 1.5 * r, 7 + 2 * s)); p['head'][:] = (-5 + 5 * s, -5 + 3 * math.sin(2 * w - .6), 21 + 5 * math.sin(w - .5)); feet(p); V.swingarm(p, 1, 7 + 5 * s, 20 + 3 * s, 32)
        h = like(p); V.arm(h, 0, (.105 + .008 * s, -.150, .030 + .010 * r), (.10, -.15, .95), (-.85, .40, 0), (.85, -.25, -.6)); h['shrug'][0] = .045; [p[n].__setitem__(0, h[n][0]) for n in ARMS]; p['curl'][:] = (.25 + .15 * r, .25); squash(p, -.010 * r); return p
    return loop(T, pose, faced([(-1, BLISS)], blush=lambda t: 1.05 + .10 * math.sin(4 * PI * t / T)), tail([(0, 'party')], 2 / T, 8, 20), fx=lambda t, q: ground(q))
LAUGH = 3.75
def tickle():        # doubles up with laughter, holds its belly, steps from foot to foot
    T = 1.6
    def pose(t):
        w = 2 * PI * t / T; s = math.sin(w); l = math.sin(w - .5); g = math.sin(6 * w); q = abs(math.sin(w)); p = B((.030 * s, 0, STAND - .030 + .012 * q + .005 * g), (15 * l, 11 + 5 * math.sin(2 * w), 8 * s), (-12 * l, 7 + 2.5 * g, 7 * s)); p['head'][:] = (-10 * math.sin(w - .8), -13 + 4 * math.sin(2 * w - .7) + 2.5 * g, -12 * math.sin(w - .7)); feet(p, side=.080, turn=4)
        for i in (0, 1):
            k = max(0., -SG[i] * s) ** 1.6; p['foot'][i] += A(SG[i] * .020 * k, -.055 * k, .070 * k); p['toe'][i] = unit(p['toe'][i] + A(0, -.1, .55) * k); p['sole'][i] = unit(p['sole'][i] + A(0, -.45, 0) * k); p['kpole'][i] = p['kpole'][i] + A(-SG[i] * .25, 0, .3) * k
            V.arm(p, i, (-.050 + .012 * g * SG[i], -.150, -.112 + (.030 if i else -.022) + .010 * l * SG[i]), (-.90, -.25, -.10), (-.15, .95, 0), (.9, -.15, -.45))
        p['shrug'][:] = .030 + .008 * g; p['curl'][:] = .15 + .12 * g; squash(p, .018 * g + .015 * math.sin(2 * w)); return p
    f = faced([(-1, look('H', mouth='O', mo=1.0, brow=1.1))], blush=lambda t: .75); return loop(T, pose, lambda t: dict(f(t), mo=.90 + .20 * math.sin(2 * PI * LAUGH * t)), tail([(0, 'party')], 2 / T, 10, 24), fx=lambda t, q: ground(q))
def pet_sit():
    T = 2.4
    def pose(t):
        w = 2 * PI * t / T; r = math.sin(2 * w); p = N.sit_pose(t, w); p['hip'][1] -= 2; p['chest'][1] -= 8 + 2 * r; p['chest'][2] += 3 * math.sin(w); p['head'][:] = (9 * math.sin(w - .5), -6 - 4 * math.sin(2 * w - .5), 13 * math.sin(w - .35)); squash(p, -.016 * r); p['shrug'][:] = .02
        for i in (0, 1): p['toe'][i] = unit(p['toe'][i] + A(.22 * SG[i] * r, 0, 0))
        return p
    return loop(T, pose, faced([(-1, BLISS)], blush=lambda t: .85), tail([(0, 'sit')], 2 / T, 7, 12), fx=lambda t, q: ground(q, None, 1.15))
def pet_cling():
    T = 2.4
    def pose(t):
        w = 2 * PI * t / T; s = math.sin(w); r = math.sin(2 * w); p = V.P_climb(0, K.C0); d = A(-K.CX, 0, K.HIPZ - V.climb_z(K.C0)); [p.__setitem__(n, p[n] + d) for n in ('pos', 'foot', 'hand')]
        p['pos'] += A(-.024, 0, -.014 + .007 * r); p['chest'][1] += 2 * r - 2; p['hip'][0] -= 12; p['head'][:] = (-48 + 8 * s, -9 - 4 * math.sin(2 * w - .5), 11 * math.sin(w - .4)); return p
    return loop(T, pose, faced([(-1, BLISS)], blush=lambda t: .85), K.tail('hang', 11, 8, lambda t: 2 * PI * t / T * 2), pivot=lambda p: A(K.EDGE, 0, p['pos'][2]))
def pet_chill():     # on its back with the headphones on: rolls its head into the hand
    T = 4.0
    def pose(t): w = 2 * PI * t / T; p = N5.chill_pose(t, T); p['head'] += A(4 * math.sin(2 * w - .4), -5 - 3 * math.sin(4 * w - .5), 11 * math.sin(2 * w - .3)); return p
    return loop(T, pose, faced([(-1, BLISS)], blush=lambda t: .85), N5.ltail(), fx=lambda t, q: ground(q, None, 1.5))
def pet_sleep():     # sleeps on, smiles, snuggles deeper and stretches its toes
    T = 4.4
    def pose(t):
        w = 2 * PI * t / T; b = -math.sin(w); p = N.lie_pose(t, b); g = .5 - .5 * math.cos(w); p['head'][:] += (5 * math.sin(w - .3), -5 * g, -4 * g); p['chest'][1] += 3 * g; p['shrug'][:] += .018 * g; p['foot'][0] += A(.020, 0, .010) * g * math.sin(3 * w) ** 2; p['curl'][:] += .25 * g; return p
    return loop(T, pose, faced([(-1, look('Z', mouth='S', brow=1.0))], blush=lambda t: .95), tail([(0, 'lie')], 2 / T, 7, 9), fx=lambda t, q: ground(q, None, 1.55))
def pet_end():       # a deep happy breath, eyes open, a look with big eyes and a tilted head
    T = 1.9
    def pose(t):
        g = win(t, .30, .62, 1.42, 1.80); up = win(t, .05, .32, .40, .70); w = osc(t, .9); p = B((.010 * g, 0, STAND + .014 * up - .004 * g + .003 * w), (2 * g, 1 - 2 * up, 2 * g), (-2 * g, -2 - 8 * up + 1.5 * w * g, 3 * g)); p['head'][:] = (3 * g, -8 * up - 5 * g, 13 * g + 2 * w * g); feet(p); relaxed(p, t); h = like(p); h['shrug'][:] = .030 * g
        for i in (0, 1): V.arm(h, i, (-.030, -.150, -.105 + .006 * w), (-.55, -.45, .55), (-.8, .5, -.1), (.85, .3, -.6))
        q = mix(p, h, g); take(p, q); p['curl'][:] = .2 + .2 * g; squash(p, -.030 * up + .020 * ring(t, .55)); return p
    return once(T, pose, faced([(-1, BLISS), (.42, look(mouth='S', brow=1.1, wide=1.07)), (1.50, O)], (1.05,), blush=lambda t: .85 * (1 - float(smooth(.9, 1.8, t)))), tail([(0, 'party'), (T, 'stand')], 1.3, 8, 18), fx=lambda t, q: ground(q, 0.))

# ---------------------------------------------------------------- one tap
def nose_tap():      # both eyes squeeze shut, the nose wiggles, the head shakes it off
    T = 1.15
    def pose(t):
        hit = math.exp(-((t - .08) / .06) ** 2); s = win(t, .10, .22, .55, .80); p = stand(t); p['pos'] += A(0, .012 * hit + .006 * s, -.010 * hit); p['chest'][1] -= 5 * hit + 2 * s; p['head'][:] = (9 * math.sin(2 * PI * 4.2 * (t - .30)) * win(t, .32, .42, .66, .86), -13 * hit - 6 * s, 3 * math.sin(2 * PI * 4.2 * (t - .30) + 1) * s); h = like(p); h['shrug'][:] = .035
        for i in (0, 1): V.arm(h, i, (.100, -.095, -.055), (.45, -.55, .65), (0, -.9, -.3), (.85, .3, -.5))
        take(p, mix(p, h, .8 * s)); p['curl'][:] = .2 + .35 * s; squash(p, .035 * hit - .02 * ring(t, .16)); return p
    wig = lambda t: (.0075 * math.sin(2 * PI * 7 * t) * win(t, .14, .22, .60, .78), .004 * math.sin(2 * PI * 7 * t + 1.2) * win(t, .14, .22, .60, .78) + .003 * win(t, .02, .07, .10, .16), 1 + .30 * math.exp(-((t - .07) / .05) ** 2) + .10 * win(t, .14, .22, .60, .78))
    return once(T, pose, faced([(-1, O), (.03, look('Z', mouth='S', brow=-1.2)), (.80, look(brow=.9, wide=1.05)), (1.02, O)], (), nose=wig), tail([(0, 'stand')], 1.2, 6, 12), fx=lambda t, q: ground(q, 0.))
def ear_tap():       # the ear on the right side of the screen flaps, the monkey looks where that came from
    T = 1.15
    def pose(t):
        hit = math.exp(-((t - .08) / .06) ** 2); g = win(t, .14, .36, .74, 1.05); p = stand(t); p['pos'] += A(-.010 * g, 0, 0); p['hip'][2] -= 2 * g; p['chest'][2] -= 3 * g; p['head'][:] = (20 * g, -7 * g, -11 * hit - 9 * g + 5 * ring(t, .12, 4.5, 6)); squash(p, .02 * hit); return p
    Follow.push = lambda t: (46 * math.exp(-max(0, t - .02) * 3.4) * math.sin(2 * PI * 5.2 * max(0, t - .02)), 0.)
    try: return once(T, pose, faced([(-1, O), (.10, look(mouth='O', mo=.35, brow=1.3, wide=1.08)), (.46, look(mouth='S', brow=1.0, wide=1.04)), (.98, O)], (.09, .70)), tail([(0, 'stand')], 1.2, 7, 14), fx=lambda t, q: ground(q, 0.))
    finally: Follow.push = None
def belly_tap():     # bends over the finger, both hands jump to the belly, a short laugh
    T = 1.35
    def pose(t):
        hit = math.exp(-((t - .09) / .065) ** 2); g = win(t, .07, .22, .82, 1.18); s = math.sin(2 * PI * 4.4 * t) * win(t, .2, .3, .75, .95); p = stand(t); p['pos'] += A(0, .020 * hit, -.022 * hit - .012 * g + .006 * s); p['hip'][1] += 9 * hit + 6 * g; p['chest'][1] += 11 * hit + 4 * g + 3 * s; p['chest'][0] += 4 * osc(t, 1.4) * g; p['head'][:] = (-4 * osc(t, 1.4) * g, 6 * hit - 9 * g + 3 * s, 8 * math.sin(2 * PI * 1.4 * t) * g); h = like(p); h['shrug'][:] = .025
        for i in (0, 1): V.arm(h, i, (-.045, -.150, -.125 + (.030 if i else -.022) + .008 * s), (-.90, -.25, -.10), (-.15, .95, 0), (.9, -.15, -.45))
        take(p, mix(p, h, g)); p['curl'][:] = .2; squash(p, .045 * hit + .014 * s - .02 * ring(t, 1.10)); return p
    f = faced([(-1, O), (.06, look('H', mouth='O', mo=1., brow=1.)), (.95, look('H', mouth='S', brow=.8)), (1.18, O)], (), blush=lambda t: .5 * win(t, .1, .3, .9, 1.3)); return once(T, pose, lambda t: dict(f(t), **(dict(mo=.82 + .22 * math.sin(2 * PI * 4.4 * t)) if .14 < t < .93 else {})), tail([(0, 'stand'), (.4, 'party'), (T, 'stand')], 1.8, 8, 16), fx=lambda t, q: ground(q, 0.))
def foot_tap():      # pulls the foot on the right side of the screen up, stands on the other one, shakes it, puts it down
    T = 1.40
    def pose(t):
        g = win(t, .03, .20, .92, 1.16); sh = math.sin(2 * PI * 5.5 * t) * win(t, .26, .36, .74, .92); p = stand(t); p['pos'] += A(-.052 * g, 0, .006 * g + .006 * osc(t, 2.2) * g); p['hip'][2] -= 7 * g; p['hip'][0] -= 6 * g; p['chest'][2] += 12 * g; p['head'][:] = (13 * g, 17 * g - 5 * win(t, .7, .9, 1.0, 1.2), 5 * g + 2 * sh)
        k = g; p['foot'][0] += A(.030 * k + .006 * sh, -.105 * k, .150 * k + .040 * math.sin(PI * k)); p['toe'][0] = unit(p['toe'][0] * (1 - .6 * k) + A(.25 + .35 * sh, -.55, .75) * k); p['sole'][0] = unit(p['sole'][0] * (1 - k) + A(.1, -.85, -.35) * k); p['kpole'][0] = p['kpole'][0] + A(.55, -.2, .35) * k
        h = like(p); h['shrug'][:] = .02; V.arm(h, 0, (.175, -.060, .020 + .02 * sh), (.75, -.2, .45), (0, -.8, -.5), (.6, .5, -.6)); V.arm(h, 1, (.190, -.030, .065 - .02 * sh), (.80, -.1, .55), (0, -.8, -.5), (.6, .5, -.6)); take(p, mix(p, h, g)); p['curl'][:] = .2 - .3 * g; squash(p, -.015 * g + .035 * math.exp(-((t - 1.18) / .06) ** 2)); return p
    return once(T, pose, faced([(-1, O), (.05, look(mouth='O', mo=.62, brow=1.5, wide=1.09)), (.50, look('H', mouth='S', brow=.9)), (.98, look(brow=.7, wide=1.03)), (1.25, O)], ()), tail([(0, 'stand'), (.3, 'party'), (T, 'stand')], 1.6, 8, 14), fx=lambda t, q: ground(q, 0.))
def tail_tap():      # a little jump with a start, then it looks back over its shoulder at its tail, and laughs about itself
    T = 1.95; U0, U1, UP = .10, .36, .060; hy = lambda t: 4 * UP * (lambda s: s * (1 - s))(float(np.clip((t - U0) / (U1 - U0), 0, 1)))
    def pose(t):
        air = win(t, U0 - .03, U0 + .05, U1 - .05, U1 + .02); land = math.exp(-((t - U1 - .06) / .06) ** 2); g = win(t, .40, .66, 1.12, 1.45); p = stand(t); p['pos'][2] += hy(t) + .012 * air - .030 * land; p['hip'][0] += 15 * g; p['chest'][:] += (10 * g, 5 * land - 6 * air, 0); p['head'][:] = (24 * g, 13 * g + 6 * land - 8 * air, 6 * g); p['foot'][:, 2] += hy(t); h = like(p); h['shrug'][:] = .05 * air
        for i in (0, 1): V.arm(h, i, (.185, -.070, .060 * air - .06 * g), (.75, -.15, .55 - .7 * g), (0, -.9, -.3), (.65, .4, -.6))
        take(p, mix(p, h, max(air, .75 * g))); p['curl'][:] = .2 - .45 * air; squash(p, -.05 * air + .055 * land - .02 * ring(t, .48)); return p
    return once(T, pose, faced([(-1, O), (.04, look(mouth='O', mo=.95, brow=1.6, wide=1.10)), (.62, look(mouth='O', mo=.35, brow=1.2, wide=1.05)), (1.18, look('H', mouth='S', brow=.9)), (1.70, O)], (.80,)), tail([(0, 'stand'), (.12, 'air'), (.55, 'party'), (T, 'stand')], 2.2, 12, 22), fx=lambda t, q: ground(q, 0., 1 - 1.5 * hy(t)))

# ---------------------------------------------------------------- too many taps
CROSS = 1.0
def crossed(p, t):
    """arms folded in front of the chest, the left one on top"""
    b = .004 * osc(t, .5); p['shrug'][:] = .022
    V.arm(p, 0, (-.098, -.160, -.072 + b), (-.96, -.02, .22), (-.1, .98, 0), (.95, -.25, -.35)); V.arm(p, 1, (-.090, -.128, -.098 + b), (-.96, .05, .05), (-.1, .98, 0), (.95, -.25, -.45)); p['curl'][:] = .3; return p
HUFF = look(open=.62, mouth='S', brow=-1.7); AWAY = look('Z', mouth='S', brow=-1.7)
def sulking(t):      # turned to the left side of the screen, nose in the air
    b = osc(t, .5); p = B((-.010, 0, STAND + .004 * b), (-34, 0, -1), (-10, -5 - 1.8 * b, 0)); p['head'][:] = (-10, -15 - 1.5 * osc(t, .5, -.1), -5); feet(p, turn=10); return crossed(p, t)
def sulk_in():       # stamps its foot, folds its arms, turns away with a jerk
    T = 1.70
    def pose(t):
        up = win(t, .10, .26, .32, .38); hit = math.exp(-((t - .42) / .055) ** 2); a = stand(t); a['pos'] += A(-.022 * up, 0, .006 * up - .020 * hit); a['chest'][1] += 6 * hit; a['head'][:] = (0, 8 * up + 11 * hit + 4 * win(t, .05, .2, .9, 1.1), 0); a['foot'][0] += A(0, -.030, .095) * up; a['kpole'][0] = a['kpole'][0] + A(.2, 0, .4) * up
        for i in (0, 1): V.arm(a, i, (.075, -.045 - .02 * hit, -.195 + .045 * up - .02 * hit), (.18, -.35, -.9), (-1, 0, 0), (.6, .8, 0))
        a['curl'][:] = .9; s = stand(t); g0 = float(smooth(0, .12, t)); p = mix(s, a, g0); c = like(p); crossed(c, t); f = float(smooth(.52, .86, t)); take(p, mix(p, c, f)); p['curl'] = a['curl'] * (1 - f) * g0 + .3 * f; p['hand'][:, 1] -= .05 * math.sin(PI * f); k = float(key(t, [(0, 0), (.92, 0), (1.02, -.06), (1.26, 1.08), (1.42, 1.), (T, 1)])); p = mix(p, sulking(t), k) if t > .92 else p; squash(p, .05 * hit - .02 * ring(t, .48) - .012 * ring(t, 1.25)); return p
    return once(T, pose, faced([(-1, O), (.08, HUFF), (1.08, AWAY)], (), pout=lambda t: smooth(.10, .34, t)), tail([(0, 'stand')], 1.6, 9, 14), fx=lambda t, q: {**ground(q, 0.), **N.puff((t - .42) / .5, .09, .45)})
def sulk():          # taps its foot, and twice it peeks with one eye whether somebody is still looking
    T = 6.0
    def pose(t):
        w = 2 * PI * t / T; b = math.sin(6 * w); p = sulking(0); p['pos'][2] += .004 * b; p['chest'][1] -= 1.8 * b; g = win(t % T, 2.55, 2.75, 3.70, 3.90); p['head'][:] += (24 * g, 5 * g, 3 * math.sin(w)); k = max(0, math.sin(2 * PI * 2.5 * t)) * win(t % T, .5, .7, 2.1, 2.3) + max(0, math.sin(2 * PI * 2.5 * t)) * win(t % T, 4.3, 4.5, 5.5, 5.7); a = rad(24 * k); p['toe'][0] = unit(p['toe'][0] * math.cos(a) + A(0, 0, math.sin(a))); p['sole'][0] = unit(p['sole'][0] * math.cos(a) + A(0, -1, 0) * math.sin(a)); p['foot'][0][2] += .012 * k; p['hand'] += A(0, 0, .003 * b); return p
    def face(t): t = t % T; return dict(track(t + 1, [(-1, AWAY), (3.60, look(open=.60, mouth='S', brow=-1.3)), (4.62, AWAY)], ()), pout=1.)
    return loop(T, pose, face, tail([(0, 'stand')], 4 / T, 8, 18), fx=lambda t, q: ground(q, 0.))
def sulk_out():      # peeks, thinks about it, lets its arms fall, turns back and smiles
    T = 2.30
    def pose(t):
        a = sulking(t); g = win(t, .08, .30, .62, .80); a['head'][:] += (26 * g, 7 * g, 0); s = stand(t); k = float(key(t, [(0, 0), (.80, 0), (1.18, 1.05), (1.34, 1), (T, 1)])); f = float(smooth(.92, 1.30, t)); p = mix(a, s, k); q = mix(a, s, f); rel = like(p); crossed(rel, t); lo = like(p); relaxed(lo, t); take(p, mix(rel, lo, f)); p['hand'][:, 1] -= .045 * math.sin(PI * f); sg = win(t, .82, 1.02, 1.10, 1.36); p['chest'][1] += 5 * sg; p['head'][:] += (0, 6 * sg - 5 * win(t, 1.4, 1.6, 1.9, 2.2), 12 * win(t, 1.36, 1.62, 1.90, 2.20)); squash(p, .025 * sg - .015 * ring(t, 1.30)); return p
    return once(T, pose, faced([(-1, AWAY), (.10, look(open=.72, mouth='S', brow=-.2)), (.88, look(open=.95, mouth='S', brow=1.2)), (1.38, look('H', mouth='S', brow=.9)), (2.05, O)], (.60,), pout=lambda t: 1 - smooth(.95, 1.30, t), blush=lambda t: .6 * win(t, 1.2, 1.5, 1.8, 2.25)), tail([(0, 'stand'), (1.4, 'party'), (T, 'stand')], 1.0, 8, 16), fx=lambda t, q: ground(q, 0.))

# ---------------------------------------------------------------- everything together
PLAIN = dict(Pet_Head=pet_head, Tickle=tickle, Pet_Sit=pet_sit, Pet_Chill=pet_chill, Pet_End=pet_end, Nose_Tap=nose_tap, Belly_Tap=belly_tap, Tail_Tap=tail_tap, Sulk_In=sulk_in, Sulk=sulk, Sulk_Out=sulk_out)
SIDED = dict(Pet_Cheek=pet_cheek, Pet_Cling=pet_cling, Pet_Sleep=pet_sleep, Ear_Tap=ear_tap, Foot_Tap=foot_tap)
NEW = [*PLAIN, *(f'{n}_{s}' for n in SIDED for s in 'RL')]
def make(only=None):
    out = _b7([n for n in only if n not in NEW] or ['-']) if only else _b7()
    for n, f in PLAIN.items():
        if not only or n in only: out[n] = N6.rest(f())
    for n, f in SIDED.items():
        if not only or {n + '_R', n + '_L'} & set(only): c = N6.dress(f(), None, N6.breath_cover()) if n == 'Pet_Sleep' else N6.rest(f()); out[n + '_R'] = c; out[n + '_L'] = N6.mirror(c)
    return out
N6.make = make
if __name__ == '__main__':
    import sys
    for n, c in make(sys.argv[1:] or NEW).items():
        if n.endswith('_L'): continue
        H = np.array([q['H'] for q in c['frames']]); m = np.array([q['miss'] for q in c['frames']]).max(0); ix = [i for b, i in IX.items() if b[:3] in ('hip', 'che', 'hea', 'arm', 'leg', 'foo', 'han', 'tai')]; j = np.abs(np.diff(H[:, ix], 2, axis=0)).max(2); q = np.argsort(-j.max(1))[:3]
        print(f"{n:12s} {c['times'][-1]:.2f} s  out of reach hand {m[:2].max():.3f} foot {m[2:].max():.3f}  sharpest", [(round(c['times'][i + 1], 2), M.NAMES[ix[j[i].argmax()]], round(float(j[i].max()), 3)) for i in q])
