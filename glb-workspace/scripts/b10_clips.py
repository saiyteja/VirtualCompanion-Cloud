"""Blue monkey, stage B10: battery of the phone (milestone 7 of the app).
  Charge_In     the cable is in: power runs through it, it flexes its arms
  Charge_Toy    now and then while charging: takes out a small battery that fills up, and hugs it
  Battery_Low   wipes its forehead, breathes out, shows a battery that is almost empty, looks at the viewer
  Salute        the cable is out: a short thank you with the hand at the head
  make() -> every B8 clip plus the new ones"""
import math
import numpy as np
import b8_clips as N8                    # first: bones and clips of all stages before
import b6_clips as N6, b2_clips as K, b3_clips as N, b10_model as P10
import b1_monkey as M, b1_moves as V
from b1_monkey import A, unit, smooth
from b1_moves import key, rad, Rx, Ry, Rz, PI
from b3_clips import B, mix, feet, squash, osc, ring, look, tail, once, ground, STAND, O
from b4_clips import take, win, like, at_head, stand, relaxed, ARMS
from b5_clips import sparks
from b8_clips import faced
CRUMBS = N.CRUMBS; IX, SG = M.IX, V.SG; _b8 = N8.make
for n in P10.PIECES: K.FX[n] = A(0, 0, 0)
pop = lambda t, t0, up=.10: 0. if t <= t0 else float(smooth(t0, t0 + up, t)) * (1 + .55 * math.exp(-(t - t0) * 9) * math.sin(min((t - t0) * 22, PI * 3)))
bump = lambda t, t0, w=.07: math.exp(-((t - t0) / w) ** 2)

def charge_in():
    T = 2.75; GO = .92
    def pose(t):
        c = win(t, .10, .40, GO - .06, GO + .10); load = float(smooth(.30, GO - .05, t)) * (1 - float(smooth(GO - .04, GO + .06, t))); sh = math.sin(2 * PI * 11 * t) * load; f = win(t, GO - .02, GO + .18, 2.10, 2.50); pump = math.sin(2 * PI * 2.2 * (t - GO - .1)) * win(t, GO + .22, GO + .34, 1.95, 2.15); hop = 4 * .055 * (lambda s: s * (1 - s))(float(np.clip((t - GO) / .24, 0, 1))); hit = bump(t, GO + .29, .05)
        z = key(t, [(0, STAND), (.10, .328), (.42, .268), (GO - .06, .250), (GO, .345), (GO + .24, .335), (GO + .32, .285), (GO + .48, .325), (2.2, .318), (T, STAND)]) + hop
        p = B((.004 * sh, 0, z + .005 * pump), (3 * pump, key(t, [(0, 1), (.42, 13), (GO - .06, 17), (GO + .05, -6), (GO + .32, 5), (GO + .5, -3), (T, 1)]), 2 * pump), (4 * pump, key(t, [(0, -2), (.42, 8), (GO - .06, 13), (GO + .06, -14), (GO + .5, -9), (2.1, -8), (T, -2)]), 5 * pump)); p['head'][:] = (4 * pump, key(t, [(0, 0), (.14, -7), (.42, 8), (GO - .06, 15), (GO + .06, -14), (GO + .45, -6), (T, 0)]) + 2 * sh, 6 * pump + 1.5 * sh); feet(p, side=.085 + .012 * f); p['foot'][:, 2] += hop
        relaxed(p, t); lo, hi = like(p), like(p); lo['shrug'][:] = .030; hi['shrug'][:] = .025 + .012 * pump
        for i in (0, 1): V.arm(lo, i, (.050, -.120 + .004 * sh, -.120), (-.25, -.80, .45), (-1, 0, 0), (.85, .5, -.25)); V.arm(hi, i, (.128, -.052, .108 + .016 * pump), (-.42, -.18, .90), (-.75, .1, -.5), (.98, .12, -.12))
        take(p, mix(mix(p, lo, c), hi, f)); p['curl'][:] = .2 + .75 * max(c, f); squash(p, .055 * load - .075 * bump(t, GO + .05, .06) + .07 * hit - .03 * ring(t, GO + .36) + .010 * sh); return p
    f = faced([(-1, O), (.07, look(mouth='O', mo=.55, brow=1.5, wide=1.10)), (.42, look('Z', mouth='S', brow=-.6)), (GO, look('H', mouth='O', mo=1.10, brow=1.2)), (GO + .75, look(mouth='S', brow=.5, wide=1.05)), (2.30, O)], (2.18,), blush=lambda t: .7 * win(t, GO, GO + .2, 2.0, 2.5))
    def fx(t, q): c = q['H'][IX['chest']] + A(0, -.05, .16); return {**ground(q, 0.), **sparks(c, (t - GO) / .95, .50, .06, 1.15), **N.puff((t - GO - .24) / .5, 0., .6)}
    return once(T, pose, f, tail([(0, 'stand'), (GO + .1, 'party'), (T, 'stand')], 2.0, 9, 18), fx=fx)

BACK = dict(off=(.075, .105, -.165), d=(-.35, .45, -.80), pal=(-.6, -.6, 0), pole=(.85, .60, .05))
HOLD = lambda p, i, up=0., out=0.: V.arm(p, i, (-.046, -.190 - out, -.055 + up), (-.30, -.72, .62), (-1, -.05, .15), (.85, .25, -.6))
def grip(q):
    """between the two hands, a little toward the viewer"""
    a, b = IX['hand_L'], IX['hand_R']; return (q['H'][a] + q['H'][b]) / 2 + (q['R'][a] @ M.ARMD + q['R'][b] @ (M.ARMD * A(-1, 1, 1))) * .018 + A(0, -.034, .024)
def carried(p, t, t0, t1, up=0., out=0.):
    """hand 1 takes the battery from behind its back from t0 on, and both hold it; from t1 on it goes back there -> how much it is held"""
    a = win(t, t0, t0 + .30, t0 + .36, t0 + .74); b = win(t, t1, t1 + .38, t1 + .50, t1 + .86); h = win(t, t0 + .36, t0 + .76, t1, t1 + .38); g = like(p); [V.arm(g, i, BACK['off'], BACK['d'], BACK['pal'], BACK['pole']) for i in (0, 1)]; f = like(p); f['shrug'][:] = .012; [HOLD(f, i, up, out) for i in (0, 1)]; w = max(a, b)
    for n in ARMS: p[n][1] = p[n][1] * (1 - w) + g[n][1] * w
    take(p, mix(p, f, h)); s = math.sin(PI * h); Rc = V.body(p)[1]; p['hand'][1] += Rc @ A(-.085, -.02, 0) * s; p['hand'][0] += Rc @ A(.03, -.03, 0) * s; p['chest'][0] += 10 * w; p['head'][0] += -16 * w; p['head'][1] += 5 * w; p['curl'][:] = .2 + .30 * h; p['curl'][1] = max(p['curl'][1], .5 * w); return h
def toy(q, t, t0, t1, turn=0., **k):
    """the battery on its way: small behind the back, then in the hand, then between both hands"""
    s = win(t, t0 + .30, t0 + .44, t1 + .42, t1 + .56); h = win(t, t0 + .44, t0 + .80, t1 - .02, t1 + .34); one = q['H'][IX['hand_R']] + q['R'][IX['hand_R']] @ (M.ARMD * A(-1, 1, 1)) * .045 + A(0, -.034, 0); return P10.cell_at(one * (1 - h) + grip(q) * h, Ry(rad(turn + 28 * (1 - h))) @ Rx(rad(-8 * h)), s * (1 + .10 * bump(t, t0 + .80, .10)), **k)

BAR = (1.35, 1.80, 2.25); FULL = 2.72
def charge_toy():
    T = 5.35; IN, OUT = .10, 4.25
    def pose(t):
        see = win(t, .85, 1.10, FULL + .05, FULL + .30); tick = sum(bump(t, b + .05, .07) for b in BAR); hug = win(t, 3.05, 3.38, 4.02, 4.28); w = math.sin(2 * PI * (t - 3.1) / .95) * hug; jump = bump(t, FULL + .10, .09); p = stand(t); p['pos'] += A(.020 * w, 0, .010 * tick + .014 * jump); p['hip'][2] += 4 * w; p['chest'][:] += (0, 3 * see - 4 * jump, 5 * w); p['head'][:] = (3 * w, 15 * see - 5 * tick * see - 8 * jump - 3 * hug, 5 * see * osc(t, .55) + 12 * hug + 5 * w)
        carried(p, t, IN, OUT, up=.012 * hug - .030 * win(t, 2.45, 2.75, 3.0, 3.3), out=-.030 * hug); squash(p, .020 * tick - .035 * jump + .03 * bump(t, FULL + .24, .05)); return p
    f = faced([(-1, O), (.50, look(brow=.9, wide=1.03)), (BAR[0], look(mouth='O', mo=.40, brow=1.2, wide=1.08)), (FULL, look('H', mouth='O', mo=1.0, brow=1.2)), (3.10, look('H', mouth='S', brow=.8)), (4.55, O)], (.62, 5.05), blush=lambda t: .8 * win(t, 3.0, 3.4, 4.1, 4.6))
    def fx(t, q): glow = 1 + .05 * math.sin(2 * PI * 1.5 * t); c = grip(q); b = pop(t, FULL) * (1 - float(smooth(4.25, 4.45, t))); return {**ground(q, 0.), **toy(q, t, IN, OUT, turn=4 * osc(t, .9), bars=[pop(t, x) * glow for x in BAR], bolt=b * (1 + .07 * math.sin(2 * PI * 2.1 * t))), **sparks(c, (t - FULL) / .80, .30, .06, .85)}
    return once(T, pose, f, tail([(0, 'stand'), (2.8, 'party'), (T, 'stand')], 1.5, 8, 16), fx=fx)

def battery_low():
    T = 5.55; IN, OUT = 1.95, 4.45
    def pose(t):
        g = win(t, .08, .42, 1.02, 1.30); s = key(t, [(0, 0), (.44, 0), (.98, 1), (T, 1)]); sigh = win(t, 1.32, 1.62, 1.70, 2.05); down = win(t, 1.62, 1.95, 2.1, 2.5); ask = win(t, 2.75, 3.15, 4.30, 4.60); tired = win(t, .10, .5, 4.8, 5.45); p = stand(t); p['pos'] += A(.006 * osc(t, .5) * tired, 0, -.012 * tired + .010 * sigh - .012 * down); p['hip'][1] += 3 * tired; p['chest'][:] += (0, 7 * tired - 11 * sigh + 6 * down, 2 * osc(t, .5) * tired); p['head'][:] = (7 * g * (1 - 2 * s), 7 * tired + 9 * g - 10 * sigh + 9 * down - 14 * ask, 5 * g + 13 * ask + 2 * osc(t, .6) * ask); p['shrug'][:] = .025 * sigh
        h = like(p); at_head(h, 0, (.150 - .185 * s, -.246, .292 + .012 * math.sin(PI * s)), (-.95, -.10, .10), (0, 1, -.1), (.90, .1, -.42)); h['shrug'][0] = .060; h['reach'][0] = 1.50; p['reach'][0] = 1.50; w = g; [p[n].__setitem__(0, p[n][0] * (1 - w) + h[n][0] * w) for n in ARMS]; p['hand'][0] += V.body(p)[1] @ A(.07, -.06, 0) * math.sin(PI * w)
        carried(p, t, IN, OUT, up=.012 * ask, out=.028 * ask); p['curl'][0] = max(p['curl'][0], .35 * g); squash(p, -.030 * sigh + .025 * down); return p
    f = faced([(-1, O), (.10, look(open=.70, mouth='S', brow=.9)), (.50, look('Z', mouth='O', mo=.35, brow=1.0)), (1.20, look(open=.66, mouth='S', brow=.9)), (1.36, look('Z', mouth='O', mo=.55, brow=1.1)), (2.02, look(open=.70, mouth='S', brow=.9)), (2.85, look(open=.98, mouth='O', mo=.32, brow=1.5, wide=1.10)), (4.40, look(open=.72, mouth='S', brow=.9)), (5.25, O)], (3.45, 4.95), pout=lambda t: .55 * win(t, 1.9, 2.2, 2.7, 2.85) + .45 * win(t, 4.42, 4.6, 5.0, 5.3))
    def fx(t, q): on = win(t, IN + .5, IN + .7, 4.6, 4.8) * (.98 + .22 * math.cos(2 * PI * 1.6 * (t - 2.9))) ; return {**ground(q, 0.), **toy(q, t, IN, OUT, turn=-5 * win(t, 2.7, 3.0, 4.3, 4.5), red=max(.03, on))}
    return once(T, pose, f, tail([(0, 'stand'), (1.6, 'sit'), (3.0, 'stand')], .55, 4, 9), fx=fx)

def salute():
    T = 1.75
    def pose(t):
        g = win(t, .10, .34, .92, 1.14); hit = bump(t, .36, .05); off = win(t, .92, 1.02, 1.06, 1.24); nod = bump(t, .62, .12); p = stand(t); p['pos'] += A(0, 0, .012 * g - .010 * hit); p['chest'][1] -= 6 * g; p['chest'][2] += 3 * g; p['head'][:] = (4 * g, -5 * g + 12 * nod - 3 * off, 7 * g); h = like(p); h['shrug'][0] = .065; h['reach'][0] = 1.42; p['reach'][0] = 1.42
        at_head(h, 0, (.182 + .10 * off, -.165 - .11 * off, .268 + .03 * off), (-.72 + 1.0 * off, -.30, .55), (-.2, -.45, -.85), (.95, .05, -.35)); [p[n].__setitem__(0, p[n][0] * (1 - g) + h[n][0] * g) for n in ARMS]; p['hand'][0] += V.body(p)[1] @ A(.07, -.05, 0) * math.sin(PI * g); p['curl'][0] = .2 - .25 * g; squash(p, -.025 * g + .030 * hit - .018 * ring(t, 1.18)); return p
    return once(T, pose, faced([(-1, O), (.22, look(mouth='S', brow=.8, wide=1.05)), (.54, look('H', mouth='S', brow=.9)), (1.22, O)], (1.42,)), tail([(0, 'stand')], 1.1, 6, 12), fx=lambda t, q: ground(q, 0.))

PLAIN = dict(Charge_In=charge_in, Charge_Toy=charge_toy, Battery_Low=battery_low, Salute=salute); NEW = [*PLAIN]
def make(only=None):
    out = _b8([n for n in only if n not in NEW] or ['-']) if only else _b8()
    for n, f in PLAIN.items():
        if not only or n in only: out[n] = N6.rest(f())
    return out
N6.make = make
if __name__ == '__main__':
    import sys
    for n, c in make(sys.argv[1:] or NEW).items():
        H = np.array([q['H'] for q in c['frames']]); m = np.array([q['miss'] for q in c['frames']]).max(0); ix = [i for b, i in IX.items() if b[:3] in ('hip', 'che', 'hea', 'arm', 'leg', 'foo', 'han', 'tai')]; j = np.abs(np.diff(H[:, ix], 2, axis=0)).max(2); q = np.argsort(-j.max(1))[:3]
        print(f"{n:12s} {c['times'][-1]:.2f} s  out of reach hand {m[:2].max():.3f} foot {m[2:].max():.3f}  sharpest", [(round(c['times'][i + 1], 2), M.NAMES[ix[j[i].argmax()]], round(float(j[i].max()), 3)) for i in q])
