"""Blue monkey, stage B5: rainbow headphones and coloured sparks, both made from formulas.
Must be imported before b1_moves, because it gives the skeleton one more bone:
  phones     sits in the head and is moved by the clips (pops on, lifts off)
  phones_on  hangs on it and carries the shape; the app switches it on and off, no clip touches it
SPARKS small stars fly around when the headphones come and go."""
import math
import numpy as np
import b1_monkey as M
from b1_monkey import A, unit, lin, smooth
MIDDLE = A(0, 0, .56); SPARKS = 10
if 'phones' not in M.BONES: M.BONES['phones'] = ('head', MIDDLE.copy()); M.IX['phones'] = len(M.NAMES); M.NAMES.append('phones')
CUP = A(.284, -.052, .792); CUPD = unit(A(.66, -.75, .02)); TOPP = A(0, .030, 1.030)      # left cup, where it looks to, top of the band
TONE = A(.90, .80, .80)
def hue(h):
    """soft rainbow, h = 0 .. 1 from pink over yellow and green to violet"""
    C = [lin(c) for c in ('ff4f9a', 'ff8a3c', 'ffd23c', '58d668', '38b6f0', '9a6bf5', 'ff4f9a')]; x = np.clip(h, 0, 1) * (len(C) - 1); i = np.minimum(x.astype(int), len(C) - 2); f = (x - i)[:, None]; C = np.array(C); return C[i] * (1 - f) + C[i + 1] * f
def phones():
    """-> v, n, colour, faces around MIDDLE"""
    V, N, C, F = [], [], [], []; k = 0
    def add(v, n, c, f): nonlocal k; V.append(v); N.append(n); C.append(np.broadcast_to(c, v.shape)); F.append(np.asarray(f) + k); k += len(v)
    q = np.linspace(0, math.pi, 33); a = A(.272, 0, .800); c = np.stack([a[0] * np.cos(q), -.030 + .060 * np.sin(q), a[2] + (TOPP[2] - a[2]) * np.sin(q)], 1); v, n, f = M.tube(c, np.full(33, .0195), 10, A(0, 1, 0))[:3]; add(v, n, hue(np.repeat(np.linspace(0, 1, 33), 10)), f)
    q = np.linspace(.62, math.pi - .62, 17); c = np.stack([.258 * np.cos(q), -.030 + .060 * np.sin(q), a[2] + (TOPP[2] - .014 - a[2]) * np.sin(q)], 1); v, n, f = M.tube(c, .021 * np.sin(np.linspace(.35, math.pi - .35, 17)) ** .4, 8, A(0, 1, 0))[:3]; add(v, n, lin('fff3e6'), f)      # soft lining
    for g in (1, -1):
        d = CUPD * A(g, 1, 1); s = unit(np.cross(d, A(0, 0, 1))); Q = np.stack([s, d, np.cross(s, d)], 1)      # own y axis = outward
        for r, th, off, col, nu, nv in ((.092, .036, .000, 'ff5fa2', 10, 22), (.077, .034, .020, 'ffc928', 9, 20), (.053, .032, .030, 'ff5fa2', 8, 16), (.034, .030, .037, 'fff3e6', 7, 14)):
            v, n, f = M.egg(A(0, 0, 0), A(r, r, th), nu, nv); R = Q @ np.array([[1, 0, 0], [0, 0, 1], [0, 1, 0]], float); add(v @ R.T + CUP * A(g, 1, 1) + d * off, n @ R.T, lin(col), f)
    v, n, c, f = np.vstack(V), np.vstack(N), np.vstack(C), np.vstack(F); t = v[f]; flip = (np.cross(t[:, 1] - t[:, 0], t[:, 2] - t[:, 0]) * n[f].sum(1)).sum(1) < 0; f = np.where(flip[:, None], f[:, ::-1], f); ok = np.linalg.norm(np.cross(t[:, 1] - t[:, 0], t[:, 2] - t[:, 0]), axis=1) > 1e-10; return v - MIDDLE, n, np.clip(c * TONE, 0, 1), f[ok]
def sparks():
    """-> for every spark v, n, colour, faces: a small star with four points"""
    out = []; a = np.arange(8) * math.pi / 4 + math.pi / 2; r = np.where(np.arange(8) % 2 == 0, .040, .012); rim = np.stack([r * np.cos(a), 0 * a, r * np.sin(a)], 1); fan = np.array([(0, 1 + j, 1 + (j + 1) % 8) for j in range(8)])
    for i in range(SPARKS):
        V, N, F = [], [], []
        for k, s in enumerate((-1, 1)): v = np.vstack([[0, s * .010, 0], rim]); V.append(v); N.append(unit(v * .4 + A(0, s, 0))); F.append((fan if s < 0 else fan[:, ::-1]) + 9 * k)
        c = hue(np.array([(i * .37) % 1]))[0] if i % 5 else lin('ffffff'); v, n, f = np.vstack(V), np.vstack(N), np.vstack(F); t = v[f]; flip = (np.cross(t[:, 1] - t[:, 0], t[:, 2] - t[:, 0]) * n[f].sum(1)).sum(1) < 0; out.append((v, n, np.tile(np.clip(c * TONE * 1.05, 0, 1), (len(v), 1)), np.where(flip[:, None], f[:, ::-1], f)))
    return out
if __name__ == '__main__': v, n, c, f = phones(); print('headphones', len(v), 'vertices', len(f), 'triangles', (v + MIDDLE).min(0).round(3), (v + MIDDLE).max(0).round(3))
