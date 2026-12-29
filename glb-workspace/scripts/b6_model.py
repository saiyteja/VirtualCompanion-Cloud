"""Blue monkey, stage B6: a sleeping cap with a swinging tip and a blanket, both made from formulas.
Must be imported before b1_moves, because it gives the skeleton more bones:
  cap        sits in the head and is moved by the clips; cap_on hangs on it and is switched on and off by the app
  cap_1..7   the soft tip, one ring of the cap on every bone; the last one carries the bobble
  blanket    lies on the floor behind the feet and is moved by the clips; blanket_on carries the shape, for the app
  hair_on    carries the tuft of hair, so that the app can hide it under the cap; no clip touches it"""
import math
import numpy as np
import b5_model as P5                    # first: the bone of the headphones
import b1_monkey as M
from b1_monkey import A, unit, lin, smooth
LINKS = 7; MIDDLE = P5.MIDDLE
BASE = A(0, .012, .905); TILT = math.radians(15)                                # middle of the brim; the front sits higher, above the brows
STEP = np.array([.052, .054, .052, .050, .048, .046, .046]); WIDE = np.array([.186, .183, .162, .132, .099, .069, .044, .026])
UPD = A(0, math.sin(TILT), math.cos(TILT))
LONG = .490                               # the blanket reaches from its foot end (its bone) this far toward the head
def bone(n, parent, at): M.BONES[n] = (parent, np.asarray(at, float).copy()); M.IX[n] = len(M.NAMES); M.NAMES.append(n)
if 'cap' not in M.BONES:
    bone('cap', 'head', BASE); bone('cap_on', 'cap', BASE)
    for i in range(LINKS): bone(f'cap_{i + 1}', 'cap_on' if i == 0 else f'cap_{i}', BASE)      # stored pushed together, so that it fits into the camera box; every clip pulls it out
    bone('blanket', 'root', MIDDLE); bone('blanket_on', 'blanket', MIDDLE); bone('hair_on', 'hair', M.BONES['hair'][1])
CORAL, DEEP_, CREAM, SUN = lin('ff7468'), lin('ee5560'), lin('fff1dc'), lin('ffc938'); TONE = A(.92, .82, .80)

def turned(f, v, n):
    """faces whose front looks along the normals"""
    t = v[f]; c = np.cross(t[:, 1] - t[:, 0], t[:, 2] - t[:, 0]); flip = (c * n[f].sum(1)).sum(1) < 0; f = np.where(flip[:, None], f[:, ::-1], f); return f[np.linalg.norm(c, axis=1) > 1e-10]
def cap():
    """-> v (around MIDDLE), n, colour, faces, bone of every vertex"""
    V, N, C, F, B = [], [], [], [], []; k = 0; nv = 40; s, t = A(1, 0, 0), np.cross(UPD, A(1, 0, 0)); th = np.arange(nv) * 2 * math.pi / nv
    def add(v, n, c, f, b): nonlocal k; V.append(v); N.append(unit(n)); C.append(np.broadcast_to(c, v.shape)); F.append(turned(np.asarray(f), v, n) + k); B.append(np.broadcast_to(b, len(v))); k += len(v)
    ring = np.cos(th)[:, None] * s + np.sin(th)[:, None] * t; flat = lambda r, z: ring * (r * (1 - .10 * np.abs(np.sin(th)) * smooth(.10, .19, r)))[:, None] + BASE + UPD * z
    zs = np.r_[0, np.cumsum(STEP)]; rows, bones = [], []
    for i in range(LINKS + 1): rows.append(flat(np.full(nv, WIDE[i]), zs[i])); bones.append('cap_on' if i == 0 else f'cap_{i}' if i < LINKS else f'cap_{LINKS}')
    v = np.vstack(rows); slope = np.gradient(WIDE, zs); n = np.vstack([ring - UPD * slope[i] for i in range(LINKS + 1)]); u = np.tile(th, LINKS + 1); z = np.repeat(zs, nv); col = np.tile(CORAL, (len(v), 1)); stripe = (np.repeat(np.arange(LINKS + 1), nv) % 2 == 1); col[stripe] = CREAM * A(1, .93, .90)
    # every stripe has its own two rings, so that the colours meet in a clear line
    for i in range(LINKS): a = np.vstack([rows[i], rows[i + 1]]); m = np.vstack([n[i * nv:(i + 1) * nv], n[(i + 1) * nv:(i + 2) * nv]]); add(a, m, CORAL if i % 2 == 0 else CREAM * A(1, .90, .86), M.lattice(2, nv), np.repeat([M.IX[bones[i]], M.IX[bones[i + 1]]], nv))
    # the brim: a soft roll around the head
    q = np.linspace(0, 2 * math.pi, 41)[:-1]; path = flat(np.full(nv, .190), .004); a = np.arange(9) * 2 * math.pi / 9; out = unit(ring); rr = .030 * (1 + .05 * np.sin(7 * th)); P = (path[:, None] + (np.cos(a)[None, :, None] * out[:, None] + np.sin(a)[None, :, None] * UPD) * rr[:, None, None]).reshape(-1, 3); Q = (np.cos(a)[None, :, None] * out[:, None] + np.sin(a)[None, :, None] * UPD).reshape(-1, 3)
    f = [(i * 9 + j, ((i + 1) % nv) * 9 + j, ((i + 1) % nv) * 9 + (j + 1) % 9) for i in range(nv) for j in range(9)] + [(i * 9 + j, ((i + 1) % nv) * 9 + (j + 1) % 9, i * 9 + (j + 1) % 9) for i in range(nv) for j in range(9)]; add(P, Q, CREAM, f, M.IX['cap_on'])
    v, n, f = M.egg(A(0, 0, 0), A(.050, .050, .050), 12, 16); bump = 1 + .07 * np.sin(9 * np.arctan2(n[:, 1], n[:, 0])) * np.sin(7 * np.arccos(np.clip(n[:, 2], -1, 1))); add(v * bump[:, None] + BASE + UPD * (zs[-1] + .030), n, SUN, f, M.IX[f'cap_{LINKS}'])
    b = np.concatenate(B); far = np.array([zs[max(0, int(M.NAMES[i][4:]) - 1)] if M.NAMES[i][4:].isdigit() else 0. for i in b]); return np.vstack(V) - MIDDLE - UPD * far[:, None], np.vstack(N), np.clip(np.vstack(C) * TONE, 0, 1), np.vstack(F), b

NX, NA = 30, 44
def dome(points):
    """height of the blanket over a cloud of body points (x along the body, foot end at 0, head toward -x):
    -> radius for every (x, angle). Angle 0 = floor in front, pi = floor behind; the same in front and behind, so that it can be turned around"""
    from scipy.ndimage import gaussian_filter, maximum_filter
    xs = np.linspace(-LONG, 0, NX); an = np.linspace(0, math.pi, NA); y, z = points[:, 1], np.maximum(points[:, 2], 0); r, a = np.hypot(y, z), np.arctan2(z, -y); a = np.where(a > math.pi, 0, a); R = np.zeros((NX, NA)); i = np.round((points[:, 0] + LONG) / LONG * (NX - 1)).astype(int); j = np.round(a / math.pi * (NA - 1)).astype(int); ok = (i >= 0) & (i < NX); np.maximum.at(R, (i[ok], j[ok]), r[ok]); R = np.maximum(R, R[:, ::-1])
    R = maximum_filter(R, (3, 5)); R = gaussian_filter(R, (1.8, 2.8), mode='nearest') + .024; return xs, an, R
def blanket(points):
    """-> v (around MIDDLE), n, colour, faces of a blanket that lies over the given points"""
    xs, an, R = dome(points); e = np.clip(-xs / .060, 0, 1); end = np.maximum(1 - (1 - e) ** 2.4, .02) ** .5; R = R * end[:, None]
    X, T = np.meshgrid(xs, an, indexing='ij'); floor = np.exp(-(np.minimum(T, math.pi - T) / .30) ** 2); fold = np.sin(X * 34 + 2.2 * np.sin(T * 2)) * .0045 + np.sin(X * 17 + T * 5) * .0045 * np.sin(T) + floor * .013 * (1 + np.sin(X * 46 + 1)); R = R + fold
    Y, Z = -R * np.cos(T), R * np.sin(T) + .004; v = np.stack([X, Y, Z], -1).reshape(-1, 3); g = v.reshape(NX, NA, 3); n = np.cross(np.gradient(g, axis=0), np.gradient(g, axis=1)).reshape(-1, 3); mid = np.stack([X * 0, -np.cos(T), np.sin(T)], -1).reshape(-1, 3); n = unit(n * np.sign((n * mid).sum(1, keepdims=True) + 1e-9)); L = M.lattice(NX, NA, wrap=False)
    x = v[:, 0]; col = CORAL * (.95 + .05 * np.sin(x * 34 + 1))[:, None]
    V, N, C, F = [v, v - n * .010], [n, -n], [col, np.tile(DEEP_ * .8, (len(v), 1))], [turned(L, v, n), turned(L, v - n * .010, -n) + len(v)]; k = 2 * len(v)
    # rolled hem at the head end, turned over like on a real bed
    c = g[0] + A(-.004, 0, 0); a = np.arange(9) * 2 * math.pi / 9; o = n.reshape(NX, NA, 3)[0]; w = A(-1, 0, 0); P = (c[:, None] + (np.cos(a)[None, :, None] * o[:, None] + np.sin(a)[None, :, None] * w) * A(1, 1, 1) * .024).reshape(-1, 3); Q = (np.cos(a)[None, :, None] * o[:, None] + np.sin(a)[None, :, None] * w).reshape(-1, 3); V.append(P); N.append(Q); C.append(np.tile(CREAM, (len(P), 1))); F.append(turned(M.lattice(NA, 9), P, Q) + k)
    # round spots, laid on the surface like bricks
    from scipy.ndimage import map_coordinates
    k += len(P); arc = np.linalg.norm(np.diff(g, axis=1), axis=2); arc = np.cumsum(np.c_[np.zeros(NX), arc], axis=1); nn = n.reshape(NX, NA, 3); w = np.arange(12) * math.pi / 6; da, db, r = .086, .082, .0165
    for row in range(1, 7):
        x0 = -LONG + .012 + db * row * .86
        if x0 > -.045: break
        i = (x0 + LONG) / LONG * (NX - 1); full = np.interp(i, np.arange(NX), arc[:, -1]); m = int(full / da)
        for j in range(m + 1):
            s0 = full / 2 + (j - m / 2 + .5 * (row % 2)) * da
            if not .03 < s0 < full - .03: continue
            u = np.r_[0, np.cos(w)] * r; q = np.r_[0, np.sin(w)] * r; I = i + u / LONG * (NX - 1); c = arc[int(round(i))]; Jx = np.interp(s0 + q, c, np.arange(NA)); at = lambda a: np.stack([map_coordinates(a[..., d], [I, Jx], order=1, mode='nearest') for d in range(3)], 1); N1 = unit(at(nn)); P1 = at(g) + N1 * .0035; V.append(P1); N.append(N1); C.append(np.tile(CREAM, (13, 1))); F.append(turned(np.array([(0, 1 + a, 1 + (a + 1) % 12) for a in range(12)]), P1, N1) + k); k += 13
    return np.vstack(V) + 0, np.vstack(N), np.clip(np.vstack(C) * TONE, 0, 1), np.vstack(F)
if __name__ == '__main__': v, n, c, f, b = cap(); print('cap', len(v), 'vertices', len(f), 'triangles', (v + MIDDLE).min(0).round(3), (v + MIDDLE).max(0).round(3))
