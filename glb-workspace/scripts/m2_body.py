"""Milestone 2 production body: a hand-planned quad mesh (edge rings at every joint) wrapped onto smooth body shapes.
Reads the approved A+B settings and never writes to them. Units: total height ~1, faces -Y, its left is +X, up +Z.
  build() -> dict(v, f, mirror, joints, field, ...)      m2_body.py  prints the checks."""
import sys, os, math
import numpy as np
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import creature_design as cd
from creature_variants import VARIANTS
from copy import deepcopy
A, unit, Ell, Sweep, smin, smax, F = cd.A, cd.unit, cd.Ell, cd.Sweep, cd.smin, cd.smax, np.float32

# ------------------------------------------------------------------ joints of the neutral pose (left side)
HEAD_UP = .018                                   # a little more visible neck than the concept, for shoulder lift
S = A(.0965, .007, .568); D1 = unit((.72, .035, -.69)); D2 = unit((.665, -.150, -.73)); HD = unit((.655, -.165, -.735))
L1, L2, PALM, FING = .1955, .1755, .0590, (.0500, .0560, .0490)
EL = S + D1 * L1; WR = EL + D2 * L2
HIP = A(.0560, .012, .3650); KNEE = A(.0700, -.0400, .2060); ANK = A(.0730, .0230, .0510)
SIDE = unit(A(0, -1, 0) - HD * float(A(0, -1, 0) @ HD))   # across the palm, toward the thumb (forward)
BACK = unit(np.cross(HD, SIDE)); BACK = BACK if BACK[2] > 0 else -BACK   # back of the hand (up / outward)
TB, TD, TL = A(0, .055, .362), unit((0, 1, .06)), .462; TR = [.0255, .0285, .0335, .0395, .0420, .0330, .0050]
FC = [(-.0268, -.12, 0), (0, 0, 1), (.0268, .12, 2)]       # finger offset across palm (+ = little-finger side), splay, length index
TOE = [(-.0275, -.10), (0, 0), (.0275, .12)]
def finger(i):
    o, sp, k = FC[i]; b = WR + HD * (PALM - .010 - .004 * (i != 1)) - SIDE * o; d = unit(HD - SIDE * sp - BACK * .10); L = FING[k] + .010
    m = b + d * L * .52; d2 = unit(d - BACK * .22); return b, m, m + d2 * L * .48
def thumb():
    b = WR + HD * .0145 + SIDE * .014 - BACK * .004; d = unit(HD * .56 + SIDE * .80 - BACK * .20); m = b + d * .0425; return b, m, m + unit(d * .8 + HD * .45 - BACK * .15) * .024
def toe(i):
    o, sp = TOE[i]; b = A(ANK[0] + .003 + o, -.034 - .004 * (i == 1), .0185); t = b + A(sp * .05, -.036 - .004 * (i == 1), -.0025); return b, b * .5 + t * .5 + A(0, 0, .001), t

class Body:
    def __init__(s):
        V = deepcopy(VARIANTS['AB']); V['head_z'] += HEAD_UP; s.V = V; s.concept = C = cd.Creature(V); s.P = []; s.C = C
        add = lambda part, prim, k: s.P.append((part, prim, k))
        def both(part, f, k):
            for g in (1, -1): add(part, f(A(g, 1, 1)), k)
        e = lambda c, r: (lambda m: Ell(A(*c) * m, r))
        w = lambda pts, rad, n=10: (lambda m: Sweep([A(*p) * m for p in pts], rad, n))
        # trunk: pelvis, waist, ribcage on an S-curved spine
        add('torso', Ell((0, .016, .374), (.072, .066, .058)), .05); add('torso', Ell((0, .002, .450), (.0700, .0600, .078)), .05); add('torso', Ell((0, -.018, .425), (.050, .043, .056)), .04); add('torso', Ell((0, -.004, .531), (.0890, .0670, .068)), .05)
        both('torso', e((.030, -.040, .545), (.042, .026, .032)), .03)      # chest
        both('torso', e((.044, .046, .553), (.036, .020, .040)), .03)       # shoulder blades
        both('torso', e((.036, .046, .350), (.040, .036, .042)), .035)      # seat
        add('torso', Sweep([(0, .008, .575), (0, .004, .625), (0, -.004, .690)], [.054, .0455, .052], 6), .030)
        both('torso', w([(.022, .012, .612), (.058, .010, .594), (.098, .007, .580)], [.024, .025, .024], 6), .030)   # neck-to-shoulder slope
        # arm: rounded shoulder cap, biceps, defined elbow, tapering forearm
        U = lambda t: S + D1 * L1 * t; O = lambda t: EL + D2 * L2 * t; eb = unit(D1 - D2 + A(0, .9, 0)); eb = unit(eb - D1 * float(eb @ D1))
        both('arm', w([U(0), U(.22), U(.45), U(.72), EL], [.0405, .0410, .0380, .0325, .0288], 12), .030)
        both('arm', e(S + A(.012, .001, .004), (.041, .040, .040)), .022)
        both('arm', w([U(.30) - eb * .009, U(.52) - eb * .012, U(.76) - eb * .006], [.022, .027, .018], 6), .018)
        both('arm', w([EL, O(.28), O(.62), O(.9), WR + HD * .004], [.0288, .0335, .0285, .0222, .0212], 12), .010)
        both('arm', e(EL + eb * .0145, (.0165, .0165, .0165)), .012)
        # hand
        R = np.stack([SIDE, BACK, HD], 1).astype(F)
        both('hand', lambda m: Ell((WR + HD * .0305) * m, (.0365, .0200, .0340), R * m[:, None]), .012)
        for o in (-.0238, 0, .0238): both('hand', w([WR + HD * .012 - SIDE * o * .55, WR + HD * .044 - SIDE * o], [.0160, .0150], 3), .010)
        both('hand', w([WR + HD * .012 + SIDE * .010 - BACK * .005, WR + HD * .029 + SIDE * .022 - BACK * .006], [.0165, .0140], 3), .010)
        both('hand', e(WR + HD * .032 - BACK * .0135, (.019, .012, .019)), .012)
        for i in range(3): b, m_, t = finger(i); both(f'f{i}', w([b, b * .5 + m_ * .5, m_, m_ * .45 + t * .55, t - unit(t - m_) * .0108], [.0124, .0114, .0119, .0114, .0108], 8), .0045)
        b, m_, t = thumb(); both('thumb', w([b, b * .5 + m_ * .5, m_, m_ * .45 + t * .55, t - unit(t - m_) * .0112], [.0150, .0130, .0126, .0120, .0112], 8), .0090)
        # leg: full thigh, defined kneecap, calf, narrow ankle
        T = lambda t: HIP + (KNEE - HIP) * t; N = lambda t: KNEE + (ANK - KNEE) * t
        both('leg', w([HIP, T(.30), T(.62), T(.86), KNEE], [.0510, .0530, .0465, .0380, .0345], 12), .026)
        both('leg', w([T(.15) + A(.008, -.010, 0), T(.45) + A(.004, -.012, 0), T(.75) + A(0, -.006, 0)], [.036, .037, .024], 6), .022)
        both('leg', w([KNEE, N(.28), N(.62), N(.88), ANK], [.0335, .0350, .0285, .0232, .0238], 12), .010)
        both('leg', e(KNEE + A(.001, -.0165, .003), (.0200, .0165, .0220)), .012)
        both('leg', w([N(.12) + A(0, .010, 0), N(.34) + A(.001, .015, 0), N(.62) + A(0, .008, 0)], [.018, .0245, .014], 6), .016)
        # foot: heel, arch, ball
        ax = float(ANK[0])
        both('foot', e((ax, .0375, .0250), (.0250, .0255, .0260)), .014)
        both('foot', w([N(.66) + A(0, .006, 0), (ax, .0345, .0480), (ax, .0375, .0300)], [.0160, .0175, .0220], 6), .018)     # Achilles line, so the heel is not a ball
        both('foot', w([(ax, .030, .036), (ax + .001, .002, .030), (ax + .003, -.026, .0225)], [.0235, .0240, .0215], 6), .012)
        for o in (-.0235, 0, .0235): both('foot', w([(ax + o * .55 + .002, .010, .020), (ax + .003 + o, -.030, .0195)], [.0180, .0190], 4), .010)
        for i in range(3): b, m_, t = toe(i); both(f't{i}', w([b, m_, t], [.0150, .0130, .0124], 5), .0030)
        # tail: narrow root, fuller end; dead straight so all five segments start from the same pose
        add('tail', Sweep([TB + TD * TL * t for t in (0, .2, .4, .6, .75, .88, 1)], TR, 24), .022)
        # head: blocked-in size and shape of the approved design, no facial detail (Milestone 3)
        s.tufts = []
        for g, p, k, _ in C.prims:
            if (g == 'head' and isinstance(p, Ell)) or g == 'muzzle': add('head', p, k)
            elif g == 'ear': add('ear', p, k)
            elif g in ('head', 'brow') or (g == 'body' and isinstance(p, Sweep) and p.r[-1] < .003): s.tufts.append((g, p))
    def field(s, P, parts=None):
        P = np.asarray(P, F); d = np.full(len(P), .06, F)
        for part, p, k in s.P:
            if parts and part not in parts: continue
            m = np.nonzero(((P > p.lo - k - .02) & (P < p.hi + k + .02)).all(1))[0]
            if len(m): d[m] = smin(d[m], p.d(P[m]).astype(F), k)
        if not parts or 'ear' in parts:
            for p in s.C.ear_in:
                n = ((P > p.lo - .02) & (P < p.hi + .02)).all(1)
                if n.any(): # shallow ear hollow that fades out before it reaches the skull
                    q = P[n] - s.C.H; hr = np.asarray(s.V['head_r'], F) * 1.02; hd_ = (np.linalg.norm(q / hr, axis=1) - 1) * hr.min(); d[n] = smax(d[n], -(p.d(P[n]) + .004 + .035 * np.clip(1 - hd_ / .060, 0, 1)), .014)
        n = P[:, 2] < .03
        if n.any(): d[n] = smax(d[n], -P[n, 2], .006)       # flat soles on the ground
        return d
    def grad(s, P, e=.0012):
        g = np.stack([s.field(P + np.eye(3, dtype=F)[i] * e) - s.field(P - np.eye(3, dtype=F)[i] * e) for i in range(3)], 1) / (2 * e); return g
    def project(s, P, n=3, lim=.006):
        P = np.asarray(P, F).copy()
        for _ in range(n):
            d = s.field(P); g = s.grad(P); P -= (np.clip(d, -lim, lim) / np.maximum((g * g).sum(1), .25))[:, None] * g
        return P
    def ray(s, c, D, parts, rmax):
        """first exit from the shape along rays that start inside it"""
        c = np.broadcast_to(np.asarray(c, F), D.shape); t = np.linspace(0, rmax, 80, dtype=F); Q = (c[:, None] + D[:, None] * t[None, :, None]).reshape(-1, 3)
        d = s.field(Q, parts).reshape(len(D), -1); out = d > 0; i = np.where(out.any(1), out.argmax(1), len(t) - 1); i = np.maximum(i, 1); a = np.arange(len(D))
        d0, d1 = d[a, i - 1], d[a, i]; h = np.where(d1 > 0, np.clip(-d0 / np.maximum(d1 - d0, 1e-9), 0, 1), 1); return c + D * (t[i - 1] + (t[i] - t[i - 1]) * h)[:, None]

# ------------------------------------------------------------------ the planned quad layout (left half, then mirrored)
def cage(B):
    X, tag, faces = [], [], []
    def V(p, t): X.append(np.asarray(p, F)); tag.append(t); return len(X) - 1
    def bridge(a, b, closed=True):
        n = len(a)
        for i in range(n if closed else n - 1): faces.append((a[i], a[(i + 1) % n], b[(i + 1) % n], b[i]))
    def ring(c, D, parts, rmax, t): return [V(p, t) for p in B.ray(c, np.asarray(D, F), parts, rmax)]
    M = 11; ph = np.arange(M + 1) * math.pi / M
    # ---- trunk rows
    zc = [.316, .334, .353, .373, .393, .418, .444, .470, .496, .519, .540, .562, .585, .6070]; side = [.046, .036, .024, .013, .005, 0, 0, 0, -.001, .001, .003, .003, .003, 0]
    rows = []
    for r, (z, up) in enumerate(zip(zc, side)):
        D = np.stack([np.sin(ph), -np.cos(ph), 0 * ph], 1); c = np.stack([0 * ph, 0 * ph + .008, z + up * np.sin(ph) ** 2], 1)
        rows.append([V(p, 'torso') for p in B.ray(c, D.astype(F), ('torso',), .16)])
    H = B.C.H; th = np.radians([27, 36, 46, 56, 66, 76, 86, 96, 107, 118, 128, 138, 148, 158])
    z = .6265; rows.append([V(p, 'torso') for p in B.ray(np.stack([0 * ph, 0 * ph + .004, 0 * ph + z], 1), np.stack([np.sin(ph), -np.cos(ph), 0 * ph], 1).astype(F), ('torso',), .1)])
    n0 = len(rows)
    for t in th: rows.append([V(p, 'head') for p in B.ray(H, np.stack([np.sin(t) * np.sin(ph), -np.sin(t) * np.cos(ph), 0 * ph - np.cos(t)], 1).astype(F), ('head',), .3)])
    ARM = (8, 12, 4, 7); TAIL = (1, 4, 10, 11); EAR = (n0 + 9, n0 + 13, 5, 6)
    hole = lambda r, j: any(a <= r < b and c <= j < d for a, b, c, d in (ARM, TAIL, EAR))
    for r in range(len(rows) - 1):
        for j in range(M):
            if not hole(r, j): faces.append((rows[r][j], rows[r][j + 1], rows[r + 1][j + 1], rows[r + 1][j]))
    # crown: 3 (half of 6) x 5 patch closes the 11-edge half ring
    top = rows[-1]; G = {}
    for i in range(4): G[i, 0] = top[i]; G[i, 5] = top[M - i]
    for k in range(6): G[3, k] = top[3 + k]
    for i in range(3):
        for k in range(1, 5):
            a, b = X[G[3, k]], X[top[0]] * (1 - k / 5) + X[top[M]] * (k / 5); d = unit(A(*(a * (i / 3) + b * (1 - i / 3))) + A(0, 0, .02) - H); G[i, k] = V(B.ray(H, d[None], ('head',), .3)[0], 'head')
    for i in range(3):
        for k in range(5): faces.append((G[i, k], G[i + 1, k], G[i + 1, k + 1], G[i, k + 1]))
    def loop_of(b):  # boundary of a hole: bottom (front->back), back (up), top (back->front), front (down)
        r0, r1, j0, j1 = b; return [rows[r0][j] for j in range(j0, j1)] + [rows[r][j1] for r in range(r0, r1)] + [rows[r1][j] for j in range(j1, j0, -1)] + [rows[r][j0] for r in range(r1, r0, -1)]
    def tube(prev, stations, front, parts, rmax, t, off, n, turn=1):
        """stations: (centre, normal). Vertex k sits at angle off + k; angle 0 = 'front' direction, going front -> back over the underside"""
        for c, nrm in stations:
            nrm = unit(nrm); fr = unit(front - nrm * float(front @ nrm)); dn = unit(np.cross(nrm, fr)); a = (np.arange(n) + off) * 2 * math.pi / n * turn
            D = np.cos(a)[:, None] * fr + np.sin(a)[:, None] * dn; cur = ring(c, D, parts, rmax, t); bridge(prev, cur); prev = cur
        return prev
    def patch(loop, cols, nr, t, parts, ctr): # rectangular end patch: loop starts at corner; edges: cols, nr, cols, nr. returns grid[col][row]
        g = {}; nc = cols
        for i in range(nc + 1): g[i, 0] = loop[i]
        for k in range(nr + 1): g[nc, k] = loop[(nc + k) % len(loop)]
        for i in range(nc + 1): g[nc - i, nr] = loop[(nc + nr + i) % len(loop)]
        for k in range(nr + 1): g[0, nr - k] = loop[(2 * nc + nr + k) % len(loop)]
        for i in range(1, nc):
            for k in range(1, nr): g[i, k] = V(X[g[i, 0]] * (1 - k / nr) + X[g[i, nr]] * (k / nr), t)
        return g
    def digit(g, i, stations, front, part, rmax, off, turn=1): # one column x two rows becomes a six-sided finger
        lp = [g[i, 0], g[i + 1, 0], g[i + 1, 1], g[i + 1, 2], g[i, 2], g[i, 1]]; e = tube(lp, stations, front, (part,), rmax, part, off, 6, turn); q = patch(e, 1, 2, part, None, None)
        for k in range(2): faces.append((q[0, k], q[1, k], q[1, k + 1], q[0, k + 1]))
    # ---- arm: 14 around. angle 0 = forward, underside next
    front = A(0, -1, 0); st = [(A(.114, .007, .5590), A(1, .02, -.34)), (A(.1295, .007, .5455), A(1, .03, -.68))]
    st += [(S + D1 * u, D1) for u in (.066, .090, .115, .138, .158, .1752)] + [(EL + (D2 * max(u, 0) + D1 * min(u, 0)), unit(D1 * (.5 - u * 30) + D2 * (.5 + u * 30))) for u in (-.007, .006)]
    st += [(EL + D2 * u, D2) for u in (.0200, .036, .056, .078, .101, .123, .142, .158)] + [(WR + HD * u, unit(D2 + HD)) for u in (-.005, .004)]
    lp = loop_of(ARM); lp = lp[-1:] + lp[:-1]  # start one step up the front so 5 edges run along the palm
    e = tube(lp, st, front, ('arm', 'hand'), .062, 'arm', 1.0, 14)
    # palm: rings go from round to rectangular; thumb leaves from the front pair of edges (indices 12, 13)
    def rect(u, hw, ht, th_=0, bow=.0):
        c = WR + HD * u; pts = []; xs = np.linspace(1, -1, 6)
        pts += [(x * hw, -ht) for x in xs] + [(-hw * 1.12, 0)] + [(x * hw, ht) for x in xs[::-1]] + [(hw * 1.12, 0)]; D = np.stack([SIDE * x + BACK * y for x, y in pts]).astype(F); n = np.linalg.norm(D, axis=1, keepdims=True); return c, D / n
    def palm(prev, u, hw, skip=False):
        c, D = rect(u, hw, .021); cur = ring(c, D, ('hand', 'arm'), .055, 'palm')
        for i in range(14):
            if not (skip and i in (12, 13)): faces.append((prev[i], prev[(i + 1) % 14], cur[(i + 1) % 14], cur[i]))
        return cur
    e = palm(e, .0110, .025); r1 = e; e = palm(e, .0310, .031, True); r2 = e; e = palm(e, .0430, .036)
    lp = [r1[12], r1[13], r1[0], r2[0], r2[13], r2[12]]; b, m_, t = thumb(); lp = [r1[0], r2[0], r2[13], r2[12], r1[12], r1[13]]
    d0, d1 = unit(m_ - b), unit(t - m_); Lt = float(np.linalg.norm(t - m_)); st = [(b + d0 * u, d0) for u in (.0290, .0330, .0375)] + [(m_, unit(d0 + d1))] + [(m_ + d1 * u, d1) for u in (.0065, .0125, Lt - .0050)]
    ee = tube(lp, st, -BACK, ('thumb',), .020, 'thumb', -.5, 6); q = patch(ee, 1, 2, 'thumb', None, None)
    for k in range(2): faces.append((q[0, k], q[1, k], q[1, k + 1], q[0, k + 1]))
    g = patch(e, 5, 2, 'palm', None, None); fr3 = [finger(i) for i in range(3)]
    for i in range(6): # knuckle line: seat the end patch just past the palm
        for k in range(3):
            fi = min(i // 2, 2); b, m_, t = fr3[fi]; d = unit(m_ - b); sgn = 1 if i % 2 == 0 else -1; X[g[i, k]] = b + d * .0105 + SIDE * sgn * .0108 + BACK * (k - 1) * .0112
    for i, c in enumerate((0, 2, 4)):
        b, m_, t = fr3[i]; d0, d1 = unit(m_ - b), unit(t - m_); La, Lb = float(np.linalg.norm(m_ - b)), float(np.linalg.norm(t - m_))
        digit(g, c, [(b + d0 * u, d0) for u in (.0155, .0200, La - .0050)] + [(m_, unit(d0 + d1))] + [(m_ + d1 * u, d1) for u in (.0055, .0125, .0185, Lb - .0045)], -BACK, f'f{i}', .018, -.5)
    for c in (1, 3):
        for k in range(2): faces.append((g[c, k], g[c + 1, k], g[c + 1, k + 1], g[c, k + 1]))
    # ---- leg: half ring of the trunk plus two crotch points = 14 around
    y0, y1 = X[rows[0][0]][1], X[rows[0][M]][1]; c1 = V((0, y1 * .66 + y0 * .34, .305), 'torso'); c2 = V((0, y1 * .30 + y0 * .70, .305), 'torso'); lp = rows[0] + [c1, c2]
    dT, dN = unit(KNEE - HIP), unit(ANK - KNEE); Lt, Ln = float(np.linalg.norm(KNEE - HIP)), float(np.linalg.norm(ANK - KNEE))
    st = [(A(.0650, -.006, .3030), A(-.42, -.10, -1)), (A(.0640, -.017, .2790), A(-.12, -.24, -1))] + [(HIP + dT * Lt * u, dT) for u in (.640, .750, .840, .915)] + [(KNEE + (dN * max(u, 0) + dT * min(u, 0)), unit(dT * (.5 - u * 30) + dN * (.5 + u * 30))) for u in (-.0065, .0065)]
    st += [(KNEE + dN * Ln * u, dN) for u in (.115, .20, .32, .45, .58, .70, .80)] + [(ANK - dN * .017, unit(dN * .7 + A(0, 0, -.3))), (ANK - A(0, .001, -.004), A(0, -.12, -1))]
    # off: vertex 1.5 is the front, 5 the outside, 8.5 the back
    def legtube(prev, stations, parts, rmax, t):
        for c, nrm in stations:
            nrm = unit(nrm); out = A(1, 0, 0); out = unit(out - nrm * float(out @ nrm)); fr = unit(np.cross(nrm, out)); a = (np.arange(14) - 1.5) * 2 * math.pi / 14
            cur = ring(c, np.cos(a)[:, None] * fr + np.sin(a)[:, None] * out, parts, rmax, t); bridge(prev, cur); prev = cur
        return prev
    e = legtube(lp, st, ('leg',), .085, 'leg'); ax = float(ANK[0])
    e = legtube(e, [(A(ax, .0235, .0400), A(0, -.38, -1)), (A(ax, .0220, .0350), A(0, -.66, -1)), (A(ax, .0190, .0300), A(0, -1, -.85)), (A(ax + .001, .0120, .0260), A(0, -1, -.42)), (A(ax + .001, .0000, .0225), A(0, -1, -.12)), (A(ax + .002, -.0150, .0205), A(0, -1, 0))], ('leg', 'foot'), .07, 'foot')
    # e indices: 13..4 top (inner->outer), 4..6 outside, 6..11 sole (outer->inner), 11..13 inside
    lp = [e[(13 + i) % 14] for i in range(14)]; cur = []; T3 = [toe(i) for i in range(3)]; xs = []
    for b, m_, t in T3: xs += [b[0] - .0112, b[0] + .0112]
    pos = [A(x, -.040 - .002 * (i in (2, 3)), .0325) for i, x in enumerate(xs)] + [A(xs[5] + .003, -.040, .018)] + [A(x, -.040, .002) for x in xs[::-1]] + [A(xs[0] - .003, -.040, .018)]
    cur = [V(p, 'foot') for p in pos]; bridge(lp, cur); g = patch(cur, 5, 2, 'foot', None, None)
    for i, c in enumerate((0, 2, 4)):
        b, m_, t = T3[i]; d = unit(t - b); L = float(np.linalg.norm(t - b)) + .0128
        digit(g, c, [(b + d * L * u, d) for u in (.26, .40, .56, .72, .88)], A(0, 0, 1), f't{i}', .022, -.5, -1)
    for c in (1, 3):
        for k in range(2): faces.append((g[c, k], g[c + 1, k], g[c + 1, k + 1], g[c, k + 1]))
    # ---- tail: half tube, 5 edges from underside to top, 4 rings per segment
    lp = [rows[1][11], rows[1][10], rows[2][10], rows[3][10], rows[4][10], rows[4][11]]; a = np.arange(6) * math.pi / 5; D = np.stack([np.sin(a), 0 * a, -np.cos(a)], 1).astype(F); prev = lp
    for u in np.r_[np.linspace(.062, .95, 19), .985]:
        cur = ring(TB + TD * TL * u, D, ('tail',), .06, 'tail'); bridge(prev, cur, False); prev = cur
    c1 = V(X[prev[1]] * A(0, 1, 1) + A(0, .004, .002), 'tail'); c2 = V(X[prev[4]] * A(0, 1, 1) + A(0, .004, -.002), 'tail'); q = [prev[0], c1, c2, prev[5]]
    q = [(prev[0], prev[1], prev[2], c1), (c1, prev[2], prev[3], c2), (c2, prev[3], prev[4], prev[5])]; faces += q
    # ---- ear: 10 around, front face four edges wide so the hollow has room
    ep = [p for part, p, k in B.P if part == 'ear' and p.p[-1][0] > 0][0]; lp = loop_of(EAR); r = B.V['ear']; nr = unit(r['normal'])
    cen = ep.p; dirs = ep.dirs(); prev = lp
    for u in (.30, .42, .54, .66, .78, .89, .97):
        x = u * (len(cen) - 1); i = min(int(x), len(dirs) - 1); c = cen[i] + (cen[i + 1] - cen[i]) * (x - i); d = dirs[i]; wide = unit(np.cross(d, nr)); wide = wide if wide[0] > 0 else -wide; n_ = unit(np.cross(wide, d)); n_ = n_ if n_[1] < 0 else -n_
        w = float(np.interp(x, range(len(ep.r)), ep.r)); t_ = w / r['flat']; # order: bottom edge(front->back, lateral), back edge going up/medial, top edge(back->front), front going down/lateral
        pts = [(1, .55), (1, -.55)] + [(1 - .5 * k, -1.05 if k in (1, 2, 3) else -.55) for k in (1, 2, 3)] + [(-1, -.55), (-1, .55)] + [(-1 + .5 * k, .8) for k in (1, 2, 3)]
        cur = [V(c + wide * w * a_ * .97 + n_ * t_ * b_, 'ear') for a_, b_ in pts]; bridge(prev, cur); prev = cur
    q = [(prev[0], prev[1], prev[2], prev[9]), (prev[9], prev[2], prev[3], prev[8]), (prev[8], prev[3], prev[4], prev[7]), (prev[7], prev[4], prev[5], prev[6])]; faces += q
    return np.array(X, F), tag, faces

def orient(Q):
    """make all faces wind the same way by walking across shared edges"""
    from collections import defaultdict, deque
    Q = [tuple(int(i) for i in q) for q in Q]; by = defaultdict(list)
    for f, q in enumerate(Q):
        for i in range(4): by[frozenset((q[i], q[(i + 1) % 4]))].append(f)
    seen = {0}; todo = deque([0])
    while todo:
        f = todo.popleft(); q = Q[f]
        for i in range(4):
            a, b = q[i], q[(i + 1) % 4]
            for h in by[frozenset((a, b))]:
                if h in seen: continue
                r = Q[h]
                if any((r[k], r[(k + 1) % 4]) == (a, b) for k in range(4)): Q[h] = r[::-1]
                seen.add(h); todo.append(h)
    return Q

def subdivide(X, tag, Q):
    E = {}; X = list(X); tag = list(tag); out = []
    def mid(a, b):
        k = (min(a, b), max(a, b))
        if k not in E: E[k] = len(X); X.append((X[a] + X[b]) / 2); tag.append(tag[a] if tag[a] == tag[b] else ('J' + tag[a].strip('J') if a > b else 'J' + tag[b].strip('J')))
        return E[k]
    for q in Q:
        m = [mid(q[i], q[(i + 1) % 4]) for i in range(4)]; c = len(X); X.append(sum(X[i] for i in q) / 4); tag.append(tag[max(q)])
        for i in range(4): out.append((q[i], m[i], c, m[i - 1]))
    return np.array(X, F), tag, out

def build(relax=90, verbose=True):
    B = Body(); X, tag, Q = cage(B); used = np.unique(np.array(Q)); new = -np.ones(len(X), int); new[used] = np.arange(len(used)); X = X[used]; tag = [tag[i] for i in used]; Q = orient([tuple(new[list(q)]) for q in Q])
    cageX, cageQ = X.copy(), np.array(Q); X, tag, Q = subdivide(X, tag, Q); n = len(X); cen = np.abs(X[:, 0]) < 1e-5; X[cen, 0] = 0
    mir = np.arange(n); k = n; add = []
    for i in range(n):
        if not cen[i]: mir[i] = k; k += 1; add.append(i)
    X = np.vstack([X, X[add] * A(-1, 1, 1)]); tag = tag + [tag[i] + '-' for i in add]; mirror = np.r_[mir, add]; Q = np.array(Q); Q = np.vstack([Q, mir[Q][:, ::-1]])
    E = np.unique(np.sort(np.vstack([Q[:, [i, (i + 1) % 4]] for i in range(4)]), 1), axis=0); deg = np.bincount(E.ravel(), minlength=len(X))
    lam = np.array([dict(torso=.45, head=.45, palm=.35, foot=.30, tail=.08, ear=.06, arm=.12, leg=.14).get(t.strip('J-'), .10) for t in tag], F)
    J = lambda c, r: np.minimum(*[np.linalg.norm(X - A(*c) * A(g, 1, 1), axis=1) for g in (1, -1)]) < r
    lam[J(S + A(.02, 0, -.01), .062)] = .45; lam[J((.055, 0, .30), .07)] = .45; lam[J(TB, .045)] = .4; ec = B.concept.V['ear']['pts'][0]; lam[J((ec[0], ec[1] + B.concept.V['head_y'], ec[2] + B.concept.V['head_z'] - .005), .056)] = .35
    for i in range(3): b, m_, t = finger(i); lam[J(b + unit(m_ - b) * .010, .0165)] = .45; b, m_, t = toe(i); lam[J(b, .017)] = .45
    b, m_, t = thumb(); lam[J(b + unit(m_ - b) * .026, .020)] = .45; lam[J(ANK + A(0, -.006, 0), .036)] = .5; lam[J((ANK[0], .034, .026), .036)] = .5
    left = np.nonzero(X[:, 0] >= 0)[0]; flip = A(-1, 1, 1); cenv = mirror == np.arange(len(X))
    def fill(L): Y = np.empty_like(X); Y[left] = L; Y[mirror[left]] = L * flip; Y[cenv, 0] = 0; return Y   # solve one half, mirror it exactly
    X = fill(B.project(X[left], 4)); g = B.grad(X[left])
    for it in range(relax):
        L = np.zeros_like(X); np.add.at(L, E[:, 0], X[E[:, 1]]); np.add.at(L, E[:, 1], X[E[:, 0]]); L = (L / deg[:, None] - X)[left]; n_ = g / np.maximum(np.linalg.norm(g, axis=1, keepdims=True), .3)
        Y = X[left] + lam[left][:, None] * (L - (L * n_).sum(1, keepdims=True) * n_); d = np.clip(B.field(Y), -.006, .006)
        if it % 3 == 2: g = B.grad(Y)
        X = fill(Y - (d / np.maximum((g * g).sum(1), .25))[:, None] * g)
    X = fill(B.project(X[left], 3))
    for it in range(40):    # open up any cramped or folded cells
        P = X[Q]; N = np.zeros_like(X); w = np.zeros(len(X), bool); c = []
        for i in range(4): a, b = P[:, i - 1] - P[:, i], P[:, (i + 1) % 4] - P[:, i]; c.append((a * b).sum(1) / np.maximum(np.linalg.norm(a, axis=1) * np.linalg.norm(b, axis=1), 1e-12))
        el = np.min([np.linalg.norm(P[:, i] - P[:, (i + 1) % 4], axis=1) for i in range(4)], 0); bad = (np.min(c, 0) < -.88) | (np.max(c, 0) > .90) | (el < .0011); w[Q[bad]] = True; w |= w[mirror]
        if not w.any(): break
        np.logical_or.at(w, E[:, 0], w[E[:, 1]].copy()); np.add.at(N, E[:, 0], X[E[:, 1]]); np.add.at(N, E[:, 1], X[E[:, 0]]); X = X + .5 * w[:, None] * (N / deg[:, None] - X); k = left[w[left]]; Y = X[left].copy(); sub = w[left]; Y[sub] = Y[sub] + .6 * (B.project(Y[sub], 1, .003) - Y[sub]); X = fill(Y)
    # outward winding
    nf = np.cross(X[Q[:, 2]] - X[Q[:, 0]], X[Q[:, 3]] - X[Q[:, 1]]); vol = (X[Q].mean(1) * nf).sum() / 6
    return dict(v=X, f=Q if vol > 0 else Q[:, ::-1], mirror=mirror, tag=tag, B=B, E=E, deg=deg, cage=(cageX, cageQ))

def checks(R):
    X, Q, E = R['v'], R['f'], R['E']; H = float(X[:, 2].max()); ek = {}; bad = 0
    for q in Q:
        for i in range(4): k = (int(q[i]), int(q[(i + 1) % 4])); bad += k in ek; ek[k] = 1
    openE = sum((b, a) not in ek for a, b in ek)
    from scipy.sparse import coo_matrix; from scipy.sparse.csgraph import connected_components
    comp = connected_components(coo_matrix((np.ones(len(E)), E.T), shape=(len(X),) * 2))[0]
    P = X[Q]; e = np.stack([np.linalg.norm(P[:, i] - P[:, (i + 1) % 4], axis=1) for i in range(4)], 1); c = []
    for i in range(4): a, b = P[:, i - 1] - P[:, i], P[:, (i + 1) % 4] - P[:, i]; c.append((a * b).sum(1) / np.maximum(np.linalg.norm(a, axis=1) * np.linalg.norm(b, axis=1), 1e-12))
    ang = np.degrees(np.arccos(np.clip(np.stack(c, 1), -1, 1))); n1 = np.cross(P[:, 1] - P[:, 0], P[:, 2] - P[:, 0]); n2 = np.cross(P[:, 2] - P[:, 0], P[:, 3] - P[:, 0]); fold = (n1 * n2).sum(1) <= 0
    g = R['B'].grad(X); nf = np.cross(P[:, 2] - P[:, 0], P[:, 3] - P[:, 1]); inv = (nf * g[Q].mean(1)).sum(1) <= 0
    arm = (L1 + L2 + PALM - .010 + FING[1] + .010 - .0) / H; leg = (np.linalg.norm(KNEE - HIP) + np.linalg.norm(ANK - KNEE) + ANK[2]) / H
    return dict(vertices=len(X), quads=len(Q), triangles=2 * len(Q), quads_percent=100., regular_vertices_percent=round(float(100 * np.mean(R['deg'] == 4)), 2), open_edges=int(openE), inconsistent_edges=int(bad), pieces=int(comp),
        symmetry_error=float(np.abs(X - X[R['mirror']] * A(-1, 1, 1)).max()), folded_faces=int(fold.sum()), inverted_faces=int(inv.sum()), min_angle=round(float(ang.min()), 1), max_angle=round(float(ang.max()), 1), faces_angle_outside_30_150=int(((ang.min(1) < 30) | (ang.max(1) > 150)).sum()),
        shortest_edge=round(float(e.min()), 5), longest_edge=round(float(e.max()), 5), surface_error_max=round(float(np.abs(R['B'].field(X)).max()), 5), height=round(H, 4), arm_percent=round(float(arm * 100), 1), leg_percent=round(float(leg * 100), 1))
if __name__ == '__main__':
    import time; t = time.time(); R = build(); print('built %.1fs' % (time.time() - t)); [print(f'  {k}: {v}') for k, v in checks(R).items()]
    if len(sys.argv) > 1: np.savez(sys.argv[1], v=R['v'], f=R['f'], tag=np.array(R['tag']), mirror=R['mirror'], cv=R['cage'][0], cf=R['cage'][1])
