"""Blue monkey, stage B3: the same monkey with half the triangles, and four foods that can be bitten away in three pieces.
  light() -> mesh like b1_monkey.build()      foods() -> name -> list of three pieces (v, n, colour, faces, gloss)"""
import math
import numpy as np
import b1_monkey as M
from b1_monkey import A, unit, lin, smooth

def light(density=.66, detail=.72, wide=1.20):
    """fewer and wider fur tufts, rounder shapes with fewer steps; sides of a tuft that lie against the skin are left out"""
    egg, tube = M.egg, M.tube; less = lambda k, lo: max(lo, int(round(k * detail)))
    try:
        M.egg = lambda C, R, nu=22, nv=32: egg(C, R, less(nu, 9), less(nv, 12))
        M.tube = lambda cs, rs, nv=20, side=A(1, 0, 0), flat=1.: tube(cs, rs, nv if nv <= 12 else less(nv, 8), side, flat)
        D = M.build(density=density)
    finally: M.egg, M.tube = egg, tube
    s, n = D['skin'], D['tufts']; t = D['v'][s:].reshape(n, 7, 3); root, mid = t[:, :3].mean(1, keepdims=True), t[:, 3:6].mean(1, keepdims=True); t[:, :3] = root + (t[:, :3] - root) * wide; t[:, 3:6] = mid + (t[:, 3:6] - mid) * wide
    F = D['f'][-9 * n:].reshape(n, 3, 3, 3); up = unit(D['n'][s:].reshape(n, 7, 3)[:, :6].mean(1)); a = D['v'][F[:, :, 0]]; nn = np.cross(a[:, :, 1] - a[:, :, 0], a[:, :, 2] - a[:, :, 0]); low = np.einsum('nij,nj->ni', unit(nn), up); worst = low.argmin(1); keep = np.ones((n, 3), bool); hide = low[np.arange(n), worst] < -.25; keep[np.arange(n)[hide], worst[hide]] = False
    keep = np.r_[np.ones(len(D['f']) - 9 * n, bool), np.repeat(keep.reshape(-1), 3)]; D['f'], D['mat'] = D['f'][keep], D['mat'][keep]; return D

# ---------------------------------------------------------------- food: seen from the front (viewer at -y), centre at 0, bitten from the top down
def slab(half, mid, thick, colour, cuts, z0, z1, rows=(5, 5, 5), cols=11, flesh='fff3d0', dip=.020):
    """three pieces of an inflated outline: x = mid(z) +- half(z), y = +-thick(x, z). Cuts are hollow, like a bite."""
    zs = [z1, *cuts, z0]; out = []; s = np.sin(np.linspace(-1, 1, cols) * math.pi / 2)
    for k in range(3):
        top, bot = zs[k], zs[k + 1]; m = rows[k] + 1; q = np.linspace(0, 1, m) if 0 < k < 2 else (1 - np.cos(np.linspace(0, 1, m) * math.pi / 2) if k == 0 else np.sin(np.linspace(0, 1, m) * math.pi / 2)); z = top + (bot - top) * q; P = np.zeros((m, cols, 2))
        for i in range(m):
            w = (dip * (1 - q[i]) if k > 0 else 0) + (dip * q[i] if k < 2 else 0); P[i, :, 0] = mid(z[i]) + half(z[i]) * s; P[i, :, 1] = z[i] - w * (1 - s * s)
        x, zz = P[..., 0].reshape(-1), P[..., 1].reshape(-1); T = np.maximum(thick(x, zz), 0); V, N, C, F = [], [], [], []; c = 0; L = M.lattice(m, cols, wrap=False); e = 1e-3; edge = np.tile(np.abs(s) > .999, m)
        gx, gz = (thick(x + e, zz) - thick(x - e, zz)) / (2 * e), (thick(x, zz + e) - thick(x, zz - e)) / (2 * e)
        for d in (-1, 1): V.append(np.stack([x, d * T, zz], 1)); N.append(unit(np.stack([-np.clip(gx, -4, 4), np.full(len(x), d * 1.), -np.clip(gz, -4, 4)], 1))); C.append(colour(x, zz, d)); F.append(L + c); c += len(x)
        for on, i, d in ((k > 0, 0, 1), (k < 2, m - 1, -1)):      # the bitten faces
            if on: r = np.arange(cols) + i * cols; V += [np.stack([x[r], -T[r], zz[r]], 1), np.stack([x[r], T[r], zz[r]], 1)]; N += [np.tile(unit(A(0, -.5, d)), (cols, 1)), np.tile(unit(A(0, .5, d)), (cols, 1))]; C += [np.tile(lin(flesh), (2 * cols, 1))]; F.append(M.lattice(2, cols, wrap=False) + c); c += 2 * cols
        out.append([np.vstack(V), np.vstack(N), np.vstack(C), np.vstack(F), 1])
    return out
def dot(P, R, col, k): v, n, f = M.egg(A(*P), A(*R), 6, 9); return v, n, np.tile(lin(col), (len(v), 1)), f
def join(piece, extra): v, n, c, f, g = piece; a, b, d, e = extra; return [np.vstack([v, a]), np.vstack([n, b]), np.vstack([c, d]), np.vstack([f, e + len(v)]), g]

def banana():
    h = .118; mid = lambda z: .050 - .062 * (1 - (z / h) ** 2); half = lambda z: .031 * np.clip(1 - np.abs(z / h) ** 5, 0, 1) ** .5 * (1 - .28 * smooth(.3, 1, np.abs(z) / h)) + .0035; Y, S, B = lin('ffc91f'), lin('e9a200'), lin('5a3a12')
    def col(x, z, d): u = np.clip((x - mid(z)) / half(z), -1, 1)[:, None]; e = smooth(.86, .97, np.abs(z) / h)[:, None]; c = Y * (1 - .45 * np.clip(u, 0, 1)) + S * .45 * np.clip(u, 0, 1); return c * (1 - e) + B * e
    return slab(half, mid, lambda x, z: .92 * np.sqrt(np.maximum(half(z) ** 2 - (x - mid(z)) ** 2, 0)), col, (.040, -.036), -h, h, flesh='fff0c4', dip=.012)
def apple():
    r = .082; half = lambda z: np.sqrt(np.maximum(r * r - (z / .93) ** 2, 1e-8)) * (1 + .10 * z / r); R, D, H = lin('e5202b'), lin('a80f22'), lin('ff8a5c'); th = lambda x, z: np.sqrt(np.maximum(half(z) ** 2 - x * x, 0)) * (1 - .30 * np.exp(-(x / .022) ** 2) * smooth(.045, .078, z))
    def col(x, z, d): k = smooth(-.03, .075, z + .35 * x)[:, None] * .35; b = smooth(-.02, -.08, z)[:, None] * .5; return (R * (1 - k) + H * k) * (1 - b) + D * b
    p = slab(half, lambda z: 0 * z, th, col, (.030, -.026), -.076, .076, flesh='fff4d6', dip=.020); t = np.linspace(0, 1, 5); v, n, f = M.tube(np.stack([.010 * t ** 2, 0 * t, .060 + .048 * t], 1), np.array([.0045, .0040, .0040, .0045, .0010]), 6, A(0, 1, 0)); p[0] = join(p[0], (v, n, np.tile(lin('6b4423'), (len(v), 1)), f))
    v, n, f = M.egg(A(0, 0, 0), A(.030, .006, .013), 7, 10); q = math.radians(-28); Q = np.array([[math.cos(q), 0, math.sin(q)], [0, 1, 0], [-math.sin(q), 0, math.cos(q)]]); p[0] = join(p[0], (v @ Q.T + A(.036, -.004, .098), n @ Q.T, np.tile(lin('4fb53a'), (len(v), 1)), f)); return p
def melon():
    r = .128; c = .058; half = lambda z: np.sqrt(np.maximum(r * r - (z - c) ** 2, 1e-8)); F, W, G = lin('f8394b'), lin('f4f8dc'), lin('2f9e44')
    def col(x, z, d): q = np.hypot(x, z - c) / r; a, b = smooth(.80, .84, q)[:, None], smooth(.90, .93, q)[:, None]; return (F * (1 - a) + W * a) * (1 - b) + G * b
    p = slab(half, lambda z: 0 * z, lambda x, z: .024 * np.clip((1 - (np.hypot(x, z - c) / r) ** 10), 0, 1) ** .5, col, (.026, -.010), c - r + .001, c, rows=(5, 6, 10), cols=25, flesh='f8394b', dip=.012)
    for k, x, z in ((0, -.075, .040), (0, .070, .042), (0, .0, .044), (1, -.040, .004), (1, .044, .004), (2, .0, -.034)): p[k] = join(p[k], dot((x, -.024, z), (.0050, .0035, .0085), '2b1214', 0))
    return p
def cookie():
    r = .092; half = lambda z: np.sqrt(np.maximum(r * r - z * z, 1e-8)); B, E = lin('dfa052'), lin('b5712c')
    def col(x, z, d): q = smooth(.72, 1, np.hypot(x, z) / r)[:, None]; m = .5 + .5 * np.sin(x * 210 + 1) * np.sin(z * 190); return (B * (1 - q) + E * q) * (.93 + .07 * m[:, None])
    p = slab(half, lambda z: 0 * z, lambda x, z: .020 * np.clip(1 - (np.hypot(x, z) / r) ** 4, 0, 1) ** .5, col, (.034, -.030), -r + .001, r - .001, flesh='f0c27c', dip=.020)
    for k, x, z in ((0, -.030, .058), (0, .034, .050), (1, -.052, .012), (1, .004, .010), (1, .056, .002), (2, -.030, -.048), (2, .026, -.060)): p[k] = join(p[k], dot((x, -.0185, z), (.0125, .0060, .0110), '3d1d10', 0))
    return p
def foods(): return dict(banana=banana(), apple=apple(), melon=melon(), cookie=cookie())
if __name__ == '__main__':
    D = light(); print('monkey', len(D['v']), 'vertices', len(D['f']), 'triangles', D['tufts'], 'tufts'); [print(k, [len(q[3]) for q in p], 'half size', np.abs(np.vstack([q[0] for q in p])).max(0).round(3)) for k, p in foods().items()]
