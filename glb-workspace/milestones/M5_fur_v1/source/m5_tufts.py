"""Milestone 5: small solid fur tufts that break up the smooth outline. One separate object; the approved mesh is not touched.
Each tuft is a flat curved blade (13 points, 20 triangles) growing out of the skin along the hair direction. It uses the fur texture and the skin weights of the spot
where it grows, so colour and movement match. Tufts that would cut into the body in any test pose are shortened, then left out."""
import numpy as np, math
from mathutils import Vector
from mathutils.bvhtree import BVHTree
from scipy.spatial import cKDTree
import m4_rig as rg
from m5_fur import unit, Z
RINGS = (0., .34, .68); NV, NT = 13, 20
def zones(X, N, reg_v, H, blocked):
    """where tufts grow on the left half: list of (name, strength per vertex, spacing, length, lift)"""
    x, y, z = X.T; nx, ny, nz = N.T; hd = np.isin(reg_v, ['head_front', 'head_back']); ear = np.char.startswith(reg_v, 'ear'); arm = np.char.startswith(reg_v, 'arm'); leg = np.char.startswith(reg_v, 'leg'); tail = reg_v == 'tail'; torso = np.char.startswith(reg_v, 'torso'); q = lambda m: (m & ~blocked).astype(float); u = (y - .09) / .43
    return [('cheek', q(hd & (nx > .72) & (z < H[2] + .045) & (z > H[2] - .125) & (y > -.075) & (y < .06)), .023, .034, .36), ('ear_edge', q(ear & (nx * .9 + nz * .35 > .62) & (z > H[2] + .115) & (z < .985)), .021, .026, .26), ('ear_base', q(ear & (ny < -.2) & (z < H[2] + .150) & (z > H[2] + .085)), .017, .034, .20),
            ('nape', q(hd & (ny > .45) & (z < H[2] - .02) & (z > H[2] - .13) & (x > .008)), .026, .038, .22), ('chest', q(torso & (ny < -.45) & (z < .600) & (z > .50) & (x > .006) & (x < .055)), .021, .038, .20), ('elbow', q(arm & (ny * .8 - nz * .55 > .45) & (x > .17) & (x < .33)), .027, .036, .19), ('thigh', q(leg & (nx * .75 + ny * .6 > .62) & (z > .20)), .031, .040, .18), ('calf', q(leg & (ny > .45) & (z > .075) & (z < .20)), .025, .034, .20),
            ('hip', q(torso & (nx > .5) & (z < .42) & (z > .33)), .030, .038, .17), ('tail', q(tail & (x > .004) & (u > .10) & (u < .60)), .030, .056, .13), ('tail_brush', q(tail & (x > .004) & (u >= .60) & (u < .93)), .0225, .064, .16)]
def seeds(X, tri, strength, gap, rng):
    """evenly spaced points on the marked skin"""
    p = X[tri]; ar = np.linalg.norm(np.cross(p[:, 1] - p[:, 0], p[:, 2] - p[:, 0]), axis=1) / 2 * strength[tri].min(1)
    if ar.sum() == 0: return np.empty(0, int), np.empty((0, 3))
    n = int(ar.sum() / gap ** 2 * 25) + 10; t = rng.choice(len(tri), n, p=ar / ar.sum()); a, b = np.sqrt(rng.random(n)), rng.random(n); bc = np.stack([1 - a, a * (1 - b), a * b], 1); P = np.einsum('ij,ijk->ik', bc, p[t]); keep = []
    for i in range(n):
        if not keep or np.min(np.linalg.norm(P[keep] - P[i], axis=1)) > gap: keep.append(i)
    return t[keep], bc[keep]
def blade(R, N, T, L, lift, side):
    """points of one tuft: three rings of four, then the tip"""
    B = np.cross(N, T); V = []; S = []; w0 = min(L * .20, .0088); path = lambda s: R - N * .0045 * (1 - s) ** 4 + T * L * (s - .06) + N * L * (lift * s * (1.35 - .55 * s)) + B * side * L * s * s
    for s in RINGS:
        c = path(s); d = unit(path(s + .05) - c); n = unit(N - (N @ d) * d); b = np.cross(n, d); w = w0 * (1 - s) ** .7 * (1.0 if s else .95); V += [c + b * w, c + n * w * .42, c - b * w, c - n * w * .34]; S += [s] * 4
    return np.array(V + [path(1.)]), np.array(S + [1.])
FACES = [(r * 4 + a, r * 4 + (a + 1) % 4, r * 4 + 4 + (a + 1) % 4, r * 4 + 4 + a) for r in range(2) for a in range(4)] + [(8 + a, 8 + (a + 1) % 4, 12) for a in range(4)]
def grow(G, body, reg_v, H, blocked, own_uv, seed=11):
    """body: X, tri, W, K (sliders).  own_uv(points, island) gives the texture position next to a point.  Left half is grown, right half is its mirror image"""
    X, tri = body['X'], body['tri']; n = len(X); N, T, isl = G['N'][:n], G['f']['T'][:n], G['isl'][:len(tri)]; rng = np.random.default_rng(seed); out = []
    for name, st, gap, L, lift in zones(X, N, reg_v, H, blocked):
        ts, bs = seeds(X, tri, st, gap, rng)
        for t, b in zip(ts, bs):
            at = lambda v: b @ v[tri[t]]; nn = unit(at(N)); d = unit(at(T)); d = unit(d - (d @ nn) * nn); a = rng.normal(0, .20); c = np.cross(nn, d); d = d * math.cos(a) + c * math.sin(a); R = at(X); l = L * rng.uniform(.8, 1.2); u = (R[1] - .09) / .43
            if name == 'tail_brush': l *= 1 - .35 * Z(u, .75, .93)
            if name in ('cheek', 'nape'): d = unit(d + nn * .10 + np.array([0, 0, -.35])); d = unit(d - (d @ nn) * nn)
            out.append(dict(zone=name, R=R, N=nn, T=d, L=l, lift=lift * rng.uniform(.85, 1.2), side=rng.normal(0, .08 if name == 'tail_brush' else .16), t=int(t), b=b, isl=int(isl[t])))
    return out
def build(tufts, body, mirror_tri, own_uv, isl_of_tri):
    """arrays for all tufts, left and right.  mirror_tri(t, b) -> triangle and barycentric position of the mirrored spot"""
    V, S, W, UV, D, BN, F, own = [], [], [], [], {k: [] for k in body['K']}, [], [], []; X, tri = body['X'], body['tri']
    for i, q in enumerate(tufts):
        v, s = blade(q['R'], q['N'], q['T'], q['L'], q['lift'], q['side'])
        for g in (1, -1):
            vv = v * [g, 1, 1]; t, b = (q['t'], q['b']) if g == 1 else mirror_tri(q['R'] * [-1, 1, 1]); nn = q['N'] * [g, 1, 1]; R = q['R'] * [g, 1, 1]; w = b @ body['W'][tri[t]]; w = np.where(w >= np.sort(w)[-4], w, 0); w = w / w.sum(); base = len(V) * NV; V.append(vv); S.append(s); W.append(np.tile(w, (NV, 1))); flat = vv - np.outer((vv - R) @ nn, nn); UV.append(own_uv(R + (flat - R) * .8, isl_of_tri[t])); BN.append(np.tile(nn, (NV, 1))); own.append(i); F += [tuple(base + k for k in (f if g == 1 else f[::-1])) for f in FACES]
            for k, d in body['K'].items(): D[k].append(np.tile(b @ d[tri[t]], (NV, 1)))
    c = lambda a: np.concatenate(a); return dict(V=c(V), S=c(S), W=c(W), UV=c(UV), D={k: c(d) for k, d in D.items()}, BN=c(BN), F=F, own=np.array(own))
def normals(M):       # tufts are shaded half like the skin below them, so they melt into the coat
    V = M['V'].reshape(-1, NV, 3); n = np.zeros_like(V); mean = M['BN']; s = M['S'][:, None]
    for r in range(3): n[:, r * 4:r * 4 + 4] = V[:, r * 4:r * 4 + 4] - V[:, r * 4:r * 4 + 4].mean(1, keepdims=True)
    n = unit(n).reshape(-1, 3); n[12::NV] = mean[12::NV]; out = (n * mean).sum(1, keepdims=True); k = np.where(out < -.2, 0, .50 - .15 * s); n = n - np.where(out < -.2, out * .55, 0) * mean; return unit(n * (1 - k) + mean * k)      # undersides are turned half sideways, so a tuft seen from below is neither a dark hole nor a black fleck
def between(J, a, b, t):
    """the body part-way between two poses, as an animation would blend them (every joint turned by the fraction t)"""
    from scipy.spatial.transform import Rotation as Ro
    A, B = rg.solve(J, a), rg.solve(J, b); G, O = {}, {}
    for k, j in J.items():
        q = j['parent']; loc = lambda S: S[0][k] if q is None else S[0][q].T @ S[0][k]; r = loc(A); d = Ro.from_matrix(r.T @ loc(B)).as_rotvec(); r = r @ Ro.from_rotvec(d * t).as_matrix(); off = lambda S: S[1][k] if q is None else S[0][q].T @ (S[1][k] - S[1][q]); o = off(A) * (1 - t) + off(B) * t; G[k] = r if q is None else G[q] @ r; O[k] = o if q is None else O[q] + G[q] @ o
    return G, O
def hits(M, body, J, poses, shapes=None, deep=.0012):
    """per tuft: poses in which its free part cuts into the skin.  Returns {tuft: {pose: deepest point in units of height}}"""
    # the lowest third of a tuft is its root and sits in the skin on purpose
    X, Q, W = body['X'], body['Q'], body['W']; NTf = len(M['V']) // NV; free = np.array([5, 8, 9, 10, 11, 12]); tf = [f for f in FACES if min(f) >= 8]; TF = [tuple(NV * i + k for k in f) for i in range(NTf) for f in tf]; per = len(tf); ql = [tuple(int(a) for a in q) for q in Q]; H = {}
    for name, p in poses.items():
        for sn, w in (shapes or {'': {}}).items():
            G, O = p if isinstance(p, tuple) else rg.solve(J, p); Xs = X + sum((a * body['K'][k] for k, a in w.items() if k in body['K']), 0.); Vs = M['V'] + sum((a * M['D'][k] for k, a in w.items() if k in M['D']), 0.); Y = rg.skin(Xs, J, W, G, O); C = rg.skin(Vs, J, M['W'], G, O); t = BVHTree.FromPolygons(Y.tolist(), ql); bad = {}
            for a, _ in BVHTree.FromPolygons(C.tolist(), TF).overlap(t): bad[a // per] = 0.
            ix = (np.arange(NTf)[:, None] * NV + free).ravel()
            for i in ix:
                q = Vector(C[i]); l, nn, _, dist = t.find_nearest(q)
                if (q - l) @ nn < 0 and dist > deep: bad[i // NV] = max(bad.get(i // NV, 0.), dist)
            for k, d in bad.items(): H.setdefault(int(k), {})[name + ('+' + sn if sn else '')] = round(d, 4)
    return H
