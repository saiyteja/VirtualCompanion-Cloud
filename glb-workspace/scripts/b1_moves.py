"""Movements of the blue monkey: one continuous performance on a phone screen, timed after the reference video.
World: x = across the screen, z = up, y = depth (viewer at -y). Every limb is solved so that hands and feet really hold their spot.
  frame list: perform(fps) -> list of dict(R, H, S per bone, extras)"""
import numpy as np, math
import b1_monkey as M
from b1_monkey import A, unit, smooth, IX, NAMES, BONES
PI = math.pi; rad = math.radians
REST = np.array([BONES[n][1] for n in NAMES]); PAR = [IX[BONES[n][0]] if BONES[n][0] else -1 for n in NAMES]
def Rx(a): c, s = math.cos(a), math.sin(a); return np.array([[1, 0, 0], [0, c, -s], [0, s, c]])
def Ry(a): c, s = math.cos(a), math.sin(a); return np.array([[c, 0, s], [0, 1, 0], [-s, 0, c]])
def Rz(a): c, s = math.cos(a), math.sin(a); return np.array([[c, -s, 0], [s, c, 0], [0, 0, 1]])
def ypr(e): return Rz(rad(e[0])) @ Rx(rad(e[1])) @ Ry(rad(e[2]))       # turn, bow forward, lean to its left
def fr(a, b): a = unit(a); b = unit(b - a * (a @ b)); return np.stack([a, b, np.cross(a, b)], 1)
def key(t, ks):
    """smooth curve through (time, value, ...) rows without overshoot"""
    from scipy.interpolate import PchipInterpolator
    k = tuple(map(tuple, ks)); f = key.c.get(k)
    if f is None: a = np.array(ks, float); f = key.c[k] = (PchipInterpolator(a[:, 0], a[:, 1:], axis=0), a[0, 0], a[-1, 0])
    r = f[0](np.clip(t, f[1], f[2])); return float(r[0]) if len(r) == 1 else r
key.c = {}

W, TOP = 2.70, 5.72                 # screen width and height in monkey heights
WALL = W - .012
FLOOR = 0.
# ---------------------------------------------------------------- timing (seconds)
STOP, JUMP, GRAB, REST0, REST1, BONK, SLIP, FALL, LAND, WAKE, RISE, WAVE, END = 4.80, 6.45, 6.85, 11.10, 12.25, 14.85, 15.45, 15.75, 16.75, 18.65, 19.25, 19.75, 22.0
T, STRIDE = .80, .435               # walk: one foot lands every 0.4 s
CT, CS = .60, .40                   # climb: one hand pulls every 0.3 s
XS = 2.12                           # where it stops in front of the edge
def walk_x(t): v = STRIDE / T; return XS - v * (STOP - t) + (0 if t < STOP - .35 else v * (.35 / 2) * ((t - STOP + .35) / .35) ** 2 * -1 + 0) if t < STOP else XS - v * .175
XE = walk_x(STOP)
HANG = dict(hand=(A(-.215, -.03, -.235), A(.215, -.03, -.235)))

def base(pos, hip=(0, 0, 0), chest=(0, 0, 0), head=(0, 0, 0)):
    return dict(pos=np.array(pos, float), hip=np.array(hip, float), chest=np.array(chest, float), head=np.array(head, float), spin=np.zeros(1), hand=np.zeros((2, 3)), hdir=np.zeros((2, 3)), hpal=np.zeros((2, 3)), epole=np.zeros((2, 3)), foot=np.zeros((2, 3)), toe=np.zeros((2, 3)), sole=np.zeros((2, 3)), kpole=np.zeros((2, 3)), sq=np.array([1., 1.]), curl=np.zeros(2))
SG = (1, -1)
def body(p):      # hips and chest frames of a pose
    Q = Ry(p['spin'][0]); Rh = Q @ ypr(p['hip']); Rc = Rh @ ypr(p['chest']); ph = p['pos']; pc = ph + Rh @ (REST[IX['chest']] - REST[IX['hips']]); return Rh, Rc, ph, pc
def shoulder(p, i): Rh, Rc, ph, pc = body(p); m = A(SG[i], 1, 1); return Rc, pc + Rc @ (M.SHO * m - REST[IX['chest']])
def hipj(p, i): Rh, Rc, ph, pc = body(p); m = A(SG[i], 1, 1); return Rh, ph + Rh @ (M.HIP * m - REST[IX['hips']])
def arm(p, i, off, d, pal, pole):      # hand placed relative to its shoulder, in chest directions; off is written for the left side
    R, s = shoulder(p, i); m = A(SG[i], 1, 1); p['hand'][i] = s + R @ (A(*off) * m); p['hdir'][i] = R @ (unit(A(*d)) * m); p['hpal'][i] = R @ (unit(A(*pal)) * m); p['epole'][i] = R @ (unit(A(*pole)) * m)
def leg(p, i, off, toe, sole, pole):
    R, s = hipj(p, i); m = A(SG[i], 1, 1); p['foot'][i] = s + R @ (A(*off) * m); p['toe'][i] = R @ (unit(A(*toe)) * m); p['sole'][i] = R @ (unit(A(*sole)) * m); p['kpole'][i] = R @ (unit(A(*pole)) * m)
def swingarm(p, i, a, out=16, bend=25):
    """arm hanging and swinging: a = degrees forward"""
    a1, a2, o = rad(a), rad(a + bend), rad(out); u = A(math.sin(o), -math.sin(a1) * math.cos(o), -math.cos(a1) * math.cos(o)); w = A(math.sin(o * .5), -math.sin(a2) * math.cos(o * .5), -math.cos(a2) * math.cos(o * .5)); arm(p, i, u * M.ELB + w * M.WRI, w, (-1, 0, -.2), (.35, 1, 0))
def stand_foot(p, i, x, yaw, side=.078, pitch=0., z=0.):
    q = Rz(rad(yaw)); f = q @ A(0, -1, 0); s = q @ A(SG[i], 0, 0); a = rad(pitch); p['toe'][i] = f * math.cos(a) + A(0, 0, math.sin(a)); p['sole'][i] = -A(0, 0, 1) * math.cos(a) + f * math.sin(a); p['foot'][i] = A(x + s[0] * side, s[1] * side, .045 + z); p['kpole'][i] = f + s * .22

def P_walk(t):
    x = walk_x(t); c = (x - XE) / STRIDE + 40.5; beat = (c * 2) % 1               # beat 0 = a foot lands
    drop = math.exp(-beat * 5.5) * math.sin(min(beat * 7.5, PI)); lift = math.sin(PI * smooth(.25, 1, beat))
    side = math.sin(2 * PI * c + .5); s1 = math.cos(2 * PI * c)
    p = base((x + .012 * math.sin(4 * PI * c), 0, .322 - .042 * drop + .018 * lift), (66 + 7 * s1, 7 + 4 * drop, 6.5 * side), (-13 * s1, -3 + 4 * drop, -8.5 * side), (0, 0, 0))
    cl = (c - .055) % 1; bl = (cl * 2) % 1; nod = math.exp(-bl * 4.5) * math.sin(min(bl * 6, PI)); p['head'][:] = (-36 + 6 * s1, -2 + 11 * nod, -4.5 * math.sin(2 * PI * c - .35))
    D = .60
    for i in (0, 1):
        u = (c + (0 if i == 0 else .5)) % 1; hd = 0; half = STRIDE * D / 2
        if u < D: fx = half - STRIDE * u; h = 0; pit = 26 * (1 - smooth(0, .13, u)) - 34 * smooth(.70, 1, u / D)
        else:
            k = (u - D) / (1 - D); e = smooth(0, 1, k); fx = -half + (2 * half) * (e * .85 + k * .15); h = .088 * math.sin(PI * k ** .85) ; pit = -34 * (1 - smooth(0, .5, k)) + 26 * smooth(.45, 1, k)
        rise = max(0, -math.sin(rad(pit))) * .112 + max(0, math.sin(rad(pit))) * .030
        stand_foot(p, i, x + fx, 72, .062, pit, h + rise)
        sw = math.cos(2 * PI * (c + (.5 if i == 0 else 0)) - .30); swingarm(p, i, 33 * sw + 2, 19 + 5 * drop, 26 + 16 * max(0, sw))
    p['sq'][:] = (1 + .040 * drop, 1 - .060 * drop + .014 * lift); p['curl'][:] = .25; return p

def P_look(t):      # stops, looks up along the edge, crouches, springs
    k = STOP; z = key(t, [(k, .322), (k + .13, .298), (k + .4, .322), (5.9, .326), (6.12, .322), (6.34, .222), (6.42, .222), (6.55, .400)])
    p = base((XE + key(t, [(k, 0), (k + .15, .014), (k + .45, 0), (6.1, 0), (6.34, -.03), (6.5, .03)]), 0, z), (66, key(t, [(k, 8), (k + .15, 13), (k + .5, 2), (5.9, -3), (6.34, 34), (6.42, 34), (6.55, 2)]), key(t, [(k, 0), (5.6, 3), (6.1, 0)])),
             (0, key(t, [(k, 0), (5.9, -3), (6.34, 10), (6.55, -8)]), 0), key(t, [(k, -36, 6, 0), (k + .22, -36, 13, 0), (k + .5, -34, -2, 0), (5.45, -26, -24, 6), (5.75, -26, -27, 6), (5.98, -54, -6, -7), (6.12, -50, -6, -5), (6.34, -36, -26, 0), (6.55, -30, -24, 0)]))
    for i in (0, 1): stand_foot(p, i, XE + A(.02, -.035)[i], 68, .070); swingarm(p, i, key(t, [(k, 12 - 24 * i), (k + .4, 4), (6.05, 3), (6.34, -62), (6.42, -60), (6.68, 95)]), 19, key(t, [(k, 28), (5.9, 16), (6.34, 26)]))
    s = key(t, [(k, 0), (k + .12, .04), (k + .3, -.01), (6.05, 0), (6.35, .08), (6.42, .09), (6.55, -.07)]); p['sq'][:] = (1 + s * .7, 1 - s); p['curl'][:] = .2; return p

# ---- climb
def climb_c(t):      # climb phase: runs, rests, runs again
    t1 = np.clip(t, GRAB, REST0); a = (t1 - GRAB) / CT; b = max(0, min(t, BONK) - REST1) / CT; return a + b
C0 = climb_c(REST0); ZG = .74
def climb_z(c): return ZG + CS * c + .020 * math.sin(4 * PI * c - .4)
CS = (TOP - .715 - ZG) / climb_c(BONK)      # so that the head meets the top edge exactly at BONK
def grip(i, c, foot, D=.60):
    """holding place of a hand or foot: (height, 0 holding .. 1 middle of the swing, swing progress)"""
    c = c + ((0 if i == 0 else .5) if not foot else (.5 if i == 0 else 0)) + (.0 if not foot else -.07); n = math.floor(c); u = c - n; org = -((0 if i == 0 else .5) if not foot else (.5 if i == 0 else 0)) - (.0 if not foot else -.07)
    h = lambda m: ZG + CS * (m + org + D / 2); 
    if u < D: return h(n), 0., 0.
    k = (u - D) / (1 - D); e = smooth(0, 1, k); return h(n) + CS * e, math.sin(PI * k), k
def P_climb(t, c=None):
    c = climb_c(t) if c is None else c; pull = math.sin(4 * PI * c - .4); s1 = math.cos(2 * PI * (c - .30))            # s1 > 0: left hand high
    p = base((WALL - .238 + .020 * pull, 0, climb_z(c)), (74 + 5 * s1, 8 - 5 * pull, 7 * s1), (-9 * s1, -5 + 5 * pull, 6 * s1), (-40 - 5 * s1, -11 - 5 * math.sin(4 * PI * c + .5), -4 - 5 * math.cos(2 * PI * (c - .22))))
    up = A(0, 0, 1); toW = A(1, 0, 0)
    for i in (0, 1):
        d = SG[i]; z, sw, k = grip(i, c, False); p['hand'][i] = A(WALL - .050 - .075 * sw, d * .115 - .03, z + .232 + .02 * sw); p['hdir'][i] = unit(up + toW * (.12 - .35 * sw)); p['hpal'][i] = toW; p['epole'][i] = A(-.55, d * .75, -.75)
        z, sw, k = grip(i, c, True); p['foot'][i] = A(WALL - .058 - .070 * sw, d * .088 - .01, z - .122); p['toe'][i] = unit(up + toW * (.10 - .5 * sw)); p['sole'][i] = toW; p['kpole'][i] = A(-.35, d * .8, .75)
        p['curl'][i] = .15 + .35 * sw
    s = .025 * pull; p['sq'][:] = (1 - s * .6, 1 + s); return p
def P_rest(t):       # leans back on one arm, giggles and waves to the viewer
    p = P_climb(t, C0); u = t - REST0; g = math.sin(2 * PI * u * 4.2) * smooth(.2, .35, u) * (1 - smooth(.85, 1.05, u)); q = P_climb(t, C0)
    p['pos'] += A(-.035, 0, -.012 + .010 * g); p['hip'][:] = (34, 0, -7); p['chest'][:] = (-12, -7 + 2 * g, -5); p['head'][:] = (-14, 2 + 3 * g, 9 + 3 * g)
    w = 22 * math.sin(2 * PI * u * 2.6); a = rad(24 + w); arm(p, 1, (.185 + .045 * math.sin(a), -.10, .125), (math.sin(a), -.1, math.cos(a)), (0, -1, .1), (.8, .2, -.8)); return p
def P_bonk(t):       # head hits the top edge, squeezed; then it notices that it lost its grip
    c = climb_c(BONK); p = P_climb(t, c); u = t - BONK; h = math.exp(-u * 7) * math.sin(min(u * 16, PI)); z = key(t, [(BONK, 0), (BONK + .07, .012), (BONK + .2, -.055), (BONK + .4, -.035), (SLIP, -.050), (FALL, -.055)]); p['pos'][2] += z; p['pos'][0] -= .055 * smooth(BONK, BONK + .3, t)
    p['head'][:] = key(t, [(BONK, -42, -14, -5), (BONK + .08, -42, 16, 0), (BONK + .3, -40, 10, 4), (BONK + .45, -30, -4, 0)]); p['sq'][:] = (1 + .14 * h, 1 - .20 * h); return p
def P_flail(t):      # both hands off the edge, turned to the viewer, arms winding, tipping backwards
    p = P_bonk(t); u = t - SLIP + .1; tip = key(t, [(SLIP - .15, 0), (SLIP + .05, -5), (SLIP + .18, 2), (FALL, -24), (FALL + .1, -40)])
    p['hip'][:] = (24, -3, tip); p['chest'][:] = (-6, -6, tip * .3); p['head'][:] = (-12, 1, -tip * .3); p['pos'][0] += tip * .0030
    for i in (0, 1): a = 2 * PI * (u * 3.4 + .5 * i); arm(p, i, ((.135 if i == 0 else .205) + .025 * math.cos(a), -.07 + .05 * math.sin(a), .075 + .085 * math.sin(a)), (.5 + .3 * math.cos(a), -.1, .8), (0, -1, 0), (.7, .5, -.6))
    p['curl'][:] = -.3; return p
XF, ZL = WALL - .60, .150
def P_fall(t):       # free fall with one full turn backwards; heavy, no floating
    z0 = P_flail(FALL)['pos'][2]; x0 = P_flail(FALL)['pos'][0]; u = max(0, t - FALL); D = LAND - FALL; k = min(u / D, 1.); g = (z0 - ZL) * 2 / D ** 2 * .90; v0 = (z0 - ZL) * .10 / D; z = z0 - v0 * u - .5 * g * u * u
    x = x0 + (XF - x0) * (1 - (1 - k) ** 1.7); s0 = smooth(-.16, .97, 0); turn = -rad(24 + 336 * (smooth(-.16, .97, k) - s0) / (1 - s0)); a = u * 2 * PI
    p = base((x, 0, z), (12, -6, 0), (4 * math.sin(a * 2.2), -9, 5 * math.sin(a * 2.5)), (0, -4 + 5 * math.sin(a * 2.8), 5 * math.sin(a * 2.2))); p['spin'][0] = turn; c = Ry(turn) @ A(0, 0, .16); p['pos'] += (A(0, 0, .16) - c) * (1 - smooth(.8, 1, k)) * min(1, 4 * k)
    for i in (0, 1):
        q = a * 2.6 + PI * i; e = smooth(.70, 1, k); arm(p, i, A(.185 + .02 * math.sin(q), -.03 + .06 * math.cos(q), .095 + .085 * math.sin(q)) * (1 - e) + A(.150, -.06, -.150) * e, A(.75, -.1, .6 + .5 * math.sin(q)) * (1 - e) + A(.8, -.5, -.25) * e, (0, -1, -1.6 * e), (.3, .8, -.5 + .8 * e)); q = a * 2.1 + PI * i; s = smooth(.72, 1, k)
        leg(p, i, (.055 + .02 * math.cos(q), -.115 + .06 * math.sin(q) - .06 * s, -.185 + .05 * math.cos(q) + .13 * s), (.25, -.55, .75), (0, -.9, -.5), (.35, -.8, .5))
    p['sq'][:] = (1 - .055 * smooth(0, .5, k), 1 + .085 * smooth(0, .5, k)); p['curl'][:] = -.35; return p
def P_sit(t):        # THUD: squash, one small bounce, then dizzy swaying
    u = t - LAND; hop = .085 * max(0, math.sin(PI * (u - .10) / .34)) if .10 < u < .44 else 0.; sq = key(u, [(-.02, -.07), (.045, .34), (.10, .20), (.20, -.10), (.36, -.05), (.47, .11), (.60, -.025), (.75, .012), (.95, 0)])
    amp = smooth(.45, .9, u) * (1 - smooth(1.70, 1.95, u)); w = 2 * PI * u / 1.05; sh = smooth(1.98, 2.06, u) * (1 - smooth(2.36, 2.46, u)); shake = sh * 20 * math.sin(2 * PI * (u - 1.98) * 5.2)
    p = base((XF + .012 * amp * math.sin(w), 0, ZL + hop), (6, -3 + 3 * amp * math.cos(w), 5 * amp * math.sin(w)), (0, 5, 4 * amp * math.sin(w - .5)), key(u, [(-.02, 0, -4, 0), (.05, 0, 20, 0), (.16, 0, 8, 3), (.30, 0, -9, -2), (.48, 0, 15, 2), (.75, 0, 2, 0)]))
    p['head'] += A(9 * amp * math.sin(w - .9) + shake, 8 * amp * math.cos(w - .9) + 5 * sh, 13 * amp * math.sin(w - .9)); flo = 1 - min(1, hop / .05)
    for i in (0, 1):
        d = SG[i]; spread = .03 * max(0, sq); p['hand'][i] = A(p['pos'][0] + d * (.215 + spread), -.035, .040 + hop * 1.35); p['hdir'][i] = unit(A(d * .85, -.6, -.12 - .3 * (1 - flo))); p['hpal'][i] = A(0, 0, -1); p['epole'][i] = A(d * .8, .6, .35)
        p['foot'][i] = A(p['pos'][0] + d * (.092 + spread), -.205, .080 + hop * 1.35); p['toe'][i] = unit(A(d * .20, -.32, .95)); p['sole'][i] = A(0, -1, -.25); p['kpole'][i] = A(d * .55, -.1, .9)
    p['sq'][:] = (1 + sq * .72, 1 - sq); p['curl'][:] = -.15; p['spin'][0] = -2 * PI; return p
def P_wave(t):       # stands up with a push and waves
    u = t - RISE; z = key(u, [(0, ZL), (.10, ZL - .012), (.34, .345), (.46, .334), (.60, .322), (.75, .324)]); b = math.sin(2 * PI * max(0, u - .5) * 1.3) * smooth(.5, .8, u)
    p = base((XF + key(u, [(0, 0), (.3, .01), (.6, 0)]), 0, z), (8, key(u, [(0, -3), (.12, 24), (.34, 4), (.6, -1)]), 2.5 * b), (0, key(u, [(0, 5), (.4, -3)]), 2.5 * b), (0, key(u, [(0, 2), (.14, 9), (.36, -9), (.55, -2)]), 5 * b - 3 * smooth(.4, .7, u)))
    for i in (0, 1): stand_foot(p, i, XF, 8 + SG[i] * 12, .085); p['foot'][i][1] += -.05
    low = 1 - smooth(.15, .32, z); swingarm(p, 0, 6 + 3 * b + 25 * low, 21 + 14 * low, 22 + 55 * low); w = rad(20 + 26 * math.sin(2 * PI * (u - .45) * 2.3)); k = smooth(.0, .45, u); arm(p, 1, (.195 + .040 * math.sin(w), -.09, -.12 + .235 * k), (math.sin(w), -.05, math.cos(w)), (0, -1, .05), (.8, .25, -.8)); p['curl'][:] = (.2, -.25)
    s = key(u, [(0, 0), (.10, .06), (.30, -.08), (.48, .045), (.62, -.012), (.8, 0)]); p['sq'][:] = (1 + s * .7, 1 - s); p['spin'][0] = -2 * PI; return p

def mix(a, b, k): return {n: a[n] * (1 - k) + b[n] * k for n in a}
SEG = [(P_walk, STOP - .02, .14), (P_look, 6.50, .34), (P_climb, REST0, .34), (P_rest, REST1 - .28, .28), (P_climb, BONK, .02), (P_bonk, SLIP - .22, .20), (P_flail, FALL - .0, .12), (P_fall, LAND - .035, .035), (P_sit, RISE, .10), (P_wave, 99, 0)]
def pose(t):
    for j, (fn, end, bl) in enumerate(SEG):
        if t < end: return fn(t)
        if t < end + bl:
            k = float(smooth(end, end + bl, t)); p = mix(fn(t), SEG[j + 1][0](t), k)
            if fn is P_look: p['pos'] += A(-.03, 0, .06) * math.sin(PI * k)              # leap toward the edge
            return p

def limb(R, H, a, b, c, target, l1, l2, u0, p0, pole):
    """two-bone reach. a, b, c = bone names; returns how far the target was out of reach"""
    s = H[IX[a]]; d = target - s; L = np.linalg.norm(d); m = (l1 + l2) * .998; miss = max(0, L - m); L = np.clip(L, abs(l1 - l2) + .05, m); d = unit(d); pole = unit(pole - d * (pole @ d)); x = (l1 * l1 - l2 * l2 + L * L) / (2 * L); y = math.sqrt(max(l1 * l1 - x * x, 0)); e = s + d * x + pole * y; w = s + d * L
    ax = np.cross(d, pole); q0 = fr(u0, np.cross(u0, p0)); R[IX[a]] = fr(e - s, -ax * -1) @ q0.T; R[IX[b]] = fr(w - e, ax) @ q0.T; H[IX[b]] = e; H[IX[c]] = w; return miss
def solve(p):
    n = len(NAMES); R = np.tile(np.eye(3), (n, 1, 1)); H = REST.copy(); S = np.ones((n, 3)); Rh, Rc, ph, pc = body(p); miss = np.zeros(4)
    R[IX['hips']], H[IX['hips']], R[IX['chest']], H[IX['chest']] = Rh, ph, Rc, pc; R[IX['head']] = Rc @ ypr(p['head']); H[IX['head']] = pc + Rc @ (REST[IX['head']] - REST[IX['chest']])
    for i, s in enumerate('LR'):
        g = SG[i]; m = A(g, 1, 1); u = M.ARMD * m; H[IX[f'armU_{s}']] = shoulder(p, i)[1]; H[IX[f'legU_{s}']] = hipj(p, i)[1]
        miss[i] = limb(R, H, f'armU_{s}', f'armL_{s}', f'hand_{s}', p['hand'][i], M.ELB, M.WRI, u, A(0, 1, 0), p['epole'][i]); miss[2 + i] = limb(R, H, f'legU_{s}', f'legL_{s}', f'foot_{s}', p['foot'][i], M.THI, M.SHI, A(0, 0, -1), A(0, -1, 0), p['kpole'][i])
        pal = np.cross(u, A(0, -1, 0)); pal = pal if pal[0] * g < 0 else -pal; Rw = fr(p['hdir'][i], p['hpal'][i]) @ fr(u, pal).T; R[IX[f'hand_{s}']] = Rw; b = np.cross(u, pal); c = rad(75 * p['curl'][i]); H[IX[f'fing_{s}']] = H[IX[f'hand_{s}']] + Rw @ (REST[IX[f'fing_{s}']] - REST[IX[f'hand_{s}']])
        K = np.cross(np.eye(3), -b); K = np.array([[0, -b[2], b[1]], [b[2], 0, -b[0]], [-b[1], b[0], 0]]); R[IX[f'fing_{s}']] = Rw @ (np.eye(3) + math.sin(c) * K + (1 - math.cos(c)) * K @ K)
        R[IX[f'foot_{s}']] = fr(p['toe'][i], p['sole'][i]) @ fr(A(0, -1, 0), A(0, 0, -1)).T
    return R, H, S, miss

# ---------------------------------------------------------------- face: which eyes and mouth, and blinking
BLINK = [2.35, 5.02, 7.55, 10.3, 13.3, 20.0]
def face(t):
    o = 1.
    for b in BLINK: o = min(o, 1 - .93 * math.exp(-((t - b) / .055) ** 4) if abs(t - b) < .2 else 1)
    eye, mouth, mo, brow, wide = 'O', 'S', 1., 0., 1.
    if REST0 + .18 < t < REST1 - .28: eye, mouth, mo = 'H', 'O', .70 + .22 * math.sin(2 * PI * (t - REST0) * 4.2)
    if BONK < t < BONK + .38: eye, o, mouth, mo, brow = 'O', .07 + .5 * max(0, 1 - (t - BONK) / .06), 'O', .5, -1
    if BONK + .38 <= t < LAND - .04: eye, mouth, mo, brow, wide = 'O', 'O', key(t, [(BONK + .38, .6), (FALL, .85), (FALL + .2, 1.15), (LAND, 1.15)]), 1.5, 1.09
    if LAND - .04 <= t < WAKE + .04: eye, mouth, mo, brow = 'S', 'O', .50 + .05 * math.sin(t * 9), .7
    if WAKE + .04 <= t < RISE + .10: eye, o, mouth = 'O', .07, 'S'
    if RISE + .10 <= t < RISE + .25: eye, o, mouth, mo = 'O', .07 + .93 * float(smooth(RISE + .1, RISE + .25, t)), 'O', .6
    if t >= RISE + .25: mouth, mo, brow = 'O', .80 + .16 * math.sin(t * 8.5), .6
    if t > WAVE + .55: eye = 'H'
    return dict(eye=eye, open=o, mouth=mouth, mo=mo, brow=brow, wide=wide)
def apply_face(R, H, S, f, t):
    Rh, ph = R[IX['head']], H[IX['head']]; at = lambda n: ph + Rh @ (REST[IX[n]] - REST[IX['head']])
    for n in NAMES:
        if n[:3] == 'eye' or n[:5] in ('brow_', 'mouth'): R[IX[n]] = Rh; H[IX[n]] = at(n)
    for s, g in (('L', 1), ('R', -1)):
        for k in 'OHS': S[IX[f'eye{k}_{s}']] = 1e-4 if f['eye'] != k else 1
        if f['eye'] == 'O': S[IX[f'eyeO_{s}']] = (f['wide'] * (1 + .10 * (1 - f['open'])), 1, f['wide'] * f['open'])
        if f['eye'] == 'S': n = M.front(M.HC, M.HR, g * M.EYE[0], M.EYE[1], 0.)[1]; q = -g * t * 7.5; K = np.array([[0, -n[2], n[1]], [n[2], 0, -n[0]], [-n[1], n[0], 0]]); R[IX[f'eyeS_{s}']] = Rh @ (np.eye(3) + math.sin(q) * K + (1 - math.cos(q)) * K @ K)
        H[IX[f'brow_{s}']] = at(f'brow_{s}') + Rh @ A(0, 0, .010 * f['brow']); R[IX[f'brow_{s}']] = Rh @ Ry(g * .22 * max(0, f['brow']) - g * .30 * max(0, -f['brow']))
    S[IX['mouthS']] = 1 if f['mouth'] == 'S' else 1e-4; S[IX['mouthO']] = 1e-4 if f['mouth'] == 'S' else (.75 + .25 * f['mo'], 1, f['mo'])

# ---------------------------------------------------------------- tail, hair and ears follow with weight (springs)
def tail_goal(t, i):
    """wanted bend at each tail joint, degrees: (up, sideways)"""
    hang = smooth(GRAB - .3, GRAB + .3, t) * (1 - smooth(FALL - .2, FALL, t)); air = smooth(FALL - .1, FALL + .2, t) * (1 - smooth(LAND - .05, LAND + .1, t)); sit = smooth(LAND - .05, LAND + .1, t) * (1 - smooth(RISE, RISE + .4, t))
    w = 2 * PI * (t / T if t < STOP else t / 1.3); c = climb_c(t); walk = 1 - max(hang, air, sit); up = 0.; sd = 0.
    up += walk * ([-34, 6, 30, 38, 34, 26, 16, 8, 4][i] + 5 * math.sin(w * 2 - .55 * i)); sd += walk * 9 * math.sin(w - .5 * i)
    up += hang * ([-46, 2, 16, 26, 28, 26, 22, 16, 10][i] + 11 * math.sin(2 * PI * c - .60 * i)); sd += hang * 5 * math.sin(2 * PI * c - .5 * i)
    up += air * ([20, 8, 6, 8, 8, 8, 6, 6, 6][i] + 10 * math.sin(t * 17 - .7 * i)); up += sit * ([-8, 2, 2, 5, 8, 12, 12, 10, 8][i]); sd += sit * (15 + 4 * math.sin(t * 5 - .5 * i)); return up, sd
class Follow:
    def __init__(s): s.d = None; s.h = None
    def step(s, R, H, t, dt):
        Rh, ph = R[IX['hips']], H[IX['hips']]; root = ph + Rh @ (M.TAILR - REST[IX['hips']]); N = M.TAILN; goal = []; Q = Rh.copy()
        for i in range(N): u, sd = tail_goal(t, i); Q = Q @ Rx(rad(u)) @ Rz(rad(sd)); goal.append(Q.copy())
        g = np.array([q @ M.TAILD for q in goal]); hd = R[IX['head']]; hg = np.array([hd @ A(0, 0, 1), hd @ A(1, 0, 0), hd @ A(-1, 0, 0)]); hr = H[IX['head']] + hd @ (REST[IX['hair']] - REST[IX['head']])
        if s.d is None: s.d, s.v = g.copy(), 0 * g; s.h, s.hv = hg.copy(), 0 * hg; s.r = root.copy(); s.rv = A(0, 0, 0); s.k = hr.copy(); s.kv = A(0, 0, 0)
        n = max(1, int(round(dt / .002))); r0, k0 = s.r.copy(), s.k.copy(); v1, w1 = (root - r0) / dt, (hr - k0) / dt; acc = np.clip((v1 - s.rv) / dt, -45, 45); kac = np.clip((w1 - s.kv) / dt, -45, 45); s.rv, s.kv, s.r, s.k = v1, w1, root.copy(), hr.copy(); stiff = np.linspace(330, 95, N)[:, None]; damp = 2 * .42 * np.sqrt(stiff)
        for _ in range(n):
            h = dt / n; a = stiff * (g - s.d) - damp * s.v - acc * np.linspace(.35, 1.0, N)[:, None] * 1.1 - v1 * np.linspace(.3, 1.6, N)[:, None] * 1.6; s.v += a * h; s.d = unit(s.d + s.v * h); s.v -= s.d * (s.v * s.d).sum(1, keepdims=True)
            a = 420 * (hg - s.h) - 2 * .26 * 20.5 * s.hv - kac * np.array([[1.5], [.55], [.55]]) - w1 * np.array([[2.2], [.5], [.5]]); s.hv += a * h; s.h = unit(s.h + s.hv * h)
        pt = root; prev = Rh
        turn = lambda Q, a, b: (lambda v, c: (np.eye(3) + (K := np.array([[0, -v[2], v[1]], [v[2], 0, -v[0]], [-v[1], v[0], 0]])) + K @ K / (1 + c)) @ Q)(np.cross(a, b), max(float(a @ b), -.98))
        for i in range(N): prev = turn(prev, prev @ M.TAILD, s.d[i]); R[IX[f'tail_{i}']] = prev; H[IX[f'tail_{i}']] = pt; pt = pt + s.d[i] * M.TAILL
        for j, (nm, ax) in enumerate((('hair', A(0, 0, 1)), ('ear_L', A(1, 0, 0)), ('ear_R', A(-1, 0, 0)))): R[IX[nm]] = turn(hd, hd @ ax, s.h[j]); H[IX[nm]] = H[IX['head']] + hd @ (REST[IX[nm]] - REST[IX['head']])

def perform(fps=30, t0=0., t1=END):
    F = Follow(); out = []; t = 0. - .3; dt = 1 / fps
    for k in range(-int(.3 * fps), int(round(END * fps))):
        t = k * dt; p = pose(t); R, H, S, miss = solve(p); apply_face(R, H, S, face(t), t); F.step(R, H, t, dt)
        if t >= 0: out.append(dict(t=t, R=R, H=H, S=S, miss=miss, p=p, face=face(t)))
    return out
def skin(D, fr_):
    """vertex positions of one frame; squash and stretch act around the contact point"""
    v, J, Wt = D['v'], D['J'], D['W']; R, H, S = fr_['R'], fr_['H'], fr_['S']; out = np.zeros_like(v)
    for k in range(2):
        j = J[:, k]; x = (v - REST[j]) * S[j]; out += Wt[:, k:k + 1] * (np.einsum('nij,nj->ni', R[j], x) + H[j])
    p, t = fr_['p'], fr_['t']; sx, sz = p['sq']; hold = GRAB - .2 < t < FALL; piv = p['pos'] * A(1, 1, 0) if not hold else A(WALL, 0, TOP - .01 if t > BONK - .05 else p['pos'][2])
    if FALL <= t < LAND - .035: piv = p['pos'] + A(0, 0, .2)
    return piv + (out - piv) * A(sx, sx, sz)
if __name__ == '__main__':
    fr_ = perform(30); ms = np.array([f['miss'] for f in fr_]); t = np.array([f['t'] for f in fr_]); print('climb step', round(CS, 3))
    for n, a, b in (('walk', .3, STOP), ('look', STOP, 6.5), ('climb', 7.0, REST0), ('rest', REST0, REST1), ('climb2', REST1, BONK), ('bonk', BONK, FALL), ('fall', FALL, LAND), ('sit', LAND, RISE), ('wave', RISE, END)): k = (t >= a) & (t < b); print(n, 'out of reach: hand %.3f foot %.3f' % (ms[k][:, :2].max(), ms[k][:, 2:].max()))
    H = np.array([f['H'] for f in fr_]); sp = np.linalg.norm(np.diff(H, axis=0), axis=2); j = np.abs(np.diff(H, 2, axis=0)).max(2); q = np.argsort(-j.max(1))[:12]; print('sharpest moments', [(round(t[i + 1], 2), NAMES[j[i].argmax()], round(j[i].max(), 3)) for i in q])
