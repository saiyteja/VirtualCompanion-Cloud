"""Blue monkey, stage B11: playing with toys (milestone 8 of the app). "_R" clips play to the right.
  Ready         bounces on its knees and waits for the toy
  Kick          kicks a ball that lies beside its foot            KICK = contact
  Ball_Pick     bends down, picks the ball up, shows it           TAKE = from here on the ball is part of the clip
  Ball_Carry    walks with the ball in its arms (as fast as Walk)
  Ball_Throw    throws it up to the side                          THROW = it leaves the hands
  Header        jumps and heads something that comes from above   HEAD = contact; the window travels
  Balloon_Blow  blows a balloon up and lets it go                 RELEASE = it leaves the hands
  Bubble_Blow   blows soap bubbles through a wand                 BLOWS = times at which bubbles leave the ring
  Startle       the balloon has popped: a big fright, then it laughs
  make() -> every B10 clip plus the new ones"""
import math
import numpy as np
import b10_clips as N10                  # first: bones and clips of all stages before
import b6_clips as N6, b2_clips as K, b3_clips as N, b11_model as P11
import b1_monkey as M, b1_moves as V
from b1_monkey import A, unit, smooth
from b1_moves import key, rad, Rx, Ry, Rz, PI
from b3_clips import B, mix, feet, hand, squash, osc, ring, look, tail, once, ground, STAND, O
from b4_clips import take, win, like, at_head, stand, relaxed, ARMS
from b8_clips import faced, loop
from b10_clips import bump, BACK
IX, SG = M.IX, V.SG; _b10 = N6.make; EYE3 = np.eye(3)
for n in P11.PIECES: K.FX[n] = A(0, 0, 0)
BR = P11.BALL_R; KICK, TAKE, THROW, HEAD, RELEASE = .42, .30, .46, .47, 3.16; BLOWS = (1.20, 1.45, 2.20, 2.45, 3.20, 3.45)
KICK_AT = A(.345, -.05, BR); PICK_AT = A(0, -.215, BR + .028); HOP = .165
hands_off = lambda p, t, a=8, out=20, bend=26: [V.swingarm(p, i, a, out, bend) for i in (0, 1)]
def hold(p, c, r=BR, w=1., high=0.):
    """both hands at the sides of a ball with its middle at c (place on the screen)"""
    Rc = V.body(p)[1]; x = Rc @ A(1, 0, 0)
    for i in (0, 1): hand(p, i, c + x * SG[i] * r * .80 + A(0, .030, -.030 + .01 * high), (-.20 * SG[i], -.80, .25 + .5 * high), (-SG[i], -.1, .1), (.9 * SG[i], .35, -.45 + .3 * high), w)

def ready():
    T = 1.6
    def pose(t):
        b = math.cos(4 * PI * t / T); s = math.sin(2 * PI * t / T); p = B((.018 * s, 0, .288 - .016 * b), (4 * s, 8 + 2 * b, 3 * s), (-3 * s, 2 + 2 * b, -4 * s)); p['head'][:] = (5 * s, -14 - 4 * math.cos(4 * PI * t / T - .6), -5 * math.sin(2 * PI * t / T - .5)); feet(p, side=.096)
        for i in (0, 1): V.arm(p, i, (.085 + .012 * b, -.125, -.085 + .018 * math.cos(4 * PI * t / T - .5)), (.15, -.80, .45), (-.8, -.2, .4), (.85, .5, -.25))
        p['curl'][:] = .05; squash(p, .020 * b); return p
    return loop(T, pose, faced([(-1, look(mouth='S', brow=1.0, wide=1.07))], (1.05,)), K.tail('stand', 7, 16, lambda t: 2 * PI * 2 * t / T), fx=lambda t, q: ground(q, 0.))

def kick():
    T = 1.25
    def pose(t):
        back = win(t, .06, .26, .30, KICK); go = win(t, .32, .50, .66, .96); lean = key(t, [(0, 0), (.24, -1), (KICK, .8), (.58, 1), (.95, 0), (T, 0)]); z = key(t, [(0, STAND), (.22, .298), (KICK, .322), (.56, .326), (.86, .300), (T, STAND)])
        p = B((-.030 * win(t, .08, .28, .80, 1.05), 0, z), (26 * win(t, 0, .25, .75, 1.1), 2 - 6 * lean, -7 * lean), (-22 * win(t, .05, .26, .30, .44) + 16 * go, -3 - 3 * lean, 5 * lean)); feet(p); i = 0; w = win(t, .04, .16, .88, 1.06)
        rows = [(0, (.085, 0, .045)), (.14, (.02, .04, .13)), (.26, (-.075, .075, .150)), (KICK, (.205, -.045, .100)), (.54, (.275, -.065, .185)), (.68, (.240, -.060, .150)), (.90, (.110, -.02, .070)), (1.06, (.085, 0, .045)), (T, (.085, 0, .045))]; at = A(*(key(t, [(a, b[k]) for a, b in rows]) for k in range(3))); pit = key(t, [(0, 0), (.24, -46), (KICK, -4), (.54, 34), (.75, 16), (1.0, 0), (T, 0)]); q = like(p); V.stand_foot(q, i, 0, 62, 0., pit, 0.)
        for n in ('toe', 'sole', 'kpole'): p[n][i] = p[n][i] * (1 - w) + q[n][i] * w
        p['foot'][i] = p['foot'][i] * (1 - w) + at * w
        V.swingarm(p, 0, key(t, [(0, 6), (.25, 48), (.55, -42), (T, 5)]), key(t, [(0, 20), (.5, 44), (T, 19)]), 30); V.swingarm(p, 1, key(t, [(0, 6), (.25, -46), (.55, 52), (T, 5)]), key(t, [(0, 20), (.5, 48), (T, 19)]), 34)
        p['head'][:] = (-4 * w + 14 * go, 8 * win(t, .05, .2, KICK, .6) - 9 * go, 4 * lean); squash(p, .03 * back - .04 * bump(t, .52, .08) + .04 * bump(t, .98, .05)); return p
    return once(T, pose, faced([(-1, look(mouth='S', brow=1.0, wide=1.05)), (.10, look(mouth='S', brow=-.7)), (KICK, look('H', mouth='O', mo=1.0, brow=1.2)), (1.05, look(mouth='S', brow=1.0, wide=1.07))]), tail([(0, 'stand'), (.5, 'party'), (T, 'stand')], 1.6, 8, 16), fx=lambda t, q: ground(q, 0.))

UP = A(0, -.215, .470)
def picked(t): u = float(smooth(.56, .98, t)); show = win(t, 1.02, 1.20, 1.50, 1.74); return PICK_AT + (UP - PICK_AT) * u + A(0, -.035 * math.sin(PI * u), .060 * show)
def ball_pick():
    T = 1.90
    def pose(t):
        d = win(t, .06, .40, .56, .92); show = win(t, 1.02, 1.20, 1.50, 1.74); p = B((0, .035 * d, STAND - .128 * d - .008 * bump(t, 1.0, .07) + .010 * show), (0, 1 + 27 * d, 0), (0, -2 + 30 * d - 9 * show, 0)); p['head'][:] = (0, -16 * d - 5 * show + 7 * win(t, 0, .12, .25, .45), 7 * osc(t, 1.5) * show); feet(p, side=.085 + .020 * d); relaxed(p, t); g = float(smooth(.12, .46, t)); p['reach'][:] = 1.45; q = like(p); q['reach'][:] = 1.45; q['shrug'][:] = .03 * d + .012; hold(q, picked(t)); take(p, q, w=g)
        for i in (0, 1): p['hand'][i][0] += SG[i] * .055 * math.sin(PI * g)
        p['curl'][:] = .15 + .15 * g; squash(p, .035 * d - .035 * bump(t, .92, .08)); return p
    fx = lambda t, q: {**ground(q, 0.), **({'ball': (picked(t), Rx(rad(-14 * float(smooth(.56, 1.0, t)))), 1.)} if t >= TAKE - .001 else {})}
    return once(T, pose, faced([(-1, look(mouth='S', brow=1.0, wide=1.05)), (.15, look(mouth='S', brow=.8)), (.92, look('H', mouth='O', mo=1.0, brow=1.2)), (1.62, look(mouth='S', brow=.8))], (.52,)), tail([(0, 'stand'), (1.0, 'party'), (T, 'stand')], 1.8, 8, 16), fx=fx)

def carried(q, dz=0.):
    a, b = IX['hand_L'], IX['hand_R']; f = q['R'][IX['chest']] @ A(0, -1, 0); return (q['H'][a] + q['H'][b]) / 2 + f * .030 + A(0, 0, .030 + dz)
def ball_carry():
    base = K.walk_loop; w0 = N.make(['Walk_R'])['Walk_R'] if False else None; T = 4 * V.T; v = V.STRIDE / V.T; t0 = (12. * V.STRIDE - 40.5 * V.STRIDE + V.XE - V.XS) / v + V.STOP
    def pose(t):
        p = V.P_walk(t + t0); d = A(-V.walk_x(t + t0), 0, 0); p['pos'] += d; p['foot'] += d; p['hand'] += d; p.setdefault('shrug', np.zeros(2)); p.setdefault('reach', np.array([1.30, 1.30])); p['reach'][:] = 1.35; s = math.cos(4 * PI * t / V.T)
        for i in (0, 1): V.arm(p, i, (-.010, -.185, -.085 + .006 * s), (-.20, -.80, .25), (-1, -.1, .1), (.9, .35, -.45))
        p['curl'][:] = .3; return p
    return loop(T, pose, faced([(-1, look(mouth='S', brow=.9, wide=1.04))], (1.9,)), K.tail('stand', 5, 9, lambda t: 4 * PI * t / V.T), fx=lambda t, q: {**ground(q), 'ball': (carried(q), q['R'][IX['chest']], 1.)})

def thrown(t): return A(*(key(t, [(a, b[k]) for a, b in ((0, UP), (.24, (-.030, -.215, .300)), (THROW, (.130, -.185, .690)))]) for k in range(3)))
def ball_throw():
    T = 1.30
    def pose(t):
        d = win(t, .04, .24, .28, THROW); u = win(t, .30, THROW, .62, 1.0); p = B((.02 * u - .012 * d, 0, STAND - .060 * d + .018 * u), (14 * u - 8 * d, 2 + 12 * d - 5 * u, 3 * u), (10 * u - 8 * d, -2 + 12 * d - 11 * u, 4 * u)); p['head'][:] = (6 * u, 4 * d - 14 * u, 6 * u); feet(p, side=.090); hands_off(p, t); p['reach'][:] = 1.45; q = like(p); q['reach'][:] = 1.45; q['shrug'][:] = .010 + .055 * u; c = thrown(min(t, THROW)) + A(.02, 0, .05) * float(smooth(THROW, .62, t)); hold(q, c, high=u); open_ = .05 * float(smooth(THROW - .02, .62, t))
        for i in (0, 1): q['hand'][i][0] += SG[i] * open_
        take(p, q, w=1 - float(smooth(.66, 1.06, t))); p['curl'][:] = .3 - .5 * float(smooth(THROW - .04, THROW + .06, t)) * (1 - float(smooth(.8, 1.1, t))) - .1 * float(smooth(.9, 1.2, t)); squash(p, .05 * d - .05 * bump(t, THROW, .08) + .03 * bump(t, 1.02, .06)); return p
    return once(T, pose, faced([(-1, look(mouth='S', brow=.8)), (.10, look(mouth='S', brow=-.4)), (THROW - .06, look('H', mouth='O', mo=1.05, brow=1.2)), (1.0, look(mouth='S', brow=1.0, wide=1.07))]), tail([(0, 'stand'), (.5, 'party'), (T, 'stand')], 1.8, 8, 16), fx=lambda t, q: {**ground(q, 0.), **({'ball': (thrown(t), Rx(rad(-14 * (1 - float(smooth(.2, THROW, t))))), 1.)} if t <= THROW + .01 else {})})

def header():
    T = 1.20; U0, U1 = .30, .66; hop = lambda t: 4 * HOP * (lambda s: s * (1 - s))(float(np.clip((t - U0) / (U1 - U0), 0, 1)))
    def pose(t):
        d = win(t, .02, .20, .24, U0 + .04); a = win(t, U0 - .04, U0 + .08, U1 - .06, U1 + .22); hit = bump(t, HEAD, .05); p = B((0, 0, key(t, [(0, .300), (.20, .222), (.24, .222), (U0, .342), (U1, .338), (U1 + .09, .262), (U1 + .26, .322), (T, .300)]) + hop(t)), (0, key(t, [(0, 6), (.2, 20), (U0, -3), (U1, 3), (U1 + .1, 13), (T, 7)]), 0), (0, key(t, [(0, 2), (.2, 9), (U0, -10), (HEAD, -2), (U1, 0), (U1 + .1, 8), (T, 2)]), 0)); p['head'][:] = (0, key(t, [(0, -14), (.2, -24), (U0 + .04, -22), (HEAD, 3), (HEAD + .10, 6), (U1 + .1, -4), (T, -14)]), 0); feet(p, side=.092); up = float(smooth(0, .11, hop(t)))
        for i in (0, 1):
            p['foot'][i][2] += hop(t); f = B(p['pos'], p['hip']); V.leg(f, i, (.050, -.045, -.205), (.25, -.7, -.5), (0, -.5, -.9), (.5, -1, .1)); [p[n].__setitem__(i, p[n][i] * (1 - up) + f[n][i] * up) for n in ('toe', 'sole', 'kpole')]; p['foot'][i] = p['foot'][i] * (1 - up) + f['foot'][i] * up
        for i in (0, 1): V.arm(p, i, (.090, -.120, -.080), (.15, -.80, .45), (-.8, -.2, .4), (.85, .5, -.25))
        q = like(p); q['shrug'][:] = .045; [V.arm(q, i, (.135, -.055, .060 + .03 * hit), (.45, -.25, .85), (-.2, -.9, .3), (.95, .1, -.35)) for i in (0, 1)]; take(p, q, w=a); p['curl'][:] = .05 - .3 * a; squash(p, .07 * d - .06 * bump(t, U0 + .05, .05) + .05 * hit + .09 * bump(t, U1 + .08, .05) - .025 * ring(t, U1 + .16)); return p
    return once(T, pose, faced([(-1, look(mouth='S', brow=1.0, wide=1.07)), (.08, look(mouth='S', brow=.9, wide=1.08)), (HEAD - .03, look('H', mouth='S', brow=.6)), (HEAD + .10, look('H', mouth='O', mo=1.05, brow=1.2)), (1.0, look(mouth='S', brow=1.0, wide=1.07))]), tail([(0, 'stand'), (.5, 'air'), (.9, 'party'), (T, 'stand')], 1.5, 8, 16), travel=lambda t: (0, hop(t)), fx=lambda t, q: {**ground(q, 0., 1 - .4 * hop(t) / HOP), **N.puff((t - U1) / .5, 0., .55)}, pivot=lambda p, t: A(0, 0, hop(t)))

PUFF = ((.62, 1.10), (1.30, 1.78), (1.98, 2.50)); SIZE = (.24, .50, .74, 1.)
def full(t): s = SIZE[0]; [s := s + (SIZE[k + 1] - SIZE[k]) * float(smooth(a, b, t)) for k, (a, b) in enumerate(PUFF)]; return s
def balloon_blow():
    """it looks to the side, so that the balloon beside it never hides its face"""
    T = 4.0; r = P11.BALLOON_R; FREE = 2.58
    def pose(t):
        g = win(t, .10, .42, 3.30, 3.70); blow = sum(win(t, a, a + .10, b - .08, b + .04) for a, b in PUFF); draw = sum(win(t, a - .26, a - .06, a - .02, a + .10) for a, b in PUFF); tie = win(t, FREE, FREE + .14, 2.86, 3.0); go = win(t, 2.92, RELEASE, 3.36, 3.66); p = stand(t); p['pos'] += A(0, 0, .010 * draw - .008 * blow - .020 * win(t, 2.86, 3.0, 3.02, RELEASE) + .010 * go); p['hip'][0] = 10 * g; p['chest'][:] += (12 * g, -9 * draw + 7 * blow - 8 * go, 2 * g); p['head'][:] = (30 * g - 10 * go, -8 * draw + 5 * blow + 12 * tie - 16 * go, 3 * g); p['shrug'][:] = .025 * draw; p['reach'][:] = 1.45
        q = like(p); q['reach'][:] = 1.45; q['shrug'][:] = .02 + .03 * go; c, knot = place(p, t); k = full(t); x = V.body(p)[1] @ A(1, 0, 0)
        for i in (0, 1): hand(q, i, (knot + A(0, 0, -.045)) * (1 - go) + (c - A(0, 0, .75 * r)) * go + x * SG[i] * (.034 + .06 * go), (-.25 * SG[i], -.75, .55), (-SG[i], -.1, .1), (.9 * SG[i], .3, -.5))
        take(p, q, w=g); p['curl'][:] = .2 + .35 * g * (1 - go); squash(p, -.030 * draw + .030 * blow); return p
    def place(p, t):
        """middle of the balloon: its knot is at the mouth while it is blown up, then it is held in front and lifted"""
        Rh, Rc, ph, pc = V.body(p); Q = Rc @ V.ypr(p['head']); h = pc + Rc @ (V.REST[IX['head']] - V.REST[IX['chest']]); mouth = h + Q @ (V.REST[IX['mouthO']] - V.REST[IX['head']]); d = unit(Q @ A(0, -1, 0) * A(1, 1, 0)); a = mouth + d * .035 + A(0, 0, .005); k = full(t); lay = a + d * 1.20 * P11.BALLOON_R * k + A(0, 0, .0); held = pc + Rc @ A(.145, -.215, .190); m = float(smooth(FREE, FREE + .22, t)); up = float(smooth(2.95, RELEASE, t)); rise = A(.03, 0, .16) * up; return lay * (1 - m) + held * m + rise, a * (1 - m) + (held - A(0, 0, 1.22 * P11.BALLOON_R)) * m + rise
    def turnof(t): m = float(smooth(FREE, FREE + .24, t)); return m
    def fx(t, q):
        p = q['p']; out = ground(q, 0.)
        if .30 < t <= RELEASE + .01:
            Q = q['R'][IX['head']]; d = unit(Q @ A(0, -1, 0) * A(1, 1, 0)); side_ = unit(np.cross(A(0, 0, 1), d)); lying = np.stack([side_, np.cross(d, side_), d], 1); m = turnof(t); a = PI / 2 * (1 - m); ax = unit(np.cross(A(0, 0, 1), d)); C_ = np.array([[0, -ax[2], ax[1]], [ax[2], 0, -ax[0]], [-ax[1], ax[0], 0]]); R = EYE3 + math.sin(a) * C_ + (1 - math.cos(a)) * C_ @ C_; wob = 1 + .03 * sum(ring(t, b, 5, 7) for _, b in PUFF); out['balloon'] = (place(p, t)[0], R, full(t) * wob * float(smooth(.30, .42, t)))
        return out
    rows = [(-1, O), (.14, look(mouth='S', brow=.8))]
    for a, b in PUFF: rows += [(a - .24, look(mouth='O', mo=.70, brow=1.3, wide=1.06)), (a, look('Z', mouth='O', mo=.26, brow=.9))]
    rows += [(FREE - .02, look(mouth='S', brow=.7)), (RELEASE - .05, look('H', mouth='O', mo=1.05, brow=1.2)), (3.62, look(mouth='S', brow=1.0, wide=1.07))]
    return once(T, pose, faced(rows, (2.78,), blush=lambda t: .9 * sum(win(t, a, a + .1, b, b + .25) for a, b in PUFF)), tail([(0, 'stand'), (3.1, 'party'), (T, 'stand')], 1.2, 7, 13), fx=fx)

def bubble_blow():
    T = 4.45; IN, OUT = .10, 3.72; G = ((1.10, 1.58), (2.10, 2.58), (3.10, 3.58))
    def pose(t):
        a = win(t, IN, IN + .28, IN + .32, IN + .66); b = win(t, OUT, OUT + .34, OUT + .42, T - .02); h = win(t, IN + .34, IN + .74, OUT, OUT + .34); blow = sum(win(t, x, x + .12, y - .10, y + .04) for x, y in G); draw = sum(win(t, x - .30, x - .08, x - .03, x + .10) for x, y in G); w = max(a, b); p = stand(t); p['hip'][0] = 8 * h; p['chest'][:] += (10 * w + 8 * h, -8 * draw + 6 * blow, 0); p['head'][:] = (-14 * w + 18 * h, 4 * w - 7 * draw + 3 * blow, -3 * h); p['pos'] += A(0, 0, .008 * draw - .006 * blow); p['shrug'][:] = .02 * draw; p['reach'][:] = 1.45
        g = like(p); V.arm(g, 1, BACK['off'], BACK['d'], BACK['pal'], BACK['pole'])
        for n in ARMS: p[n][1] = p[n][1] * (1 - w) + g[n][1] * w
        f = like(p); f['reach'][:] = 1.45; f['shrug'][1] = .035; at_head(f, 1, (-.030, -.330, -.060), (-.15, -.35, .90), (-.6, -.8, 0), (.9, .15, -.5)); take(p, f, w=0.)
        for n in ARMS: p[n][1] = p[n][1] * (1 - h) + f[n][1] * h
        p['hand'][1] += V.body(p)[1] @ A(-.07, -.03, 0) * math.sin(PI * h); p['curl'][1] = .2 + .4 * max(w, h); squash(p, -.022 * draw + .022 * blow); return p
    def fx(t, q):
        out = ground(q, 0.); s = win(t, IN + .28, IN + .44, OUT + .34, OUT + .48)
        if s > .02:
            i = IX['hand_R']; c = q['H'][i] + q['R'][i] @ (M.ARMD * A(-1, 1, 1)) * .040; up = win(t, IN + .36, IN + .74, OUT, OUT + .32); out['wand'] = (c, Rz(rad(20)) @ Ry(rad(8 * up + 60 * (1 - up))) @ Rx(rad(14 * up)), s)
        return out
    rows = [(-1, O), (.5, look(mouth='S', brow=.9))]
    for x, y in G: rows += [(x - .28, look(mouth='O', mo=.66, brow=1.2, wide=1.05)), (x, look(mouth='O', mo=.24, brow=.7)), (y + .02, look(mouth='S', brow=1.0, wide=1.07))]
    return once(T, pose, faced(rows, (.34, 4.0), pout=lambda t: .8 * sum(win(t, x, x + .1, y - .05, y + .05) for x, y in G)), tail([(0, 'stand')], 1.0, 7, 13), fx=fx)

def startle():
    T = 2.75; hop = lambda t: 4 * .075 * (lambda s: s * (1 - s))(float(np.clip((t - .06) / .26, 0, 1)))
    def pose(t):
        f = win(t, .02, .12, .78, 1.05); l = win(t, 1.02, 1.25, 2.25, 2.60); sh = math.sin(2 * PI * 4.3 * t) * l; tr = .006 * math.sin(2 * PI * 13 * t) * win(t, .30, .36, .60, .90); p = B((tr, .02 * f, key(t, [(0, STAND), (.06, .30), (.12, .345), (.30, .338), (.40, .275), (.52, .305), (1.0, .318), (1.3, .306), (2.3, .310), (T, STAND)]) + hop(t) + .006 * sh), (0, -6 * f + 7 * l, 0), (0, -9 * f + 8 * l + 2 * sh, 5 * osc(t, .7) * l)); p['head'][:] = (18 * osc(t, 1.6) * win(t, .5, .6, .85, 1.0), -7 * f - 8 * l + 4 * sh, 8 * osc(t, .7, .6) * l); feet(p, side=.085 + .015 * f); p['foot'][:, 2] += hop(t); relaxed(p, t); a = like(p); a['shrug'][:] = .055; [V.arm(a, i, (.165, -.060, .100), (.55, -.15, .85), (-.1, -1, .1), (.95, .1, -.35)) for i in (0, 1)]; b = like(p); b['shrug'][:] = .012 + .012 * sh; V.arm(b, 0, (-.045, -.150, -.155 + .008 * sh), (-.75, -.40, -.2), (-.3, 1, 0), (.9, .3, -.3)); V.arm(b, 1, (-.045, -.215, .085), (-.55, -.15, .80), (-.2, 1, 0), (.9, -.1, -.5)); take(p, mix(mix(p, a, f), b, l)); p['curl'][:] = .2 - .5 * f; squash(p, -.07 * bump(t, .12, .06) + .08 * bump(t, .36, .05) - .02 * ring(t, .46) + .012 * sh); return p
    rows = [(-1, look(mouth='O', mo=1.0, brow=1.8, wide=1.14)), (.62, look(mouth='O', mo=.50, brow=1.5, wide=1.12)), (.98, look(mouth='S', brow=1.0)), (1.15, look('H', mouth='O', mo=1.05, brow=1.1)), (2.30, look('H', mouth='S', brow=.8)), (2.50, O)]
    return once(T, pose, faced(rows, (.88,), blush=lambda t: .6 * win(t, 1.1, 1.4, 2.2, 2.6)), tail([(0, 'air'), (.8, 'stand'), (1.4, 'party'), (T, 'stand')], 1.8, 8, 16), fx=lambda t, q: {**ground(q, 0., 1 - .25 * hop(t) / .075), **N.puff((t - .34) / .45, 0., .5)})

PLAIN = dict(Ready=ready, Ball_Pick=ball_pick, Header=header, Balloon_Blow=balloon_blow, Bubble_Blow=bubble_blow, Startle=startle); SIDED = dict(Kick=kick, Ball_Carry=ball_carry, Ball_Throw=ball_throw); NEW = [*PLAIN, *(f'{n}_{s}' for n in SIDED for s in 'RL')]
def make(only=None):
    out = _b10([n for n in only if n not in NEW] or ['-']) if only else _b10()
    for n, f in PLAIN.items():
        if not only or n in only: out[n] = N6.rest(f())
    for n, f in SIDED.items():
        if only and not any(f'{n}_{s}' in only for s in 'RL'): continue
        c = N6.rest(f()); out[n + '_R'] = c; out[n + '_L'] = N6.mirror(c)
    return out
N6.make = make
if __name__ == '__main__':
    import sys
    for n, c in make(sys.argv[1:] or [x for x in NEW if x[-2:] != '_L']).items():
        H = np.array([q['H'] for q in c['frames']]); m = np.array([q['miss'] for q in c['frames']]); w = m.argmax(0); m = m.max(0); ix = [i for b, i in IX.items() if b[:3] in ('hip', 'che', 'hea', 'arm', 'leg', 'foo', 'han', 'tai')]; j = np.abs(np.diff(H[:, ix], 2, axis=0)).max(2); q = np.argsort(-j.max(1))[:3]
        print(f"{n:13s} {c['times'][-1]:.2f} s  out of reach hand {m[:2].max():.3f} at {c['times'][w[:2][m[:2].argmax()]]:.2f} foot {m[2:].max():.3f} at {c['times'][w[2:][m[2:].argmax()]]:.2f}  sharpest", [(round(c['times'][i + 1], 2), M.NAMES[ix[j[i].argmax()]], round(float(j[i].max()), 3)) for i in q])
