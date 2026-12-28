"""Milestone 5: the fur itself, calculated on the surface of the approved model and baked into textures (no extra geometry).
Tens of thousands of small tapered locks lie on the skin along a hair-direction field, each tip on top of the next roots, as real fur does.
Every texel looks up the locks that cover it in 3D, so the fur runs across the cuts of the UV layout without a visible break."""
import numpy as np, math
from scipy.spatial import cKDTree
from scipy.ndimage import distance_transform_edt, gaussian_filter
unit = lambda a: a / np.maximum(np.linalg.norm(a, axis=-1, keepdims=True), 1e-12)
def Z(x, a, b): t = np.clip((x - a) / (b - a), 0, 1); return t * t * (3 - 2 * t)
COL = dict(base=(.93, .235, .018), deep=(.78, .13, .008), cream=(.96, .78, .50), ear=(.92, .46, .30), ear_deep=(.62, .19, .11), lash=(.030, .010, .006), mouth=(.115, .010, .012), brow=(.36, .055, .008), nose=(.055, .016, .012), teeth=(.93, .89, .80), tongue=(.80, .16, .15))
PARTS = ('Cheek_Tufts', 'Hair_Tuft', 'Brows', 'Nose', 'Teeth_Upper', 'Teeth_Lower', 'Tongue')
def body_fields(X, N, Q, E, tag, H, J, W, moved, m):
    """per vertex: hair direction, lock length, lock width, relief, how much the locks may shape the colour, colour, roughness.  moved = furthest any slider moves a point, m = the approved colour masks"""
    T_ = np.array([str(t).strip('J-') for t in tag]); n = len(X); x, y, z = X.T; names = list(J)
    D = np.stack([unit(J[b]['tail'] - J[b]['head']) for b in names])
    for i, b in enumerate(names):
        if b.split('.')[0] in ('root', 'hips', 'spine', 'chest', 'neck', 'shoulder', 'head') or b.startswith(('Mouth', 'eye')): D[i] = (0, 0, -1)
        if b.startswith('shoulder'): D[i] = unit(np.array([.7 * np.sign(J[b]['tail'][0]), 0, -.7]))
        if b.startswith('paw_foot'): D[i] = unit(np.array([0, -1, -.35]))
        if b.startswith('ear'): D[i] = unit(np.array([.35 * np.sign(J[b]['head'][0]), 0, 1.]))
    T = W @ D; hd = T_ == 'head'; q = X - (H + np.array([0, -.145, -.035])); rad = unit(q) + np.array([0, .30, -.10]); back = Z(y, -.055, .125)[:, None]; rad = rad * (1 - back) + np.array([0, .0, -1.]) * back + np.stack([.35 * np.sign(x) * back[:, 0], 0 * x, 0 * x], 1); T[hd] = rad[hd]
    pr = lambda t: unit(t - (t * N).sum(1, keepdims=True) * N); T = pr(T); deg = np.bincount(E.ravel(), minlength=n).astype(float)
    def smooth(a, k, w=.5):
        for _ in range(k):
            s = np.zeros_like(a); np.add.at(s, E[:, 0], a[E[:, 1]]); np.add.at(s, E[:, 1], a[E[:, 0]]); a = a * (1 - w) + w * s / (deg[:, None] if a.ndim > 1 else deg)
        return a
    for _ in range(16): T = pr(smooth(T, 2))
    muzzle = Z(np.linalg.norm((X - (H + np.array([0, -.150, -.060]))) / np.array([.085, .07, .05]), axis=1), 1.35, .85) * hd; front = Z(-y, -.01, .09) * hd
    L = np.select([hd, T_ == 'torso', np.isin(T_, ['arm', 'leg']), T_ == 'tail', T_ == 'ear', np.isin(T_, ['palm', 'foot'])], [.046 - .019 * front - .012 * muzzle, .050, .043, .062, .030, .024], .015); L = smooth(L, 8); w = L * .105 + .0010
    amp = np.select([hd, T_ == 'ear', np.isin(T_, ['arm', 'leg', 'torso']), T_ == 'tail', np.isin(T_, ['palm', 'foot'])], [1 - .30 * front - .30 * muzzle, .7, 1., 1.15, .6], .42); amp = smooth(amp, 6)
    g = lambda k, a: Z(m[k], -a, a); inner = g('ear', .10); lash, mouth = g('lash', .12), g('mouth', .12); calm = np.clip(np.maximum.reduce([lash * 1.3, mouth * 1.3, inner * .55]), 0, 1); lid = Z(smooth(np.where(hd & (z > H[2] - .035), moved, 0), 1), .0020, .0120); lips = Z(smooth(np.where(hd & (z <= H[2] - .035), moved, 0), 1), .0015, .0100); calm = np.maximum.reduce([calm, lid * .9, lips * .55])
    col = np.tile(COL['base'], (n, 1)).astype(float); mix = lambda c, a, k: c * (1 - a[:, None]) + np.array(COL[k]) * a[:, None]
    rich = Z(N[:, 1] * .55 + N[:, 2] * .45, .15, .95) * .45 * (1 - front * .7) * (1 - calm); return dict(T=T, L=L, w=w, amp=amp * (1 - calm), rich=rich, jag=1 - np.clip(np.maximum.reduce([lash * 2, mouth * 2, inner * 2, lid * .5]), 0, 1), muzzle=muzzle, inner=inner, rough=.70 - .12 * inner - .2 * lash - .2 * mouth, **{'m_' + k: m[k] for k in ('belly', 'face', 'tail', 'ear', 'lash', 'mouth')})
def paint(f, sel=slice(None)):       # the approved colours, in the approved order
    col = np.tile(COL['base'], (len(f['m_belly'][sel]), 1)).astype(float)
    def mix(a, k): nonlocal col; col = col * (1 - a[:, None]) + np.array(COL[k]) * a[:, None]
    mix(f['rich'][sel], 'deep')
    for k, c, w in (('belly', 'cream', .03), ('face', 'cream', .03), ('tail', 'cream', .03), ('ear', 'ear', .03), ('lash', 'lash', .12), ('mouth', 'mouth', .12)): mix(Z(f['m_' + k][sel], -w, w), c)
    return col
def spikes(X, Q, comp):       # closed tufts: hair runs from the root pole to the tip
    T = np.zeros_like(X); u = np.zeros(len(X)); cnt = np.bincount(np.concatenate([np.asarray(q) for q in Q]), minlength=len(X))
    for c in np.unique(comp): i = np.nonzero(comp == c)[0]; a, b = X[i[0]], X[i[-1]]; d = unit(b - a); T[i] = d; s = (X[i] - a) @ d; u[i] = s / s.max()
    return T, u
class Locks:
    def __init__(s, P, tri, N, f, comp, seed=5, cover=5.5):
        """roots spread over the triangles tri; f = per-vertex fields"""
        r = np.random.default_rng(seed); p = P[tri]; ar = np.linalg.norm(np.cross(p[:, 1] - p[:, 0], p[:, 2] - p[:, 0]), axis=1) / 2; m = lambda k: f[k][tri].mean(1); rate = ar * cover / (m('L') * m('w') * 1.1) * (m('amp') > .02); n = r.poisson(rate * 3); t = np.repeat(np.arange(len(tri)), n); a = np.sqrt(r.random(len(t))); b = r.random(len(t)); bc = np.stack([1 - a, a * (1 - b), a * b], 1); at = lambda v: np.einsum('ij,ij...->i...', bc, v[tri[t]])
        R = at(P); w = at(f['w']); o = r.permutation(len(R)); keep = np.ones(len(R), bool); kd = cKDTree(R); nb = kd.query(R, k=9, distance_upper_bound=.02, workers=4); rk = np.empty(len(R), int); rk[o] = np.arange(len(R))      # thin out to an even spread: a root survives only if no earlier one is close
        dist, ix = nb; ok = ix < len(R); close = ok & (dist < (np.sqrt(at(f['L']) * w * 1.1 / cover) * .80)[:, None]); close[:, 0] &= False; keep = ~(close & (rk[np.minimum(ix, len(R) - 1)] < rk[:, None])).any(1); t, bc = t[keep], bc[keep]; R = R[keep]; s.R, s.n = R, len(R); q = lambda v: np.einsum('ij,ij...->i...', bc, v[tri[t]])
        s.N = unit(q(N)); T = q(f['T']); a = r.normal(0, .13, s.n); T = unit(T - (T * s.N).sum(1, keepdims=True) * s.N); B = np.cross(s.N, T); s.T = T * np.cos(a)[:, None] + B * np.sin(a)[:, None]; s.B = np.cross(s.N, s.T); s.L = q(f['L']) * r.uniform(.75, 1.25, s.n); s.w = q(f['w']) * r.uniform(.75, 1.2, s.n); s.amp = q(f['amp']); s.bend = r.normal(0, .12, s.n) * s.L; s.rnd = r.random((s.n, 3)); s.tri, s.bc = t, bc; s.f = {k: q(v) if k not in ('m_ear', 'm_lash', 'm_mouth') else np.full(s.n, -1.) for k, v in f.items() if k.startswith('m_') or k == 'rich'}      # lash, lip and inner-ear colours stay exactly where they were approved
        s.sub = np.concatenate([s.R + s.T * (s.L * u)[:, None] + s.B * (s.bend * u * u)[:, None] for u in (.06, .2, .34, .48, .62, .76, .9)]); s.kd = cKDTree(s.sub)
    def cover(s, P, N, k=26, chunk=150000):
        """for points on the skin: height of the fur, index of the lock on top, position along and across it"""
        H = np.zeros(len(P)); I = np.full(len(P), -1); U = np.zeros(len(P)); V = np.zeros(len(P)); rim = np.zeros(len(P))
        for c in range(0, len(P), chunk):
            p, n = P[c:c + chunk], N[c:c + chunk]; _, ix = s.kd.query(p, k=k, distance_upper_bound=.011, workers=4); no = ix == len(s.sub); j = np.where(no, 0, ix) % s.n; d = p[:, None] - s.R[j]; u = (d * s.T[j]).sum(2) / s.L[j]; v = (d * s.B[j]).sum(2) - s.bend[j] * u * np.abs(u); wd = s.w[j] * np.clip((u + .10) / .30, 0, 1) ** .6 * np.clip(1 - u, 0, 1) ** .9; e = v / np.maximum(wd, 1e-6); ins = ~no & (np.abs(e) < 1) & (u > -.1) & (u < 1) & ((n[:, None] * s.N[j]).sum(2) > .35)
            h = np.where(ins, .28 + .72 * np.clip(u, 0, 1) ** .8 + .20 * s.rnd[j, 0], 0) * np.sqrt(np.clip(1 - e * e, 0, 1)) ** .55; top = h.argmax(1); a = np.arange(len(p)); hit = h[a, top] > 0; H[c:c + chunk] = h[a, top]; I[c:c + chunk] = np.where(hit, j[a, top], -1); U[c:c + chunk] = u[a, top]; V[c:c + chunk] = v[a, top]
        return H, I, U, V
def raster(uv, size):
    """uv: triangles x 3 x 2. Returns texel list (row, column), triangle and barycentric position; texels at the edge of an island are included"""
    T = uv * size - .5; lo = np.maximum(np.floor(T.min(1)).astype(int), 0); hi = np.minimum(np.ceil(T.max(1)).astype(int), size - 1); own = np.full((size, size), -1, np.int32); out = np.full((size, size), 9., np.float32)
    det = (T[:, 1, 0] - T[:, 0, 0]) * (T[:, 2, 1] - T[:, 0, 1]) - (T[:, 2, 0] - T[:, 0, 0]) * (T[:, 1, 1] - T[:, 0, 1]); ok = np.abs(det) > 1e-9
    for i in np.nonzero(ok)[0]:
        x0, y0 = lo[i]; x1, y1 = hi[i]; a, b, c = T[i]; gx = np.arange(x0, x1 + 1)[None]; gy = np.arange(y0, y1 + 1)[:, None]; w1 = ((gx - a[0]) * (c[1] - a[1]) - (c[0] - a[0]) * (gy - a[1])) / det[i]; w2 = ((b[0] - a[0]) * (gy - a[1]) - (gx - a[0]) * (b[1] - a[1])) / det[i]; e = -np.minimum(np.minimum(w1, w2), 1 - w1 - w2); q = out[y0:y1 + 1, x0:x1 + 1]; m = (e < q) & (e < 1e-6); q[m] = e[m]; own[y0:y1 + 1, x0:x1 + 1][m] = i
    r, c = np.nonzero(own >= 0); t = own[r, c]; a, b, d = T[t, 0], T[t, 1], T[t, 2]; w1 = ((c - a[:, 0]) * (d[:, 1] - a[:, 1]) - (d[:, 0] - a[:, 0]) * (r - a[:, 1])) / det[t]; w2 = ((b[:, 0] - a[:, 0]) * (r - a[:, 1]) - (c - a[:, 0]) * (b[:, 1] - a[:, 1])) / det[t]; return own, r, c, t, np.stack([1 - w1 - w2, w1, w2], 1)
def srgb(c): c = np.clip(c, 0, 1); return np.where(c <= .0031308, c * 12.92, 1.055 * c ** (1 / 2.4) - .055)
def bake(G, locks, size, relief=.0024, colour=1.):
    """G: P, N per vertex; tri, tuv, tn, tt (per corner uv, normal, tangent+sign); fields f; solid = per-vertex plain colours (or nan)"""
    tri = G['tri']; own, r, c, t, bc = raster(G['tuv'], size); at = lambda v: np.einsum('ij,ij...->i...', bc, v[tri[t]]); corner = lambda v: np.einsum('ij,ij...->i...', bc, v[t]); P = at(G['P']); N = unit(corner(G['tn'])); f = {k: at(v) for k, v in G['f'].items()}
    h, I, U, V = locks.cover(P, N); on = I >= 0; j = np.maximum(I, 0); rn = locks.rnd[j]; ws = np.maximum(locks.w[j] * .42, .0013); st = np.sin(2 * np.pi * (V / ws + rn[:, 1] + .35 * U)) * .6 + np.sin(2 * np.pi * (V / ws * 1.73 + rn[:, 2] * 3 - .5 * U)) * .4; st = st * on * f['amp']      # single hairs inside each lock
    ht = h * f['amp'] + .10 * st * Z(U, -.05, .25)
    grid = lambda a, fill=0.: (lambda g: (g.__setitem__((r, c), a), g)[1])(np.full((size, size) + np.shape(a)[1:], fill, np.float64)); isl = np.full((size, size), -1); isl[r, c] = G['isl'][t]
    def diff(a):      # slope along x and y of the picture, never across the edge of an island
        o = []
        for ax in (1, 0):
            f_, b_ = np.roll(a, -1, ax), np.roll(a, 1, ax); mf, mb = np.roll(isl, -1, ax) == isl, np.roll(isl, 1, ax) == isl; e = (lambda q: q[..., None] if a.ndim > 2 else q); k = np.maximum(mf.astype(int) + mb, 1); o.append((((f_ - a) * e(mf) + (a - b_) * e(mb)) / e(k))[r, c])
        return o
    px, py = diff(grid(P)); hx, hy = diff(grid(ht * relief * G.get('relief', 1.))); a, b, d = (px * px).sum(1), (px * py).sum(1), (py * py).sum(1); det = np.maximum(a * d - b * b, 1e-20); g = ((d * hx - b * hy) / det)[:, None] * px + ((a * hy - b * hx) / det)[:, None] * py; gl = np.linalg.norm(g, axis=1, keepdims=True); g *= np.minimum(1, 1.1 / np.maximum(gl, 1e-9)); n = unit(N - g)
    T = corner(G['tt'][..., :3]); T = unit(T - (T * N).sum(1, keepdims=True) * N); B = np.cross(N, T) * np.sign(corner(G['tt'][..., 3]))[:, None]; nt = np.stack([(n * T).sum(1), (n * B).sum(1), (n * N).sum(1)], 1)
    # colour: a lock takes the colour at its own root, which gives the pointed, furry edges between orange and cream
    own_c = paint(f); lk = paint(locks.f)[j]; k = (f['jag'] * on * np.minimum(1, f['amp'] * 2.5))[:, None]; col = own_c * (1 - k) + lk * k; plain = ~np.isnan(G['solid'][tri[t]][:, 0, 0]); col[plain] = at(np.nan_to_num(G['solid']))[plain]
    gh = grid(ht); m = grid(np.ones(len(r))); s = 2.2 * size / 1024; bl = (gaussian_filter(gh, s) / np.maximum(gaussian_filter(m, s), 1e-3))[r, c]; cav = np.clip((bl - ht) * 1.6, 0, 1) * np.minimum(1, f['amp'] * 1.4); tip = Z(U, .35, 1.) * on * f['amp']
    v = 1 + colour * (((rn[:, 0] - .5) * .16) * on * f['amp'] + tip * .10 - cav * .42 + st * .055) - .10 * G['shade'][tri[t]].mean(1); warm = np.stack([v ** .8, v ** 1.15, v ** 1.25], 1); col = col * np.where(v[:, None] < 1, warm, v[:, None]); rough = np.clip(f['rough'] + .16 * cav - .06 * tip, .2, .95); ao = np.clip(1 - .65 * cav, 0, 1)
    dist, near = distance_transform_edt(own < 0, return_indices=True); full = lambda a: grid(a)[near[0], near[1]]; to8 = lambda a: (np.clip(a, 0, 1) * 255 + .5).astype(np.uint8)[::-1]      # colours run on past the island edges, so mip levels show no seams
    return dict(base=to8(srgb(full(col))), normal=to8(full(nt) * .5 + .5), orm=to8(full(np.stack([ao, rough, 0 * ao], 1))), height=to8(full(ht)), filled=round(float((own >= 0).mean()), 3), bare=round(float((~on & (f['amp'] > .3)).mean()), 4))
