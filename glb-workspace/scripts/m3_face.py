"""Milestone 3 face: eyelids, lips, mouth cavity, eyes, teeth, tongue, nose, brows and tufts on the approved Milestone 2 body.
Every M2 vertex outside the front of the head stays exactly where it was. Units as in M2: height ~1, faces -Y, its left +X, up +Z.
  build() -> Face object: skin mesh, separate parts, and one position set per facial shape (see KEYS)."""
import sys, os, math
import numpy as np
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import m2_body as mb
from m2_body import A, unit, smin, smax, Sweep, F
from collections import defaultdict
from scipy.interpolate import PchipInterpolator
Z = lambda x, a, b: (lambda t: t * t * (3 - 2 * t))(np.clip((np.asarray(x, float) - a) / (b - a), 0, 1))
rx = lambda deg: (lambda c, s: np.array([[1, 0, 0], [0, c, -s], [0, s, c]]))(math.cos(math.radians(deg)), math.sin(math.radians(deg)))   # + = chin / nose down
FLIP = np.array([-1., 1, 1])

# ------------------------------------------------------------------ facial shapes. 0-12 keep the names and order the app already uses
KEYS = ['Eye_Wide', 'Brow_Happy', 'Brow_Sad', 'Brow_Angry', 'Ear_Twitch_L', 'Ear_Twitch_R', 'Blink_Left_Mid', 'Blink_Right_Mid', 'Blink_Left_Full', 'Blink_Right_Full', 'Mouth_Close', 'Mouth_Seal_Corrective', 'Mouth_Open_Original',
        'Lid_Happy', 'Lid_Sad', 'Lid_Angry', 'Mouth_Smile', 'Mouth_Happy', 'Mouth_Sad', 'Mouth_Angry', 'Mouth_Surprised', 'Viseme_A', 'Viseme_E', 'Viseme_I', 'Viseme_O', 'Viseme_U']
MOUTH = dict(   # jaw degrees; corner out / up; upper lip up; lower lip down; width change; forward push; tongue (up, forward); lower teeth up (bite); strict = two-way fold cleaning (shapes revised in v2)
    Mouth_Open_Original=dict(jaw=13), Mouth_Smile=dict(cx=.0045, cz=.0075), Mouth_Happy=dict(jaw=11, cx=.0030, cz=.0070, ul=.0010, tongue=(.002, .004)), Mouth_Sad=dict(cx=-.0030, cz=-.0070, ul=.0012, ll=-.0018, pro=.0008, round=1.6, strict=True),
    Mouth_Angry=dict(cz=-.0035, ul=.0010, ll=-.0018, pro=.0012, round=1.55, strict=True), Mouth_Surprised=dict(jaw=11.5, wide=-.50, pro=.0040, ul=.0030, ll=.0070, cz=-.0030, round=1.0),
    # speech: A tall and open, E half open and wide with the tongue up, I stretched wide with the teeth together, O a round ring, U a small pucker pushed forward
    Viseme_A=dict(jaw=15.5, wide=-.24, cz=-.0050, ul=.0012, ll=.0050, round=.9, tongue=(-.003, 0), bite=-.004, strict=True), Viseme_E=dict(jaw=6.0, cx=.0050, cz=-.0020, ul=.0028, ll=.0025, round=.65, tongue=(.009, .008), bite=-.003, strict=True),
    Viseme_I=dict(jaw=0, cx=.0110, cz=.0020, ul=.0056, ll=.0068, round=.9, tongue=(-.003, -.006), bite=.0030, strict=True), Viseme_O=dict(jaw=8, wide=-.56, pro=.0095, ul=.0032, ll=.0120, cz=-.0010, round=1.1, tongue=(-.005, -.012), bite=-.008, strict=True),
    Viseme_U=dict(jaw=2.0, wide=-.70, pro=.0140, ul=.0018, ll=.0080, round=1.05, tongue=(-.006, -.022), bite=-.007, strict=True))
N_ = lambda s: np.clip(s, -1, 1)      # s: -1 = inner corner of the eye, +1 = outer corner; value = share of the way to closed
LIDS = dict(Eye_Wide=(lambda s: 0 * s - .115, lambda s: 0 * s - .16), Lid_Happy=(lambda s: 0 * s + .06, lambda s: .62 * (1 - .35 * s * s)), Lid_Sad=(lambda s: .15 + .27 * (N_(s) + 1) / 2, lambda s: 0 * s + .10), Lid_Angry=(lambda s: .43 - .33 * (N_(s) + 1) / 2, lambda s: 0 * s + .27))
BROW = dict(Eye_Wide=[(0, .013), (0, .015), (0, .012)], Brow_Happy=[(0, .006), (0, .011), (.001, .006)], Brow_Sad=[(-.007, .019), (-.003, 0), (.001, -.018)], Brow_Angry=[(-.013, -.021), (-.006, -.013), (.003, .012)])
FULL = dict(neutral={}, eyes_closed=dict(Blink_Left_Full=1, Blink_Right_Full=1), half_blink=dict(Blink_Left_Mid=1, Blink_Right_Mid=1), wink=dict(Blink_Left_Full=1, Brow_Happy=.6, Mouth_Happy=1), happy=dict(Brow_Happy=1, Lid_Happy=1, Mouth_Happy=1), smile=dict(Brow_Happy=.6, Lid_Happy=.5, Mouth_Smile=1),
    sad=dict(Brow_Sad=1, Lid_Sad=1, Mouth_Sad=1), angry=dict(Brow_Angry=1, Lid_Angry=1, Mouth_Angry=1), surprised=dict(Eye_Wide=1, Mouth_Surprised=1), mouth_open=dict(Mouth_Open_Original=1), **{'viseme_' + k: {'Viseme_' + k: 1} for k in 'AEIOU'})

# ------------------------------------------------------------------ measurements (relative to the head centre H)
EYE_R, LID = .072, .0050              # a larger, flatter eyeball than the concept's, same visible front: a blink then needs a much shorter lid path
OPEN = (.0428, .0435, .0445)          # opening: half width, up, down
IRIS, PUPIL = math.radians(34.0), math.radians(20.0); GAZE_IN = .10
MW, MZ, MCURVE, MDIP = .0470, -.0755, 5.0, .0032     # mouth: half width, height, smile curve, centre dip
CM, MD = A(0, -.095, -.060), .075     # muzzle rays start here; mouth is laid out on a plane this far in front
LU, LA, IC, R0 = .85, 1.5, 6, 7        # how the lip points spread toward the corner; index of the corner; first head row of the mouth window
LI = np.arange(15); TAU = np.where(LI <= IC, LI / IC, (14 - LI) / (14 - IC))      # half ring of the lips: 0 = middle of the upper lip, IC = corner, 14 = middle of the lower lip
HINGE = A(0, -.030, -.050)

class Face:
    def __init__(s):
        R = s.R2 = mb.build(); B = s.B = R['B']; s.H = B.C.H.astype(float)
        for i, (part, p, k) in enumerate(B.P):      # muzzle: slightly lower and slimmer on top than the M2 block-in, so the lower eyelids have room
            if part == 'head' and isinstance(p, mb.Ell):
                o = p.c - B.C.H
                if abs(o[1] + .1216) < 1e-4 and abs(o[2] + .0589) < 1e-4: B.P[i] = (part, mb.Ell(p.c + A(0, 0, -.0040), (.0560, .0475, .0305)), .024)
                elif abs(o[1] + .1501) < 1e-4: B.P[i] = (part, mb.Ell(p.c + A(0, .0010, -.0035), (.0290, .0266, .0205)), .014)
        s.chin = mb.Ell(B.C.H + A(0, -.1250, -.0900), (.0400, .0400, .0260)); y = B.V['eye']; H = s.H
        f = unit(A(math.sin(math.radians(y['yaw'])), -1, math.tan(math.radians(y['pitch'])))).astype(float); xo = -unit(np.cross(f, (0, 0, 1))).astype(float); s.ef, s.ex, s.eu = f, xo, np.cross(f, xo) * -1
        if s.eu[2] < 0: s.eu = -s.eu
        s.ec = H + A(*y['c']) - f * (EYE_R - y['r']); s.layout(); s.settle()
    # ---- skin surface without eye and mouth openings
    def field(s, P):
        P = np.asarray(P, F); d = s.B.field(P); n = (np.abs(P - s.chin.c) < .08).all(1)
        if n.any(): d[n] = smin(d[n], s.chin.d(P[n]).astype(F), .020)
        for g in (1, -1):
            r = np.linalg.norm(P - (s.ec * A(g, 1, 1)).astype(F), axis=1); n = r < .13
            if n.any(): d[n] = smin(d[n], r[n] - (EYE_R + LID), .016)
        return d
    def grad(s, P, e=.0012):
        P = np.asarray(P, F); I = np.eye(3, dtype=F) * e; return np.stack([s.field(P + I[i]) - s.field(P - I[i]) for i in range(3)], 1) / (2 * e)
    def normal(s, P): g = s.grad(P); return g / np.maximum(np.linalg.norm(g, axis=1, keepdims=True), 1e-6)
    def ray(s, c, D, r0=.0, r1=.16, n=60):
        D = np.asarray(D, F); D = D / np.linalg.norm(D, axis=1, keepdims=True); c = np.broadcast_to(np.asarray(c, F), D.shape); t = np.linspace(r0, r1, n, dtype=F); d = s.field((c[:, None] + D[:, None] * t[None, :, None]).reshape(-1, 3)).reshape(len(D), -1)
        ins = d < 0; i = np.clip(n - 1 - ins[:, ::-1].argmax(1), 0, n - 2); a, b = t[i], t[i + 1]     # last exit
        for _ in range(9): m = (a + b) / 2; inside = s.field(c + D * m[:, None]) < 0; a = np.where(inside, m, a); b = np.where(inside, b, m)
        return (c + D * ((a + b) / 2)[:, None]).astype(float)
    # ---- mouth plane <-> surface
    def surf(s, u, w): return s.ray(s.H + CM, np.stack([u, 0 * u - MD, w - CM[2]], 1), .02, .15)
    def plane(s, P): d = np.asarray(P, float) - s.H - CM; k = MD / np.maximum(-d[:, 1], 1e-3); return d[:, 0] * k, d[:, 2] * k + CM[2], d[:, 1]
    line = staticmethod(lambda u: MZ + MCURVE * u * u - MDIP * np.exp(-(u / .011) ** 2))
    # ---- topology: open two windows in the M2 head grid and fill them with rings
    def layout(s):
        X, Q, tag = s.R2['v'].astype(float), s.R2['f'], s.R2['tag']; nb, sh = defaultdict(set), defaultdict(set)
        for q in Q:
            for i in range(4): nb[q[i]] |= {q[i - 1], q[(i + 1) % 4]}; sh[q[i]] |= set(q)
        mid = [i for i in range(len(X)) if abs(X[i, 0]) < 1e-7 and X[i, 1] < 0 and X[i, 2] > .60]; ch = [min(mid, key=lambda i: X[i, 2])]
        while len(ch) < 30: ch.append([n for n in nb[ch[-1]] if abs(X[n, 0]) < 1e-7 and n not in ch and X[n, 2] > X[ch[-1], 2] - .004][0])
        G = {}
        for r, i in enumerate(ch):
            row = [i, [k for k in nb[i] if X[k, 0] > 1e-6][0]]
            while len(row) < 12: row.append([n for n in nb[row[-1]] if n != row[-2] and n not in sh[row[-2]]][0])
            for c, k in enumerate(row): G[r, c] = int(k)
        s.G = G; EB, MB = (14, 24, 1, 7), (R0, R0 + 6, 0, 4); inside = lambda b, r, c: b[0] <= r < b[1] and b[2] <= c < b[3]
        half = X[:, 0] > -1e-7; old = np.nonzero(half)[0]; new = -np.ones(len(X), int); new[old] = np.arange(len(old)); Qh = [tuple(int(new[i]) for i in q) for q in Q if half[q].all()]
        cut = {frozenset(int(new[G[k]]) for k in ((r, c), (r + 1, c), (r + 1, c + 1), (r, c + 1))) for r in range(29) for c in range(11) if inside(EB, r, c) or inside(MB, r, c)}
        Qh = [q for q in Qh if frozenset(q) not in cut]; P = list(X[old]); T = [tag[i] for i in old]; g = {k: int(new[i]) for k, i in G.items()}; ring = {}
        def add(n, t='head'): k = len(P); P.extend([np.zeros(3)] * n); T.extend([t] * n); return list(range(k, k + n))
        def bridge(a, b, closed): n = len(a); Qh.extend((a[i], a[(i + 1) % n], b[(i + 1) % n], b[i]) for i in range(n if closed else n - 1))
        r0, r1, c0, c1 = EB; lp = [g[r0, c] for c in range(c0, c1)] + [g[r, c1] for r in range(r0, r1)] + [g[r1, c] for c in range(c1, c0, -1)] + [g[r, c0] for r in range(r1, r0, -1)]; prev = lp; ring['eb'] = lp
        for n in ('ea', 'crease', 'lid3', 'lid2', 'lid1', 'rim', 'rimb', 'sock1', 'sock2'): ring[n] = add(32); bridge(prev, ring[n], True); prev = ring[n]
        r0, r1, c0, c1 = MB; lp = [g[r1, c] for c in range(c0, c1)] + [g[r, c1] for r in range(r1, r0, -1)] + [g[r0, c] for c in range(c1, c0 - 1, -1)]; prev = lp; ring['mb'] = lp
        for n in ('ma', 'L0', 'L1', 'L2', 'L3', 'L4', 'L5', 'C1', 'C2', 'C3', 'C4'): ring[n] = add(15); bridge(prev, ring[n], False); prev = ring[n]
        a, b = 5, 4; e = ring['C4']; gr = {}                      # back wall of the mouth: half patch 5 x 4
        for i in range(a + 1): gr[i, 0] = e[i]; gr[i, b] = e[14 - i]
        for k in range(b + 1): gr[a, k] = e[a + k]
        cap = add(a * (b - 1)); ring['cap'] = cap; s.capg = []
        for i in range(a):
            for k in range(1, b): gr[i, k] = cap[i * (b - 1) + k - 1]; s.capg.append((gr[i, k], gr[i, 0], gr[i, b], k / b))
        Qh.extend((gr[i, k], gr[i + 1, k], gr[i + 1, k + 1], gr[i, k + 1]) for i in range(a) for k in range(b))
        used = np.unique(np.array(Qh)); rn = -np.ones(len(P), int); rn[used] = np.arange(len(used)); s.old = np.r_[old, -np.ones(len(P) - len(old), int)][used]; s.P = np.array(P)[used]; s.T = [T[i] for i in used]
        s.ring = {k: np.array([rn[i] for i in v]) for k, v in ring.items()}; s.g = {k: int(rn[i]) for k, i in g.items()}; s.capg = [(rn[a_], rn[b_], rn[c_], t) for a_, b_, c_, t in s.capg]; Qh = [tuple(int(rn[i]) for i in q) for q in Qh]; s.Qh = np.array(mb.orient(Qh))
        E = s.Eh = np.unique(np.sort(np.vstack([s.Qh[:, [i, (i + 1) % 4]] for i in range(4)]), 1), axis=0); s.nh = len(s.P); s.degh = np.bincount(E.ravel(), minlength=s.nh)
        s.midline = np.abs(s.P[:, 0]) < 1e-7; s.midline[s.old < 0] = False
        for n in ('ma', 'L0', 'L1', 'L2', 'L3', 'L4', 'L5', 'C1', 'C2', 'C3', 'C4'): s.midline[s.ring[n][[0, 14]]] = True
        s.midline[s.ring['cap'][:3]] = True
        s.free = np.zeros(s.nh, bool); s.free[[k for (r, c), k in s.g.items() if 4 <= r <= 28 and c <= 9 and k >= 0]] = True; s.free[s.ring['ea']] = s.free[s.ring['ma']] = s.free[s.ring['L0']] = True
    # ---- eyelids: every column slides up and down around the eyeball's left-right axis, so a blink follows the ball
    def lids(s, X, up=None, lo=None, only=None):
        th = np.radians(-123.75 + 11.25 * np.arange(32)); up_ = np.sin(th) >= -1e-9; a, bu, bd = OPEN; b = np.where(up_, bu, bd); phi0 = 0.0
        def coord(k, rho): sx = a * k * np.cos(th) / rho; lat = np.arcsin(np.clip(sx, -1, 1)); return sx, np.arcsin(np.clip((b * k - a * .05 * np.cos(th) * 0) * np.sin(th) / (rho * np.cos(lat)), -1, 1))
        rho = EYE_R + LID; ck = 1.19 - .055 * np.clip(-np.sin(th + .35), 0, 1); cs, cp = coord(ck, rho + .001); sm = a / rho
        close = lambda sx: phi0 - math.radians(17) * (1 - np.clip(sx / sm, -1, 1) ** 2)
        for n, k, r, fr in (('lid3', 1.135, rho + .0004, .32), ('lid2', 1.095, rho + .0009, .64), ('lid1', 1.055, rho + .0009, .93), ('rim', 1., rho + .0002, 1.), ('rimb', .990, EYE_R + .0026, 1.), ('sock1', 1.09, EYE_R + .0022, .90), ('sock2', 1.20, EYE_R + .0016, .50)):
            sx, p = coord(1 + (k - 1) * (ck - 1) / .19 if 1 < k < 1.14 and n != 'sock1' else k, r); pc = close(sx) + np.where(up_, -.004, .004) * (fr > .9) * (np.abs(np.sin(th)) > .01); full = p * (1 - fr) + pc * fr if n in ('sock1', 'sock2') else cp * (1 - fr) + pc * fr
            if n in ('rimb', 'sock1'): full = full + np.where(up_, 1, -1) * (.028 * np.abs(np.sin(th)) if n == 'rimb' else .10 * np.abs(np.sin(th)) ** .5)
            sn = np.clip(sx / sm, -1, 1); t = np.zeros(32) if up is None else np.where(up_, up(sn), lo(sn)) * np.minimum(1, np.abs(np.sin(th)) * 4 + (np.abs(np.sin(th)) > .01) * .4); rm, rp = coord(1., rho + .0002); room = np.clip((cp - p) / np.where(np.abs(cp - rp) < 1e-4, 1, cp - rp), 0, 1) if n not in ('sock1', 'sock2') else 1; q = p + np.where(t >= 0, t * (full - p), t * (close(rm) - rp) * room)
            r_ = r + .0016 * np.clip(t * (1 - t) * 4, 0, 1) + .0014 * np.clip(t, 0, 1) * (n[0] == 'l' or n == 'rim') - np.where(up_, 0, .0006) * (n in ('rim', 'lid1')) * np.clip(t, 0, 1); lat = np.arcsin(np.clip(sx, -1, 1)); X[s.ring[n]] = s.ec + np.outer(r_ * sx, s.ex) + (r_ * np.cos(lat))[:, None] * (np.cos(q)[:, None] * s.ef + np.sin(q)[:, None] * s.eu)
        if up is None: d = np.outer(cs, s.ex) + np.sqrt(1 - cs ** 2)[:, None] * (np.cos(cp)[:, None] * s.ef + np.sin(cp)[:, None] * s.eu); X[s.ring['crease']] = s.ray(s.ec, d, .05, .12)
        return X
    # ---- lips and mouth cavity in their resting (closed) position
    def lips(s, X):
        i, tau = LI, TAU; sg = np.where(i <= IC, 1., -1.); u0 = MW * np.sin(math.pi / 2 * tau ** LU); al = math.pi / 2 * tau ** LA; ks = 1 - .45 * tau ** 4; s.lipuv = {}
        for n, dv, off in (('L0', .0150, 0), ('L1', .0074, .0008), ('L2', .0042, .0021), ('L3', .0014, .0012), ('L4', -.0003, -.0018), ('L5', .0016, -.0060)):
            u, w = u0 + dv * ks * np.sin(al), s.line(u0) + sg * dv * ks * np.cos(al); w = np.where(i == IC, s.line(u0) + dv * ks * .25, w); S = s.surf(u, w); X[s.ring[n]] = S + s.normal(S) * (off * ks)[:, None]; s.lipuv[n] = (u, w, off * ks)
        s.lipuv.pop('L0')
        an = math.pi / 2 * np.where(i <= IC, tau, 2 - tau)
        for n, y, wd, up, dn, zc in (('C1', -.1560, .0370, .0105, .0135, -.0700), ('C2', -.1370, .0400, .0170, .0230, -.0690), ('C3', -.1150, .0370, .0190, .0260, -.0680), ('C4', -.0960, .0270, .0150, .0190, -.0680)):
            x = wd * np.sin(an); z = zc + np.where(i <= IC, up, dn) * np.cos(an) + 5 * x * x; X[s.ring[n]] = s.H + np.stack([x, y + 17 * x * x, z], 1)
        s.cap(X); return X
    def cap(s, X):
        for v, a, b, t in s.capg: X[v] = X[a] * (1 - t) + X[b] * t + np.array([0, .009 * 4 * t * (1 - t), 0])
    def settle(s, it=420):
        X = s.P.copy(); s.lips(X); s.lids(X); fr = np.nonzero(s.free)[0]; E = s.Eh
        for n, (a, b, t) in dict(ea=('eb', 'crease', .6), ma=('mb', 'L0', .5)).items(): X[s.ring[n]] = X[s.ring[a]] * (1 - t) + X[s.ring[b]] * t
        c0 = s.H + np.array([0, -.010, -.020]); keep = None; rn = {int(i): k for k in ('mb', 'ma', 'L0', 'L1') for i in s.ring[k]}; ew = np.ones(len(E))     # hold the two rings around the lips evenly between their neighbours
        for j, (a, b) in enumerate(E): ew[j] = {('L0', 'L1'): 5, ('L0', 'ma'): 3, ('ma', 'mb'): 2, ('L0', 'L0'): .4, ('ma', 'ma'): .5}.get(tuple(sorted((rn.get(int(a), ''), rn.get(int(b), '')))), 1)
        dg = np.zeros(s.nh); np.add.at(dg, E[:, 0], ew); np.add.at(dg, E[:, 1], ew); wt = {(int(a), int(b)): w for (a, b), w in zip(E, ew)}; wt.update({(b, a): w for (a, b), w in wt.items()})
        for k in range(it):
            if k == 0: keep = X.copy(); X = X - c0; X /= np.linalg.norm(X, axis=1, keepdims=True)      # first spread the grid evenly as seen from inside the head
            if k == 260: D = X[fr].copy(); X = keep; X[fr] = s.ray(c0, D, .04, .24)                       # then drop it onto the surface
            L = np.zeros_like(X); np.add.at(L, E[:, 0], X[E[:, 1]] * ew[:, None]); np.add.at(L, E[:, 1], X[E[:, 0]] * ew[:, None]); L[:, 0] = np.where(s.midline, 0, L[:, 0]); mid = s.midline
            if k == 0: extra = dg.copy()
            # midline points also see the mirrored neighbour
            for i in np.nonzero(mid & s.free)[0]:
                if k == 0: s.__dict__.setdefault('mn', {})[i] = [int(b if a == i else a) for a, b in E if i in (a, b)]
                L[i] = sum(X[j] * wt[int(i), j] * (1 if s.midline[j] else 2) for j in s.mn[i]); extra[i] = sum(wt[int(i), j] * (1 if s.midline[j] else 2) for j in s.mn[i])
            Y = X[fr] + .5 * (L[fr] / extra[fr, None] - X[fr]); Y[s.midline[fr], 0] = 0
            if k < 260: X[fr] = Y / np.linalg.norm(Y, axis=1, keepdims=True); continue
            if k % 4 == 0: g = s.grad(Y)
            for _ in range(2 if k > it - 6 else 1): d = np.clip(s.field(Y), -.01, .01); Y = Y - (d / np.maximum((g * g).sum(1), .25))[:, None] * g
            Y[s.midline[fr], 0] = 0; X[fr] = Y
        w = s.free * ~s.midline * (1 - Z(np.linalg.norm((X - s.H - A(.070, -.128, -.092)) / A(1, 1.2, 1), axis=1), .018, .044))      # soften the hollow between chin and cheek
        for _ in range(25): L = np.zeros_like(X); np.add.at(L, s.Eh[:, 0], X[s.Eh[:, 1]]); np.add.at(L, s.Eh[:, 1], X[s.Eh[:, 0]]); X = X + .5 * w[:, None] * (L / s.degh[:, None] - X)
        X[s.midline, 0] = 0; s.P = s.untangle(X); s.ears(); s.finish()
    def folds(s):
        P = s.P[s.Qh]; a = np.cross(P[:, 1] - P[:, 0], P[:, 2] - P[:, 0]); b = np.cross(P[:, 2] - P[:, 0], P[:, 3] - P[:, 0]); return np.nonzero((a * b).sum(1) <= 0)[0]
    def untangle(s, X, both=False):
        """ease skin points of any folded cell toward their neighbours. both: test each cell along both diagonals, so the mirrored side is clean too, and let the lip edge move as well"""
        X = X.copy(); ok = s.free & ~s.midline
        if both: ok = ok.copy(); ok[s.rings('L1', 'L2', 'L3', 'L4')] = True; ok &= ~s.midline
        for _ in range(30 if both else 12):
            P = X[s.Qh]; w = np.zeros(s.nh, bool)
            for P in (P, np.roll(P, 1, 1))[:2 if both else 1]: a = np.cross(P[:, 1] - P[:, 0], P[:, 2] - P[:, 0]); b = np.cross(P[:, 2] - P[:, 0], P[:, 3] - P[:, 0]); w[s.Qh[(a * b).sum(1) <= .15 * np.linalg.norm(a, axis=1) * np.linalg.norm(b, axis=1)]] = True
            w &= ok
            if not w.any(): break
            L = np.zeros_like(X); np.add.at(L, s.Eh[:, 0], X[s.Eh[:, 1]]); np.add.at(L, s.Eh[:, 1], X[s.Eh[:, 0]]); X[w] += (.25 if both else .5) * (L[w] / s.degh[w, None] - X[w])
        return X
    def ears(s):
        """slightly longer, finer ear tips (M2's were blunt)"""
        q = [p for p in s.B.C.ear_in if p.p[-1][0] > 0][0]; w = Z(-q.d(s.P.astype(F)), -.008, .002) * np.array([t.strip('J') in ('ear', 'head') for t in s.T]) * (s.P[:, 2] > s.H[2] + .085)     # iron out the pinch inside the ear
        for _ in range(24): L = np.zeros_like(s.P); np.add.at(L, s.Eh[:, 0], s.P[s.Eh[:, 1]]); np.add.at(L, s.Eh[:, 1], s.P[s.Eh[:, 0]]); s.P = s.P + .5 * w[:, None] * (L / s.degh[:, None] - s.P)
        ep = [p for part, p, k in s.B.P if part == 'ear' and p.p[-1][0] > 0][0]; ax = unit(ep.p[-1] - ep.p[-4]).astype(float); m = np.array([t.strip('J') == 'ear' for t in s.T]); h = (s.P - ep.p[-1]) @ ax; top = h[m].max(); t = Z(h, top - .050, top) * m; c = ep.p[-1] + np.outer(h, ax)
        s.P = c + (s.P - c) * (1 - .36 * t ** 1.3)[:, None] + np.outer(.0040 * t ** 2, ax); s.earb = (ep.p[0].astype(float), ep.p[2].astype(float))
    # ---- mirror to a full mesh
    def finish(s):
        n = s.nh; add = np.nonzero(~s.midline)[0]; mir = np.arange(n); mir[add] = n + np.arange(len(add)); s.add = add; s.mirror = np.r_[mir, add]; s.f = np.vstack([s.Qh, mir[s.Qh][:, ::-1]]); s.tag = s.T + [s.T[i].rstrip('-') + '-' for i in add]; s.v = s.full(s.P)
        nf = np.cross(s.v[s.f[:, 2]] - s.v[s.f[:, 0]], s.v[s.f[:, 3]] - s.v[s.f[:, 1]])
        if (s.v[s.f].mean(1) * nf).sum() < 0: s.f = s.f[:, ::-1]
        s.E = np.unique(np.sort(np.vstack([s.f[:, [i, (i + 1) % 4]] for i in range(4)]), 1), axis=0); s.deg = np.bincount(s.E.ravel(), minlength=len(s.v)); s.oldf = np.r_[s.old, [-1 if s.old[i] < 0 else s.R2['mirror'][s.old[i]] for i in add]]
        s.jawweights()
    def full(s, L, R=None): R = L if R is None else R; return np.vstack([L, R[s.add] * FLIP])
    def rings(s, *names): return np.concatenate([s.ring[n] for n in names])
    # ---- mouth movement
    def jawweights(s):
        X = s.P - s.H; u, w, dy = s.plane(s.P); uc = np.clip(np.abs(u) / MW, 0, 1); front = dy < -.004; low = np.where(front, Z(s.line(np.clip(u, -MW, MW)) - w, -.006, .010), Z(-X[:, 2], .07, .10)); arc = np.sqrt(np.clip(1 - uc ** 2, 0, 1)); W = low * Z(np.abs(X[:, 0]), .118, .050) * Z(X[:, 1], -.040, -.100) * np.where(front, .45 + .55 * np.maximum(arc, Z(s.line(np.clip(u, -MW, MW)) - w, .004, .030)), 1)
        head = np.array([t.strip('J') == 'head' for t in s.T]); W *= s.free; i, tau = LI, TAU; an = math.pi / 2 * np.where(i <= IC, tau, 2 - tau); lw = np.where(i > IC, .30 + .70 * np.sqrt(np.clip(1 - tau ** 2, 0, 1)), .30 * tau ** 5); fix = np.zeros(s.nh, bool)
        for n in ('L0', 'L1', 'L2', 'L3', 'L4', 'L5'): W[s.ring[n]] = lw; fix[s.ring[n]] = n != 'L0'
        for k in range(40): N = np.zeros(s.nh); np.add.at(N, s.Eh[:, 0], W[s.Eh[:, 1]]); np.add.at(N, s.Eh[:, 1], W[s.Eh[:, 0]]); W = np.where(fix | ~(s.free | (W > 0)), W, .5 * W + .5 * N / s.degh); W[~s.free & ~fix] = 0; W[s.ring['L0']] = lw
        for n, k in (('C1', 1), ('C2', .85), ('C3', .6), ('C4', .3)): W[s.ring[n]] = k * (np.clip(-np.cos(an), 0, 1) ** .7 * (i > IC) + .28 * np.exp(-((i - IC) / 1.6) ** 2) * (i <= IC))
        for v, a, b, t in s.capg: W[v] = W[a] * (1 - t) + W[b] * t
        s.wj = W; s.mreg = np.nonzero(s.free & front & (np.hypot(np.maximum(np.abs(u) - MW, 0), w - s.line(np.clip(u, -MW, MW))) < .048))[0]
    def jaw(s, P, w, deg): c = s.H + HINGE; return P + np.asarray(w)[:, None] * ((P - c) @ rx(deg).T + c - P)
    def move(s, u, w, up, M):
        """slide mouth-plane coordinates for a mouth shape"""
        uc = np.clip(np.abs(u) / MW, 0, 1); d = np.hypot(np.maximum(np.abs(u) - MW, 0), w - s.line(np.clip(u, -MW, MW))); k = 1 - Z(d, 0, .044); kw = 1 - Z(d, 0, .048); sg = np.sign(u); c2 = Z(np.abs(u), .012, MW)
        du = sg * M.get('cx', 0) * c2 * k + u * M.get('wide', 0) * kw; dw = M.get('cz', 0) * c2 * k + up * k * M.get('ul', 0) * (1 - uc ** 2) - (1 - up) * k * M.get('ll', 0) * (1 - uc ** 2) - M.get('round', 0) * k * (s.line(np.clip(u, -MW, MW)) - MZ - .003); return u + du, w + dw, k
    def mouth(s, M):
        X = s.P.copy(); r = s.mreg; u, w, _ = s.plane(X[r]); up = Z(w - s.line(np.clip(u, -MW, MW)), -.002, .002); u2, w2, k = s.move(u, w, up, M); S0, S1 = s.surf(u, w), s.surf(u2, w2); X[r] = X[r] + S1 - S0 + s.normal(S1) * (M.get('pro', 0) * k)[:, None]
        upl = np.where(LI < IC, 1., np.where(LI > IC, 0., .5))
        for n, (u, w, off) in s.lipuv.items(): u2, w2, k = s.move(u, w, upl, M); S = s.surf(u2, w2); X[s.ring[n]] = S + s.normal(S) * (off + M.get('pro', 0) * k)[:, None]
        D = X - s.P; m = s.free & ~s.midline     # spread the pull of the lips evenly over the skin around them
        for _ in range(5): L = np.zeros_like(D); np.add.at(L, s.Eh[:, 0], D[s.Eh[:, 1]]); np.add.at(L, s.Eh[:, 1], D[s.Eh[:, 0]]); D[m] += .5 * (L[m] / s.degh[m, None] - D[m])
        X = s.untangle(s.P + D); d5 = X[s.ring['L5']] - s.P[s.ring['L5']]
        for n, k in (('C1', .75), ('C2', .35), ('C3', .1)): X[s.ring[n]] += d5 * k
        X[s.midline, 0] = 0; return s.untangle(s.jaw(X, s.wj, M.get('jaw', 0)), M.get('strict', False))
    def shape(s, key):
        """full-mesh positions of the skin for one facial shape at strength 1"""
        if key in MOUTH: return s.full(s.mouth(MOUTH[key]))
        if key in LIDS: return s.full(s.lids(s.P.copy(), *LIDS[key]))
        if key.startswith('Blink'):
            t = 1. if key.endswith('Full') else .5; L = s.lids(s.P.copy(), lambda q: 0 * q + t, lambda q: 0 * q + t); return s.full(L, s.P) if 'Left' in key else s.full(s.P, L)
        if key.startswith('Ear'):
            b, m = s.earb; w = np.array([t.strip('J') == 'ear' for t in s.T]) * Z((s.P - b) @ unit(m - b), .012, .060); a = rx(-9); r = np.array([[math.cos(.16), 0, math.sin(.16)], [0, 1, 0], [-math.sin(.16), 0, math.cos(.16)]]); L = s.P + w[:, None] * ((s.P - b) @ (r @ a).T + b - s.P); return s.full(L, s.P) if key.endswith('L') else s.full(s.P, L)
        return s.v.copy()

# ------------------------------------------------------------------ separate parts. each: dict(v, f, col=face colour names, shapes={key: v}, follow)
def lathe(st, n, close=True):
    """rings of n points -> quads, plus fan-free caps when the first / last ring is a single point"""
    f, k = [], 0; idx = []
    for r in st: idx.append(np.arange(k, k + len(r))); k += len(r)
    for a, b in zip(idx, idx[1:]):
        for i in range(n):
            j = (i + 1) % n
            f.append((a[0], b[j], b[i]) if len(a) == 1 else (a[i], a[j], b[0]) if len(b) == 1 else (a[i], a[j], b[j], b[i]))
    return np.vstack(st), f
def outward(v, f): c = v.mean(0); vol = sum(np.dot(v[q[0]] - c, np.cross(v[q[1]] - c, v[q[2]] - c)) for q in f); return f if vol > 0 else [tuple(q[::-1]) for q in f]
def join(parts):
    v, f, k = [], [], 0
    for a, b in parts: v.append(a); f += [tuple(int(i) + k for i in q) for q in b]; k += len(a)
    return np.vstack(v), f
def eyeball(Fc, g):
    """dome up to 100 degrees from the gaze axis with real edge rings at pupil and iris, closed at the back"""
    m = np.array([g, 1, 1.]); f, x, u, c = Fc.ef * m, Fc.ex * m, Fc.eu * m, Fc.ec * m; gz = unit(f + np.array([-g * GAZE_IN, 0, 0])).astype(float); x = unit(x - gz * float(x @ gz)).astype(float); u = np.cross(gz, x); u = u if u[2] > 0 else -u; n = 36; ph = np.arange(n) * 2 * math.pi / n
    ths = np.array([PUPIL * .55, PUPIL - .012, PUPIL + .012, PUPIL + (IRIS - PUPIL) * .35, PUPIL + (IRIS - PUPIL) * .72, IRIS - .012, IRIS + .012, math.radians(46), math.radians(62), math.radians(80), math.radians(100)]); C = Fc.B.V['col']; pt = lambda t: c + EYE_R * (math.cos(t) * gz + math.sin(t) * (np.outer(np.cos(ph), x) + np.outer(np.sin(ph), u)))
    st = [(c + gz * EYE_R)[None]] + [pt(t) for t in ths] + [(c + gz * EYE_R * math.cos(ths[-1]))[None]]; v, fc = lathe(st, n); up = np.sin(ph); lo, hi = np.array(C['iris'][0]), np.array(C['iris'][1]); iris = lambda dark: (lo * (1 - (.5 - .5 * up)[:, None]) + hi * (.5 - .5 * up)[:, None]) * dark; blk = np.tile([.006, .004, .004], (n, 1)); wh = np.tile([.90, .88, .84], (n, 1))
    col = np.vstack([blk[:1], blk, blk, iris(.80), iris(1.05), iris(1.0), iris(.28), wh * .96, wh, wh, wh, wh, wh[:1]]); return dict(v=v, f=outward(v, fc), vcol=col, c=c, gaze=gz)
def highlight(Fc, g):
    """two small white discs just above the eyeball; they stay put when the eye turns"""
    m = np.array([g, 1, 1.]); c = Fc.ec * m; f = unit(Fc.ef * m + np.array([-g * GAZE_IN, 0, 0])).astype(float); P = []
    for dx, dz, r in ((-.235, .245, .130), (.185, -.215, .058)):
        d = unit(f + np.array([dx, 0, dz])).astype(float); a = unit(np.cross(d, (0, 0, 1))).astype(float); b = np.cross(a, d); ph = np.arange(16) * math.pi / 8; q = lambda t: c + (EYE_R + .0007) * (math.cos(t) * d + math.sin(t) * (np.outer(np.cos(ph), a) + np.outer(np.sin(ph), b))); v, fc = lathe([(c + (EYE_R + .0007) * d)[None], q(r * .55), q(r)], 16); n = np.cross(v[fc[0][1]] - v[fc[0][0]], v[fc[0][2]] - v[fc[0][0]]); P.append((v, fc if n @ d > 0 else [t[::-1] for t in fc]))
    v, f = join(P); return dict(v=v, f=f)
def nose(Fc):
    n = Fc.B.V['nose']; ph = np.arange(24) * math.pi / 12; st = [np.array([[0, -1., 0]])] + [np.stack([math.sin(t) * np.cos(ph), 0 * ph - math.cos(t), math.sin(t) * np.sin(ph)], 1) for t in np.radians([16, 32, 48, 64, 80, 98, 120, 145])] + [np.array([[0, 1., 0]])]; v, f = lathe(st, 24); z = v[:, 2].copy(); v = v * np.stack([1 + .28 * z, 1 + 0 * z, 1 - .12 * z], 1)
    v[:, 1] += .32 * sum(np.exp(-(((v[:, 0] - g * .56) / .17) ** 2 + ((z + .30) / .15) ** 2)) for g in (1, -1)) * (v[:, 1] < 0); c = np.array(n['c']) + (0, 0, -.0035); y = Fc.surf(np.array([0.]), np.array([(c[2] - CM[2]) * MD / .085 + CM[2]]))[0][1]; v = v * np.array(n['r']) + np.array([0, y + .0020, Fc.H[2] + c[2]]); return dict(v=v, f=outward(v, f))
def tooth(Fc, u, top, bot, wd, th, pt):
    """rounded tooth hanging from height top to bot, standing just behind the lips"""
    S = Fc.surf(np.array([u]), np.array([Fc.line(u)]))[0]; N = Fc.normal(S[None])[0]; N = unit(N * (1, 1, 0)).astype(float); T = np.array([-N[1], N[0], 0]); base = S - N * (.0098 + th * .5); a = np.arange(10) * math.pi / 5; sq = lambda q: np.sign(q) * np.abs(q) ** .7; st = []
    for t, k in ((0, .86), (.35, 1), (.72, .97 - .40 * pt), (.93, .74 - .45 * pt)): st.append(base + np.outer(sq(np.cos(a)) * wd * .5 * k, T) + np.outer(sq(np.sin(a)) * th * .5 * k, N) + np.array([0, 0, Fc.H[2] + top + (bot - top) * t - base[2]]))
    e = lambda t: (base * (1, 1, 0) + np.array([0, 0, Fc.H[2] + top + (bot - top) * t]))[None]; v, f = lathe([e(0)] + st + [e(1)], 10); return v, outward(v, f)
def teeth(Fc):
    l = lambda u: float(Fc.line(u)); U = [tooth(Fc, g * u, .55 * l(u) + .45 * MZ + .0125, .55 * l(u) + .45 * MZ - q, w, .0052, p) for u, w, q, p in ((.0046, .0090, .0036, 0), (.0132, .0080, .0032, 0), (.0210, .0074, .0062, .9), (.0282, .0068, .0024, .3)) for g in (1, -1)]
    D = [tooth(Fc, g * u, MZ + 4 * u * u - .0150, MZ + 4 * u * u - .0062, w, .0044, p) for u, w, p in ((.0036, .0066, 0), (.0104, .0062, 0), (.0166, .0056, .4)) for g in (1, -1)]; D = [(v + np.array([0, .0058, 0]), f) for v, f in D]; return join(U), join(D)
def tongue(Fc, up=0, fwd=0):
    n = 14; a = np.arange(n) * 2 * math.pi / n; st = []; ys = np.linspace(0, 1, 9)
    for t in ys:
        w = .0235 * np.sqrt(np.clip(1 - np.clip((t - .55) / .455, 0, 1) ** 2, 0, 1)) * (.80 + .20 * Z(t, 0, .5)); th = .0072 * (1 - .45 * Z(t, .5, 1)); c = np.array([0, -.098 - (.056 + fwd) * t, -.0850 + .004 * math.sin(t * 2.6) + up * Z(t, .1, .7)]); x = np.cos(a) * w; z = np.sin(a) * th - .0022 * np.exp(-(x / .005) ** 2) * (np.sin(a) > 0) * math.sin(math.pi * min(t * 1.1, 1)); st.append(np.stack([x, 0 * a, z], 1) + c)
    tip = st[-1].mean(0) + np.array([0, -.0012, 0]); v, f = lathe([st[0].mean(0)[None]] + st + [tip[None]], n); return v + Fc.H, outward(v, f)
def spike(p, rad, flat=None, n=8, m=7):
    """tapered, curved tuft"""
    s_ = Sweep(p, rad, m, flat); d = np.vstack([s_.dirs(), s_.dirs()[-1:]]); st = []; nr = unit(flat[0]) if flat else None; a = np.arange(n) * 2 * math.pi / n
    for c, r, t in zip(s_.p[:-1], s_.r[:-1], d): w = unit(np.cross(t, nr if nr is not None else (0, 1, 0))); q = np.cross(w, t); st.append(c + r * (np.outer(np.cos(a), w) + np.outer(np.sin(a), q) / (flat[1] if flat else 1)))
    v, f = lathe([s_.p[0][None]] + st + [s_.p[-1][None]], n); v = v.astype(float); return v, outward(v, f)
CHEEK = [   # refined cheek fur: flared at the root so it grows out of the cheek, and higher and further forward than the concept's, so raised arms pass behind and below it
    ([(.100, -.046, -.014), (.134, -.045, -.022), (.164, -.040, -.033), (.1910, -.028, -.044)], [.0420, .0330, .0205, .0110, .0010]), ([(.094, -.050, -.044), (.122, -.052, -.057), (.148, -.052, -.074), (.1700, -.044, -.0935)], [.0400, .0310, .0190, .0100, .0010])]
def tufts(Fc):
    fl = lambda g: (unit((.45 * g, -1, .1)), 1.7); C = [spike([(A(*q) + Fc.H.astype(F)) * A(g, 1, 1) for q in p], r, fl(g), 10, 9) for p, r in CHEEK for g in (1, -1)]; H = [spike([A(*q) + Fc.H.astype(F) for q in t['pts']], t['rad'], None, 10, 8) for t in Fc.B.V['tufts'][:3]]; return join(C), join(H)
def brows(Fc, d=((0, 0),) * 3):
    b = Fc.B.V['brow']; P = []; t = np.linspace(0, 1, 12)
    for g in (1,):
        q = np.array([(p + e[0], z_ + e[1]) for p, z_, e in zip((.0350, .0700, .1060), (.0765, .0915, .0825), d)]); x, z = (PchipInterpolator([0, .5, 1], q[:, i])(t) for i in (0, 1)); r = PchipInterpolator([0, .5, 1], np.array([.0052, .0078, .0046]))(t) * np.sqrt(np.clip(1 - np.clip(np.abs(t - .5) * 2, 0, 1) ** 7, .02, 1)); c0 = Fc.H + np.array([0, -.02, .01]); C = np.stack([x, 0 * x - .125, z], 1) + Fc.H; S = Fc.ray(c0, C - c0, .04, .2); N = Fc.normal(S); T = np.gradient(S, axis=0); T /= np.linalg.norm(T, axis=1, keepdims=True); U = np.cross(N, T); a = np.arange(8) * math.pi / 4
        st = [S[k] + N[k] * .0006 + np.outer(np.cos(a) * r[k], U[k]) + np.outer(np.sin(a) * r[k] * .75, N[k]) for k in range(len(t))]; v, f = lathe([S[0][None] + N[0] * .0006] + st + [S[-1][None] + N[-1] * .0006], 8); f = outward(v, f); P += [(v, f), (v * FLIP, [q_[::-1] for q_ in f])]
    return join(P)
def parts(Fc):
    (tu, fu), (td, fd) = teeth(Fc); (cv, cf), (hv, hf) = tufts(Fc); tv, tf = tongue(Fc); bv, bf = brows(Fc); one = lambda v: np.ones(len(v)); J = lambda v, k: Fc.jaw(v, one(v), MOUTH[k].get('jaw', 0))
    sh = {}
    for k, M in MOUTH.items():
        q = 1 + .5 * M.get('wide', 0); a, _ = tongue(Fc, *M.get('tongue', (0, 0))); a = a * np.array([q, 1, 1]); sh[k] = J(a, k)
    P = dict(Eye_L=eyeball(Fc, 1), Eye_R=eyeball(Fc, -1), Eye_Highlight_L=highlight(Fc, 1), Eye_Highlight_R=highlight(Fc, -1), Nose=nose(Fc), Teeth_Upper=dict(v=tu, f=fu), Teeth_Lower=dict(v=td, f=fd, shapes={k: J(td + np.array([0, 0, M.get('bite', 0)]), k) for k, M in MOUTH.items()}), Tongue=dict(v=tv, f=tf, shapes=sh), Brows=dict(v=bv, f=bf, shapes={k: brows(Fc, d)[0] for k, d in BROW.items()}), Cheek_Tufts=dict(v=cv, f=cf), Hair_Tuft=dict(v=hv, f=hf))
    for p in P.values(): p.setdefault('shapes', {})
    return P
def blend(base, shapes, w):
    """what the app does: base + sum of weight x difference"""
    return base + sum((k * (shapes[n] - base) for n, k in w.items() if n in shapes), np.zeros_like(base))
