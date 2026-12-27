"""Milestone 1 concept generator: one look per run. Concept meshes only (dense, unrigged, not production geometry).
Usage: .venv/bin/python scripts/creature_design.py A|B|C OUTDIR [--draft] [--views front,side,...] [--no-blend]
Units: total height ~1. Character faces -Y, its left is +X, up is +Z."""
import sys, os, json, math, time
import numpy as np
from scipy.interpolate import PchipInterpolator
from scipy.ndimage import map_coordinates
from skimage.measure import marching_cubes
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from creature_variants import VARIANTS
F = np.float32
def A(*p): return np.array(p, F)
def unit(v): v = np.asarray(v, F); return v / max(float(np.linalg.norm(v)), 1e-9)

# ---------------------------------------------------------------- SDF primitives
def smin(a, b, k):
    h = np.clip(.5 + .5 * (b - a) / k, 0, 1); return b + (a - b) * h - k * h * (1 - h)
def smax(a, b, k): return -smin(-a, -b, k)
class Ell:
    def __init__(s, c, r, R=None): s.c, s.r, s.R = A(*c), A(*r), R; m = max(r); s.lo, s.hi = s.c - m, s.c + m
    def d(s, P):
        q = P - s.c
        if s.R is not None: q = q @ s.R
        k0 = np.linalg.norm(q / s.r, axis=1); k1 = np.linalg.norm(q / (s.r * s.r), axis=1); return k0 * (k0 - 1) / np.maximum(k1, 1e-6)
class Sweep:
    """Round tube along a smooth curve. flat=(normal, factor) squashes it along a direction (ears, tufts)."""
    def __init__(s, pts, rad, n=10, flat=None):
        pts = np.asarray(pts, F); t = np.linspace(0, 1, len(pts)); u = np.linspace(0, 1, n + 1)
        s.p = np.stack([PchipInterpolator(t, pts[:, i])(u) for i in range(3)], 1).astype(F)
        s.r = PchipInterpolator(np.linspace(0, 1, len(rad)), rad)(u).astype(F); s.flat = flat
        m = s.r.max(); s.lo, s.hi = s.p.min(0) - m, s.p.max(0) + m
    def d(s, P, param=False):
        Q, C = P, s.p
        if s.flat: # stretch space along the thin axis
            n, f = unit(s.flat[0]), s.flat[1]; Q = P + (P @ n)[:, None] * n * (f - 1); C = s.p + (s.p @ n)[:, None] * n * (f - 1)
        best = np.full(len(P), 9., F); par = np.zeros(len(P), F); N = len(C) - 1
        for i in range(N):
            ab = C[i + 1] - C[i]; h = np.clip(((Q - C[i]) @ ab) / max(ab @ ab, 1e-12), 0, 1)
            e = np.linalg.norm(Q - C[i] - h[:, None] * ab, axis=1) - (s.r[i] + (s.r[i + 1] - s.r[i]) * h)
            m = e < best; best[m] = e[m]; par[m] = (i + h[m]) / N
        if s.flat: best = best / (1 + (s.flat[1] - 1) * .5)
        return (best, par) if param else best
    def dirs(s): d = np.diff(s.p, axis=0); return d / np.linalg.norm(d, axis=1, keepdims=True)

class Creature:
    def __init__(s, V, reach=False): s.V, s.prims = V, []; s.build(reach)
    def add(s, group, prim, k, flow=None): s.prims.append((group, prim, k, flow))
    def both(s, group, f, k, flow=None):
        for m in (1, -1): s.add(group, f(A(m, 1, 1), m), k, None if flow is None else (flow * A(m, 1, 1) if isinstance(flow, np.ndarray) else flow))
    def build(s, reach):
        V = s.V; hz = V['head_z']; hr = V['head_r']; hy = V['head_y']; s.H = A(0, hy, hz); down = A(0, .15, -1)
        # torso: one swept trunk with an S-curved spine, plus ribcage / pelvis masses
        for (c, r) in V['torso']: s.add('body', Ell(c, r), .05, down)
        s.add('body', Sweep(V['neck'][0], V['neck'][1], 5), .035, down)
        # head
        s.add('head', Ell((0, hy, hz), hr), .04, 'head')
        for c, r, k in V['head_masses']:
            for m in ((1, -1) if c[0] else (1,)): s.add('head', Ell((c[0] * m, hy + c[1], hz + c[2]), r), k, 'head')
        s.face_y = hy - hr[1]
        for c, r, k in V['muzzle']:
            for m in ((1, -1) if c[0] else (1,)): s.add('muzzle', Ell((c[0] * m, hy + c[1], hz + c[2]), r), k, 'head')
        # ears
        e = V['ear']
        def ear(m, g): return Sweep([(A(*p) + A(0, hy, hz)) * m for p in e['pts']], e['rad'], 12, (unit(e['normal']) * m, e['flat']))
        s.both('ear', ear, .022, unit(A(*e['pts'][-1]) - A(*e['pts'][0])))
        s.ear_in = []
        for g in (1, -1):
            m = A(g, 1, 1); nrm = unit(e['normal']) * m; p = [(A(*q) + A(0, hy, hz)) * m + nrm * e['in_off'] for q in e['pts']]
            p[0] = p[0] * .75 + p[1] * .25; p[-1] = p[-1] * .8 + p[-2] * .2
            s.ear_in.append(Sweep(p, [r * e['in_scale'] for r in e['rad']], 12, (nrm, e['flat'])))
        # tufts: (group, points relative to head or absolute, radii, flat normal, mirrored)
        for t in V['tufts']:
            off = s.H if t.get('head', True) else A(0, 0, 0)
            for g in ((1, -1) if t.get('mirror') else (1,)):
                m = A(g, 1, 1); p = [(A(*q) + off) * m for q in t['pts']]
                s.add(t.get('group', 'head'), Sweep(p, t['rad'], 7, (unit(t['flat'][:3]) * m, t['flat'][3]) if 'flat' in t else None), t.get('k', .012), 'along')
        for b in V.get('horns', []):
            for g in (1, -1): s.add('horn', Sweep([(A(*q) + s.H) * A(g, 1, 1) for q in b['pts']], b['rad'], 8), .004, 'along')
        # arms
        a = V['arm']; sh = A(*a['shoulder']); L1, L2 = a['len'][:2]
        for g in (1, -1):
            m = A(g, 1, 1)
            if reach and 'reach' in V and (g == 1 or reach == 'both'): d1, d2, hd = (unit(q) for q in V['reach']['dirs']); S = sh + A(*V['reach']['lift'])
            elif reach and g == 1: d1, d2, hd = unit((.46, -.20, 1)), unit((.06, -.14, 1)), unit((.02, -.05, 1)); S = sh + A(0, 0, .022)
            elif reach and 'reach' in V: d1, d2, hd = (unit(q) for q in V['reach']['low']); S = sh
            elif reach: d1, d2, hd = unit((.8, -.55, .1)), unit((.05, -.55, .85)), unit((0, -.25, 1)); S = sh
            else: d1, d2, hd = unit((.62, .06, -.80)), unit((.34, -.30, -.90)), unit((.22, -.22, -.95)); S = sh
            el = S + d1 * L1; wr = el + d2 * L2; q = lambda x: x * m
            s.add('arm', Sweep([q(S), q(S + d1 * L1 * .5), q(el), q(el + d2 * L2 * .4), q(wr)], a['rad'], 14), .03, 'along')
            if 'elbow' in a: s.add('arm', Sweep([q(el), q(el - unit(d2 - d1 + A(0, -.6, 0)) * .035), q(el - unit(d2 - d1 + A(0, -.6, 0)) * a['elbow'] - d1 * .012)], [.020, .014, .002], 6), .012, 'along')
            s.hand(q, wr, hd, unit(np.cross(d2, (0, -1, 0)) if not reach else (1, 0, 0)), a, m, reach)
        # legs
        l = V['leg']
        for g in (1, -1):
            m = A(g, 1, 1); K = [A(*p) * m for p in l['pts']]
            if reach and g == -1 and reach != 'both':
                hip = K[0]; th = np.linalg.norm(K[2] - K[0]); shn = np.linalg.norm(K[4] - K[2]); kn = hip + unit((-.32, -.93, .0)) * th; an = kn + unit((0, .2, -1)) * shn
                K = [hip, hip * .5 + kn * .5, kn, kn * .5 + an * .5 + A(0, .006, 0), an]
            s.add('leg', Sweep(K, l['rad'], 14), .035, 'along'); an = K[-1]; f = l['foot']
            s.add('foot', Ell(an + A(.003 * g, -f[1] * .42, f[2] * .72 - an[2] * 0 - .045), (f[0], f[1], f[2])), .02, A(0, -1, -.1))
            for i in (-1, 0, 1):
                b = an + A(i * f[0] * .62 + .003 * g, -f[1] * .95, -.045 + f[3] * 1.05)
                s.add('foot', Sweep([b, b + A(i * .005, -f[3] * 1.15, -.001)], [f[3] * 1.05, f[3]], 3), .007, A(0, -1, 0))
        # tail
        t = V['tail']; s.tail = Sweep(t['pts'], t['rad'], 24); s.add('tail', s.tail, .025, 'along')
        # brows
        # eyes
        y = V['eye']; s.eyes = []
        for g in (1, -1):
            f = unit(A(math.sin(math.radians(y['yaw'])) * g, -1, math.tan(math.radians(y['pitch'])))); right = unit(np.cross(f, (0, 0, 1))); up = np.cross(right, f)
            s.eyes.append(dict(c=(A(*y['c']) + s.H) * A(g, 1, 1), r=y['r'], f=f, x=right, u=up, g=g))
        # brows are snapped to the finished surface so they never float or sink
        q = [A(*p) + s.H for p in V['brow']['pts']]; ys = np.linspace(-.35, 0, 701, dtype=F); pts = []
        for p in q:
            L = np.tile(p, (len(ys), 1)); L[:, 1] = ys; d = s.raw(L); e = s.eyes[0]; d = smin(d, np.linalg.norm(L - e['c'], axis=1) - e['r'] * 1.115, .018); pts.append(A(p[0], ys[np.argmax(d < 0)] + V['brow'].get('sink', .001), p[2]))
        for g in (1, -1): s.add('brow', Sweep([p * A(g, 1, 1) for p in pts], V['brow']['rad'], 8), .004, 'along')
    def hand(s, q, wr, hd, side, a, m, reach):
        h = a['len'][2]; back = unit(np.cross(hd, side)); R = np.stack([side, back, hd], 1).astype(F); w, t = a['palm']
        s.add('hand', Ell(q(wr + hd * h * .30), (w, t, h * .36), (R * m[:, None])), .014, q(hd))
        for i in (-1, 0, 1):
            b = wr + hd * h * .5 + side * i * w * .62; sp = unit(hd + side * i * .20); cu = unit(sp + A(0, -.35, 0) * (0 if reach else 1)); L = h * (.46 if i == 0 else .41)
            s.add('hand', Sweep([q(b), q(b + sp * L * .55), q(b + sp * L * .55 + cu * L * .45)], [a['finger'], a['finger'] * 1.02, a['finger'] * .88], 5), .006, q(hd))
        fr = A(-1, 0, 0) if not reach else A(-1, 0, 0); tb = wr + hd * h * .24 + unit(fr * .7 + A(0, -.7, 0)) * w * .7; td = unit(fr * .45 + A(0, -.62, 0) + hd * .8)
        s.add('hand', Sweep([q(tb), q(tb + td * h * .22), q(tb + td * h * .36 + hd * h * .04)], [a['finger'] * 1.05, a['finger'], a['finger'] * .85], 5), .008, q(hd))
    # ---- field
    def raw(s, P, groups=None):
        d = np.full(len(P), .06, F)
        for g, p, k, _ in s.prims:
            if groups and g not in groups: continue
            pad = k + .02; m = np.nonzero(((P > p.lo - pad) & (P < p.hi + pad)).all(1))[0]
            if len(m): d[m] = smin(d[m], p.d(P[m]).astype(F), k)
        return d
    def eye_open(s, P, e):
        y = s.V['eye']; q = P - e['c']; a = (q @ e['x']) * e['g']; b = q @ e['u']; c = q @ e['f'] # a>0 = toward the outside? (sign fixed below)
        a = -a if np.dot(e['x'] * e['g'], (e['g'], 0, 0)) < 0 else a
        b = b - a * y['tilt']; o = (np.sqrt((a / y['open'][0]) ** 2 + (b / y['open'][1]) ** 2) - 1) * min(y['open'][:2])
        top = b - (y['lid'][0] + y['lid'][1] * a - y['lid'][2] * a * a / .05); bot = -(b + y['lower'][0]) + y['lower'][1] * (1 - (a / .05) ** 2) * 0
        return smax(smax(o, top, .008), bot, .008), a, b, c
    def mouth(s, P):
        M = s.V['mouth']; x = P[:, 0] - M.get('skew', 0) * .5; z = P[:, 2] - (s.H[2] + M['z']); ax = np.abs(x)
        up = M['curve'] * x * x + M.get('skew', 0) * x * 3 - M.get('w', 0) * np.exp(-(x / .012) ** 2); lo = up - M['open'] * np.sqrt(np.clip(1 - (x / M['width']) ** 2, 0, 1))
        return smax(np.maximum(z - up, lo - z), ax - M['width'], .004) * .8, np.abs(z - up), ax
    def field(s, P, full=False):
        d0 = s.raw(P); d = d0
        for e in s.eyes:
            r = np.linalg.norm(P - e['c'], axis=1); n = r < e['r'] * 1.9
            if not n.any(): continue
            Q = P[n]; op, a, b, c = s.eye_open(Q, e); x = smin(d[n], r[n] - e['r'] * 1.115, .018)
            x = smax(x, -np.maximum(op, -c), .005); d = d.copy(); d[n] = np.maximum(x, e['r'] * 1.02 - r[n])
        for p in s.ear_in:
            n = ((P > p.lo - .02) & (P < p.hi + .02)).all(1)
            if n.any(): d = d.copy(); d[n] = smax(d[n], -p.d(P[n]), .006)
        n = (P[:, 1] < s.H[1] - s.V['head_r'][1] * .55) & (np.abs(P[:, 2] - s.H[2] - s.V['mouth']['z']) < .07) & (np.abs(P[:, 0]) < .1)
        if n.any():
            mo, line, ax = s.mouth(P[n]); M = s.V['mouth']; d = d.copy()
            x = smax(d[n], -np.maximum(mo, P[n][:, 1] - (s.H[1] - s.V['head_r'][1] * .62)), .003)
            d[n] = x + .0045 * np.exp(-(line / .0028) ** 2) * np.clip((M['width'] * M['ext'] - ax) / .008, 0, 1)
        return d

def mesh(C, h):
    lo, hi = A(-.47, -.36, -.012), A(.47, .5, 1.16); c = h * 6; n = np.ceil((hi - lo) / c).astype(int)
    g = np.stack(np.meshgrid(*[lo[i] + c * np.arange(n[i] + 1) for i in range(3)], indexing='ij'), -1).astype(F)
    dc = C.field(g.reshape(-1, 3)).reshape(n + 1); nf = n * 6 + 1
    # coarse sign everywhere, exact values only near the surface
    vol = np.repeat(np.repeat(np.repeat(dc, 6, 0), 6, 1), 6, 2)[3:3 + nf[0], 3:3 + nf[1], 3:3 + nf[2]]
    vol = np.pad(vol, [(0, nf[i] - vol.shape[i]) for i in range(3)], constant_values=.06).astype(F)
    from scipy.ndimage import binary_dilation, minimum_filter, maximum_filter
    near = (np.abs(dc) < c * 1.1) | ((minimum_filter(dc, 3) < 0) & (maximum_filter(dc, 3) > 0)); near = binary_dilation(near)
    nn = np.pad(np.repeat(np.repeat(np.repeat(near, 6, 0), 6, 1), 6, 2)[3:, 3:, 3:], [(0, 3)] * 3)[:nf[0], :nf[1], :nf[2]]
    ix = np.argwhere(nn); P = (lo + ix * h).astype(F); out = np.empty(len(P), F)
    for i in range(0, len(P), 400000): out[i:i + 400000] = C.field(P[i:i + 400000])
    vol[tuple(ix.T)] = out; vol = np.where(np.abs(vol) < h * .06, np.where(vol < 0, -h * .06, h * .06), vol).astype(F) # no sliver triangles
    v, f, _, _ = marching_cubes(vol, 0, spacing=(h,) * 3); v = v.astype(F) + lo
    # keep the biggest shells only
    from scipy.sparse import coo_matrix; from scipy.sparse.csgraph import connected_components
    k, lab = connected_components(coo_matrix((np.ones(len(f) * 2), (np.r_[f[:, 0], f[:, 1]], np.r_[f[:, 1], f[:, 2]])), shape=(len(v),) * 2), directed=False)
    keep = np.bincount(lab)[lab] == np.bincount(lab).max(); new = np.cumsum(keep) - 1; f = new[f[keep[f[:, 0]]]]
    lost = np.unique(lab[~keep], return_counts=True)[1]
    if len(lost) and lost.max() > 60: print('WARNING detached parts dropped:', lost[lost > 60])
    return v[keep], f

def normals(v, f):
    n = np.cross(v[f[:, 1]] - v[f[:, 0]], v[f[:, 2]] - v[f[:, 0]]); N = np.zeros_like(v)
    for i in range(3): np.add.at(N, f[:, i], n)
    return N / np.maximum(np.linalg.norm(N, axis=1, keepdims=True), 1e-12)

NOISE = np.random.default_rng(7).random((72, 72, 72)).astype(F)
def noise(P, w): return map_coordinates(NOISE, (P / w).T, order=1, mode='grid-wrap')
def streaks(P, T, w, L, n=14): # line-integral convolution: noise smeared along the hair direction
    o = sum(noise(P + T * (t * L), w) * a for t, a in zip(np.linspace(-.5, .5, n), np.hanning(n + 2)[1:-1])) / np.hanning(n + 2)[1:-1].sum()
    return np.clip((o - o.mean()) / (o.std() * 2.2), -1, 1)
def ss(x, a, b): t = np.clip((x - a) / (b - a), 0, 1); return t * t * (3 - 2 * t)

def dress(C, v, N):
    """Hair direction, fur relief and colour, all per vertex (what a later bake would capture)."""
    V = C.V; P = v; H = C.H; T = np.zeros_like(P); W = np.full(len(P), 1e-6, F); gd = {}
    for g, p, k, fl in C.prims:
        pad = .05; m = np.nonzero(((P > p.lo - pad) & (P < p.hi + pad)).all(1))[0]
        if not len(m): continue
        Q = P[m]; par = None
        if isinstance(p, Sweep): d, par = p.d(Q, True)
        else: d = p.d(Q)
        w = np.exp(-np.clip(d, -.01, .2) / .008)
        if isinstance(fl, str) and fl == 'along': D = p.dirs()[np.minimum((par * (len(p.p) - 1)).astype(int), len(p.p) - 2)]
        elif isinstance(fl, str): q = Q - (H + A(0, -V['head_r'][1] * 1.1, -.03)); D = q / np.maximum(np.linalg.norm(q, axis=1, keepdims=True), 1e-6) + A(0, .25, -.35)
        else: D = np.broadcast_to(unit(fl), Q.shape)
        T[m] += D * w[:, None]; W[m] += w; a = gd.setdefault(g, np.full(len(P), .2, F)); a[m] = np.minimum(a[m], d)
    T -= (T * N).sum(1, keepdims=True) * N; T /= np.maximum(np.linalg.norm(T, axis=1, keepdims=True), 1e-6)
    G = lambda g: gd.get(g, np.full(len(P), .2, F)); fur = V['fur']
    clump = streaks(P, T, .0105, .055); strand = streaks(P + 1.7, T, .0045, .035); pre = C.raw(P)
    inner = ss(-pre, .004, .008)
    mz = ss(G('muzzle') - np.minimum(G('head'), .02), .012, -.004)
    x, y, z = P.T; hz = H[2]; jag = clump * .010 + strand * .004
    # ---- colour (linear RGB)
    c = V['col']; col = np.tile(A(*c['base']), (len(P), 1))
    def mix(col, m, k): return col * (1 - m[:, None]) + A(*k) * m[:, None]
    col = mix(col, ss(N[:, 1] * .5 + N[:, 2] * .55 + jag * 6, .15, .95) * .55, c['deep'])  # back and top richer
    b = V['belly']; e = np.sqrt((x / b[0]) ** 2 + ((z - b[1]) / b[2]) ** 2) + jag * 4; onb = np.minimum(G('arm'), G('leg')) > -.05
    col = mix(col, ss(e, 1.08, .92) * ss(-N[:, 1], -.05, .25) * (G('head') > .004) * (y < .03) * ss(G('arm'), -.002, .006), c['cream'])
    mk = V['mask']; fx = np.abs(x); f = np.sqrt((fx / mk[0]) ** 2 + ((z - hz - mk[1]) / mk[2]) ** 2) + jag * 3
    face = ss(f, 1.06, .93) * ss(-(y - H[1]), .02, .06) * (np.minimum(G('head'), G('muzzle')) < .02); col = mix(col, face, c['cream'])
    for q in V.get('patches', []): # soft ellipsoid colour patches on the head
        for g in (1, -1): r = np.linalg.norm((P - (A(*q['c']) + H) * A(g, 1, 1)) / A(*q['r']), axis=1) + jag * 4; col = mix(col, ss(r, 1.1, .85) * q.get('a', 1) * (G('head') < .03), c[q['col']])
    td, tp = C.tail.d(P, True); ont = (td < .02) * ss(tp, .05, .15)
    for a0, a1, k in V['tail']['bands']: col = mix(col, ss(tp + jag * 3, a0 - .012, a0 + .012) * ss(tp + jag * 3, a1 + .012, a1 - .012) * ont, c[k])
    if 'socks' in V:
        k, zf, hl = V['socks']; col = mix(col, ss(np.minimum(G('foot'), G('hand')) - jag * .35, hl, hl * .35), c[k])
    ei = np.minimum(*[p.d(P) for p in C.ear_in]); em = ss(ei, .004, .0005) * (G('ear') < .03); ep = np.minimum.reduce([np.where(p.d(P) < .012, p.d(P, True)[1], 1) for p in C.ear_in]); col = mix(col, em, c['ear']); col = mix(col, em * ss(ep, .55, .05) * .65, c['ear_deep'])
    if V['ear'].get('tip'): tpz = P @ A(0, 0, 1); col = mix(col, ss(tpz + jag, V['ear']['tip'][0], V['ear']['tip'][0] + .02) * (G('ear') < .004) * (1 - em), c[V['ear']['tip'][1]])
    col = mix(col, ss(G('brow'), .0035, .0005) * .85, c['brow']); col = mix(col, ss(G('horn'), .002, 0), c.get('horn', (1, 1, 1)))
    col *= (1 + strand * .10 + clump * .10)[:, None]
    furm = 1 - np.maximum.reduce([em * .8, inner, ss(G('horn'), .002, 0)])
    # lids and lash line
    for e_ in C.eyes:
        r = np.linalg.norm(P - e_['c'], axis=1); n = r < e_['r'] * 1.3; op, a, bb, cc = C.eye_open(P[n], e_); rim = np.zeros(len(P), F)
        rim[n] = ss(op, .0065, .002) * (cc > 0) * np.where(bb > -.012, 1, .55); col = mix(col, rim, c['lash']); lid = np.zeros(len(P), F); lid[n] = ss(r[n], e_['r'] * 1.24, e_['r'] * 1.14) * (cc > 0); furm = furm * (1 - lid * .85)
    mo, line, ax = C.mouth(P); fr = (y < H[1] - V['head_r'][1] * .6) & (np.abs(z - hz - V['mouth']['z']) < .06)
    col = mix(col, inner * fr, c['mouth']); col = mix(col, ss(line, .0035, .0012) * (ax < V['mouth']['width'] * V['mouth']['ext']) * fr * .8, c['lash'])
    furm = furm * (1 - ss(G('hand'), .004, 0) * .6) * (1 - ss(G('foot'), .004, 0) * .6) * (1 - .55 * mz) * (1 - .35 * ss(G('head'), .01, 0))
    out = P + N * (furm * (np.abs(clump) ** .8 * np.sign(clump) * fur[0] + strand * fur[1]))[:, None]
    return out, np.clip(col, 0, 1).astype(F)

def measure(C):
    V = C.V; a = V['arm']; top = V['head_z'] + V['head_r'][2]; ear = max(V['head_z'] + p[2] for p in V['ear']['pts']); ear += V['ear']['rad'][-1]; H = ear; L = [np.asarray(p) for p in V['leg']['pts']]
    r = lambda x: round(float(x / H), 3)
    return dict(arm_with_hand=r(sum(a['len'])), shoulder_to_skull_top=r(top - a['shoulder'][2]), shoulder_to_ear_tip=r(ear - a['shoulder'][2]), leg_to_ground=r(sum(np.linalg.norm(q - p) for p, q in zip(L, L[1:])) + L[-1][2]),
                head_width=r(2 * V['head_r'][0]), head_height=r(2 * V['head_r'][2]), tail_length=r(np.linalg.norm(np.diff(C.tail.p, axis=0), axis=1).sum()))

# ---------------------------------------------------------------- Blender scene
def main():
    import bpy
    from mathutils import Vector, Matrix
    key, out = sys.argv[1], os.path.abspath(sys.argv[2]); draft = '--draft' in sys.argv; V = VARIANTS[key]; os.makedirs(out, exist_ok=True)
    views = sys.argv[sys.argv.index('--views') + 1].split(',') if '--views' in sys.argv else ['front', 'three_quarter', 'side', 'face_front', 'face_three_quarter', 'reach']
    h = .0042 if draft else .0024
    bpy.ops.wm.read_factory_settings(use_empty=True); sc = bpy.context.scene
    def material(name, rough, sheen=0, coat=0, attr=True, color=(1, 1, 1), emit=False):
        m = bpy.data.materials.new(name); m.use_nodes = True; nt = m.node_tree; b = nt.nodes['Principled BSDF']; b.inputs['Roughness'].default_value = rough
        b.inputs['Sheen Weight'].default_value = sheen; b.inputs['Sheen Roughness'].default_value = .45; b.inputs['Sheen Tint'].default_value = (1, .75, .5, 1); b.inputs['Coat Weight'].default_value = coat; b.inputs['Coat Roughness'].default_value = .03
        if attr:
            a = nt.nodes.new('ShaderNodeAttribute'); a.attribute_name = 'Col'; nt.links.new(a.outputs['Color'], b.inputs['Base Color'])
            if emit: # painted catch-lights: alpha drives emission
                nt.links.new(a.outputs['Color'], b.inputs['Emission Color']); nt.links.new(a.outputs['Alpha'], b.inputs['Emission Strength'])
        else: b.inputs['Base Color'].default_value = (*color, 1)
        return m
    M = {'fur': material('Fur', .72, .28), 'eye': material('Eye', .06, 0, 1, emit=True), 'nose': material('Nose', .22, 0, .5, False, V['col']['nose']), 'tongue': material('Tongue', .35, 0, .3, False, V['col']['tongue']), 'tooth': material('Tooth', .25, 0, .3, False, (.93, .88, .78))}
    def obj(n, v, f, mat, col=None, coll=None):
        me = bpy.data.meshes.new(n); me.vertices.add(len(v)); me.vertices.foreach_set('co', np.asarray(v, F).ravel()); f = np.asarray(f, np.int32); k = f.shape[1]
        me.loops.add(f.size); me.loops.foreach_set('vertex_index', f.ravel()); me.polygons.add(len(f)); me.polygons.foreach_set('loop_start', np.arange(len(f), dtype=np.int32) * k); me.update(calc_edges=True); me.shade_smooth()
        if col is not None: a = me.color_attributes.new('Col', 'FLOAT_COLOR', 'POINT'); a.data.foreach_set('color', np.hstack([col, np.zeros((len(col), 1), F)] if col.shape[1] == 3 else [col]).astype(F).ravel())
        me.materials.append(M[mat]); o = bpy.data.objects.new(n, me); coll.objects.link(o); return o
    def ball(fr, uu, rr, ff, c, r, nr=90, ns=72): # sphere whose poles lie on the gaze axis, so iris rings are crisp
        t = np.linspace(0, math.pi, nr + 1); p = np.arange(ns) * 2 * math.pi / ns; tt, pp = np.meshgrid(t, p, indexing='ij'); a, b, k = np.sin(tt) * np.cos(pp), np.sin(tt) * np.sin(pp), np.cos(tt)
        v = c + r * (a[..., None] * rr + b[..., None] * uu + k[..., None] * ff); i, j = np.meshgrid(np.arange(nr), np.arange(ns), indexing='ij'); q = lambda i, j: i * ns + j % ns
        return v.reshape(-1, 3), np.stack([q(i, j), q(i, j + 1), q(i + 1, j + 1), q(i + 1, j)], -1).reshape(-1, 4)[:, ::-1], tt.ravel(), a.ravel(), b.ravel()
    def assemble(reach):
        t = time.time(); C = Creature(V, reach); coll = bpy.data.collections.new({'both': 'Overhead', True: 'Reach'}.get(reach, 'Character')); sc.collection.children.link(coll)
        v, f = mesh(C, h); v, col = dress(C, v, normals(v, f)); obj(f'{key}_Body', v, f, 'fur', col, coll); y = V['eye']
        for e in C.eyes:
            v, f, th, a, b = ball(e['f'], e['u'], e['x'], e['f'], e['c'], e['r']); ec = V['col']; ir, pu = math.radians(y['iris']), math.radians(y['pupil'])
            gx, gu = y.get('look', (0, 0)); d = (v - e['c']) / e['r']; g = unit(e['f'] * (1) + A(1, 0, 0) * (gx + y['cross'] * -e['g']) + A(0, 0, 1) * gu); th = np.arccos(np.clip(d @ g, -1, 1)); up = d @ e['u']
            c = np.tile(A(.90, .88, .84), (len(v), 1)); k = ss(th, ir + .02, ir - .02)[:, None]; gr = np.clip(.5 - up / (2 * math.sin(ir)), 0, 1)[:, None]
            iris = A(*ec['iris'][0]) * (1 - gr) + A(*ec['iris'][1]) * gr; ang = np.arctan2(d @ e['u'], d @ e['x']); iris = iris * (1 + .13 * np.sin(ang * 23) * np.sin(ang * 9 + 1))[:, None]; lim = ss(th, ir * .80, ir * .98)[:, None]; iris = iris * (1 - .8 * lim)
            c = c * (1 - k) + iris * k; k = ss(th, pu + .03, pu - .03)[:, None]; c = c * (1 - k) + A(.006, .004, .004) * k; al = np.zeros(len(v))
            for (dx, du, sz) in ((-.33, .36, .20), (.26, -.30, .09)): q = unit(g + A(1, 0, 0) * dx + A(0, 0, 1) * du); w = ss(np.arccos(np.clip(d @ q, -1, 1)), sz, sz * .8); c = c * (1 - w[:, None]) + w[:, None]; al = np.maximum(al, w)
            obj(f'{key}_Eye_{"L" if e["g"] > 0 else "R"}', v, f, 'eye', np.hstack([c, al[:, None] * .9]), coll)
        n = V['nose']; v, f, *_ = ball(A(0, -1, 0), A(0, 0, 1), A(1, 0, 0), A(0, -1, 0), A(0, 0, 0), 1, 40, 48); v = v * (1 - .10 * (np.abs(v[:, :1]) < 0)); z = v[:, 2]; v = v * np.stack([1 + .28 * z, np.ones(len(v)), 1 - .12 * z + .0 * z], 1)
        nd = sum(np.exp(-(((v[:, 0] - g * .5) / .17) ** 2 + ((z + .28) / .16) ** 2)) for g in (1, -1)) * (v[:, 1] < 0); v[:, 1] += nd * .32
        obj(f'{key}_Nose', v * A(*n['r']) + C.H + A(*n['c']), f, 'nose', None, coll)
        t_ = V['tongue']; v, f, *_ = ball(A(0, -1, 0), A(0, 0, 1), A(1, 0, 0), A(0, -1, 0), A(0, 0, 0), 1, 24, 32); v[:, 2] -= .25 * np.exp(-(v[:, 0] / .15) ** 2) * (v[:, 2] > 0); obj(f'{key}_Tongue', v * A(*t_['r']) + C.H + A(*t_['c']), f, 'tongue', None, coll)
        for (cx, cy, cz, w, l) in V.get('teeth', []):
            for g in (1, -1): v, f, *_ = ball(A(0, 0, -1), A(0, 1, 0), A(1, 0, 0), A(0, 0, -1), A(0, 0, 0), 1, 12, 16); s_ = np.clip(1 - .75 * np.clip(-v[:, 2], 0, 1) ** 1.5, 0, 1)[:, None]; v[:, :2] *= s_; obj(f'{key}_Tooth', v * A(w, w * .7, l) + C.H + A(cx * g, cy, cz), f, 'tooth', None, coll)
        print(key, 'reach' if reach else 'main', 'built %.1fs' % (time.time() - t), len(coll.objects[0].data.vertices), 'verts', flush=True); return coll, C
    main_c, C = assemble(False); reach_c = assemble(True)[0] if 'reach' in views else None; over_c = assemble('both')[0] if 'overhead' in views else None
    # ---- identical studio for all variations
    prof = [(-14, 0)] + [(3.2 + 2.2 * math.sin(t), 2.2 - 2.2 * math.cos(t)) for t in np.linspace(0, math.pi / 2, 24)] + [(5.4, 12)]
    vv = [(x, y, z - .002) for y, z in prof for x in (-16, 16)]; ff = [(2 * i, 2 * i + 1, 2 * i + 3, 2 * i + 2) for i in range(len(prof) - 1)]
    gm = bpy.data.meshes.new('Backdrop'); gm.from_pydata(vv, [], ff); gm.shade_smooth(); g = bpy.data.objects.new('Backdrop', gm); sc.collection.objects.link(g)
    mt = bpy.data.materials.new('Backdrop'); mt.use_nodes = True; gb = mt.node_tree.nodes['Principled BSDF']; gb.inputs['Base Color'].default_value = (.30, .42, .50, 1); gb.inputs['Roughness'].default_value = .95; gb.inputs['Specular IOR Level'].default_value = .05; gm.materials.append(mt)
    w = bpy.data.worlds.new('Studio'); sc.world = w; w.use_nodes = True; bg = w.node_tree.nodes['Background']; bg.inputs[0].default_value = (.62, .74, .82, 1); bg.inputs[1].default_value = .55
    rig = bpy.data.objects.new('LightRig', None); sc.collection.objects.link(rig); g.parent = rig
    for n, loc, size, e, c in (('Key', (-1.5, -2.2, 2.2), 1.1, 66, (1, .95, .88)), ('Fill', (2.2, -1.7, 1.0), 2.0, 13, (.86, .93, 1)), ('RimL', (1.5, 1.7, 1.9), .9, 55, (1, .93, .82)), ('RimR', (-1.7, 1.5, 1.4), .9, 32, (.85, .93, 1))):
        l = bpy.data.lights.new(n, 'AREA'); l.size = size; l.energy = e; l.color = c; o = bpy.data.objects.new(n, l); o.location = loc; o.rotation_euler = (Vector((0, 0, .5)) - Vector(loc)).to_track_quat('-Z', 'Y').to_euler(); o.parent = rig; sc.collection.objects.link(o)
    cam = bpy.data.objects.new('Cam', bpy.data.cameras.new('Cam')); sc.collection.objects.link(cam); sc.camera = cam; cam.data.lens = 85
    sc.render.engine = 'CYCLES'; sc.cycles.device = 'CPU'; sc.cycles.samples = 14 if draft else 48; sc.cycles.max_bounces = 5; sc.cycles.use_denoising = True
    sc.view_settings.view_transform = 'Khronos PBR Neutral'; sc.view_settings.exposure = 0
    hd = float(C.H[2]); az = {'front': 0, 'three_quarter': -38, 'side': -90, 'back': 180, 'reach': -20, 'overhead': 0, 'face_front': 0, 'face_three_quarter': -35}
    for n in views:
        fc = n.startswith('face'); tgt = Vector((0, 0 if not fc else -.05, hd + .015 if fc else (.55 if n in ('reach', 'overhead') else .49))); dist = 1.45 if fc else 3.15; el = math.radians(3 if fc else 6); a = math.radians(az[n])
        d = Vector((math.sin(a) * math.cos(el), -math.cos(a) * math.cos(el), math.sin(el))); cam.location = tgt + d * dist; cam.rotation_euler = d.to_track_quat('Z', 'Y').to_euler(); rig.rotation_euler = (0, 0, a)
        sc.render.resolution_x, sc.render.resolution_y = (900, 900) if fc else (900, 1080); sc.render.resolution_percentage = 50 if draft else 100
        main_c.hide_render = n in ('reach', 'overhead')
        if over_c: over_c.hide_render = n != 'overhead'
        if reach_c: reach_c.hide_render = n != 'reach'
        sc.render.filepath = f'{out}/{n}.png'; t = time.time(); bpy.ops.render.render(write_still=True); print(key, n, '%.1fs' % (time.time() - t), flush=True)
    V['measured'] = measure(C)
    json.dump(V, open(f'{out}/parameters.json', 'w'), indent=1)
    if '--no-blend' not in sys.argv and not draft: main_c.hide_render = False; bpy.ops.wm.save_as_mainfile(filepath=f'{out}/{key}_concept.blend', compress=True)
if __name__ == '__main__': main()
