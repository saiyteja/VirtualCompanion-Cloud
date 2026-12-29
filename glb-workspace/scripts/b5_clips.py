"""Blue monkey, stage B5: headphones, dancing to music and chilling on the back (milestone 4 of the app).
The dance is made of pieces of 8 beats (4 s). Every piece starts and ends in the same groove, so the app can put them in any order;
Dance_End closes the dance with a pose. Then it lies down with crossed legs (Chill_Down, Chill, Chill_Peek) and jumps up again (Chill_Up).
  make() -> every B4 clip plus the new ones"""
import math
import numpy as np
import b5_model as P                      # first: adds the bone of the headphones
import b1_monkey as M, b1_moves as V, b2_clips as K
for i in range(P.SPARKS): K.FX[f'spark_{i}'] = np.zeros(3)
import b3_clips as N, b4_clips as N4
from b1_monkey import A, unit, smooth
from b1_moves import key, rad, Rx, Ry, Rz, PI
from b3_clips import B, mix, squash, osc, ring, look, track, tail, once, ground, FPS, STAND, SITY, SITZ, O
from b4_clips import take, win, like, at_head, stand, sitting, ARMS
CRUMBS = N.CRUMBS; _b4 = N4.make; IX, REST, SG = M.IX, V.REST, V.SG
BEAT = .5; PIECE = 8 * BEAT; LEGS = ('foot', 'toe', 'sole', 'kpole')

# ---------------------------------------------------------------- legs that may be longer: reach above 1.06 also stretches a bent leg
def solve(p):
    if 'reach' not in p or p['reach'][1] <= 1.06: return N.solve(p)
    grow = {}; least = 1 + max(0., p['reach'][1] - 1.06)
    def limb(R, H, a, b, c, target, l1, l2, u0, p0, pole):
        arm = a[:3] == 'arm'; k = float(np.clip(np.linalg.norm(target - H[IX[a]]) / ((l1 + l2) * .985), 1 if arm else least, max(p['reach'][0 if arm else 1], 1))); grow[a] = grow[b] = k; return N._limb(R, H, a, b, c, target, l1 * k, l2 * k, u0, p0, pole)
    V.limb = limb
    try: R, H, T, miss = N._solve(p)
    finally: V.limb = N._limb
    for b, k in grow.items(): T[IX[b]] = k
    return R, H, T, miss
V.solve = solve

# ---------------------------------------------------------------- headphones follow the head; a face can wink
_face = V.apply_face
def apply_face(R, H, S, f, t):
    _face(R, H, S, f, t); Rh = R[IX['head']]; u, turn, k = f.get('phones', (A(0, 0, 0), np.eye(3), 1.)); piv = A(0, 0, .86); at = lambda x: H[IX['head']] + Rh @ (x - REST[IX['head']])
    R[IX['phones']] = Rh @ turn; S[IX['phones']] = max(k, 1e-3); H[IX['phones']] = at(piv + u) + Rh @ turn @ (P.MIDDLE - piv) * max(k, 1e-3)
    w = f.get('wink', 0.)      # the monkey's left eye does the opposite of the right one
    if w > 0:
        a, b = f['wkind']; k = max(.06, abs(2 * w - 1)); g = a if w < .5 else b
        for e in 'OHS': S[IX[f'eye{e}_L']] = 1e-4
        S[IX[f'eye{g}_L']] = A(1 + .12 * (1 - k), 1, k)
V.apply_face = apply_face
def sparks(c, u, r=.42, drop=.10, size=1.):
    """stars flying out from c; u = 0..1"""
    out = {}
    if not 0 < u < 1: return out
    for i in range(P.SPARKS):
        a = 2 * PI * (i + .35 * math.sin(i * 7.)) / P.SPARKS + .3; far = r * (.72 + .28 * math.sin(i * 3.7)); e = 1 - (1 - u) ** 2.4; d = A(math.cos(a), -.35, math.sin(a) * .85); s = size * min(1, u / .10) * (1 - u) ** .7 * (1 + .25 * math.sin(20 * u + i)) * (.75 + .35 * (i % 3) / 2)
        out[f'spark_{i}'] = (c + d * (.10 + far * e) - A(0, 0, drop * u * u), Ry(.8 * u * (1 if i % 2 else -1)), s)
    return out

# ---------------------------------------------------------------- the groove that everything starts from and returns to; one sway = two beats
def foot(p, i, x, yaw=13., pitch=0., z=0., y=0.): V.stand_foot(p, i, 0, SG[i] * yaw, 0., pitch, z + max(0., -math.sin(rad(pitch))) * .085); p['foot'][i][0] += x; p['foot'][i][1] += y
def body(t, amp=.036, low=0., bounce=1., twist=6., lean=5., nod=5., x=0.):
    s = math.sin(2 * PI * t) + .10 * math.sin(6 * PI * t); l = math.sin(2 * PI * t - .42); c = math.cos(4 * PI * t); p = B((x + amp * s, 0, STAND - .015 - low - .016 * bounce * c), (twist * l, 3 + 3 * bounce * c + 60 * low, lean * s), (-1.25 * twist * l, -4 - 2.5 * bounce * c - 30 * low, -1.55 * lean * s))
    p['head'][:] = (.8 * twist * math.sin(2 * PI * t - .75), -2 + nod * math.cos(4 * PI * t - .55), -1.5 * lean * math.sin(2 * PI * t - .70)); squash(p, .028 * bounce * c); p['curl'][:] = .1; return p
def tap(p, t, side=.088):      # the foot without weight lifts its heel
    for i in (0, 1): k = max(0., -SG[i] * math.sin(2 * PI * t)) ** 1.5; foot(p, i, SG[i] * side, 13 + 5 * k, -24 * k, .010 * k)
def groove(t):
    p = body(t); tap(p, t); c = math.cos(4 * PI * t - .3)
    for i in (0, 1): u = SG[i] * math.sin(2 * PI * t - .3); V.arm(p, i, (.128 + .012 * u, -.105 - .035 * u, -.095 + .022 * c + .026 * u), (.10, -.80, .55 + .12 * c), (-1, .05, .1), (.75, .55, -.55))
    p['curl'][:] = .45; return p
def happy(t, extra=()): return track(t, [(-1, look('H', mouth='O', mo=.62 + .14 * math.cos(4 * PI * t - .4), brow=.7)), *extra])

def clap(p, k):      # hands from wide open to together
    a, b = like(p), like(p)
    for i in (0, 1): V.arm(a, i, (.205, -.075, .010), (.80, -.35, .55), (0, -.9, -.3), (.35, .5, -.75)); V.arm(b, i, (-.082, -.172, -.085), (-.20, -.55, .80), (-1, 0, .1), (.85, .25, -.6))
    take(p, mix(a, b, k)); p['curl'][:] = -.1
def step(t):         # step to the side, close and clap
    b = (t / BEAT) % 4; g = lambda u: key(u % 4, [(0, -1), (.62, 1), (2, 1), (2.62, -1), (4, -1)]); X = .078 * g(b - .05); lf = lambda u, a: math.sin(PI * float(np.clip((u - a) / .72, 0, 1)))
    p = body(t, .0, .006, 1.1, 0., 0., 6., X); d = g(b + .12) - g(b - .12); p['hip'][2] += 5 * d + 2 * g(b); p['chest'][2] -= 8 * d; p['hip'][0] = 10 * g(b - .2); p['chest'][0] = -9 * g(b - .2); p['head'][:2] += A(6 * g(b - .3), 0); p['head'][2] = -7 * g(b - .35)
    foot(p, 0, key(b, [(0, .020), (.62, .168), (3.0, .168), (3.62, .020), (4, .020)]), 15, -14 * (lf(b, 0) + lf(b, 3)), .050 * lf(b, 0) + .034 * lf(b, 3)); foot(p, 1, key(b, [(0, -.168), (1.0, -.168), (1.62, -.020), (2.0, -.020), (2.62, -.168), (4, -.168)]), 15, -14 * (lf(b, 1) + lf(b, 2)), .034 * lf(b, 1) + .050 * lf(b, 2))
    clap(p, max(0., math.cos(2 * PI * (t - .56))) ** 1.6); return p
def arms(t):         # both arms up, waving from side to side, one wave = four beats
    w = PI * t; s = math.sin(w) + .08 * math.sin(3 * w); p = body(t, 0., 0., 1.1, 0., 0., 5., .058 * s); p['hip'][2] = 7 * s; p['chest'][2] = 8 * s; p['head'][2] = 9 * math.sin(w - .45); p['hip'][0] = 5 * s; p['head'][1] -= 6
    for i in (0, 1): k = max(0., -SG[i] * s) ** 1.6; foot(p, i, SG[i] * .098, 14, -30 * k, .012 * k); p['shrug'][i] = .075; p['reach'][0] = 1.52; a = rad(24 * math.sin(w - .35) + SG[i] * 8); V.arm(p, i, (.150 + SG[i] * .095 * math.sin(a), -.045, .300), (SG[i] * math.sin(a * 1.5), -.12, math.cos(a)), (0, -1, .1), (.95, .15, -.35))
    p['curl'][:] = -.25; return p
def disco(t):
    if abs(t - 2) < .16: k = float(smooth(1.84, 2.16, t)); return mix(disco_side(t, 1), disco_side(t, 0), k)
    return disco_side(t, 1 if t < 2 else 0)
def disco_side(t, i):        # one arm points up and out, then down across; the other hand on the hip; after four beats the other side
    g = SG[i]; u = float(smooth(-.45, .55, math.cos(2 * PI * (t - .06)))); p = body(t, 0., .004, 1., 0., 0., 5., g * .040 * (2 * u - 1)); p['hip'][2] = g * 9 * (2 * u - 1); p['chest'][2] = -g * 10 * (2 * u - 1) + g * 5; p['chest'][0] = g * (14 - 22 * u); p['head'][:] = (g * (16 * u - 8), -13 * u + 8 * (1 - u), g * (6 - 10 * u))
    for j in (0, 1): k = (1 - u) if j == i else u; foot(p, j, SG[j] * .100, 16 + 8 * k, -26 * k ** 1.5, .010 * k)
    a, b, h = like(p), like(p), like(p); a['shrug'][i] = .075; p['reach'][0] = 1.50; V.arm(a, i, (.215, -.055, .265), (.62, -.12, .85), (0, -1, .1), (.80, .3, -.5)); V.arm(b, i, (-.140, -.180, -.100), (-.92, -.30, .12), (-.2, .9, -.2), (.90, .1, -.45)); q = mix(b, a, u); V.arm(h, 1 - i, (.092, -.030, -.165), (-.62, -.30, -.65), (-.5, .7, .1), (.95, .25, .05))
    for n in ARMS: p[n][i] = q[n][i]; p[n][1 - i] = h[n][1 - i]
    p['hand'][i] += V.body(p)[1] @ (A(.10 * g, -.06, 0) * 4 * u * (1 - u)); p['curl'][:] = .5; return p
def hop(t):          # a small hop on every beat, one leg kicks out
    s = math.sin(2 * PI * t); up = abs(s) ** .8; p = body(t, .020, 0., .8, 5., 6., 6.); p['pos'][2] += .034 * up
    for i in (0, 1):
        k = max(0., -SG[i] * s) ** 1.2; foot(p, i, SG[i] * (.080 - .030 * max(0., SG[i] * s)), 13, -20 * (1 - k) * up, .026 * up); f = p['foot'][i]; f += A(SG[i] * .085 * k, -.105 * k, .050 * k); p['toe'][i] = unit(p['toe'][i] * (1 - .6 * k) + A(SG[i] * .45, -.55, .75) * k); p['sole'][i] = unit(p['sole'][i] * (1 - .6 * k) + A(SG[i] * .2, -.85, -.5) * k)
        v = .5 - .5 * SG[i] * math.sin(2 * PI * t - .15); lo, hi = like(p), like(p); V.arm(lo, i, (.110, -.030, -.110), (.15, -.75, .60), (-1, 0, 0), (.6, .75, -.4)); V.arm(hi, i, (.075, -.130, .160), (-.05, -.25, .95), (-1, .1, 0), (.9, .2, -.5)); hi['shrug'][i] = .035; q = mix(lo, hi, float(smooth(.08, .92, v)))
        for n in ARMS: p[n][i] = q[n][i]
    squash(p, .045 * (1 - up) - .030 * up); p['curl'][:] = .6; return p
def twist(t):        # knees bent, hips and feet turn one way, shoulders the other; lower and lower, then up again
    s = math.sin(2 * PI * t); deep = float(smooth(.4, 2.1, t) * (1 - smooth(2.6, 3.4, t))); p = body(t, .012, .022 + .052 * deep, .7, 0., 0., 4.); p['hip'][0] = 26 * s; p['chest'][0] = -44 * s; p['head'][0] = 17 * s; p['hip'][2] = 4 * s; p['head'][2] = 6 * math.sin(2 * PI * t - .5)
    for i in (0, 1): foot(p, i, SG[i] * (.104 + .010 * deep), 15 + SG[i] * 30 * s, -16, .004); u = SG[i] * s; V.arm(p, i, (.140 + .020 * u, -.120 - .050 * u, -.080 + .015 * math.cos(4 * PI * t)), (-.25, -.85, .35), (-.5, .1, -.8), (.95, .45, -.1))
    p['curl'][:] = .6; return p
SP0, SP1 = 1.02, 1.80
def spin(t):         # winds up, turns once around in the air, lands with open arms
    k = float(np.clip((t - SP0) / (SP1 - SP0), 0, 1)); e = k * k * (3 - 2 * k) * .55 + k * .45; turn = 360 * e if t < SP1 else 0.; wind = win(t, .35, .85, SP0 - .02, SP0 + .16); air = 4 * k * (1 - k); land = math.exp(-((t - SP1 - .07) / .07) ** 2); out = win(t, SP1 - .05, SP1 + .25, 3.10, 3.55)
    g = groove(t); a = 1 - win(t, .30, .75, 3.0, 3.5); p = B((0, 0, STAND - .010 - .060 * wind + .085 * air - .050 * land + .010 * out * math.cos(4 * PI * t)), (turn - 38 * wind, 3 + 12 * wind - 3 * air + 9 * land, 0), (-22 * wind + 12 * (0 < k < 1) * air, -4 + 5 * wind + 5 * land - 6 * out, 0), (14 * wind + 0, -3 + 3 * wind + 8 * land - 10 * out, 5 * math.sin(2 * PI * t) * out)); squash(p, .06 * wind - .065 * air + .09 * land - .035 * ring(t, SP1 + .10))
    Q = Rz(rad(turn))
    for i in (0, 1): foot(p, i, SG[i] * (.090 - .035 * air), 13, -34 * air - 12 * wind, .085 * air); [p.__setitem__(n, p[n]) for n in LEGS]; p['foot'][i] = Q @ p['foot'][i]; p['toe'][i] = Q @ p['toe'][i]; p['sole'][i] = Q @ p['sole'][i]; p['kpole'][i] = Q @ p['kpole'][i]
    w, c, o = like(p), like(p), like(p)
    for i in (0, 1): V.arm(w, i, (.150, -.050, -.080) if i == 0 else (-.020, -.180, -.070), (.5, -.6, .2) if i == 0 else (-.8, -.4, .2), (-.6, -.1, -.6), (.8, .5, -.3)); V.arm(c, i, (-.040, -.150, -.060), (-.75, -.35, .45), (-.5, .9, 0), (.9, .2, -.5)); o['shrug'][i] = .070; V.arm(o, i, (.215, -.060, .245 + .014 * math.cos(4 * PI * t)), (.62, -.12, .80), (0, -1, .1), (.8, .3, -.5))
    q = mix(w, c, float(smooth(SP0 - .05, SP0 + .20, t))); q = mix(q, o, float(smooth(SP1 - .16, SP1 + .22, t))); take(p, q); p['reach'][0] = 1.30 + .20 * out; p['curl'][:] = .4 - .65 * out; return mix(p, g, a) if a > 0 else p

def piece(special, face=None, tl=None, off=.42, tend=PIECE, pre=2.0, end=None, fx=None):
    """8 beats: groove -> special -> groove. The springs of tail and hair have already swung in"""
    old = V.tail_goal; V.tail_goal = tl or tail([(0, 'party')], 1., 9, 22); F = V.Follow(); fr = []; f = face or happy
    for k in range(-round(pre * FPS), round(tend * FPS) + 1):
        t = k / FPS; w = float(smooth(0, off, t)) * (1. if end else 1 - float(smooth(PIECE - off, PIECE, t))); p = groove(t)
        if special and w > 0 and t > 0:
            q = special(t); p = mix(p, q, w) if w < 1 else q; h = math.sin(PI * w) * .022 if special is not spin else 0.; p['pos'][2] += h; p['foot'][:, 2] += h; p['hand'] += (V.body(p)[1] @ A(1, -.35, 0))[None] * np.array([[1.], [-1.]]) * .085 * math.sin(PI * w) if w < 1 else 0.      # a tiny hop hides the change of the feet
        q = K.frame(p, f(max(t, 0)), t, F, 1 / FPS)
        if k >= 0: q['t'] = t; q['piv'] = q['p']['pos'] * A(1, 1, 0); q['fx'] = {**ground(q, None, 1 - 1.6 * max(0., min(p['foot'][:, 2].min() - .045, .2))), **(fx(t, q) if fx else {})}; fr.append(q)
    V.tail_goal = old; return dict(times=[q['t'] for q in fr], frames=fr, loop=False)
wide = lambda t: track(t, [(-1, look('H', mouth='O', mo=.62, brow=.7)), (.30, look('H', mouth='O', mo=.92 + .16 * math.cos(4 * PI * t - .4), brow=1.0)), (3.65, look('H', mouth='O', mo=.62, brow=.7))])
cool = lambda t: track(t, [(-1, look('H', mouth='O', mo=.62, brow=.7)), (.28, look(open=.80, mouth='S', brow=-.1)), (1.96, look(open=.80, mouth='S', brow=.2)), (3.60, look('H', mouth='O', mo=.62, brow=.7))], (1.98,))
oho = lambda t: track(t, [(-1, look('H', mouth='O', mo=.62, brow=.7)), (.45, look(open=.92, mouth='S', brow=.1)), (SP0, look(mouth='O', mo=.85, brow=1.2, wide=1.05)), (SP1 + .05, look('H', mouth='O', mo=1.05, brow=1.1)), (3.60, look('H', mouth='O', mo=.62, brow=.7))])

# ---------------------------------------------------------------- the end of the dance: big jump and a pose with a wink
J0, J1 = 1.02, 1.46
def finale():
    T = 4.0; hy = lambda t: 4 * .095 * (lambda s: s * (1 - s))(float(np.clip((t - J0) / (J1 - J0), 0, 1)))
    def special(t):
        up = win(t, J0 - .05, J0 + .10, J1 - .09, J1 + .01); g = win(t, J1 - .06, J1 + .24, 3.42, 3.85); br = osc(t, 1.55); crouch = win(t, .55, .92, J0 - .04, J0 + .06); land = math.exp(-((t - J1 - .07) / .07) ** 2); z = STAND - .070 * crouch + .020 * up - .055 * land + hy(t); p = B((-.022 * g, 0, z), (9 * g, 2 + 14 * crouch - 4 * up + 8 * land - 2 * g, -5 * g), (5 * g, -3 + 6 * crouch - 9 * up + 4 * land - 3 * g - 2.4 * br * g, 9 * g), )
        p['head'][:] = (-6 * g, -6 * crouch - 14 * up + 5 * land - 5 * g + 1.6 * osc(t, 1.55, -.7) * g, 9 * g); squash(p, .060 * crouch - .070 * up + .10 * land - .035 * ring(t, J1 + .11) - .010 * br * g)
        for i in (0, 1): foot(p, i, SG[i] * (.086 + .030 * g), 13 + 10 * g, -30 * up, 0.); f = like(p); V.leg(f, i, (.085, -.06, -.195), (.45, -.65, -.5), (0, -.5, -.9), (.6, -1, .1)); p['foot'][i][2] += hy(t); [p[n].__setitem__(i, p[n][i] * (1 - up) + f[n][i] * up) for n in LEGS]
        lo, hi, en = like(p), like(p), like(p); hi['shrug'][:] = .070; en['shrug'][1] = .075; p['reach'][0] = 1.50
        for i in (0, 1): V.swingarm(lo, i, -58 * crouch + 10, 22, 26); V.arm(hi, i, (.190, -.055, .275), (.45, -.1, .9), (0, -1, .1), (.85, .2, -.45))
        V.arm(en, 1, (.195, -.060, .280), (.50, -.12, .88), (0, -1, .1), (.80, .3, -.5)); V.arm(en, 0, (.092, -.030, -.165), (-.62, -.30, -.65), (-.5, .7, .1), (.95, .25, .05)); q = mix(mix(lo, hi, float(smooth(J0 - .20, J0 + .16, t))), en, float(smooth(J1 - .12, J1 + .16, t))); take(p, q); p['curl'][:] = (.4, .3); return p
    f = lambda t: dict(track(t, [(-1, look('H', mouth='O', mo=.62, brow=.7)), (.55, look(mouth='S', brow=.2)), (J0, look('H', mouth='O', mo=1.12, brow=1.2)), (J1 + .30, look(mouth='S', brow=.9, wide=1.03)), (2.95, look('H', mouth='O', mo=.70, brow=.8))], (J1 + .29,)), **(dict(wink=win(t, 2.02, 2.16, 2.62, 2.76), wkind='OH') if 2.02 < t < 2.76 else {}))
    def last(t): p = special(t); s = float(smooth(3.45, 3.95, t)); return mix(p, stand(t), s) if s > 0 else p
    return piece(last, f, tail([(0, 'party'), (T, 'stand')], 1., 9, 20), end=True, fx=lambda t, q: N.puff((t - J1) / .6, 0., .7))

# ---------------------------------------------------------------- the headphones come: it hears something, they pop on, both hands hold them
CUPS = ((.300, -.105, .120), (-.10, .06, 1), (-.80, .55, 0), (.95, .10, -.40))
def hold(p, dz=0., dx=0.):
    h = like(p); h['shrug'][:] = .070; h['reach'][0] = p['reach'][0] = 1.42
    for i in (0, 1): at_head(h, i, (CUPS[0][0] + dx, CUPS[0][1], CUPS[0][2] + dz), *CUPS[1:])
    return h
ON = .92
def phones_on():
    T = 3.0
    def pose(t):
        hear = win(t, .06, .26, .74, .90); hit = math.exp(-((t - ON - .07) / .07) ** 2); g = float(smooth(2.52, 2.96, t)); h = win(t, 1.12, 1.44, 2.46, 2.86); n = win(t, 1.45, 1.7, 2.4, 2.7); c = math.cos(4 * PI * (t - T)); b = stand(t); p = B((.010 * hear, 0, STAND + .012 * hear - .042 * hit + .010 * n * -c), (4 * hear, 0, 2 * hear + 3 * n * math.sin(2 * PI * (t - T))), (3 * hear, -4 * hear + 5 * hit, -3 * n * math.sin(2 * PI * (t - T)))); p['head'][:] = (15 * hear, -9 * hear + 12 * hit - 2 * n + 5 * n * c, 11 * hear - 7 * n * math.sin(2 * PI * (t - T) - .4)); N.feet(p); take(p, b, w=1.)
        for i in (0, 1): u = like(p); V.arm(u, i, (.135, -.120, .010), (.45, -.35, .85), (0, -1, 0), (.85, .3, -.6)); w = win(t, ON - .30, ON + .02, 1.20, 1.45); [p[m].__setitem__(i, p[m][i] * (1 - w) + u[m][i] * w) for m in ARMS]
        take(p, hold(p), w=h); p['hand'] += A(0, -.05, 0) * math.sin(PI * h); squash(p, -.030 * hear + .095 * hit - .045 * ring(t, ON + .10) + .018 * n * c); p['curl'][:] = .2 - .4 * win(t, ON - .2, ON, 1.2, 1.4) + .1 * h; return mix(p, groove(t - T), g) if g > 0 else p
    def face(t):
        u = float(np.clip((t - ON + .22) / .22, 0, 1)); grow = float(smooth(.56, .74, t)) * (1 + .22 * math.exp(-max(0, t - .70) * 9) * math.sin(max(0, t - .70) * 26)); dz = .150 * (1 - u * u) + .020 * math.exp(-max(0, t - ON) * 9) * math.sin(max(0, t - ON) * 30) * (t > ON); f = track(t, [(-1, O), (.12, look(mouth='O', mo=.42, brow=1.2, wide=1.05)), (ON - .02, look(mouth='O', mo=.95, brow=1.5, wide=1.09)), (1.42, look('H', mouth='S', brow=.8)), (2.05, look('H', mouth='O', mo=.62 + .14 * math.cos(4 * PI * (t - T) - .4), brow=.7))], (.10,))
        f['phones'] = (A(0, 0, max(dz, -.02)), Ry(rad(5 * math.sin(14 * t) * (1 - u))), grow if t > .56 else 0.); return f
    def fx(t, q): c = q['H'][IX['head']] + q['R'][IX['head']] @ A(0, -.10, .34); return {**ground(q, None), **sparks(c, (t - .58) / .95, .40)}
    return once(T, pose, face, tail([(0, 'stand'), (1.0, 'party')], 1., 8, 18), fx=fx)

# ---------------------------------------------------------------- they go: lifted with both hands, a small bounce, they shrink into stars
OFF = .82
def lifted(t): return .185 * float(smooth(.26, .58, t)) + .022 * math.sin(PI * float(np.clip((t - .56) / .22, 0, 1)))
def vanish(t):
    """(offset, turn, size) of the headphones"""
    k = float(np.clip((t - OFF + .16) / .36, 0, 1)); s = (1 + .13 * math.sin(PI * min(1, k / .50))) * (1 - smooth(.30, 1, k)) ** .8; return A(0, -.02 * k, lifted(t) + .035 * k), Rz(rad(150 * k ** 3)) @ Ry(rad(4 * math.sin(18 * t) * win(t, .3, .45, .6, .7))), float(s)
def phones_off():
    T = 1.75
    def pose(t):
        h = win(t, .02, .27, OFF + .02, OFF + .48); up = float(smooth(.26, .58, t)) * (1 - float(smooth(OFF, OFF + .35, t))); pop = math.exp(-((t - OFF - .10) / .08) ** 2); p = B((0, 0, STAND - .012 * win(t, .05, .22, .25, .4) + .010 * up - .022 * pop), (0, 1 - 2 * up, 0), (0, -2 - 6 * up + 4 * pop, 0), (0, 5 * win(t, .05, .24, .3, .5) - 11 * up + 5 * pop, 4 * win(t, 1.05, 1.25, 1.5, 1.7))); N.feet(p); b = stand(t); take(p, b); x = hold(p, 0., .010); lift = V.body(p)[1] @ V.ypr(p['head']) @ A(0, 0, 1) * min(lifted(t), .150); x['hand'] += lift; x['hand'] += (V.body(p)[1] @ A(1, 0, 0))[None] * np.array([[1], [-1]]) * .075 * float(smooth(OFF - .06, OFF + .10, t)); x['reach'][0] = p['reach'][0] = 1.50; take(p, x, w=h); p['hand'] += A(0, -.045, 0) * math.sin(PI * h)
        squash(p, .02 * win(t, .05, .22, .25, .4) - .030 * up + .035 * pop - .02 * ring(t, OFF + .20)); p['curl'][:] = .25 - .5 * win(t, OFF - .08, OFF + .04, OFF + .25, OFF + .45); return p
    f = lambda t: dict(track(t, [(-1, look(brow=.2)), (.30, look(mouth='O', mo=.45, brow=1.0)), (OFF + .02, look(mouth='O', mo=.70, brow=1.4, wide=1.07)), (OFF + .42, look('H', mouth='S', brow=.8)), (T - .22, O)], (.06,)), phones=vanish(t))
    def fx(t, q): c = q['H'][IX['head']] + q['R'][IX['head']] @ A(0, -.06, .42); return {**ground(q, None), **sparks(c, (t - OFF + .04) / .92, .36, .16)}
    return once(T, pose, f, tail([(0, 'stand')], .8, 6, 12), fx=fx)

# ---------------------------------------------------------------- a short silence: it stands still in its dance, listens and blinks
def music_wait():
    T = 3.2
    def pose(t):
        w = 2 * PI * t / T; b = math.sin(2 * w); p = B((.012, 0, STAND - .006 + .004 * b), (6, 2, 3), (4, -3 - 1.6 * b, 2)); p['head'][:] = (10 + 9 * math.sin(w), -7 - 2 * b, 10 + 2 * math.sin(w - .6)); N.feet(p, side=.090); N4.relaxed(p, t, 6 - 6 * SG[1], 21); h = hold(p); [p[n].__setitem__(0, h[n][0]) for n in ARMS]; squash(p, -.006 * b); return p
    return K.loop(T, FPS, pose, lambda t: dict(track(t, [(-1, look(mouth='O', mo=.34, brow=1.0, wide=1.04))]), open=K.blink(t, .55, .85, 2.2)), tail([(0, 'stand')], 1 / T * 2, 4, 8), fx=lambda t, q: ground(q, None))

# ---------------------------------------------------------------- on its back, hands behind the head, legs crossed
CHX, CHZ = .14, .150
def lounge(t, kick=0., nod=0., b=0., arms=True):
    """head on the left, belly up, face to the viewer; kick = swing of the upper foot -1..1"""
    p = B((CHX, SITY * .8, CHZ), (58, 0, 0), (2, 10 - 1.5 * b, 2), (-48 + 1.5 * nod, 10 + 4.5 * nod, 30)); p['spin'][0] = -rad(78 - .5 * b); x, y = p['pos'][0], p['pos'][1]; p['reach'][1] = 1.40
    # the near leg: foot on the floor, knee up; the far leg lies across that knee, its foot points to the viewer and swings
    p['foot'][1] = A(x + .235, y - .140, .048); p['toe'][1] = unit(A(.90, -.45, .02)); p['sole'][1] = A(0, 0, -1); p['kpole'][1] = A(.10, -.05, 1)
    a = rad(24 * kick); p['foot'][0] = A(x + .225 + .006 * kick, y - .215, .340 + .012 * kick); p['toe'][0] = unit(A(.45 - .7 * math.sin(a), -.42, .78 + .4 * math.sin(a))); p['sole'][0] = unit(A(.60, -.75, -.25 + .5 * math.sin(a))); p['kpole'][0] = A(-.35, .35, 1)
    if arms: behind(p)
    p['curl'][:] = .3; p['sq'][:] = (1 - .003 * b, 1 + .008 * b); return p
def behind(p, w=1.):
    """hands from where they are to the back of the head, on a way around it"""
    p['reach'][0] = 1.30 + .15 * w; m, q = like(p), like(p); m['shrug'][:] = q['shrug'][:] = .050
    for i in (0, 1): at_head(m, i, (.330, -.200, .060), (.10, -.30, .95), (-.6, .6, .2), (.95, .10, -.20)); at_head(q, i, (.215, .020, .200), (-.70, .50, .45), (-.4, -.85, .1), (.95, -.15, .30))
    take(p, mix(mix(like2(p), m, float(smooth(0, .55, w))), mix(m, q, float(smooth(.40, 1, w))), float(smooth(.35, .65, w)))) if w < 1 else take(p, q)
def like2(p): q = like(p); take(q, p); return q
def chill_pose(t, T): c = math.cos(4 * PI * t); s = -math.sin(4 * PI * t); return lounge(t, .75 * s + .2 * math.sin(2 * PI * t), .5 + .5 * c, math.sin(2 * PI * t / 4))
def tail_way():
    from scipy.optimize import least_squares
    p = lounge(0); Rh, _, ph, _ = V.body(p); root = ph + Rh @ (M.TAILR - REST[IX['hips']])
    def run(x):
        Q = Rh.copy(); pt = root.copy(); out = []
        for i in range(M.TAILN): Q = Q @ Rx(rad(x[i])) @ Rz(rad(x[i + 9])); pt = pt + Q @ M.TAILD * M.TAILL; out.append(pt)
        return np.array(out)
    way = {2: (CHX + .02, -.085, .066), 4: (CHX - .11, -.160, .070), 6: (CHX - .26, -.175, .080), 8: (CHX - .37, -.150, .180)}
    def err(x): Z = run(x); return np.concatenate([np.concatenate([(Z[i] - np.array(q)) * 10 for i, q in way.items()]), np.maximum(0, .062 - Z[:, 2]) * 30, np.diff(x[:9]) * .006, np.diff(x[9:]) * .006, x * .002])
    return min((least_squares(err, np.r_[np.full(9, u), np.full(9, v)]) for u in (-10., 5.) for v in (-20., 20.)), key=lambda q: q.cost).x
LIE = None; FLY = [15., 12.]      # lifts the tail while the body rolls over it
def ltail(t0=-99., t1=-98., back=None, hz=1., up=7., first='sit', then='sit'):
    """tail for lying: from stance `first` into the lying way between t0 and t1, and back to `then` between the two times of back"""
    global LIE
    if LIE is None: LIE = tail_way()
    sit_ = lambda n: np.r_[N.CURL3[n], np.zeros(9)]
    def goal(t, i):
        w = float(smooth(t0, t1, t)); fly = FLY[0] * math.sin(PI * w); g = (float(smooth(*back, t)) if back else 0.); v = sit_(first) * (1 - w) + LIE * w if g <= 0 else LIE * (1 - g) + sit_(then) * g; k = w * (1 - g); fly += FLY[1] * math.sin(PI * g); q = 2 * PI * hz * t - .35 * i
        return v[i] + (fly if i < 3 else 0) + (up * math.sin(q) if i > 4 else 0) * k + (1 - k) * 5 * math.sin(2 * PI * t - .55 * i), v[i + 9] + (4 * math.sin(q + .8) if i > 4 else 0) * k + (1 - k) * 7 * math.sin(2 * PI * t - .55 * i)
    return goal
def chill():
    T = 8.; return K.loop(T, FPS, lambda t: (lambda p: (p['head'].__iadd__(A(3 * math.sin(2 * PI * t / T), 0, 5 * math.sin(2 * PI * t / 4))), p)[1])(chill_pose(t, T)), lambda t: track(t, [(-1, look('H', mouth='S', brow=.5 + .25 * math.cos(4 * PI * t)))]), ltail(), fx=lambda t, q: ground(q, None, 1.5))
def chill_peek():
    T = 4.; turn = lambda t: win(t, .5, .85, 3.0, 3.4)
    f = lambda t: dict(track(t, [(-1, look('H', mouth='S', brow=.5)), (1.0, look('H', mouth='O', mo=.52, brow=.9)), (2.9, look('H', mouth='S', brow=.5))]), **(dict(wink=win(t, .70, .86, 2.86, 3.02), wkind='HO') if .70 < t < 3.02 else {}))
    return once(T, lambda t: (lambda p: (p['head'].__iadd__(A(-7, -3, 7) * turn(t)), p)[1])(chill_pose(t, T)), f, ltail(), fx=lambda t, q: ground(q, None, 1.5))
def chill_wait():      # the music pauses: the foot stops, both eyes open
    T = 3.2; return K.loop(T, FPS, lambda t: (lambda p: (p['head'].__iadd__(A(-6 + 4 * math.sin(2 * PI * t / T), -5, 4)), p)[1])(lounge(t, .12 * math.sin(4 * PI * t / T), 0, math.sin(4 * PI * t / T))), lambda t: dict(track(t, [(-1, look(mouth='O', mo=.34, brow=1., wide=1.03))]), open=K.blink(t, .55, .85, 2.2)), ltail(hz=1 / T, up=3), fx=lambda t, q: ground(q, None, 1.5))
def chill_down():
    T = 2.3; T0, T1, L0, L1 = .16, .78, .92, 1.80
    def pose(t):
        if t < L0:
            a, b = stand(t), sitting(t); k = float(np.clip((t - T0) / (T1 - T0), 0, 1)); e = k * k * (3 - 2 * k); p = mix(a, b, float(smooth(0, 1, k))); p['pos'] = A(0, SITY * float(smooth(0, .8, k)), STAND + (SITZ - STAND) * e ** 1.35); s = math.sin(PI * k); p['hip'][1] += 26 * s; p['chest'][1] += 7 * s; p['head'][1] -= 14 * s; w = float(smooth(.45, 1, k))
            for n in ('foot', 'toe'): p[n] = a[n] * (1 - w) + b[n] * w
            u = t - T1; squash(p, .12 * math.exp(-u * 9) * math.cos(u * 20) if u > 0 else .12 * float(smooth(.86, 1, k)) - .02 * s); return p
        k = float(np.clip((t - L0) / (L1 - L0), 0, 1)); e = key(k, [(0, 0), (.10, -.015), (.50, .50), (.82, .98), (.93, 1.02), (1, 1)]); a = sitting(t); b = chill_pose(t - T, 4) if t > L1 else lounge(t); p = mix(a, b, float(np.clip(e, -.05, 1.05))); take(p, a); p['hand'] += p['pos'] - a['pos'] - A(0, 0, .02); behind(p, float(smooth(.12, .92, k))); lg = float(smooth(.30, 1, k)); f = mix(a, b, lg); [p.__setitem__(n, f[n]) for n in LEGS]; p['foot'][:, 2] += A(.05, .10) * math.sin(PI * lg); p['head'][2] += 8 * math.sin(PI * k); p['pos'][2] += .012 * math.sin(PI * k); squash(p, .05 * math.exp(-((t - L1 + .10) / .09) ** 2)); return p
    return once(T, pose, lambda t: track(t, [(-1, look(brow=.3)), (T1 - .06, look('H', mouth='O', mo=.55, brow=.8)), (1.5, look('H', mouth='S', brow=.6))], (.12,)), ltail(.95, 1.75, first='sit'), fx=lambda t, q: ground(q, None, 1 + .5 * float(smooth(L0, L1, t))))
def chill_up():
    T = 1.75; U0, U1 = .72, 1.06; hy = lambda t: 4 * .060 * (lambda s: s * (1 - s))(float(np.clip((t - U0) / (U1 - U0), 0, 1)))
    def pose(t):
        a, m, g = lounge(t, arms=False), sitting(t), stand(t); k = float(np.clip(t / .56, 0, 1)); e = key(k, [(0, 0), (.16, -.02), (.75, .92), (1, 1)]); p = mix(a, m, float(np.clip(e, 0, 1))); take(p, m); p['hand'] += p['pos'] - m['pos']; behind(p, 1 - float(smooth(.05, .85, k))); k2 = float(np.clip((t - .50) / (U1 - .50), 0, 1)); p = mix(p, g, float(smooth(.05, .9, k2))); z = key(t, [(0, CHZ), (.40, SITZ + .005), (.56, SITZ - .012), (U0, .325), (U1, .325), (U1 + .10, .262), (U1 + .28, .330), (U1 + .42, .318), (T, STAND)]); p['pos'][2] = z + hy(t); p['foot'][:, 2] += hy(t); p['hip'][1] += 22 * win(t, .46, .60, .66, .90) + 7 * math.exp(-((t - U1 - .09) / .07) ** 2); p['head'][1] -= 9 * win(t, .5, .7, .9, 1.1)
        up = win(t, U0 - .04, U0 + .12, U1, U1 + .35); h = like(p); h['shrug'][:] = .070; [V.arm(h, i, (.200, -.055, .255), (.55, -.1, .85), (0, -1, .1), (.8, .3, -.5)) for i in (0, 1)]; take(p, h, w=up); p['reach'][0] = 1.30 + .20 * up; squash(p, key(t, [(0, 0), (.50, .03), (.58, .06), (U0 + .04, -.075), (U1, -.03), (U1 + .09, .10), (U1 + .27, -.035), (U1 + .42, .012), (T, 0)])); j = float(smooth(T - .42, T - .03, t)); return mix(p, groove(t - T), j) if j > 0 else p
    return once(T, pose, lambda t: track(t, [(-1, look('H', mouth='S', brow=.5)), (.18, look(mouth='O', mo=.55, brow=1.1, wide=1.04)), (U0, look('H', mouth='O', mo=1.0, brow=1.0)), (T - .3, look('H', mouth='O', mo=.62, brow=.7))]), ltail(back=(.05, .55), then='party'), fx=lambda t, q: {**ground(q, None, 1.5 - .5 * float(smooth(0, .9, t))), **N.puff((t - U1) / .5, 0., .5)})
def chill_off():      # the headphones go while it lies there
    T = 1.6
    def pose(t):
        p = lounge(t, 0, 0, 0); h = win(t, .02, .28, OFF, OFF + .40); q = like(p); q['shrug'][:] = .06; q['reach'][0] = p['reach'][0] = 1.45; up = .55 * lifted(t); [at_head(q, i, (.305 + .06 * float(smooth(OFF - .06, OFF + .1, t)), -.105, .120 + up), *CUPS[1:]) for i in (0, 1)]; take(p, q, w=h); p['head'] += A(-6, -5, 4) * win(t, .1, .3, 1.2, 1.55); p['hand'] += A(0, -.05, .02) * math.sin(PI * h); p['curl'][:] = .3 - .5 * win(t, OFF - .08, OFF + .04, OFF + .2, OFF + .4); return p
    f = lambda t: dict(track(t, [(-1, look(brow=.4)), (.30, look(mouth='O', mo=.45, brow=1.0)), (OFF + .02, look(mouth='O', mo=.70, brow=1.4, wide=1.07)), (OFF + .42, look('H', mouth='S', brow=.8))], (.06,)), phones=(lambda v: (v[0] * A(1, 1, .55), v[1], v[2]))(vanish(t)))
    def fx(t, q): c = q['H'][IX['head']] + q['R'][IX['head']] @ A(0, -.10, .34); return {**ground(q, None, 1.5), **sparks(c, (t - OFF) / .80, .30, .16)}
    return once(T, pose, f, ltail(hz=.5, up=3), fx=fx)

DANCE = dict(Groove=lambda: piece(None), Step=lambda: piece(step), Arms=lambda: piece(arms, wide), Disco=lambda: piece(disco, cool), Hop=lambda: piece(hop, wide), Twist=lambda: piece(twist, cool), Spin=lambda: piece(spin, oho), End=finale)
NEW = dict(Phones_On=phones_on, **{f'Music_{n}': f for n, f in DANCE.items()}, Music_Wait=music_wait, Phones_Off=phones_off, Chill_Down=chill_down, Chill=chill, Chill_Peek=chill_peek, Chill_Wait=chill_wait, Chill_Off=chill_off, Chill_Up=chill_up)
def make(only=None):
    out = _b4([n for n in only if n not in NEW] or ['-']) if only else _b4()
    for n, f in NEW.items():
        if not only or n in only: out[n] = f()
    return out
if __name__ == '__main__':
    import sys
    for n, c in make(sys.argv[1:] or list(NEW)).items():
        H = np.array([q['H'] for q in c['frames']]); m = np.array([q['miss'] for q in c['frames']]).max(0); ix = [i for n_, i in IX.items() if n_ != 'phones']; j = np.abs(np.diff(H[:, ix], 2, axis=0)).max(2); q = np.argsort(-j.max(1))[:3]; sp = np.linalg.norm(np.diff(H[:, [IX['head'], IX['hand_L'], IX['hand_R'], IX['hips']]], axis=0), axis=2).max(1)
        print(f"{n:13s} {c['times'][-1]:.2f} s  out of reach hand {m[:2].max():.3f} foot {m[2:].max():.3f}  tail lowest {H[:, [IX[f'tail_{i}'] for i in range(9)], 2].min():.3f}  slowest {sp.min() * 60:.3f}/s  sharpest", [(round(c['times'][i + 1], 2), M.NAMES[ix[j[i].argmax()]], round(float(j[i].max()), 3)) for i in q])
